package ba.dhairstudio.salonmanager.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ba.dhairstudio.salonmanager.BuildConfig
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toAppointmentSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toSalonSettingsSafe
import ba.dhairstudio.salonmanager.data.local.ReminderLocalStore
import ba.dhairstudio.salonmanager.data.model.SalonSettings
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Spark-plan-compatible background synchronization worker using Android WorkManager.
 * Note: Android OS schedules periodic work roughly every 15+ minutes subject to Doze/battery
 * optimizations; exact alarm timing is handled separately by AlarmManager.
 */
class SalonSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val localStore = ReminderLocalStore.getInstance(applicationContext)
        val app = runCatching { FirebaseApp.getInstance() }.getOrNull()
            ?: return Result.success()

        val auth = FirebaseAuth.getInstance(app)
        val user = auth.currentUser
        if (user == null || user.isAnonymous || !user.isEmailVerified) {
            localStore.recordSyncResult(
                success = false,
                statusLabel = "Nema aktivne prijavljene Firebase sesije za pozadinsku sinhronizaciju",
                errorMessage = null
            )
            return Result.success()
        }

        val prefs = localStore.getPreferencesState()
        val salonId = prefs.salonId.ifBlank { BuildConfig.SALON_ID }

        return try {
            val db = FirebaseFirestore.getInstance(app, BuildConfig.FIRESTORE_DATABASE_ID)
            val settingsSnap = db.collection("settings").document(salonId).get().await()
            val settings = if (settingsSnap.exists()) {
                settingsSnap.toSalonSettingsSafe() ?: SalonSettings(salonId = salonId)
            } else {
                SalonSettings(
                    salonId = salonId,
                    notificationsEnabled = prefs.notificationsEnabled,
                    reminderMinutesBefore = prefs.reminderMinutesBefore
                )
            }

            val aptSnap = db.collection("appointments")
                .whereEqualTo("salonId", salonId)
                .limit(400)
                .get()
                .await()

            val appointments = aptSnap.documents.mapNotNull { it.toAppointmentSafe() }
            AppointmentReminderScheduler(applicationContext).syncAndScheduleAll(
                appointments = appointments,
                salonId = salonId,
                enabled = settings.notificationsEnabled,
                minutesBefore = settings.reminderMinutesBefore
            )

            localStore.recordSyncResult(
                success = true,
                statusLabel = "Sinhronizovano (${appointments.size} termina)"
            )
            Result.success()
        } catch (err: Throwable) {
            val isTransient = err is FirebaseFirestoreException &&
                (err.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    err.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
            localStore.recordSyncResult(
                success = false,
                statusLabel = if (isTransient) "Offline — čekam mrežu" else "Greška sinhronizacije",
                errorMessage = err.localizedMessage
            )
            if (isTransient) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "dhair_periodic_firestore_sync"
        private const val IMMEDIATE_WORK_NAME = "dhair_immediate_firestore_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SalonSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SalonSyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelAllSyncWork(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
    }
}
