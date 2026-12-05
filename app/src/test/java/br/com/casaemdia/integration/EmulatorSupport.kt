package br.com.casaemdia.integration

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import java.util.UUID
import org.junit.Assert.fail
import org.robolectric.Shadows.shadowOf

/**
 * Apoio aos testes de integração contra o Firebase Emulator Suite (Auth em 9099, Firestore em
 * 8080, regras de firestore.rules). Rodam só com -PfirebaseEmulator=true, dentro de
 * `firebase emulators:exec` (ver .github/workflows/android-ci.yml).
 *
 * Cada [EmulatorClient] é um FirebaseApp separado, com seu próprio login: assim um teste
 * simula dois usuários diferentes. O projeto "demo-…" não existe de verdade; o emulador o aceita
 * sem credenciais e nada sai da máquina.
 */
internal const val EMULATOR_HOST = "127.0.0.1"
internal const val PROJECT_ID = "demo-casa-em-dia"

internal class EmulatorClient {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val app: FirebaseApp = FirebaseApp.initializeApp(
        context,
        FirebaseOptions.Builder()
            .setProjectId(PROJECT_ID)
            .setApplicationId("1:000000000000:android:0000000000000000")
            .setApiKey("chave-falsa-para-o-emulador")
            .build(),
        "teste-${UUID.randomUUID()}",
    )

    val auth: FirebaseAuth = FirebaseAuth.getInstance(app).apply { useEmulator(EMULATOR_HOST, 9099) }
    val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(app).apply {
        useEmulator(EMULATOR_HOST, 8080)
        // Sem cache em disco: cada teste começa limpo e lê do emulador.
        firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings {}) }
    }

    /** Cria um usuário novo (e-mail único) no emulador do Auth e entra com ele. */
    fun signUpNewUser(): FirebaseUser {
        val email = "teste-${UUID.randomUUID()}@exemplo.com"
        return auth.createUserWithEmailAndPassword(email, "senha-de-teste").awaitResult().user
            ?: error("O emulador não devolveu o usuário")
    }

    fun close() {
        runCatching { firestore.terminate().awaitResult() }
        app.delete()
    }
}

/**
 * Espera [condition] ficar verdadeira. No Robolectric o teste roda na thread principal e os
 * callbacks do Firebase são entregues nela, então é preciso "rodar" a fila principal enquanto espera.
 */
internal fun idleUntil(timeoutMs: Long = 20_000, what: String = "condição", condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition()) {
        shadowOf(Looper.getMainLooper()).idle()
        if (System.currentTimeMillis() > deadline) fail("Tempo esgotado esperando: $what")
        Thread.sleep(20)
    }
}

/** Espera a Task terminar (sem bloquear a fila principal) e devolve o resultado ou lança o erro. */
internal fun <T> Task<T>.awaitResult(): T {
    idleUntil(what = "Task do Firebase") { isComplete }
    exception?.let { throw it }
    return result
}
