package ba.dhairstudio.salonmanager.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ba.dhairstudio.salonmanager.BuildConfig

data class CachedReminderAppointment(
    val appointmentId: String,
    val salonId: String,
    val customerName: String,
    val customerPhone: String,
    val dateIso: String,
    val startTime: String,
    val durationMinutes: Int,
    val servicesSummary: String,
    val employeeName: String,
    val status: String,
    val reminderAtMillis: Long,
    val requestCode: Int
)

data class ScheduledAlarmRecord(
    val appointmentId: String,
    val requestCode: Int,
    val triggerAtMillis: Long,
    val dateIso: String,
    val startTime: String,
    val customerName: String,
    val servicesSummary: String
)

data class ReminderPreferencesState(
    val salonId: String,
    val notificationsEnabled: Boolean,
    val reminderMinutesBefore: Int,
    val lastSyncAtMillis: Long,
    val lastSyncStatus: String,
    val lastSyncError: String?
)

/**
 * Reliable device-local SQLite + SharedPreferences storage for native Android reminders.
 * Enables offline notifications, alarm cleanup on deletion/cancellation, boot recovery,
 * and per-device deduplication without relying on cloud functions or paid services.
 */
class ReminderLocalStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cached_appointments (
                appointment_id TEXT PRIMARY KEY,
                salon_id TEXT NOT NULL,
                customer_name TEXT NOT NULL,
                customer_phone TEXT NOT NULL,
                date_iso TEXT NOT NULL,
                start_time TEXT NOT NULL,
                duration_minutes INTEGER NOT NULL,
                services_summary TEXT NOT NULL,
                employee_name TEXT NOT NULL,
                status TEXT NOT NULL,
                reminder_at_millis INTEGER NOT NULL,
                request_code INTEGER NOT NULL,
                updated_locally_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scheduled_alarms (
                appointment_id TEXT PRIMARY KEY,
                request_code INTEGER NOT NULL,
                trigger_at_millis INTEGER NOT NULL,
                date_iso TEXT NOT NULL,
                start_time TEXT NOT NULL,
                customer_name TEXT NOT NULL,
                services_summary TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fired_dedup (
                dedup_key TEXT PRIMARY KEY,
                appointment_id TEXT NOT NULL,
                fired_at_millis INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive future migrations can go here without losing fired dedup keys
    }

    fun getPreferencesState(): ReminderPreferencesState = ReminderPreferencesState(
        salonId = prefs.getString(KEY_SALON_ID, BuildConfig.SALON_ID) ?: BuildConfig.SALON_ID,
        notificationsEnabled = prefs.getBoolean(KEY_NOTIF_ENABLED, true),
        reminderMinutesBefore = prefs.getInt(KEY_MINUTES_BEFORE, 60).coerceIn(5, 1440),
        lastSyncAtMillis = prefs.getLong(KEY_LAST_SYNC_AT, 0L),
        lastSyncStatus = prefs.getString(KEY_LAST_SYNC_STATUS, "Sinhronizacija još nije pokrenuta")
            ?: "Sinhronizacija još nije pokrenuta",
        lastSyncError = prefs.getString(KEY_LAST_SYNC_ERROR, null)
    )

    fun saveSettingsSnapshot(salonId: String, notificationsEnabled: Boolean, reminderMinutesBefore: Int) {
        prefs.edit()
            .putString(KEY_SALON_ID, salonId.ifBlank { BuildConfig.SALON_ID })
            .putBoolean(KEY_NOTIF_ENABLED, notificationsEnabled)
            .putInt(KEY_MINUTES_BEFORE, reminderMinutesBefore.coerceIn(5, 1440))
            .apply()
    }

    fun recordSyncResult(success: Boolean, statusLabel: String, errorMessage: String? = null) {
        val editor = prefs.edit()
            .putString(KEY_LAST_SYNC_STATUS, statusLabel)
        if (success) {
            editor.putLong(KEY_LAST_SYNC_AT, System.currentTimeMillis())
            editor.remove(KEY_LAST_SYNC_ERROR)
        } else if (errorMessage != null) {
            editor.putString(KEY_LAST_SYNC_ERROR, errorMessage)
        }
        editor.apply()
    }

    @Synchronized
    fun getOrCreateRequestCode(appointmentId: String): Int {
        val existingKey = "req_$appointmentId"
        val existing = prefs.getInt(existingKey, -1)
        if (existing > 0) return existing

        val next = prefs.getInt(KEY_NEXT_REQUEST_CODE, 1000)
        prefs.edit()
            .putInt(existingKey, next)
            .putInt(KEY_NEXT_REQUEST_CODE, if (next >= Int.MAX_VALUE - 10) 1000 else next + 1)
            .apply()
        return next
    }

    @Synchronized
    fun replaceCachedAppointments(items: List<CachedReminderAppointment>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("cached_appointments", null, null)
            val now = System.currentTimeMillis()
            for (item in items) {
                val cv = ContentValues().apply {
                    put("appointment_id", item.appointmentId)
                    put("salon_id", item.salonId)
                    put("customer_name", item.customerName)
                    put("customer_phone", item.customerPhone)
                    put("date_iso", item.dateIso)
                    put("start_time", item.startTime)
                    put("duration_minutes", item.durationMinutes)
                    put("services_summary", item.servicesSummary)
                    put("employee_name", item.employeeName)
                    put("status", item.status)
                    put("reminder_at_millis", item.reminderAtMillis)
                    put("request_code", item.requestCode)
                    put("updated_locally_at", now)
                }
                db.insertWithOnConflict("cached_appointments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun getCachedAppointments(): List<CachedReminderAppointment> {
        val db = readableDatabase
        val list = mutableListOf<CachedReminderAppointment>()
        db.query("cached_appointments", null, null, null, null, null, "date_iso ASC, start_time ASC").use { c ->
            while (c.moveToNext()) {
                list.add(
                    CachedReminderAppointment(
                        appointmentId = c.getString(c.getColumnIndexOrThrow("appointment_id")),
                        salonId = c.getString(c.getColumnIndexOrThrow("salon_id")),
                        customerName = c.getString(c.getColumnIndexOrThrow("customer_name")),
                        customerPhone = c.getString(c.getColumnIndexOrThrow("customer_phone")),
                        dateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
                        startTime = c.getString(c.getColumnIndexOrThrow("start_time")),
                        durationMinutes = c.getInt(c.getColumnIndexOrThrow("duration_minutes")),
                        servicesSummary = c.getString(c.getColumnIndexOrThrow("services_summary")),
                        employeeName = c.getString(c.getColumnIndexOrThrow("employee_name")),
                        status = c.getString(c.getColumnIndexOrThrow("status")),
                        reminderAtMillis = c.getLong(c.getColumnIndexOrThrow("reminder_at_millis")),
                        requestCode = c.getInt(c.getColumnIndexOrThrow("request_code"))
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun getCachedAppointment(appointmentId: String): CachedReminderAppointment? {
        val db = readableDatabase
        db.query(
            "cached_appointments",
            null,
            "appointment_id = ?",
            arrayOf(appointmentId),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return null
            return CachedReminderAppointment(
                appointmentId = c.getString(c.getColumnIndexOrThrow("appointment_id")),
                salonId = c.getString(c.getColumnIndexOrThrow("salon_id")),
                customerName = c.getString(c.getColumnIndexOrThrow("customer_name")),
                customerPhone = c.getString(c.getColumnIndexOrThrow("customer_phone")),
                dateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
                startTime = c.getString(c.getColumnIndexOrThrow("start_time")),
                durationMinutes = c.getInt(c.getColumnIndexOrThrow("duration_minutes")),
                servicesSummary = c.getString(c.getColumnIndexOrThrow("services_summary")),
                employeeName = c.getString(c.getColumnIndexOrThrow("employee_name")),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                reminderAtMillis = c.getLong(c.getColumnIndexOrThrow("reminder_at_millis")),
                requestCode = c.getInt(c.getColumnIndexOrThrow("request_code"))
            )
        }
    }

    @Synchronized
    fun upsertScheduledAlarm(record: ScheduledAlarmRecord) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("appointment_id", record.appointmentId)
            put("request_code", record.requestCode)
            put("trigger_at_millis", record.triggerAtMillis)
            put("date_iso", record.dateIso)
            put("start_time", record.startTime)
            put("customer_name", record.customerName)
            put("services_summary", record.servicesSummary)
        }
        db.insertWithOnConflict("scheduled_alarms", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun removeScheduledAlarm(appointmentId: String) {
        writableDatabase.delete("scheduled_alarms", "appointment_id = ?", arrayOf(appointmentId))
    }

    @Synchronized
    fun clearScheduledAlarms() {
        writableDatabase.delete("scheduled_alarms", null, null)
    }

    @Synchronized
    fun getScheduledAlarms(): List<ScheduledAlarmRecord> {
        val list = mutableListOf<ScheduledAlarmRecord>()
        readableDatabase.query(
            "scheduled_alarms",
            null,
            null,
            null,
            null,
            null,
            "trigger_at_millis ASC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ScheduledAlarmRecord(
                        appointmentId = c.getString(c.getColumnIndexOrThrow("appointment_id")),
                        requestCode = c.getInt(c.getColumnIndexOrThrow("request_code")),
                        triggerAtMillis = c.getLong(c.getColumnIndexOrThrow("trigger_at_millis")),
                        dateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
                        startTime = c.getString(c.getColumnIndexOrThrow("start_time")),
                        customerName = c.getString(c.getColumnIndexOrThrow("customer_name")),
                        servicesSummary = c.getString(c.getColumnIndexOrThrow("services_summary"))
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun hasFired(dedupKey: String): Boolean {
        readableDatabase.query(
            "fired_dedup",
            arrayOf("dedup_key"),
            "dedup_key = ?",
            arrayOf(dedupKey),
            null,
            null,
            null
        ).use { c ->
            return c.moveToFirst()
        }
    }

    @Synchronized
    fun markFired(dedupKey: String, appointmentId: String) {
        val cv = ContentValues().apply {
            put("dedup_key", dedupKey)
            put("appointment_id", appointmentId)
            put("fired_at_millis", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("fired_dedup", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        pruneOldFiredEntries()
    }

    private fun pruneOldFiredEntries() {
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        writableDatabase.delete("fired_dedup", "fired_at_millis < ?", arrayOf(thirtyDaysAgo.toString()))
    }

    companion object {
        private const val DB_NAME = "dhair_reminders.db"
        private const val DB_VERSION = 1
        private const val PREFS_NAME = "dhair_reminder_prefs"

        private const val KEY_SALON_ID = "salon_id"
        private const val KEY_NOTIF_ENABLED = "notifications_enabled"
        private const val KEY_MINUTES_BEFORE = "reminder_minutes_before"
        private const val KEY_LAST_SYNC_AT = "last_sync_at_millis"
        private const val KEY_LAST_SYNC_STATUS = "last_sync_status"
        private const val KEY_LAST_SYNC_ERROR = "last_sync_error"
        private const val KEY_NEXT_REQUEST_CODE = "next_request_code"

        fun buildDedupKey(appointmentId: String, dateIso: String, startTime: String): String =
            "${appointmentId}_${dateIso}_${startTime}"

        @Volatile
        private var instance: ReminderLocalStore? = null

        fun getInstance(context: Context): ReminderLocalStore =
            instance ?: synchronized(this) {
                instance ?: ReminderLocalStore(context).also { instance = it }
            }
    }
}
