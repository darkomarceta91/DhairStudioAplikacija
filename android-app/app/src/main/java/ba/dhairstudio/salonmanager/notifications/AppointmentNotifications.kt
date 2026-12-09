package ba.dhairstudio.salonmanager.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ba.dhairstudio.salonmanager.MainActivity
import ba.dhairstudio.salonmanager.data.model.Appointment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object NotificationHelper {
    const val CHANNEL_ID = "dhair_appointment_reminders"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Podsjetnici za termine",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Obavijesti 1 sat prije zakazanog termina u salonu D'Hair Studio"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    fun showAppointmentReminder(
        context: Context,
        appointmentId: String,
        customerName: String,
        startTime: String,
        serviceName: String
    ) {
        ensureChannel(context)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingTap = PendingIntent.getActivity(
            context,
            appointmentId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle("Termin za 1 sat · $startTime")
            .setContentText("$customerName — $serviceName")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Klijent: $customerName\nVrijeme: $startTime\nUsluga: $serviceName")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingTap)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(appointmentId.hashCode(), notification)
    }
}

class AppointmentReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleReminder(appointment: Appointment, enabled: Boolean, minutesBefore: Int = 60) {
        cancelReminder(appointment.id)
        if (!enabled || !appointment.statusEnum().isActive()) return

        val date = runCatching { LocalDate.parse(appointment.date) }.getOrNull() ?: return
        val time = runCatching { LocalTime.parse(appointment.startTime) }.getOrNull() ?: return
        val triggerDateTime = LocalDateTime.of(date, time).minusMinutes(minutesBefore.toLong())
        val triggerAtMillis = triggerDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        if (triggerAtMillis <= System.currentTimeMillis()) return

        val intent = Intent(context, AppointmentReminderReceiver::class.java).apply {
            putExtra("appointmentId", appointment.id)
            putExtra("customerName", appointment.customerName)
            putExtra("startTime", appointment.startTime)
            putExtra("serviceName", appointment.serviceName)
        }

        val pending = PendingIntent.getBroadcast(
            context,
            appointment.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    fun cancelReminder(appointmentId: String) {
        val intent = Intent(context, AppointmentReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            appointmentId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
        }
    }
}

class AppointmentReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("appointmentId") ?: return
        val customer = intent.getStringExtra("customerName") ?: "Klijent"
        val time = intent.getStringExtra("startTime") ?: ""
        val service = intent.getStringExtra("serviceName") ?: "Tretman"
        NotificationHelper.showAppointmentReminder(context, id, customer, time, service)
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            NotificationHelper.ensureChannel(context)
            // On next app/sync wake, SalonViewModel reschedules active Firestore cached reminders
        }
    }
}
