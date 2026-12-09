package ba.dhairstudio.salonmanager.data.model

enum class AppointmentStatus(val wireValue: String, val label: String) {
    ZAKAZANO("zakazano", "Zakazano"),
    POTVRDJENO("potvrdjeno", "Potvrđeno"),
    U_TOKU("u_toku", "U toku"),
    ZAVRSENO("zavrseno", "Završeno"),
    OTKAZANO("otkazano", "Otkazano"),
    NIJE_DOSAO("nije_dosao", "Klijent nije došao");

    fun isActive(): Boolean = this != OTKAZANO && this != NIJE_DOSAO

    companion object {
        fun fromWire(value: String?): AppointmentStatus {
            val normalized = value?.trim()?.lowercase() ?: return ZAKAZANO
            return entries.firstOrNull { it.wireValue == normalized } ?: ZAKAZANO
        }
    }
}

enum class PaymentStatus(val wireValue: String, val label: String) {
    NIJE_PLACENO("nije_placeno", "Nije plaćeno"),
    DJELIMICNO("djelimicno", "Djelimično plaćeno"),
    PLACENO("placeno", "Plaćeno");

    companion object {
        fun fromWire(value: String?): PaymentStatus? {
            val normalized = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wireValue == normalized }
        }
    }
}

enum class PaymentMethod(val wireValue: String, val label: String) {
    GOTOVINA("gotovina", "Gotovina"),
    KARTICA("kartica", "Kartica"),
    DRUGO("drugo", "Drugo");

    companion object {
        fun fromWire(value: String?): PaymentMethod {
            val normalized = value?.trim()?.lowercase() ?: return GOTOVINA
            return entries.firstOrNull { it.wireValue == normalized } ?: GOTOVINA
        }
    }
}

enum class MessagingChannel(val wireValue: String, val label: String) {
    VIBER("viber", "Viber"),
    WHATSAPP("whatsapp", "WhatsApp"),
    SMS("sms", "SMS"),
    PRESKOCENO("preskoceno", "Preskočeno");

    companion object {
        fun fromWire(value: String?): MessagingChannel? {
            val normalized = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wireValue == normalized }
        }
    }
}

data class TreatmentFormula(
    val treatmentType: String = "",
    val dyeBrand: String = "",
    val productLine: String = "",
    val colorCode: String = "",
    val colorFormula: String = "",
    val mixingRatio: String = "",
    val developerStrength: String = "",
    val dyeAmountGrams: String = "",
    val developerAmountGrams: String = "",
    val otherProducts: String = "",
    val usedMaterials: String = "",
    val processingTimeMinutes: String = "",
    val additionalNotes: String = ""
) {
    fun hasContent(): Boolean = listOf(
        treatmentType,
        dyeBrand,
        productLine,
        colorCode,
        colorFormula,
        mixingRatio,
        developerStrength,
        dyeAmountGrams,
        developerAmountGrams,
        otherProducts,
        usedMaterials,
        processingTimeMinutes,
        additionalNotes
    ).any { it.isNotBlank() }
}

typealias TreatmentDetails = TreatmentFormula

data class AppointmentServiceItem(
    val serviceId: String = "",
    val serviceName: String = "",
    val durationMinutes: Int = 30,
    val priceBam: Double = 0.0
)

data class Payment(
    val id: String = "",
    val amountBam: Double = 0.0,
    val method: String = PaymentMethod.GOTOVINA.wireValue,
    val date: String = "",
    val time: String = "",
    val note: String = ""
) {
    fun methodEnum(): PaymentMethod = PaymentMethod.fromWire(method)
}

data class MaterialUsageEntry(
    val materialId: String = "",
    val materialName: String = "",
    val quantityUsed: Double = 0.0,
    val unit: String = ""
)

data class ReminderLog(
    val notificationShownAt: String? = null,
    val selectedChannel: String? = null,
    val appOpenedAt: String? = null,
    val statusLabel: String = ""
) {
    fun channelEnum(): MessagingChannel? = MessagingChannel.fromWire(selectedChannel)
}

