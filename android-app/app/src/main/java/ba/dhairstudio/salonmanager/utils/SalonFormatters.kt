package ba.dhairstudio.salonmanager.utils

import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.AppointmentStatus
import ba.dhairstudio.salonmanager.data.model.DaySchedule
import ba.dhairstudio.salonmanager.data.model.Employee
import ba.dhairstudio.salonmanager.data.model.SalonSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TimelineGap(
    val startTime: String,
    val endTime: String,
    val durationMinutes: Int
)

data class TimeSlotStatus(
    val time: String,
    val conflict: Appointment?,
    val isBreak: Boolean
)

data class SalonOpenState(
    val open: Boolean,
    val detail: String
)

object SalonFormatters {

    val DAY_NAMES_FULL = listOf(
        "Nedjelja",
        "Ponedjeljak",
        "Utorak",
        "Srijeda",
        "Četvrtak",
        "Petak",
        "Subota"
    )

    val DAY_NAMES_SHORT = listOf("Ned", "Pon", "Uto", "Sri", "Čet", "Pet", "Sub")

    val MONTH_NAMES = listOf(
        "Januar", "Februar", "Mart", "April", "Maj", "Juni",
        "Juli", "Avgust", "Septembar", "Oktobar", "Novembar", "Decembar"
    )

    // Monday-first order for settings & employee weekly schedules (matching PWA [1,2,3,4,5,6,0])
    val WEEKDAYS_MON_TO_SUN = listOf(1, 2, 3, 4, 5, 6, 0)

    fun defaultWorkingHours(): Map<String, DaySchedule> = mapOf(
        "0" to DaySchedule(enabled = false, start = "09:00", end = "15:00"),
        "1" to DaySchedule(enabled = true, start = "09:00", end = "20:00"),
        "2" to DaySchedule(enabled = true, start = "09:00", end = "20:00"),
        "3" to DaySchedule(enabled = true, start = "09:00", end = "20:00"),
        "4" to DaySchedule(enabled = true, start = "09:00", end = "20:00"),
        "5" to DaySchedule(enabled = true, start = "09:00", end = "20:00"),
        "6" to DaySchedule(enabled = true, start = "09:00", end = "16:00")
    )

    fun todayIso(): String = LocalDate.now().toString()

    fun currentTimeHHMM(): String =
        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

    fun addDaysIso(isoDate: String, days: Long): String {
        val dt = runCatching { LocalDate.parse(isoDate) }.getOrElse { LocalDate.now() }
        return dt.plusDays(days).toString()
    }

    /**
     * PWA / JS Date.getDay(): 0 = Sunday, 1 = Monday, ..., 6 = Saturday.
     */
    fun getJsDayOfWeek(isoDate: String): Int {
        val dt = runCatching { LocalDate.parse(isoDate) }.getOrElse { LocalDate.now() }
        return when (dt.dayOfWeek) {
            DayOfWeek.SUNDAY -> 0
            DayOfWeek.MONDAY -> 1
            DayOfWeek.TUESDAY -> 2
            DayOfWeek.WEDNESDAY -> 3
            DayOfWeek.THURSDAY -> 4
            DayOfWeek.FRIDAY -> 5
            DayOfWeek.SATURDAY -> 6
        }
    }

    fun formatDateDMY(isoDate: String): String {
        if (isoDate.isBlank()) return ""
        val parts = isoDate.split("-")
        if (parts.size != 3) return isoDate
        return "${parts[2]}.${parts[1]}.${parts[0]}"
    }

    fun formatLongDate(isoDate: String): String {
        val dow = getJsDayOfWeek(isoDate)
        return "${DAY_NAMES_FULL[dow]}, ${formatDateDMY(isoDate)}."
    }

