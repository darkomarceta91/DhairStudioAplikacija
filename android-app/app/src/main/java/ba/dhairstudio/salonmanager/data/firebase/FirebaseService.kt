package ba.dhairstudio.salonmanager.data.firebase

import ba.dhairstudio.salonmanager.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseService {

    private val app: FirebaseApp = FirebaseApp.getInstance()
    val auth: FirebaseAuth = FirebaseAuth.getInstance(app)

    // CRITICAL: Must target the exact named Firestore database shared with the PWA
    val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        app,
        BuildConfig.FIRESTORE_DATABASE_ID
    ).apply {
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
    }

    fun observeAuthUser(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithEmailAndPassword(email: String, password: String): Result<FirebaseUser> = runCatching {
        val result = auth.signInWithEmailAndPassword(email, password).await()
        result.user ?: error("Prijava nije vratila korisničku sesiju.")
    }.recoverCatching { err ->
        throw IllegalStateException(mapAuthError(err), err)
    }

    suspend fun sendEmailVerification(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("Nema aktivne sesije.")
        user.sendEmailVerification().await()
        Unit
    }

    suspend fun reloadCurrentUser(): Result<FirebaseUser> = runCatching {
        val user = auth.currentUser ?: error("Nema aktivne sesije.")
        user.reload().await()
        val refreshed = auth.currentUser ?: error("Nema aktivne sesije.")
        if (refreshed.isEmailVerified) {
            refreshed.getIdToken(true).await()
        }
        refreshed
    }

    suspend fun verifyActionPassword(password: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("Nema aktivne prijavljene sesije za provjeru lozinke.")
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: error("Nema aktivne e-mail adrese za provjeru lozinke.")
        if (password.isBlank()) error("Unesite lozinku za potvrdu brisanja.")
        val cred = EmailAuthProvider.getCredential(email, password)
        user.reauthenticate(cred).await()
        Unit
    }.recoverCatching { err ->
        val mapped = when {
            err is FirebaseAuthInvalidCredentialsException -> "Pogrešna lozinka. Pokušajte ponovo."
            err is FirebaseTooManyRequestsException -> "Previše neuspješnih pokušaja. Sačekajte minut i pokušajte ponovo."
            err is FirebaseAuthException && err.errorCode in setOf(
                "ERROR_WRONG_PASSWORD",
                "ERROR_INVALID_CREDENTIAL",
                "ERROR_INVALID_LOGIN_CREDENTIALS"
            ) -> "Pogrešna lozinka. Pokušajte ponovo."
            else -> err.localizedMessage ?: "Provjera lozinke nije uspjela. Pokušajte ponovo."
        }
        throw IllegalStateException(mapped, err)
    }

    fun signOut() {
        auth.signOut()
    }

    companion object {
        fun mapAuthError(err: Throwable): String = when (err) {
            is FirebaseAuthInvalidCredentialsException,
            is FirebaseAuthInvalidUserException -> {
                if (err is FirebaseAuthException && err.errorCode == "ERROR_USER_DISABLED") {
                    "Pristup za ovaj nalog je deaktiviran u Firebase Authentication konzoli."
                } else {
                    "Neispravno korisničko ime ili lozinka, ili Email/Password prijava još nije povezana sa postojećim Firebase nalogom."
                }
            }
            is FirebaseNetworkException ->
                "Mrežna greška pri prijavi. Provjerite internet vezu."
            is FirebaseTooManyRequestsException ->
                "Previše neuspješnih pokušaja prijave. Pokušajte ponovo za nekoliko minuta."
            is FirebaseAuthException -> when (err.errorCode) {
                "ERROR_INVALID_CREDENTIAL",
                "ERROR_WRONG_PASSWORD",
                "ERROR_USER_NOT_FOUND",
                "ERROR_INVALID_EMAIL" ->
                    "Neispravno korisničko ime ili lozinka, ili Email/Password prijava još nije povezana sa postojećim Firebase nalogom."
                "ERROR_USER_DISABLED" ->
                    "Pristup za ovaj nalog je deaktiviran u Firebase Authentication konzoli."
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Email/Password prijava nije uključena u Firebase Authentication konzoli."
                else ->
                    "Prijava nije uspjela. Pokušajte ponovo."
            }
            else ->
                "Prijava nije uspjela. Pokušajte ponovo."
        }

        fun mapFirestoreError(err: Throwable, contextLabel: String): String {
            if (err is FirebaseFirestoreException) {
                return when (err.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "Nedostaje dozvola ($contextLabel): provjerite da li je ovaj nalog odobren u kolekciji users za salon ${BuildConfig.SALON_ID}."
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        "Baza ili dokument nije pronađen ($contextLabel): provjerite da li je Android povezan na Firebase projekat i bazu ${BuildConfig.FIRESTORE_DATABASE_ID}."
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                        "Neispravna konfiguracija baze ($contextLabel): ${err.localizedMessage ?: "provjerite naziv Firestore baze."}"
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Nema veze sa Firestore serverom ($contextLabel) — koriste se lokalno keširani podaci."
                    FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                        "Nema aktivne Firebase sesije — prijavite se ponovo."
                    else ->
                        "Greška sinhronizacije ($contextLabel · ${err.code.name}): ${err.localizedMessage ?: "nepoznata greška."}"
                }
            }
            return "Greška ($contextLabel): ${err.localizedMessage ?: err.toString()}"
        }
    }
}
