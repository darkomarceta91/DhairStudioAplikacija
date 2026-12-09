package ba.dhairstudio.salonmanager.data.firebase

import ba.dhairstudio.salonmanager.BuildConfig
import ba.dhairstudio.salonmanager.data.model.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot

/**
 * Shared defensive Firestore DocumentSnapshot mappers used by both SalonRepository
 * and background SalonSyncWorker so parsing logic is single-sourced and preserves
 * compatibility with all PWA documents and extra fields.
 */
object FirestoreMappers {

    fun DocumentSnapshot.toAppointmentSafe(): Appointment? {
        val data = data ?: return null
        val servicesList = (data["services"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            AppointmentServiceItem(
                serviceId = m["serviceId"]?.toString().orEmpty(),
                serviceName = m["serviceName"]?.toString().orEmpty(),
                durationMinutes = (m["durationMinutes"] as? Number)?.toInt() ?: 30,
                priceBam = (m["priceBam"] as? Number)?.toDouble() ?: 0.0
            )
        }.orEmpty()

        val paymentsList = (data["payments"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            Payment(
                id = m["id"]?.toString().orEmpty(),
                amountBam = (m["amountBam"] as? Number)?.toDouble() ?: 0.0,
                method = m["method"]?.toString() ?: PaymentMethod.GOTOVINA.wireValue,
                date = m["date"]?.toString().orEmpty(),
                time = m["time"]?.toString().orEmpty(),
                note = m["note"]?.toString().orEmpty()
            )
        }.orEmpty()

        val singleFormula = (data["treatmentDetails"] as? Map<*, *>)?.toTreatmentFormulaSafe()
        val formulasList = (data["treatmentFormulas"] as? List<*>)?.mapNotNull { item ->
            (item as? Map<*, *>)?.toTreatmentFormulaSafe()
        }.orEmpty()

        val usagesList = (data["materialUsages"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            MaterialUsageEntry(
                materialId = m["materialId"]?.toString().orEmpty(),
                materialName = m["materialName"]?.toString().orEmpty(),
                quantityUsed = (m["quantityUsed"] as? Number)?.toDouble() ?: 0.0,
                unit = m["unit"]?.toString().orEmpty()
            )
        }.orEmpty()

        val reminderMap = data["reminderLog"] as? Map<*, *>
        val reminder = if (reminderMap != null) {
            ReminderLog(
                notificationShownAt = reminderMap["notificationShownAt"]?.toString(),
                selectedChannel = reminderMap["selectedChannel"]?.toString(),
                appOpenedAt = reminderMap["appOpenedAt"]?.toString(),
                statusLabel = reminderMap["statusLabel"]?.toString().orEmpty()
            )
        } else null

        return Appointment(
            id = id,
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            customerId = data["customerId"]?.toString().orEmpty(),
            customerName = data["customerName"]?.toString().orEmpty(),
            customerPhone = data["customerPhone"]?.toString().orEmpty(),
            date = data["date"]?.toString().orEmpty(),
            startTime = data["startTime"]?.toString().orEmpty(),
            durationMinutes = (data["durationMinutes"] as? Number)?.toInt() ?: 30,
            serviceId = data["serviceId"]?.toString().orEmpty(),
            serviceName = data["serviceName"]?.toString().orEmpty(),
            services = servicesList,
            priceBam = (data["priceBam"] as? Number)?.toDouble() ?: 0.0,
            discountBam = (data["discountBam"] as? Number)?.toDouble() ?: 0.0,
            finalAmountBam = (data["finalAmountBam"] as? Number)?.toDouble(),
            paidAmountBam = (data["paidAmountBam"] as? Number)?.toDouble(),
            paymentStatus = data["paymentStatus"]?.toString(),
            paymentMethod = data["paymentMethod"]?.toString(),
            payments = paymentsList,
            employeeId = data["employeeId"]?.toString().orEmpty(),
            employeeName = data["employeeName"]?.toString().orEmpty(),
            status = AppointmentStatus.fromWire(data["status"]?.toString()).wireValue,
            actualStartTime = data["actualStartTime"]?.toString(),
            actualStartTimestamp = (data["actualStartTimestamp"] as? Number)?.toLong(),
            actualEndTime = data["actualEndTime"]?.toString(),
            delayMinutes = (data["delayMinutes"] as? Number)?.toInt(),
            cancellationReason = data["cancellationReason"]?.toString(),
            note = data["note"]?.toString().orEmpty(),
            treatmentDetails = singleFormula,
            treatmentFormulas = formulasList,
            materialUsages = usagesList,
            reminderLog = reminder,
            nextVisitSuggestedDate = data["nextVisitSuggestedDate"]?.toString(),
            loyaltyPointsAwarded = (data["loyaltyPointsAwarded"] as? Number)?.toDouble(),
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toCustomerSafe(): Customer? {
        val data = data ?: return null
        val adjustments = (data["loyaltyAdjustments"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            LoyaltyAdjustment(
                date = m["date"]?.toString().orEmpty(),
                delta = (m["delta"] as? Number)?.toDouble() ?: 0.0,
                reason = m["reason"]?.toString().orEmpty()
            )
        }.orEmpty()

        return Customer(
            id = id,
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            firstName = data["firstName"]?.toString().orEmpty(),
            lastName = data["lastName"]?.toString().orEmpty(),
            phone = data["phone"]?.toString().orEmpty(),
            notes = data["notes"]?.toString().orEmpty(),
            preferences = data["preferences"]?.toString(),
            birthDate = data["birthDate"]?.toString(),
            firstVisitDate = data["firstVisitDate"]?.toString().orEmpty(),
            loyaltyPoints = (data["loyaltyPoints"] as? Number)?.toDouble() ?: 0.0,
            loyaltyAdjustments = adjustments,
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toServiceItemSafe(): ServiceItem? {
        val data = data ?: return null
        return ServiceItem(
            id = id,
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            name = data["name"]?.toString().orEmpty(),
            defaultDurationMinutes = (data["defaultDurationMinutes"] as? Number)?.toInt() ?: 30,
            defaultPriceBam = (data["defaultPriceBam"] as? Number)?.toDouble() ?: 0.0,
            category = data["category"]?.toString() ?: "Šišanje",
            description = data["description"]?.toString(),
            recommendedIntervalDays = (data["recommendedIntervalDays"] as? Number)?.toInt(),
            active = (data["active"] as? Boolean) ?: true,
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toEmployeeSafe(): Employee? {
        val data = data ?: return null
        return Employee(
            id = id,
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            name = data["name"]?.toString().orEmpty(),
            role = data["role"]?.toString() ?: "stylist",
            title = data["title"]?.toString().orEmpty(),
            phone = data["phone"]?.toString().orEmpty(),
            avatar = data["avatar"]?.toString().orEmpty(),
            active = (data["active"] as? Boolean) ?: true,
            schedule = (data["schedule"] as? Map<*, *>)?.toScheduleMapSafe().orEmpty(),
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toMaterialItemSafe(): MaterialItem? {
        val data = data ?: return null
        return MaterialItem(
            id = id,
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            name = data["name"]?.toString().orEmpty(),
            brand = data["brand"]?.toString().orEmpty(),
            category = data["category"]?.toString().orEmpty(),
            quantity = (data["quantity"] as? Number)?.toDouble() ?: 0.0,
            unit = data["unit"]?.toString() ?: "kom",
            minThreshold = (data["minThreshold"] as? Number)?.toDouble() ?: 0.0,
            purchasePriceBam = (data["purchasePriceBam"] as? Number)?.toDouble(),
            lastPurchaseDate = data["lastPurchaseDate"]?.toString(),
            notes = data["notes"]?.toString(),
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toSalonSettingsSafe(): SalonSettings? {
        val data = data ?: return null
        val loyaltyMap = data["loyaltySettings"] as? Map<*, *>
        val loyalty = if (loyaltyMap != null) {
            LoyaltySettings(
                enabled = (loyaltyMap["enabled"] as? Boolean) ?: true,
                pointsPerVisit = (loyaltyMap["pointsPerVisit"] as? Number)?.toDouble() ?: 10.0,
                pointsPer10Bam = (loyaltyMap["pointsPer10Bam"] as? Number)?.toDouble() ?: 1.0,
                rewardThresholdPoints = (loyaltyMap["rewardThresholdPoints"] as? Number)?.toDouble() ?: 100.0,
                rewardDiscountPercent = (loyaltyMap["rewardDiscountPercent"] as? Number)?.toDouble() ?: 15.0,
                regularCustomerDiscountPercent = (loyaltyMap["regularCustomerDiscountPercent"] as? Number)?.toDouble() ?: 10.0,
                birthdayDiscountPercent = (loyaltyMap["birthdayDiscountPercent"] as? Number)?.toDouble() ?: 20.0,
                specialPerksNote = loyaltyMap["specialPerksNote"]?.toString().orEmpty()
            )
        } else LoyaltySettings()

        return SalonSettings(
            salonId = data["salonId"]?.toString() ?: id,
            salonName = data["salonName"]?.toString() ?: "D'Hair Studio",
            city = data["city"]?.toString() ?: "Banja Luka",
            address = data["address"]?.toString() ?: "Gundulićeva 24, Banja Luka",
            workingHours = (data["workingHours"] as? Map<*, *>)?.toScheduleMapSafe().orEmpty(),
            slotIntervalMinutes = if ((data["slotIntervalMinutes"] as? Number)?.toInt() == 15) 15 else 30,
            notificationsEnabled = (data["notificationsEnabled"] as? Boolean) ?: true,
            reminderMinutesBefore = ((data["reminderMinutesBefore"] as? Number)?.toInt() ?: 60).coerceIn(5, 1440),
            loyaltySettings = loyalty,
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun DocumentSnapshot.toStaffUserSafe(): StaffUser? {
        val data = data ?: return null
        return StaffUser(
            uid = data["uid"]?.toString() ?: id,
            email = data["email"]?.toString().orEmpty(),
            name = data["name"]?.toString().orEmpty(),
            role = data["role"]?.toString() ?: "stylist",
            salonId = data["salonId"]?.toString() ?: BuildConfig.SALON_ID,
            active = (data["active"] as? Boolean) ?: true,
            createdAtMillis = (data["createdAt"] as? Timestamp)?.toDate()?.time,
            updatedAtMillis = (data["updatedAt"] as? Timestamp)?.toDate()?.time
        )
    }

    fun Map<*, *>.toTreatmentFormulaSafe(): TreatmentFormula = TreatmentFormula(
        treatmentType = this["treatmentType"]?.toString().orEmpty(),
        dyeBrand = this["dyeBrand"]?.toString().orEmpty(),
        productLine = this["productLine"]?.toString().orEmpty(),
        colorCode = this["colorCode"]?.toString().orEmpty(),
        colorFormula = this["colorFormula"]?.toString().orEmpty(),
        mixingRatio = this["mixingRatio"]?.toString().orEmpty(),
        developerStrength = this["developerStrength"]?.toString().orEmpty(),
        dyeAmountGrams = this["dyeAmountGrams"]?.toString().orEmpty(),
        developerAmountGrams = this["developerAmountGrams"]?.toString().orEmpty(),
        otherProducts = this["otherProducts"]?.toString().orEmpty(),
        usedMaterials = this["usedMaterials"]?.toString().orEmpty(),
        processingTimeMinutes = this["processingTimeMinutes"]?.toString().orEmpty(),
        additionalNotes = this["additionalNotes"]?.toString().orEmpty()
    )

    fun TreatmentFormula.toFirestoreMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "dyeBrand" to clamp(dyeBrand, 120),
            "colorCode" to clamp(colorCode, 120),
            "colorFormula" to clamp(colorFormula, 400),
            "mixingRatio" to clamp(mixingRatio, 80),
            "developerStrength" to clamp(developerStrength, 80),
            "dyeAmountGrams" to clamp(dyeAmountGrams, 60),
            "developerAmountGrams" to clamp(developerAmountGrams, 60),
            "otherProducts" to clamp(otherProducts, 300),
            "additionalNotes" to clamp(additionalNotes, 600)
        )
        if (treatmentType.isNotBlank()) map["treatmentType"] = clamp(treatmentType, 120)
        if (productLine.isNotBlank()) map["productLine"] = clamp(productLine, 120)
        if (usedMaterials.isNotBlank()) map["usedMaterials"] = clamp(usedMaterials, 300)
        if (processingTimeMinutes.isNotBlank()) map["processingTimeMinutes"] = clamp(processingTimeMinutes, 40)
        return map
    }

    fun DaySchedule.toFirestoreMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "enabled" to enabled,
            "start" to clamp(start, 5, "09:00"),
            "end" to clamp(end, 5, "20:00")
        )
        breakStart?.takeIf { it.isNotBlank() }?.let { map["breakStart"] = clamp(it, 5) }
        breakEnd?.takeIf { it.isNotBlank() }?.let { map["breakEnd"] = clamp(it, 5) }
        return map
    }

    fun Map<*, *>.toScheduleMapSafe(): Map<String, DaySchedule> {
        val result = mutableMapOf<String, DaySchedule>()
        for ((k, v) in this) {
            val key = k?.toString() ?: continue
            val m = v as? Map<*, *> ?: continue
            result[key] = DaySchedule(
                enabled = (m["enabled"] as? Boolean) ?: true,
                start = m["start"]?.toString() ?: "09:00",
                end = m["end"]?.toString() ?: "20:00",
                breakStart = m["breakStart"]?.toString(),
                breakEnd = m["breakEnd"]?.toString()
            )
        }
        return result
    }

    fun clamp(value: String?, max: Int, fallback: String = ""): String {
        val trimmed = (value ?: fallback).trim()
        val final = if (trimmed.isEmpty()) fallback else trimmed
        return if (final.length > max) final.substring(0, max) else final
    }

    fun isValidFirestoreId(id: String): Boolean =
        id.length in 1..128 && id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
}
