package br.com.casaemdia.integration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.casaemdia.data.local.AppDatabase
import br.com.casaemdia.data.local.InventoryItemEntity
import br.com.casaemdia.data.local.ShoppingItemEntity
import br.com.casaemdia.data.remote.FirestoreDataSource
import br.com.casaemdia.data.remote.FirestoreSync
import br.com.casaemdia.data.remote.inventoryEntityFrom
import br.com.casaemdia.data.remote.shoppingEntityFrom
import br.com.casaemdia.domain.model.AuthState
import br.com.casaemdia.domain.model.UserSession
import br.com.casaemdia.domain.repository.AuthRepository
import br.com.casaemdia.domain.repository.GoogleCredentialProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integração do app com o Firestore e o Auth do emulador: o [FirestoreDataSource] e o
 * [FirestoreSync] de verdade, com as regras de segurança de firestore.rules aplicadas.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreIntegrationTest {

    private val clients = mutableListOf<EmulatorClient>()
    private var syncScope: CoroutineScope? = null
    private var db: AppDatabase? = null

    @After
    fun tearDown() {
        syncScope?.cancel()
        db?.close()
        clients.forEach { it.close() }
    }

    private fun client() = EmulatorClient().also { clients += it }

    private fun stock(id: String, name: String = "Arroz", quantity: Double = 1.0) = InventoryItemEntity(
        id = id, name = name, category = "FOOD", quantity = quantity, unit = "KG",
        minQuantity = 1.0, expirationEpochDay = 20_100L, location = "PANTRY", notes = "integral",
        createdAt = 1_700_000_000_000L,
    )

    private fun EmulatorClient.serverDoc(path: String) = firestore.document(path).get(Source.SERVER).awaitResult()

    private fun assertPermissionDenied(block: () -> Unit) {
        try {
            block()
            fail("Esperava PERMISSION_DENIED das regras de segurança")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun savedInventoryItemReachesServerWithAllFields() {
        val alice = client()
        val uid = alice.signUpNewUser().uid
        val remote = FirestoreDataSource(alice.firestore, alice.auth)
        val item = stock(remote.newInventoryId())

        remote.saveInventory(item)
        alice.firestore.waitForPendingWrites().awaitResult()

        val doc = alice.serverDoc("users/$uid/inventory/${item.id}")
        assertEquals(item, inventoryEntityFrom(doc.id, doc.data.orEmpty()))
    }

    @Test
    fun purchaseMarksEntryAndRestocksInventoryInOneBatch() {
        val alice = client()
        val uid = alice.signUpNewUser().uid
        val remote = FirestoreDataSource(alice.firestore, alice.auth)
        val stockId = remote.newInventoryId()
        val entryId = remote.newShoppingId()
        remote.saveInventory(stock(stockId, quantity = 1.0))
        remote.saveShopping(
            ShoppingItemEntity(entryId, "Arroz", quantity = 2.0, unit = "KG", purchased = false, inventoryItemId = stockId),
        )
        alice.firestore.waitForPendingWrites().awaitResult()

        remote.setPurchased(entryId, purchased = true, inventoryItemId = stockId, stockDelta = 2.0)
        alice.firestore.waitForPendingWrites().awaitResult()

        val entry = alice.serverDoc("users/$uid/shopping/$entryId")
        val restocked = alice.serverDoc("users/$uid/inventory/$stockId")
        assertTrue(shoppingEntityFrom(entry.id, entry.data.orEmpty()).purchased)
        assertEquals(3.0, inventoryEntityFrom(restocked.id, restocked.data.orEmpty()).quantity, 0.0)
    }

    @Test
    fun userCannotReadOrWriteAnotherUsersData() {
        val alice = client()
        val aliceUid = alice.signUpNewUser().uid
        val aliceRemote = FirestoreDataSource(alice.firestore, alice.auth)
        val itemId = aliceRemote.newInventoryId()
        aliceRemote.saveInventory(stock(itemId))
        alice.firestore.waitForPendingWrites().awaitResult()

        val bob = client()
        bob.signUpNewUser()

        assertPermissionDenied { bob.serverDoc("users/$aliceUid/inventory/$itemId") }
        assertPermissionDenied {
            bob.firestore.document("users/$aliceUid/inventory/invasor").set(mapOf("name" to "x")).awaitResult()
        }
    }

    @Test
    fun signedOutClientCannotReadAnything() {
        val alice = client()
        val aliceUid = alice.signUpNewUser().uid
        val anonymous = client()

        assertPermissionDenied { anonymous.serverDoc("users/$aliceUid/inventory/qualquer") }
    }

    @Test
    fun syncMirrorsFirestoreIntoRoomAndClearsItOnSignOut() {
        val alice = client()
        val user = alice.signUpNewUser()
        val remote = FirestoreDataSource(alice.firestore, alice.auth)
        val authState = MutableStateFlow<AuthState>(AuthState.Authenticated(UserSession(user.uid, user.email.orEmpty())))
        val room = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { db = it }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { syncScope = it }

        FirestoreSync(StateAuthRepository(authState), remote, room, scope).start()
        val item = stock(remote.newInventoryId(), name = "Feijão")
        remote.saveInventory(item)

        idleUntil(what = "o item chegar ao Room") {
            runBlocking { room.inventoryDao().getById(item.id) } == item
        }

        authState.value = AuthState.Unauthenticated
        idleUntil(what = "o Room ser limpo no logout") {
            runBlocking { room.inventoryDao().getById(item.id) } == null
        }
    }

    /** AuthRepository mínimo: o FirestoreSync só usa o authState. */
    private class StateAuthRepository(override val authState: StateFlow<AuthState>) : AuthRepository {
        override suspend fun signInWithGoogle(provider: GoogleCredentialProvider) = error("não usado")
        override suspend fun signOut() = Unit
    }
}