    fun formatBam(amount: Double): String {
        val safe = if (amount.isFinite()) amount else 0.0
        val rounded = kotlin.math.round(safe * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()} KM"
        } else {
            String.format(Locale.US, "%.2f KM", rounded).replace('.', ',')
        }
    }

    fun timeToMinutes(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun minutesToTime(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun formatDuration(minutes: Int): String {
        if (minutes < 60) return "$minutes min"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "$h h" else "$h h $m min"
    }

    fun normalizePhoneDigits(phone: String): String {
        val raw = phone.replace(Regex("[^\\d+]"), "")
        if (raw.isEmpty()) return ""
        return when {
            raw.startsWith("+") -> raw.substring(1)
            raw.startsWith("00") -> raw.substring(2)
            raw.startsWith("0") -> "387${raw.substring(1)}"
            else -> raw
        }
    }

    fun getEffectiveSchedule(
        isoDate: String,
        settings: SalonSettings,
        employee: Employee? = null
    ): DaySchedule {
        val dowKey = getJsDayOfWeek(isoDate).toString()
        val hours = settings.workingHours.ifEmpty { defaultWorkingHours() }
        val salonDay = hours[dowKey] ?: DaySchedule(enabled = false, start = "09:00", end = "20:00")
        if (employee == null) return salonDay
        val empDay = employee.schedule[dowKey] ?: salonDay
        if (!salonDay.enabled || !empDay.enabled) {
            return DaySchedule(enabled = false, start = empDay.start, end = empDay.end)
        }
        val start = maxOf(timeToMinutes(salonDay.start), timeToMinutes(empDay.start))
        val end = minOf(timeToMinutes(salonDay.end), timeToMinutes(empDay.end))
        if (start >= end) {
            return DaySchedule(enabled = false, start = empDay.start, end = empDay.end)
        }
        return DaySchedule(
            enabled = true,
            start = minutesToTime(start),
            end = minutesToTime(end),
            breakStart = empDay.breakStart?.takeIf { it.isNotBlank() } ?: salonDay.breakStart,
            breakEnd = empDay.breakEnd?.takeIf { it.isNotBlank() } ?: salonDay.breakEnd
        )
    }

    fun isSalonOpenNow(settings: SalonSettings): SalonOpenState {
        val today = todayIso()
        val nowMin = timeToMinutes(currentTimeHHMM())
        val sched = getEffectiveSchedule(today, settings)
        if (!sched.enabled) {
            return SalonOpenState(false, "Zatvoreno · Neradni dan")
        }
        val openMin = timeToMinutes(sched.start)
        val closeMin = timeToMinutes(sched.end)
        if (nowMin < openMin || nowMin >= closeMin) {
            return SalonOpenState(false, "Zatvoreno · Radno vrijeme ${sched.start}–${sched.end}")
        }
        if (!sched.breakStart.isNullOrBlank() && !sched.breakEnd.isNullOrBlank()) {
            val bStart = timeToMinutes(sched.breakStart)
            val bEnd = timeToMinutes(sched.breakEnd)
            if (bStart < bEnd && nowMin in bStart until bEnd) {
                return SalonOpenState(false, "Pauza (${sched.breakStart}–${sched.breakEnd})")
            }
        }
        return SalonOpenState(true, "Otvoreno do ${sched.end}")
    }

    fun isSlotInBreak(startMin: Int, durationMinutes: Int, schedule: DaySchedule): Boolean {
        val bStartStr = schedule.breakStart ?: return false
        val bEndStr = schedule.breakEnd ?: return false
        if (bStartStr.isBlank() || bEndStr.isBlank()) return false
        val bStart = timeToMinutes(bStartStr)
        val bEnd = timeToMinutes(bEndStr)
        if (bStart >= bEnd) return false
        val endMin = startMin + durationMinutes
        return startMin < bEnd && endMin > bStart
    }

    fun hasAppointmentConflict(
        appointments: List<Appointment>,
        ignoreId: String?,
        date: String,
        startTime: String,
        durationMinutes: Int,
        employeeId: String
    ): Appointment? {
        val candStart = timeToMinutes(startTime)
        val candEnd = candStart + durationMinutes
        return appointments.firstOrNull { apt ->
            apt.id != ignoreId &&
                apt.date == date &&
                apt.employeeId == employeeId &&
                apt.statusEnum().isActive() &&
                candStart < timeToMinutes(apt.startTime) + apt.durationMinutes &&
                candEnd > timeToMinutes(apt.startTime)
        }
    }

    fun getDaySlotStatuses(
        appointments: List<Appointment>,
        date: String,
        employee: Employee?,
        durationMinutes: Int,
        settings: SalonSettings,
        ignoreAppointmentId: String? = null
    ): List<TimeSlotStatus> {
        if (employee == null) return emptyList()
        val schedule = getEffectiveSchedule(date, settings, employee)
        if (!schedule.enabled) return emptyList()

        val openMin = timeToMinutes(schedule.start)
        val closeMin = timeToMinutes(schedule.end)
        val step = if (settings.slotIntervalMinutes == 15) 15 else 30
        val checkDuration = maxOf(step, durationMinutes)
        val result = mutableListOf<TimeSlotStatus>()

        var t = openMin
        while (t + step <= closeMin) {
            val timeStr = minutesToTime(t)
            val inBreak = isSlotInBreak(t, step, schedule)
            val conflict = hasAppointmentConflict(
                appointments = appointments,
                ignoreId = ignoreAppointmentId,
                date = date,
                startTime = timeStr,
                durationMinutes = checkDuration,
                employeeId = employee.id
            )
            result.add(TimeSlotStatus(time = timeStr, conflict = conflict, isBreak = inBreak))
            t += step
        }
        return result
    }

    fun computeFreeGapsForDay(
        appointments: List<Appointment>,
        schedule: DaySchedule,
        minGapMinutes: Int = 30
    ): List<TimelineGap> {
        if (!schedule.enabled) return emptyList()
        val openMin = timeToMinutes(schedule.start)
        val closeMin = timeToMinutes(schedule.end)

        val occupied = appointments
            .filter { it.statusEnum().isActive() }
            .map { timeToMinutes(it.startTime) to (timeToMinutes(it.startTime) + it.durationMinutes) }
            .toMutableList()

        if (!schedule.breakStart.isNullOrBlank() && !schedule.breakEnd.isNullOrBlank()) {
            val bStart = timeToMinutes(schedule.breakStart)
            val bEnd = timeToMinutes(schedule.breakEnd)
            if (bStart < bEnd) occupied.add(bStart to bEnd)
        }

        occupied.sortBy { it.first }
        val merged = mutableListOf<Pair<Int, Int>>()
        for (iv in occupied) {
            if (merged.isEmpty() || iv.first > merged.last().second) {
                merged.add(iv)
            } else {
                val last = merged.removeAt(merged.lastIndex)
                merged.add(last.first to maxOf(last.second, iv.second))
            }
        }

        val gaps = mutableListOf<TimelineGap>()
        var cursor = openMin
        for (block in merged) {
            if (block.first > cursor && block.first - cursor >= minGapMinutes) {
                gaps.add(
                    TimelineGap(
                        startTime = minutesToTime(cursor),
                        endTime = minutesToTime(block.first),
                        durationMinutes = block.first - cursor
                    )
                )
            }
            cursor = maxOf(cursor, block.second)
        }
        if (closeMin > cursor && closeMin - cursor >= minGapMinutes) {
            gaps.add(
                TimelineGap(
                    startTime = minutesToTime(cursor),
                    endTime = minutesToTime(closeMin),
                    durationMinutes = closeMin - cursor
                )
            )
        }
        return gaps
    }

    fun findNextClientAppointment(
        appointments: List<Appointment>,
        todayIso: String,
        nowHHMM: String,
        employeeFilter: String
    ): Appointment? {
        val candidates = appointments
            .filter { it.date == todayIso }
            .filter { employeeFilter == "all" || it.employeeId == employeeFilter }
            .filter {
                val st = it.statusEnum()
                st.isActive() && st != AppointmentStatus.ZAVRSENO
            }
            .sortedBy { timeToMinutes(it.startTime) }

        if (candidates.isEmpty()) return null
        val inProgress = candidates.firstOrNull { it.statusEnum() == AppointmentStatus.U_TOKU }
        if (inProgress != null) return inProgress

        val nowMin = timeToMinutes(nowHHMM)
        val upcoming = candidates.firstOrNull {
            timeToMinutes(it.startTime) + it.durationMinutes + (it.delayMinutes ?: 0) >= nowMin - 15
        }
        return upcoming ?: candidates.last()
    }

    fun getWeekDatesIso(anchorIso: String): List<String> {
        val dt = runCatching { LocalDate.parse(anchorIso) }.getOrElse { LocalDate.now() }
        val dow = getJsDayOfWeek(anchorIso)
        val diffToMon = if (dow == 0) -6L else (1 - dow).toLong()
        val monday = dt.plusDays(diffToMon)
        return (0L..6L).map { monday.plusDays(it).toString() }
    }

    fun getMonthCalendarGrid(year: Int, monthOneBased: Int): List<String?> {
        val firstDay = LocalDate.of(year, monthOneBased, 1)
        val leadingEmpty = when (firstDay.dayOfWeek) {
            DayOfWeek.MONDAY -> 0
            DayOfWeek.TUESDAY -> 1
            DayOfWeek.WEDNESDAY -> 2
            DayOfWeek.THURSDAY -> 3
            DayOfWeek.FRIDAY -> 4
            DayOfWeek.SATURDAY -> 5
            DayOfWeek.SUNDAY -> 6
        }
        val daysInMonth = firstDay.lengthOfMonth()
        val cells = mutableListOf<String?>()
        repeat(leadingEmpty) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cells.add(LocalDate.of(year, monthOneBased, d).toString())
        }
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }
}
