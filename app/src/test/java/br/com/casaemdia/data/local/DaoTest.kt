package br.com.casaemdia.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** DAOs contra um banco Room real em memória (Robolectric), com o SQL de verdade. */
@RunWith(AndroidJUnit4::class)
class DaoTest {

    private lateinit var db: AppDatabase
    private val inventory get() = db.inventoryDao()
    private val shopping get() = db.shoppingDao()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun stock(id: String, name: String) = InventoryItemEntity(
        id = id, name = name, category = "FOOD", quantity = 1.0, unit = "UNIT",
        minQuantity = 1.0, expirationEpochDay = null, location = "PANTRY", notes = "", createdAt = 0,
    )

    private fun entry(id: String, name: String, purchased: Boolean = false) = ShoppingItemEntity(
        id = id, name = name, quantity = 1.0, unit = "UNIT", purchased = purchased, inventoryItemId = null,
    )

    @Test
    fun inventoryIsListedByNameIgnoringCase() = runTest {
        // Sem COLLATE NOCASE (ordem binária) o "Cebola" viria primeiro, porque maiúsculas vêm
        // antes das minúsculas; ignorando maiúsculas, a ordem é a alfabética.
        inventory.insertAll(listOf(stock("1", "banana"), stock("2", "Cebola"), stock("3", "abacaxi")))

        assertEquals(listOf("abacaxi", "banana", "Cebola"), inventory.observeAll().first().map { it.name })
    }

    @Test
    fun inventoryGetAndObserveById() = runTest {
        inventory.insertAll(listOf(stock("abc", "Leite")))

        assertEquals("Leite", inventory.getById("abc")?.name)
        assertEquals("Leite", inventory.observeById("abc").first()?.name)
        assertNull(inventory.getById("nao-existe"))
    }

    @Test
    fun insertAllReplacesItemsWithSameId() = runTest {
        inventory.insertAll(listOf(stock("1", "Arroz")))
        inventory.insertAll(listOf(stock("1", "Arroz integral")))

        assertEquals(listOf("Arroz integral"), inventory.observeAll().first().map { it.name })
    }

    @Test
    fun deleteAllEmptiesInventory() = runTest {
        inventory.insertAll(listOf(stock("1", "Arroz"), stock("2", "Feijão")))

        inventory.deleteAll()

        assertTrue(inventory.observeAll().first().isEmpty())
    }

    @Test
    fun shoppingListsPendingBeforePurchasedThenByNameIgnoringCase() = runTest {
        // Nos dois grupos, a ordem binária (sem COLLATE NOCASE) poria a palavra com maiúscula
        // primeiro ("Café" antes de "arroz", "Pão" antes de "azeite").
        shopping.insertAll(
            listOf(
                entry("1", "Pão", purchased = true),
                entry("2", "detergente"),
                entry("3", "Café"),
                entry("4", "azeite", purchased = true),
                entry("5", "arroz"),
            ),
        )

        assertEquals(
            listOf("arroz", "Café", "detergente", "azeite", "Pão"),
            shopping.observeAll().first().map { it.name },
        )
    }

    @Test
    fun purchasedIdsReturnsOnlyBoughtItems() = runTest {
        shopping.insertAll(listOf(entry("1", "Arroz", purchased = true), entry("2", "Pão"), entry("3", "Café", purchased = true)))

        assertEquals(setOf("1", "3"), shopping.purchasedIds().toSet())
    }

    @Test
    fun shoppingGetByIdAndDeleteAll() = runTest {
        shopping.insertAll(listOf(entry("x", "Arroz")))
        assertEquals("Arroz", shopping.getById("x")?.name)

        shopping.deleteAll()

        assertNull(shopping.getById("x"))
    }
}
