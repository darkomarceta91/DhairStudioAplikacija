package ba.dhairstudio.salonmanager.data.firebase

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import ba.dhairstudio.salonmanager.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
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

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> = runCatching {
        val credentialManager = CredentialManager.create(activityContext)

        val credentialResponse = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                .setAutoSelectEnabled(false)
                .build()
            credentialManager.getCredential(
                request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build(),
                context = activityContext
            )
        } catch (_: NoCredentialException) {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(
                BuildConfig.GOOGLE_WEB_CLIENT_ID
            ).build()
            credentialManager.getCredential(
                request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build(),
                context = activityContext
            )
        }

        val credential = credentialResponse.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(
                googleIdTokenCredential.idToken,
                null
            )
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user ?: error("Google prijava nije vratila korisnika.")
            if (!user.isEmailVerified) {
                auth.signOut()
                error("Vaš Google nalog nema verifikovanu email adresu.")
            }
            user
        } else {
            error("Nepodržan tip Google kredencijala.")
        }
    }.recoverCatching { err ->
        throw IllegalStateException(mapAuthError(err), err)
    }

    suspend fun signOut(context: Context) {
        auth.signOut()
        runCatching {
            CredentialManager.create(context)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }

    companion object {
        fun mapAuthError(err: Throwable): String = when (err) {
            is GetCredentialCancellationException -> "Google prijava je otkazana."
            is NoCredentialException ->
                "Na uređaju nije pronađen Google nalog ili je pogrešan Web Client ID / SHA-1 u Firebase projektu."
            is GetCredentialException ->
                "Google prijava nije uspjela (${err.type}): ${err.localizedMessage ?: "provjerite Google Play Services i SHA-1 u Firebase Console."}"
            is FirebaseAuthException ->
                "Firebase Auth greška (${err.errorCode}): ${err.localizedMessage ?: "prijava nije uspjela."}"
            else -> err.localizedMessage ?: "Prijava putem Google naloga nije uspjela."
        }

        fun mapFirestoreError(err: Throwable, contextLabel: String): String {
            if (err is FirebaseFirestoreException) {
                return when (err.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "Nedostaje dozvola ($contextLabel): provjerite da li je vaš Google nalog verifikovan, da li je profil u kolekciji users aktivan i da li su primijenjena Firestore pravila."
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        "Baza ili dokument nije pronađen ($contextLabel): provjerite da li je Android povezan na Firebase projekat i bazu ${BuildConfig.FIRESTORE_DATABASE_ID}."
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                        "Neispravna konfiguracija baze ($contextLabel): ${err.localizedMessage ?: "provjerite naziv Firestore baze."}"
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Nema veze sa Firestore serverom ($contextLabel) — koriste se lokalno keširani podaci."
                    FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                        "Sesija je istekla. Prijavite se ponovo putem Google naloga."
                    else ->
                        "Greška sinhronizacije ($contextLabel · ${err.code.name}): ${err.localizedMessage ?: "nepoznata greška."}"
                }
            }
            return "Greška ($contextLabel): ${err.localizedMessage ?: err.toString()}"
        }
    }
}