data class Appointment(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val date: String = "", // YYYY-MM-DD
    val startTime: String = "", // HH:mm 24h
    val durationMinutes: Int = 45,
    val serviceId: String = "",
    val serviceName: String = "",
    val services: List<AppointmentServiceItem> = emptyList(),
    val priceBam: Double = 0.0,
    val discountBam: Double = 0.0,
    val finalAmountBam: Double? = null,
    val paidAmountBam: Double? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val payments: List<Payment> = emptyList(),
    val employeeId: String = "",
    val employeeName: String = "",
    val status: String = AppointmentStatus.POTVRDJENO.wireValue,
    val actualStartTime: String? = null,
    val actualStartTimestamp: Long? = null,
    val actualEndTime: String? = null,
    val delayMinutes: Int? = null,
    val cancellationReason: String? = null,
    val note: String = "",
    val treatmentDetails: TreatmentFormula? = null,
    val treatmentFormulas: List<TreatmentFormula> = emptyList(),
    val materialUsages: List<MaterialUsageEntry> = emptyList(),
    val reminderLog: ReminderLog? = null,
    val nextVisitSuggestedDate: String? = null,
    val loyaltyPointsAwarded: Double? = null,
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
) {
    fun statusEnum(): AppointmentStatus = AppointmentStatus.fromWire(status)

    fun effectiveFinalAmountBam(): Double =
        (finalAmountBam ?: (priceBam - discountBam)).coerceAtLeast(0.0)

    fun effectivePaidAmountBam(): Double {
        if (paidAmountBam != null) return paidAmountBam.coerceAtLeast(0.0)
        if (statusEnum() == AppointmentStatus.ZAVRSENO && paymentStatus == null) {
            return effectiveFinalAmountBam()
        }
        return 0.0
    }

    fun effectivePaymentStatus(): PaymentStatus {
        val parsed = PaymentStatus.fromWire(paymentStatus)
        if (parsed != null) return parsed
        if (statusEnum() == AppointmentStatus.ZAVRSENO) return PaymentStatus.PLACENO
        return PaymentStatus.NIJE_PLACENO
    }

    fun effectiveServicesLabel(): String =
        if (services.isNotEmpty()) services.joinToString(" + ") { it.serviceName } else serviceName

    fun effectiveDebtAmountBam(): Double {
        if (!statusEnum().isActive()) return 0.0
        return (effectiveFinalAmountBam() - effectivePaidAmountBam()).coerceAtLeast(0.0)
    }

    fun effectiveFormulas(): List<TreatmentFormula> {
        if (treatmentFormulas.isNotEmpty()) return treatmentFormulas
        val single = treatmentDetails
        return if (single != null && single.hasContent()) listOf(single) else emptyList()
    }
}

data class LoyaltyAdjustment(
    val date: String = "",
    val delta: Double = 0.0,
    val reason: String = ""
)

data class Customer(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val notes: String = "",
    val preferences: String? = null,
    val birthDate: String? = null,
    val firstVisitDate: String = "",
    val loyaltyPoints: Double = 0.0,
    val loyaltyAdjustments: List<LoyaltyAdjustment> = emptyList(),
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
) {
    val fullName: String
        get() = "$firstName $lastName".trim()
}

data class ServiceItem(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val defaultDurationMinutes: Int = 45,
    val defaultPriceBam: Double = 30.0,
    val category: String = "Šišanje",
    val description: String? = null,
    val recommendedIntervalDays: Int? = null,
    val active: Boolean = true,
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
)

data class DaySchedule(
    val enabled: Boolean = true,
    val start: String = "09:00",
    val end: String = "20:00",
    val breakStart: String? = null,
    val breakEnd: String? = null
)

data class Employee(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val role: String = "stylist", // owner | stylist
    val title: String = "Frizer stilista",
    val phone: String = "",
    val avatar: String = "",
    val active: Boolean = true,
    val schedule: Map<String, DaySchedule> = emptyMap(), // "0".."6" matching PWA Record<number, DaySchedule>
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
)

data class MaterialItem(
    val id: String = "",
    val salonId: String = "dhair-banjaluka",
    val name: String = "",
    val brand: String = "",
    val category: String = "Boje za kosu",
    val quantity: Double = 0.0,
    val unit: String = "kom",
    val minThreshold: Double = 2.0,
    val purchasePriceBam: Double? = null,
    val lastPurchaseDate: String? = null,
    val notes: String? = null,
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
)

data class LoyaltySettings(
    val enabled: Boolean = true,
    val pointsPerVisit: Double = 10.0,
    val pointsPer10Bam: Double = 1.0,
    val rewardThresholdPoints: Double = 100.0,
    val rewardDiscountPercent: Double = 15.0,
    val regularCustomerDiscountPercent: Double = 10.0,
    val birthdayDiscountPercent: Double = 20.0,
    val specialPerksNote: String = "Besplatna maska za njegu ili popust pri sakupljenih 100 bodova."
)

data class SalonSettings(
    val salonId: String = "dhair-banjaluka",
    val salonName: String = "D'Hair Studio",
    val city: String = "Banja Luka",
    val address: String = "Gundulićeva 24, Banja Luka",
    val workingHours: Map<String, DaySchedule> = emptyMap(), // "0".."6"
    val slotIntervalMinutes: Int = 30,
    val notificationsEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 60,
    val loyaltySettings: LoyaltySettings = LoyaltySettings(),
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
)

data class StaffUser(
    val uid: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = "stylist", // owner | stylist
    val salonId: String = "dhair-banjaluka",
    val active: Boolean = true,
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null
) {
    val isOwner: Boolean
        get() = role.equals("owner", ignoreCase = true)
}
