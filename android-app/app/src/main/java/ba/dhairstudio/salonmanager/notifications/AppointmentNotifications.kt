package ba.dhairstudio.salonmanager.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ba.dhairstudio.salonmanager.MainActivity
import ba.dhairstudio.salonmanager.R
import ba.dhairstudio.salonmanager.data.local.CachedReminderAppointment
import ba.dhairstudio.salonmanager.data.local.ReminderLocalStore
import ba.dhairstudio.salonmanager.data.local.ScheduledAlarmRecord
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class ReminderPermissionStatus(
    val postNotificationsGranted: Boolean,
    val systemNotificationsEnabled: Boolean,
    val canScheduleExactAlarms: Boolean
) {
    val allGranted: Boolean
        get() = postNotificationsGranted && systemNotificationsEnabled && canScheduleExactAlarms
}

object NotificationHelper {
    const val CHANNEL_ID = "dhair_appointment_reminders"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Podsjetnici za termine",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Obavijesti prije zakazanog termina u salonu D’Hair Studio"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                enableLights(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    fun getPermissionStatus(context: Context): ReminderPermissionStatus {
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val sysEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val exactGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
        return ReminderPermissionStatus(
            postNotificationsGranted = postGranted,
            systemNotificationsEnabled = sysEnabled,
            canScheduleExactAlarms = exactGranted
        )
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            buildAppNotificationSettingsIntent(context)
        }
    }

    fun buildAppNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun showAppointmentReminder(
        context: Context,
        appointmentId: String,
        customerName: String,
        startTime: String,
        serviceName: String,
        minutesBefore: Int = 60,
        requestCode: Int = appointmentId.hashCode()
    ) {
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("appointmentId", appointmentId)
            putExtra("openReminder", true)
            putExtra("fromNotification", true)
        }
        val pendingTap = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cleanName = customerName.ifBlank { "Klijentica" }
        val cleanTime = startTime.ifBlank { "uskoro" }
        val cleanService = serviceName.ifBlank { "uslugu salona" }
        val title = if (minutesBefore == 60) {
            "D’Hair Studio – Termin za sat vremena!"
        } else {
            "D’Hair Studio – Termin za $minutesBefore min!"
        }
        val body = "Klijentica $cleanName dolazi u $cleanTime na uslugu $cleanService."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_salon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingTap)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(requestCode, notification)
    }
}

class AppointmentReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val localStore = ReminderLocalStore.getInstance(context)

    fun syncAndScheduleAll(
        appointments: List<Appointment>,
        salonId: String,
        enabled: Boolean,
        minutesBefore: Int
    ) {
        NotificationHelper.ensureChannel(context)
        localStore.saveSettingsSnapshot(salonId, enabled, minutesBefore)

        val cached = mutableListOf<CachedReminderAppointment>()
        val nowMillis = System.currentTimeMillis()
        val eligibleIds = mutableSetOf<String>()

        // Cancel existing tracked alarms that are no longer present, no longer eligible, or moved/disabled
        val existingAlarms = localStore.getScheduledAlarms()

        for (apt in appointments) {
            val status = apt.statusEnum()
            val reqCode = localStore.getOrCreateRequestCode(apt.id)
            val triggerMillis = computeTriggerMillis(apt.date, apt.startTime, minutesBefore)
            val servicesSummary = apt.effectiveServicesLabel().ifBlank { "Frizerska usluga" }

            // Cache active today/upcoming appointments locally for offline/boot recovery
            val aptEndMillis = computeAppointmentStartMillis(apt.date, apt.startTime)
                ?.plus(apt.durationMinutes * 60_000L)
            if (status.isActive() && status != AppointmentStatus.ZAVRSENO &&
                (aptEndMillis == null || aptEndMillis >= nowMillis - 3_600_000L)
            ) {
                cached.add(
                    CachedReminderAppointment(
                        appointmentId = apt.id,
                        salonId = apt.salonId,
                        customerName = apt.customerName,
                        customerPhone = apt.customerPhone,
                        dateIso = apt.date,
                        startTime = apt.startTime,
                        durationMinutes = apt.durationMinutes,
                        servicesSummary = servicesSummary,
                        employeeName = apt.employeeName,
                        status = status.wireValue,
                        reminderAtMillis = triggerMillis ?: 0L,
                        requestCode = reqCode
                    )
                )
            }

            val isEligibleStatus = status == AppointmentStatus.ZAKAZANO || status == AppointmentStatus.POTVRDJENO
            if (!enabled || !isEligibleStatus || triggerMillis == null || triggerMillis <= nowMillis) {
                continue
            }

            val dedupKey = ReminderLocalStore.buildDedupKey(apt.id, apt.date, apt.startTime)
            if (localStore.hasFired(dedupKey)) {
                continue
            }

            eligibleIds.add(apt.id)
            scheduleExactOrInexactAlarm(
                appointmentId = apt.id,
                requestCode = reqCode,
                triggerAtMillis = triggerMillis,
                customerName = apt.customerName,
                dateIso = apt.date,
                startTime = apt.startTime,
                servicesSummary = servicesSummary,
                minutesBefore = minutesBefore
            )
        }

        // Cancel any previously scheduled alarm whose appointment is deleted/canceled/moved out of eligibility
        for (old in existingAlarms) {
            if (old.appointmentId !in eligibleIds) {
                cancelAlarmWithCode(old.appointmentId, old.requestCode)
            }
        }

        localStore.replaceCachedAppointments(cached)
    }

    fun rescheduleFromLocalCache() {
        NotificationHelper.ensureChannel(context)
        val prefs = localStore.getPreferencesState()
        val cached = localStore.getCachedAppointments()
        if (!prefs.notificationsEnabled) {
            cancelAllAlarms()
            return
        }

        val nowMillis = System.currentTimeMillis()
        val activeScheduledIds = mutableSetOf<String>()

        for (item in cached) {
            val status = AppointmentStatus.fromWire(item.status)
            if (status != AppointmentStatus.ZAKAZANO && status != AppointmentStatus.POTVRDJENO) {
                continue
            }
            val triggerMillis = computeTriggerMillis(
                item.dateIso,
                item.startTime,
                prefs.reminderMinutesBefore
            ) ?: continue

            if (triggerMillis <= nowMillis) continue
            val dedupKey = ReminderLocalStore.buildDedupKey(
                item.appointmentId,
                item.dateIso,
                item.startTime
            )
            if (localStore.hasFired(dedupKey)) continue

            activeScheduledIds.add(item.appointmentId)
            scheduleExactOrInexactAlarm(
                appointmentId = item.appointmentId,
                requestCode = item.requestCode,
                triggerAtMillis = triggerMillis,
                customerName = item.customerName,
                dateIso = item.dateIso,
                startTime = item.startTime,
                servicesSummary = item.servicesSummary,
                minutesBefore = prefs.reminderMinutesBefore
            )
        }

        for (old in localStore.getScheduledAlarms()) {
            if (old.appointmentId !in activeScheduledIds) {
                cancelAlarmWithCode(old.appointmentId, old.requestCode)
            }
        }
    }

    fun scheduleSingleAppointment(appointment: Appointment, enabled: Boolean, minutesBefore: Int) {
        val reqCode = localStore.getOrCreateRequestCode(appointment.id)
        cancelAlarmWithCode(appointment.id, reqCode)

        val status = appointment.statusEnum()
        if (!enabled || (status != AppointmentStatus.ZAKAZANO && status != AppointmentStatus.POTVRDJENO)) {
            return
        }
        val triggerAtMillis = computeTriggerMillis(appointment.date, appointment.startTime, minutesBefore)
            ?: return
        if (triggerAtMillis <= System.currentTimeMillis()) return

        val dedupKey = ReminderLocalStore.buildDedupKey(
            appointment.id,
            appointment.date,
            appointment.startTime
        )
        if (localStore.hasFired(dedupKey)) return

        scheduleExactOrInexactAlarm(
            appointmentId = appointment.id,
            requestCode = reqCode,
            triggerAtMillis = triggerAtMillis,
            customerName = appointment.customerName,
            dateIso = appointment.date,
            startTime = appointment.startTime,
            servicesSummary = appointment.effectiveServicesLabel().ifBlank { "Frizerska usluga" },
            minutesBefore = minutesBefore
        )
    }

    fun cancelReminder(appointmentId: String) {
        val reqCode = localStore.getOrCreateRequestCode(appointmentId)
        cancelAlarmWithCode(appointmentId, reqCode)
    }

    fun cancelAllAlarms() {
        for (old in localStore.getScheduledAlarms()) {
            cancelAlarmWithCode(old.appointmentId, old.requestCode)
        }
        localStore.clearScheduledAlarms()
    }

    private fun scheduleExactOrInexactAlarm(
        appointmentId: String,
        requestCode: Int,
        triggerAtMillis: Long,
        customerName: String,
        dateIso: String,
        startTime: String,
        servicesSummary: String,
        minutesBefore: Int
    ) {
        val intent = Intent(context, AppointmentReminderReceiver::class.java).apply {
            putExtra("appointmentId", appointmentId)
            putExtra("requestCode", requestCode)
            putExtra("customerName", customerName)
            putExtra("dateIso", dateIso)
            putExtra("startTime", startTime)
            putExtra("serviceName", servicesSummary)
            putExtra("minutesBefore", minutesBefore)
        }

        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }

        localStore.upsertScheduledAlarm(
            ScheduledAlarmRecord(
                appointmentId = appointmentId,
                requestCode = requestCode,
                triggerAtMillis = triggerAtMillis,
                dateIso = dateIso,
                startTime = startTime,
                customerName = customerName,
                servicesSummary = servicesSummary
            )
        )
    }

    private fun cancelAlarmWithCode(appointmentId: String, requestCode: Int) {
        val intent = Intent(context, AppointmentReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
        localStore.removeScheduledAlarm(appointmentId)
    }

    private fun computeTriggerMillis(dateIso: String, startTime: String, minutesBefore: Int): Long? {
        val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(startTime) }.getOrNull() ?: return null
        val triggerDateTime = LocalDateTime.of(date, time).minusMinutes(minutesBefore.toLong())
        return triggerDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun computeAppointmentStartMillis(dateIso: String, startTime: String): Long? {
        val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(startTime) }.getOrNull() ?: return null
        return LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

class AppointmentReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("appointmentId") ?: return
        val localStore = ReminderLocalStore.getInstance(context)
        val prefs = localStore.getPreferencesState()
        if (!prefs.notificationsEnabled) {
            localStore.removeScheduledAlarm(id)
            return
        }

        val cached = localStore.getCachedAppointment(id)
        if (cached != null) {
            val st = AppointmentStatus.fromWire(cached.status)
            if (st != AppointmentStatus.ZAKAZANO && st != AppointmentStatus.POTVRDJENO) {
                localStore.removeScheduledAlarm(id)
                return
            }
        }

        val dateIso = intent.getStringExtra("dateIso") ?: cached?.dateIso.orEmpty()
        val time = intent.getStringExtra("startTime") ?: cached?.startTime.orEmpty()
        val dedupKey = ReminderLocalStore.buildDedupKey(id, dateIso, time)
        if (localStore.hasFired(dedupKey)) {
            localStore.removeScheduledAlarm(id)
            return
        }

        val customer = intent.getStringExtra("customerName") ?: cached?.customerName ?: "Klijentica"
        val service = intent.getStringExtra("serviceName") ?: cached?.servicesSummary ?: "Tretman"
        val minutesBefore = intent.getIntExtra("minutesBefore", prefs.reminderMinutesBefore)
        val requestCode = intent.getIntExtra("requestCode", cached?.requestCode ?: id.hashCode())

        localStore.markFired(dedupKey, id)
        localStore.removeScheduledAlarm(id)

        NotificationHelper.showAppointmentReminder(
            context = context,
            appointmentId = id,
            customerName = customer,
            startTime = time,
            serviceName = service,
            minutesBefore = minutesBefore,
            requestCode = requestCode
        )
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            try {
                NotificationHelper.ensureChannel(context)
                AppointmentReminderScheduler(context).rescheduleFromLocalCache()
                SalonSyncWorker.schedulePeriodicSync(context)
                SalonSyncWorker.enqueueImmediateSync(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
