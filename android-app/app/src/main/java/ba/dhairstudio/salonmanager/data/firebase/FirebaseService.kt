package ba.dhairstudio.salonmanager.data.firebase

import ba.dhairstudio.salonmanager.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

    companion object {
        fun mapFirestoreError(err: Throwable, contextLabel: String): String {
            if (err is FirebaseFirestoreException) {
                return when (err.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "Nedostaje dozvola ($contextLabel): provjerite da li je vaš nalog verifikovan, da li je profil u kolekciji users aktivan i da li su primijenjena Firestore pravila."
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        "Baza ili dokument nije pronađen ($contextLabel): provjerite da li je Android povezan na Firebase projekat i bazu ${BuildConfig.FIRESTORE_DATABASE_ID}."
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                        "Neispravna konfiguracija baze ($contextLabel): ${err.localizedMessage ?: "provjerite naziv Firestore baze."}"
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Nema veze sa Firestore serverom ($contextLabel) — koriste se lokalno keširani podaci."
                    FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                        "Nema aktivne Firebase sesije na ovom uređaju — baza ostaje zaštićena."
                    else ->
                        "Greška sinhronizacije ($contextLabel · ${err.code.name}): ${err.localizedMessage ?: "nepoznata greška."}"
                }
            }
            return "Greška ($contextLabel): ${err.localizedMessage ?: err.toString()}"
        }
    }
}
