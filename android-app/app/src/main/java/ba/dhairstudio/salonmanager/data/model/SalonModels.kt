package ba.dhairstudio.salonmanager.data.model

enum class AppointmentStatus(val label: String) {
    ZAKAZANO("Zakazano"),
    POTVRDJENO("Potvrđeno"),
    U_TOKU("U toku"),
    ZAVRSENO("Završeno"),
    OTKAZANO("Otkazano"),
    NIJE_DOSAO("Klijent nije došao");

    fun isActive(): Boolean = this != OTKAZANO && this != NIJE_DOSAO
}

data class TreatmentDetails(
    val dyeBrand: String = "",
    val colorCode: String = "",
    val colorFormula: String = "",
    val mixingRatio: String = "",
    val developerStrength: String = "",
    val dyeAmountGrams: String = "",
    val developerAmountGrams: String = "",
    val otherProducts: String = "",
    val additionalNotes: String = ""
)

data class Appointment(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val date: String = "", // yyyy-MM-dd
    val startTime: String = "", // HH:mm 24h
    val durationMinutes: Int = 45,
    val serviceId: String = "",
    val serviceName: String = "",
    val priceBam: Double = 0.0,
    val employeeId: String = "",
    val employeeName: String = "",
    val status: String = AppointmentStatus.POTVRDJENO.name,
    val note: String = "",
    val treatmentDetails: TreatmentDetails? = null
) {
    fun statusEnum(): AppointmentStatus =
        AppointmentStatus.entries.firstOrNull { it.name == status } ?: AppointmentStatus.ZAKAZANO
}

data class Customer(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val notes: String = "",
    val firstVisitDate: String = ""
)

data class ServiceItem(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val defaultDurationMinutes: Int = 45,
    val defaultPriceBam: Double = 30.0,
    val category: String = "Šišanje",
    val active: Boolean = true
)

data class DaySchedule(
    val enabled: Boolean = true,
    val start: String = "09:00",
    val end: String = "20:00"
)

data class Employee(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val role: String = "stylist", // owner | stylist
    val title: String = "Frizer stilista",
    val phone: String = "",
    val active: Boolean = true,
    val schedule: Map<String, DaySchedule> = emptyMap()
)

data class MaterialItem(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val brand: String = "",
    val category: String = "Boje za kosu",
    val quantity: Int = 0,
    val unit: String = "kom",
    val minThreshold: Int = 2
)

data class SalonSettings(
    val salonId: String = "dhair-banjaluka",
    val salonName: String = "D'Hair Studio",
    val city: String = "Banja Luka",
    val notificationsEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 60,
    val workingHours: Map<String, DaySchedule> = emptyMap()
)

data class StaffUser(
    val uid: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = "stylist",
    val salonId: String = "dhair-banjaluka",
    val active: Boolean = true
)
