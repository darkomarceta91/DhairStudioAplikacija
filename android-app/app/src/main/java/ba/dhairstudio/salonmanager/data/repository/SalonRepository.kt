package ba.dhairstudio.salonmanager.data.repository

import ba.dhairstudio.salonmanager.BuildConfig
import ba.dhairstudio.salonmanager.data.firebase.FirebaseService
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.clamp
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.isValidFirestoreId
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toAppointmentSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toCustomerSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toEmployeeSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toFirestoreMap
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toMaterialItemSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toSalonSettingsSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toServiceItemSafe
import ba.dhairstudio.salonmanager.data.firebase.FirestoreMappers.toStaffUserSafe
import ba.dhairstudio.salonmanager.data.model.*
import ba.dhairstudio.salonmanager.utils.SalonFormatters
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.floor
import kotlin.math.round

data class CheckoutRequest(
    val appointment: Appointment,
    val services: List<AppointmentServiceItem>,
    val discountBam: Double,
    val paidNowBam: Double,
    val paymentMethod: PaymentMethod,
    val paymentStatus: PaymentStatus,
    val paymentNote: String,
    val treatmentFormulas: List<TreatmentFormula>,
    val materialUsages: List<MaterialUsageEntry>,
    val confirmMaterialDeduction: Boolean,
    val nextVisitSuggestedDate: String?,
    val loyaltySettings: LoyaltySettings,
    val customer: Customer?,
    val allMaterials: List<MaterialItem>
)

class MissingUserProfileException(
    val uid: String,
    val email: String?
) : IllegalStateException(
    "Korisnički profil na putanji users/$uid još nije kreiran od strane administratora za salon ${BuildConfig.SALON_ID}."
)

class SalonRepository(private val firebase: FirebaseService) {

    private val db = firebase.db

    companion object {

        val STARTER_SERVICES: List<ServiceItem> = listOf(
            ServiceItem(id = "srv-sisanje", name = "Žensko šišanje", defaultDurationMinutes = 45, defaultPriceBam = 30.0, category = "Šišanje", description = "Pranje, oblikovanje frizure i sušenje.", recommendedIntervalDays = 45, active = true),
            ServiceItem(id = "srv-sisanje-feniranje", name = "Šišanje i feniranje", defaultDurationMinutes = 60, defaultPriceBam = 45.0, category = "Šišanje", description = "Kompletno šišanje sa stilizovanjem i feniranjem.", recommendedIntervalDays = 45, active = true),
            ServiceItem(id = "srv-siske", name = "Korekcija šiški", defaultDurationMinutes = 15, defaultPriceBam = 10.0, category = "Šišanje", description = "Brzo skraćivanje i oblikovanje šiški.", recommendedIntervalDays = 21, active = true),
            ServiceItem(id = "srv-feniranje", name = "Feniranje (ravno / volumen)", defaultDurationMinutes = 30, defaultPriceBam = 25.0, category = "Feniranje", description = "Pranje kose i feniranje četkom na ravno ili volumen.", recommendedIntervalDays = 7, active = true),
            ServiceItem(id = "srv-feniranje-lokne", name = "Feniranje na valove / lokne", defaultDurationMinutes = 45, defaultPriceBam = 35.0, category = "Feniranje", description = "Romantični valovi ili postojane lokne.", recommendedIntervalDays = 7, active = true),
            ServiceItem(id = "srv-izrast", name = "Bojenje izrasta", defaultDurationMinutes = 75, defaultPriceBam = 55.0, category = "Koloracija", description = "Pokrivanje izrasta profesionalnim bojama i njega.", recommendedIntervalDays = 28, active = true),
            ServiceItem(id = "srv-farbanje", name = "Kompletno farbanje kose", defaultDurationMinutes = 90, defaultPriceBam = 75.0, category = "Koloracija", description = "Farbanje cijele dužine kose sa zaštitom vlasi.", recommendedIntervalDays = 35, active = true),
            ServiceItem(id = "srv-preliv", name = "Preliv / Toniranje kose", defaultDurationMinutes = 45, defaultPriceBam = 45.0, category = "Koloracija", description = "Osvježavanje tona, sjaja i neutralizacija neželjenih odsjaja.", recommendedIntervalDays = 30, active = true),
            ServiceItem(id = "srv-balayage", name = "Balayage", defaultDurationMinutes = 180, defaultPriceBam = 160.0, category = "Pramenovi", description = "Prirodno sjenčenje sa mekanim prelazom i prelivom.", recommendedIntervalDays = 90, active = true),
            ServiceItem(id = "srv-airtouch", name = "AirTouch tehnika", defaultDurationMinutes = 210, defaultPriceBam = 190.0, category = "Pramenovi", description = "Precizna tehnika besprijekornog stapanja pramenova.", recommendedIntervalDays = 120, active = true),
            ServiceItem(id = "srv-babylights", name = "Babylights pramenovi", defaultDurationMinutes = 150, defaultPriceBam = 130.0, category = "Pramenovi", description = "Fini tanki pramenovi za prirodan sunčani efekat.", recommendedIntervalDays = 75, active = true),
            ServiceItem(id = "srv-pramenovi", name = "Pramenovi na foliju", defaultDurationMinutes = 150, defaultPriceBam = 120.0, category = "Pramenovi", description = "Klasični pramenovi na foliju + toniranje.", recommendedIntervalDays = 60, active = true),
            ServiceItem(id = "srv-olaplex", name = "Olaplex rekonstrukcija kose", defaultDurationMinutes = 45, defaultPriceBam = 50.0, category = "Njega", description = "Obnova disulfidnih veza za oštećenu i tretiranu kosu.", recommendedIntervalDays = 30, active = true),
            ServiceItem(id = "srv-keratin", name = "Keratinski tretman / botoks", defaultDurationMinutes = 120, defaultPriceBam = 140.0, category = "Njega", description = "Dubinsko zaglađivanje, sjaj i dugotrajna disciplina kose.", recommendedIntervalDays = 120, active = true),
            ServiceItem(id = "srv-tretman", name = "Dubinska hidratacija i ampula", defaultDurationMinutes = 30, defaultPriceBam = 35.0, category = "Njega", description = "Intenzivna hidratantna maska sa ampulom i masažom.", recommendedIntervalDays = 21, active = true),
            ServiceItem(id = "srv-svecana-pundja", name = "Svečana punđa / frizura", defaultDurationMinutes = 60, defaultPriceBam = 60.0, category = "Svečane frizure", description = "Elegantno podignuta frizura za vjenčanja i svečanosti.", recommendedIntervalDays = 0, active = true),
            ServiceItem(id = "srv-svecani-valovi", name = "Svečani glam valovi", defaultDurationMinutes = 60, defaultPriceBam = 55.0, category = "Svečane frizure", description = "Glamurozni holivudski valovi sa visokim sjajem.", recommendedIntervalDays = 0, active = true)
        )
    }

    // ── Real-time Firestore Observers ────────────────────────────────────────────────────────

    fun observeAppointments(salonId: String): Flow<List<Appointment>> = callbackFlow {
        val reg: ListenerRegistration = db.collection("appointments")
            .whereEqualTo("salonId", salonId)
            .limit(400)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { it.toAppointmentSafe() }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeCustomers(salonId: String): Flow<List<Customer>> = callbackFlow {
        val reg = db.collection("customers")
            .whereEqualTo("salonId", salonId)
            .limit(400)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { it.toCustomerSafe() }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeServices(salonId: String): Flow<List<ServiceItem>> = callbackFlow {
        val reg = db.collection("services")
            .whereEqualTo("salonId", salonId)
            .limit(150)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { it.toServiceItemSafe() }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeEmployees(salonId: String): Flow<List<Employee>> = callbackFlow {
        val reg = db.collection("employees")
            .whereEqualTo("salonId", salonId)
            .limit(50)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { it.toEmployeeSafe() }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeMaterials(salonId: String): Flow<List<MaterialItem>> = callbackFlow {
        val reg = db.collection("materials")
            .whereEqualTo("salonId", salonId)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { it.toMaterialItemSafe() }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeSettings(salonId: String): Flow<SalonSettings?> = callbackFlow {
        val reg = db.collection("settings").document(salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                trySend(if (snap != null && snap.exists()) snap.toSalonSettingsSafe() else null)
            }
        awaitClose { reg.remove() }
    }

    // ── User Profile Bootstrap ───────────────────────────────────────────────────────────────

    suspend fun ensureUserProfile(user: FirebaseUser): Result<StaffUser> = runCatching {
        if (user.isAnonymous) {
            error("Anonimna prijava nije podržana. Prijavite se korisničkim imenom i lozinkom.")
        }
        if (!user.isEmailVerified) {
            error("E-mail adresa naloga nije verifikovana.")
        }
        user.getIdToken(true).await()

        val userRef = db.collection("users").document(user.uid)
        val snap = userRef.get().await()
        if (!snap.exists()) {
            throw MissingUserProfileException(uid = user.uid, email = user.email)
        }

        val docUid = snap.getString("uid")
        val docSalonId = snap.getString("salonId")
        val docRole = snap.getString("role")
        val docActive = snap.getBoolean("active")

        if (docActive != true) {
            error("Pristup za ovaj nalog je deaktiviran u kolekciji users.")
        }
        if (docSalonId != BuildConfig.SALON_ID || docUid != user.uid) {
            error("Korisnički profil users/${user.uid} nije povezan sa salonom ${BuildConfig.SALON_ID}.")
        }
        if (docRole != "owner" && docRole != "stylist") {
            error("Korisnički profil u kolekciji users nema važeću ulogu.")
        }

        snap.toStaffUserSafe()
            ?: error("Korisnički profil u bazi ima neispravnu strukturu.")
    }

    // ── Appointments ─────────────────────────────────────────────────────────────────────────

    suspend fun createAppointment(appointment: Appointment): Result<String> = runCatching {
        val id = appointment.id.takeIf { it.isNotBlank() && isValidFirestoreId(it) }
            ?: "apt-${System.currentTimeMillis().toString(36)}-${(1000..9999).random()}"

        val cleanServices = appointment.services.take(10).map { srv ->
            mapOf(
                "serviceId" to clamp(srv.serviceId, 128, "custom-service"),
                "serviceName" to clamp(srv.serviceName, 100, "Usluga salona"),
                "durationMinutes" to srv.durationMinutes.coerceIn(15, 600),
                "priceBam" to srv.priceBam.coerceIn(0.0, 10000.0)
            )
        }
        val cleanFormulas = appointment.treatmentFormulas
            .take(6)
            .filter { it.hasContent() }
            .map { it.toFirestoreMap() }
        val cleanSingleFormula = appointment.treatmentDetails
            ?.takeIf { it.hasContent() }
            ?.toFirestoreMap()
            ?: cleanFormulas.firstOrNull()

        val payload = mutableMapOf<String, Any>(
            "id" to id,
            "salonId" to appointment.salonId.ifBlank { BuildConfig.SALON_ID },
            "customerId" to clamp(appointment.customerId, 128, "cust-${System.currentTimeMillis().toString(36)}"),
            "customerName" to clamp(appointment.customerName, 120, "Klijent"),
            "customerPhone" to clamp(appointment.customerPhone, 40, "065 000 000"),
            "date" to appointment.date,
            "startTime" to appointment.startTime,
            "durationMinutes" to appointment.durationMinutes.coerceIn(15, 600),
            "serviceId" to clamp(
                appointment.serviceId.ifBlank { cleanServices.firstOrNull()?.get("serviceId")?.toString().orEmpty() },
                128,
                "custom-service"
            ),
            "serviceName" to clamp(
                appointment.serviceName.ifBlank {
                    appointment.services.joinToString(" + ") { it.serviceName }
                },
                240,
                "Usluga salona"
            ),
            "priceBam" to appointment.priceBam.coerceIn(0.0, 10000.0),
            "discountBam" to appointment.discountBam.coerceIn(0.0, 10000.0),
            "finalAmountBam" to appointment.effectiveFinalAmountBam().coerceIn(0.0, 10000.0),
            "paidAmountBam" to appointment.effectiveFinalAmountBam().coerceIn(0.0, 10000.0),
            "paymentStatus" to PaymentStatus.PLACENO.wireValue,
            "employeeId" to clamp(appointment.employeeId, 128, "emp-dragana"),
            "employeeName" to clamp(appointment.employeeName, 80, "Dragana"),
            "status" to appointment.statusEnum().wireValue,
            "note" to clamp(appointment.note, 1000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (cleanServices.isNotEmpty()) payload["services"] = cleanServices
        if (cleanSingleFormula != null) payload["treatmentDetails"] = cleanSingleFormula
        if (cleanFormulas.isNotEmpty()) payload["treatmentFormulas"] = cleanFormulas

        db.collection("appointments").document(id).set(payload).await()
        id
    }

    suspend fun updateAppointmentFields(
        appointmentId: String,
        fields: Map<String, Any>
    ): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("appointments").document(appointmentId).update(patch).await()
    }

    suspend fun startTreatment(appointment: Appointment): Result<Unit> = runCatching {
        val st = appointment.statusEnum()
        if (st == AppointmentStatus.OTKAZANO || st == AppointmentStatus.NIJE_DOSAO) {
            error("Otkazani termin nije moguće pokrenuti.")
        }
        if (st == AppointmentStatus.ZAVRSENO) {
            error("Završeni termin je već okončan.")
        }
        if (st == AppointmentStatus.U_TOKU) {
            error("Tretman je već u toku.")
        }
        db.collection("appointments").document(appointment.id).update(
            mapOf(
                "status" to AppointmentStatus.U_TOKU.wireValue,
                "actualStartTime" to SalonFormatters.currentTimeHHMM(),
                "actualStartTimestamp" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun completeTreatmentAndCheckout(req: CheckoutRequest): Result<Double> = runCatching {
        val apt = req.appointment
        val cleanServices = if (req.services.isNotEmpty()) {
            req.services.take(10).map { s ->
                AppointmentServiceItem(
                    serviceId = clamp(s.serviceId, 128, "custom-service"),
                    serviceName = clamp(s.serviceName, 100, "Usluga salona"),
                    durationMinutes = s.durationMinutes.coerceIn(15, 600),
                    priceBam = s.priceBam.coerceIn(0.0, 10000.0)
                )
            }
        } else {
            listOf(
                AppointmentServiceItem(
                    serviceId = clamp(apt.serviceId, 128, "custom-service"),
                    serviceName = clamp(apt.serviceName, 100, "Usluga salona"),
                    durationMinutes = apt.durationMinutes.coerceIn(15, 600),
                    priceBam = apt.priceBam.coerceIn(0.0, 10000.0)
                )
            )
        }

        val totalPrice = cleanServices.sumOf { it.priceBam }.coerceIn(0.0, 10000.0)
        val totalDuration = cleanServices.sumOf { it.durationMinutes }.coerceIn(15, 600)
        val discountBam = req.discountBam.coerceIn(0.0, totalPrice)
        val finalAmountBam = (totalPrice - discountBam).coerceAtLeast(0.0)

        val existingPaid = apt.paidAmountBam ?: 0.0
        val paidNow = req.paidNowBam.coerceIn(0.0, 10000.0)
        val newPaidTotal = if (req.paymentStatus == PaymentStatus.NIJE_PLACENO) {
            existingPaid
        } else {
            minOf(finalAmountBam, existingPaid + paidNow)
        }

        val computedStatus = when {
            newPaidTotal <= 0.0 -> PaymentStatus.NIJE_PLACENO
            newPaidTotal >= finalAmountBam -> PaymentStatus.PLACENO
            else -> PaymentStatus.DJELIMICNO
        }

        val updatedPayments = apt.payments.toMutableList()
        if (paidNow > 0.0 && req.paymentStatus != PaymentStatus.NIJE_PLACENO) {
            updatedPayments.add(
                Payment(
                    id = "pay-${System.currentTimeMillis().toString(36)}-${(100..999).random()}",
                    amountBam = paidNow,
                    method = req.paymentMethod.wireValue,
                    date = SalonFormatters.todayIso(),
                    time = SalonFormatters.currentTimeHHMM(),
                    note = clamp(req.paymentNote.ifBlank { "Naplata tretmana" }, 120)
                )
            )
        }

        val serializedPayments = updatedPayments.takeLast(10).map { p ->
            mapOf(
                "id" to clamp(p.id, 64, "pay-${System.currentTimeMillis().toString(36)}"),
                "amountBam" to p.amountBam.coerceIn(0.0, 10000.0),
                "method" to PaymentMethod.fromWire(p.method).wireValue,
                "date" to p.date,
                "time" to p.time,
                "note" to clamp(p.note, 120)
            )
        }

        val serializedServices = cleanServices.map { s ->
            mapOf(
                "serviceId" to s.serviceId,
                "serviceName" to s.serviceName,
                "durationMinutes" to s.durationMinutes,
                "priceBam" to s.priceBam
            )
        }

        val aptUpdate = mutableMapOf<String, Any>(
            "status" to AppointmentStatus.ZAVRSENO.wireValue,
            "actualEndTime" to (apt.actualEndTime?.takeIf { it.isNotBlank() } ?: SalonFormatters.currentTimeHHMM()),
            "services" to serializedServices,
            "serviceId" to cleanServices.first().serviceId,
            "serviceName" to clamp(cleanServices.joinToString(" + ") { it.serviceName }, 240, "Usluga salona"),
            "durationMinutes" to totalDuration,
            "priceBam" to totalPrice,
            "discountBam" to discountBam,
            "finalAmountBam" to finalAmountBam,
            "paidAmountBam" to newPaidTotal,
            "paymentStatus" to computedStatus.wireValue,
            "paymentMethod" to req.paymentMethod.wireValue,
            "payments" to serializedPayments,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val cleanFormulas = req.treatmentFormulas.take(6).filter { it.hasContent() }.map { it.toFirestoreMap() }
        if (cleanFormulas.isNotEmpty()) {
            aptUpdate["treatmentFormulas"] = cleanFormulas
            aptUpdate["treatmentDetails"] = cleanFormulas.first()
        }
        req.nextVisitSuggestedDate?.takeIf { it.length == 10 }?.let {
            aptUpdate["nextVisitSuggestedDate"] = it
        }

        val batch = db.batch()

        if (req.confirmMaterialDeduction && req.materialUsages.isNotEmpty()) {
            val cleanUsages = req.materialUsages.take(10).filter { it.quantityUsed > 0.0 }
            if (cleanUsages.isNotEmpty()) {
                aptUpdate["materialUsages"] = cleanUsages.map { u ->
                    mapOf(
                        "materialId" to u.materialId,
                        "materialName" to clamp(u.materialName, 120),
                        "quantityUsed" to u.quantityUsed.coerceIn(0.0, 100000.0),
                        "unit" to clamp(u.unit, 20, "kom")
                    )
                }
                for (usage in cleanUsages) {
                    val mat = req.allMaterials.firstOrNull { it.id == usage.materialId }
                    if (mat != null) {
                        val newQty = (round((mat.quantity - usage.quantityUsed) * 100.0) / 100.0).coerceAtLeast(0.0)
                        batch.update(
                            db.collection("materials").document(mat.id),
                            mapOf(
                                "quantity" to newQty,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
        }

        var pointsEarned = 0.0
        val cfg = req.loyaltySettings
        if (cfg.enabled &&
            computedStatus != PaymentStatus.NIJE_PLACENO &&
            newPaidTotal > 0.0 &&
            (apt.loyaltyPointsAwarded == null || apt.loyaltyPointsAwarded <= 0.0) &&
            req.customer != null
        ) {
            pointsEarned = cfg.pointsPerVisit + floor(newPaidTotal / 10.0) * cfg.pointsPer10Bam
            if (pointsEarned > 0.0) {
                aptUpdate["loyaltyPointsAwarded"] = pointsEarned
                batch.update(
                    db.collection("customers").document(req.customer.id),
                    mapOf(
                        "loyaltyPoints" to (req.customer.loyaltyPoints + pointsEarned),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        batch.update(db.collection("appointments").document(apt.id), aptUpdate)
        batch.commit().await()
        pointsEarned
    }

    suspend fun recordFollowUpPayment(
        appointment: Appointment,
        amountBam: Double,
        method: PaymentMethod,
        note: String,
        loyaltySettings: LoyaltySettings,
        customer: Customer?
    ): Result<Unit> = runCatching {
        val finalAmt = appointment.effectiveFinalAmountBam()
        val alreadyPaid = appointment.effectivePaidAmountBam()
        val remaining = (finalAmt - alreadyPaid).coerceAtLeast(0.0)
        val paymentAmt = amountBam.coerceIn(0.0, remaining)
        if (paymentAmt <= 0.0) error("Nema preostalog duga za naplatu.")

        val newPaidTotal = alreadyPaid + paymentAmt
        val newStatus = if (newPaidTotal >= finalAmt) PaymentStatus.PLACENO else PaymentStatus.DJELIMICNO

        val updatedPayments = appointment.payments.toMutableList()
        updatedPayments.add(
            Payment(
                id = "pay-${System.currentTimeMillis().toString(36)}-${(100..999).random()}",
                amountBam = paymentAmt,
                method = method.wireValue,
                date = SalonFormatters.todayIso(),
                time = SalonFormatters.currentTimeHHMM(),
                note = clamp(note.ifBlank { "Naknadna uplata" }, 120)
            )
        )

        val serializedPayments = updatedPayments.takeLast(10).map { p ->
            mapOf(
                "id" to clamp(p.id, 64),
                "amountBam" to p.amountBam.coerceIn(0.0, 10000.0),
                "method" to PaymentMethod.fromWire(p.method).wireValue,
                "date" to p.date,
                "time" to p.time,
                "note" to clamp(p.note, 120)
            )
        }

        val aptUpdate = mutableMapOf<String, Any>(
            "paidAmountBam" to newPaidTotal,
            "paymentStatus" to newStatus.wireValue,
            "paymentMethod" to method.wireValue,
            "payments" to serializedPayments,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val batch = db.batch()
        if (loyaltySettings.enabled &&
            (appointment.loyaltyPointsAwarded == null || appointment.loyaltyPointsAwarded <= 0.0) &&
            customer != null
        ) {
            val earned = loyaltySettings.pointsPerVisit + floor(newPaidTotal / 10.0) * loyaltySettings.pointsPer10Bam
            if (earned > 0.0) {
                aptUpdate["loyaltyPointsAwarded"] = earned
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "loyaltyPoints" to (customer.loyaltyPoints + earned),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        batch.update(db.collection("appointments").document(appointment.id), aptUpdate)
        batch.commit().await()
    }

    suspend fun updateAppointmentStatus(
        appointmentId: String,
        status: AppointmentStatus,
        finalPriceBam: Double? = null,
        treatmentDetails: TreatmentFormula? = null,
        appointment: Appointment? = null,
        customer: Customer? = null,
        loyaltySettings: LoyaltySettings? = null
    ): Result<Double> = runCatching {
        val patch = mutableMapOf<String, Any>(
            "status" to status.wireValue,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (finalPriceBam != null) {
            val clamped = finalPriceBam.coerceIn(0.0, 10000.0)
            val discount = appointment?.discountBam ?: 0.0
            val finalAmt = (clamped - discount).coerceAtLeast(0.0)
            patch["priceBam"] = clamped
            patch["finalAmountBam"] = finalAmt
            patch["paidAmountBam"] = finalAmt
            patch["paymentStatus"] = PaymentStatus.PLACENO.wireValue
        } else if (status == AppointmentStatus.ZAVRSENO && appointment != null) {
            val finalAmt = appointment.effectiveFinalAmountBam()
            patch["finalAmountBam"] = finalAmt
            patch["paidAmountBam"] = finalAmt
            patch["paymentStatus"] = PaymentStatus.PLACENO.wireValue
        }
        if (treatmentDetails != null && treatmentDetails.hasContent()) {
            patch["treatmentDetails"] = treatmentDetails.toFirestoreMap()
        }

        var earnedPoints = 0.0
        if (status == AppointmentStatus.ZAVRSENO &&
            appointment != null &&
            customer != null &&
            loyaltySettings?.enabled == true &&
            (appointment.loyaltyPointsAwarded == null || appointment.loyaltyPointsAwarded <= 0.0)
        ) {
            val effectiveAmt = if (finalPriceBam != null) {
                (finalPriceBam.coerceIn(0.0, 10000.0) - appointment.discountBam).coerceAtLeast(0.0)
            } else {
                appointment.effectiveFinalAmountBam()
            }
            val earned = loyaltySettings.pointsPerVisit + floor(effectiveAmt / 10.0) * loyaltySettings.pointsPer10Bam
            if (earned > 0.0) {
                earnedPoints = earned
                patch["loyaltyPointsAwarded"] = earned
                val batch = db.batch()
                batch.update(db.collection("appointments").document(appointmentId), patch)
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "loyaltyPoints" to (customer.loyaltyPoints + earned),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                return@runCatching earnedPoints
            }
        }

        db.collection("appointments").document(appointmentId).update(patch).await()
        earnedPoints
    }

    suspend fun redeemCustomerLoyaltyReward(
        appointment: Appointment,
        customer: Customer,
        loyaltySettings: LoyaltySettings,
        isOwner: Boolean
    ): Result<Triple<Double, Double, Double>> = runCatching {
        if (!loyaltySettings.enabled) {
            error("Program lojalnosti je trenutno isključen.")
        }
        val threshold = loyaltySettings.rewardThresholdPoints.coerceAtLeast(1.0)
        if (customer.loyaltyPoints < threshold) {
            error("Klijentica trenutno ima ${customer.loyaltyPoints.toInt()} od potrebnih ${threshold.toInt()} bodova.")
        }
        val discountPercent = loyaltySettings.rewardDiscountPercent.coerceIn(0.0, 100.0)
        val basePrice = appointment.priceBam.coerceAtLeast(0.0)
        val discountBam = minOf(basePrice, round((basePrice * discountPercent) / 100.0))
        val finalAmountBam = (basePrice - discountBam).coerceAtLeast(0.0)
        val remainingPoints = (customer.loyaltyPoints - threshold).coerceAtLeast(0.0)

        val rewardNote = "Popust lojalnosti -${discountPercent.toInt()}% (-${SalonFormatters.formatBam(discountBam)})"
        val nextNote = when {
            appointment.note.contains("Popust lojalnosti") -> appointment.note
            appointment.note.isBlank() -> rewardNote
            else -> clamp("${appointment.note} · $rewardNote", 1000)
        }

        val updatedAdjustments = mutableListOf(
            LoyaltyAdjustment(
                date = SalonFormatters.todayIso(),
                delta = -threshold,
                reason = clamp("Iskorišten popust -${discountPercent.toInt()}% (${appointment.date})", 160)
            )
        )
        updatedAdjustments.addAll(customer.loyaltyAdjustments)
        val serializedAdj = updatedAdjustments.take(20).map { adj ->
            mapOf(
                "date" to adj.date,
                "delta" to adj.delta,
                "reason" to clamp(adj.reason, 160)
            )
        }

        val batch = db.batch()
        batch.update(
            db.collection("appointments").document(appointment.id),
            mapOf(
                "discountBam" to discountBam,
                "finalAmountBam" to finalAmountBam,
                "paidAmountBam" to finalAmountBam,
                "paymentStatus" to PaymentStatus.PLACENO.wireValue,
                "note" to nextNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        val custPatch = mutableMapOf<String, Any>(
            "loyaltyPoints" to remainingPoints,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isOwner) {
            custPatch["loyaltyAdjustments"] = serializedAdj
        }
        batch.update(db.collection("customers").document(customer.id), custPatch)
        batch.commit().await()
        Triple(discountBam, discountPercent, remainingPoints)
    }

    suspend fun updateAppointmentReminderLog(
        appointmentId: String,
        log: ReminderLog
    ): Result<Unit> = runCatching {
        val rl = mutableMapOf<String, Any>(
            "statusLabel" to clamp(log.statusLabel, 60, "Notifikacija prikazana")
        )
        log.notificationShownAt?.takeIf { it.isNotBlank() }?.let {
            rl["notificationShownAt"] = clamp(it, 40)
        }
        log.selectedChannel?.takeIf { it.isNotBlank() }?.let {
            rl["selectedChannel"] = it
        }
        log.appOpenedAt?.takeIf { it.isNotBlank() }?.let {
            rl["appOpenedAt"] = clamp(it, 40)
        }
        db.collection("appointments").document(appointmentId).update(
            mapOf(
                "reminderLog" to rl,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteAppointment(appointmentId: String): Result<Unit> = runCatching {
        db.collection("appointments").document(appointmentId).delete().await()
    }

    suspend fun deleteAppointmentsBatch(appointmentIds: List<String>): Result<Unit> = runCatching {
        if (appointmentIds.isEmpty()) return@runCatching
        for (chunk in appointmentIds.distinct().chunked(400)) {
            val batch = db.batch()
            for (id in chunk) {
                batch.delete(db.collection("appointments").document(id))
            }
            batch.commit().await()
        }
    }

    // ── Customers ────────────────────────────────────────────────────────────────────────────

    suspend fun createCustomer(customer: Customer): Result<String> = runCatching {
        val id = customer.id.takeIf { it.isNotBlank() && isValidFirestoreId(it) }
            ?: "cust-${System.currentTimeMillis().toString(36)}-${(1000..9999).random()}"
        val payload = mutableMapOf<String, Any>(
            "id" to id,
            "salonId" to customer.salonId.ifBlank { BuildConfig.SALON_ID },
            "firstName" to clamp(customer.firstName, 60, "Klijent"),
            "lastName" to clamp(customer.lastName, 60),
            "phone" to clamp(customer.phone, 40, "065 000 000"),
            "notes" to clamp(customer.notes, 1000),
            "firstVisitDate" to customer.firstVisitDate.ifBlank { SalonFormatters.todayIso() },
            "loyaltyPoints" to 0.0,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        customer.preferences?.takeIf { it.isNotBlank() }?.let {
            payload["preferences"] = clamp(it, 600)
        }
        customer.birthDate?.takeIf { it.isNotBlank() }?.let {
            payload["birthDate"] = clamp(it, 10)
        }
        db.collection("customers").document(id).set(payload).await()
        id
    }

    suspend fun updateCustomerFields(
        customerId: String,
        fields: Map<String, Any>
    ): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("customers").document(customerId).update(patch).await()
    }

    suspend fun deleteCustomerWithAppointments(
        customerId: String,
        linkedAppointmentIds: List<String>
    ): Result<Unit> = runCatching {
        val ops = linkedAppointmentIds.distinct().map { db.collection("appointments").document(it) } +
            listOf(db.collection("customers").document(customerId))
        for (chunk in ops.chunked(400)) {
            val batch = db.batch()
            for (ref in chunk) batch.delete(ref)
            batch.commit().await()
        }
    }

    suspend fun deleteCustomersBatch(
        customerIds: List<String>,
        linkedAppointmentIds: List<String>
    ): Result<Unit> = runCatching {
        val refs = customerIds.distinct().map { db.collection("customers").document(it) } +
            linkedAppointmentIds.distinct().map { db.collection("appointments").document(it) }
        for (chunk in refs.chunked(400)) {
            val batch = db.batch()
            for (ref in chunk) batch.delete(ref)
            batch.commit().await()
        }
    }

    suspend fun adjustCustomerLoyaltyPoints(
        customer: Customer,
        delta: Double,
        reason: String
    ): Result<Unit> = runCatching {
        val nextPoints = (customer.loyaltyPoints + delta).coerceAtLeast(0.0)
        val updatedAdjustments = mutableListOf(
            LoyaltyAdjustment(
                date = SalonFormatters.todayIso(),
                delta = delta,
                reason = clamp(reason, 160, "Ručna korekcija vlasnice")
            )
        )
        updatedAdjustments.addAll(customer.loyaltyAdjustments)
        val serialized = updatedAdjustments.take(20).map { adj ->
            mapOf(
                "date" to adj.date,
                "delta" to adj.delta,
                "reason" to clamp(adj.reason, 160)
            )
        }
        db.collection("customers").document(customer.id).update(
            mapOf(
                "loyaltyPoints" to nextPoints,
                "loyaltyAdjustments" to serialized,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // ── Services (Owner CRUD + Starter Catalog) ──────────────────────────────────────────────

    suspend fun createService(service: ServiceItem): Result<String> = runCatching {
        val id = service.id.takeIf { it.isNotBlank() && isValidFirestoreId(it) }
            ?: "srv-${System.currentTimeMillis().toString(36)}-${(100..999).random()}"
        val payload = mutableMapOf<String, Any>(
            "id" to id,
            "salonId" to service.salonId.ifBlank { BuildConfig.SALON_ID },
            "name" to clamp(service.name, 100, "Usluga"),
            "defaultDurationMinutes" to service.defaultDurationMinutes.coerceIn(15, 600),
            "defaultPriceBam" to service.defaultPriceBam.coerceIn(0.0, 10000.0),
            "category" to clamp(service.category, 60, "Šišanje"),
            "active" to service.active,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        service.description?.takeIf { it.isNotBlank() }?.let {
            payload["description"] = clamp(it, 400)
        }
        service.recommendedIntervalDays?.let {
            payload["recommendedIntervalDays"] = it.coerceIn(0, 365)
        }
        db.collection("services").document(id).set(payload).await()
        id
    }

    suspend fun updateServiceFields(serviceId: String, fields: Map<String, Any>): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("services").document(serviceId).update(patch).await()
    }

    suspend fun deleteService(serviceId: String): Result<Unit> = runCatching {
        db.collection("services").document(serviceId).delete().await()
    }

    suspend fun seedMissingStarterServices(salonId: String): Result<Int> = runCatching {
        val batch = db.batch()
        var added = 0
        for (srv in STARTER_SERVICES) {
            val docRef = db.collection("services").document(srv.id)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "id" to srv.id,
                    "salonId" to salonId,
                    "name" to srv.name,
                    "defaultDurationMinutes" to srv.defaultDurationMinutes,
                    "defaultPriceBam" to srv.defaultPriceBam,
                    "category" to srv.category,
                    "active" to srv.active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                srv.description?.let { payload["description"] = it }
                srv.recommendedIntervalDays?.let { payload["recommendedIntervalDays"] = it }
                batch.set(docRef, payload)
                added += 1
            }
        }
        if (added > 0) batch.commit().await()
        added
    }

    // ── Employees (Owner CRUD + Schedules & Breaks) ──────────────────────────────────────────

    suspend fun createEmployee(employee: Employee): Result<String> = runCatching {
        val id = employee.id.takeIf { it.isNotBlank() && isValidFirestoreId(it) }
            ?: "emp-${System.currentTimeMillis().toString(36)}-${(100..999).random()}"
        val scheduleMap = (employee.schedule.ifEmpty { SalonFormatters.defaultWorkingHours() })
            .mapValues { it.value.toFirestoreMap() }
        val payload = mapOf(
            "id" to id,
            "salonId" to employee.salonId.ifBlank { BuildConfig.SALON_ID },
            "name" to clamp(employee.name, 80, "Frizerka"),
            "role" to if (employee.role == "owner") "owner" else "stylist",
            "title" to clamp(employee.title, 100, "Frizer stilista"),
            "phone" to clamp(employee.phone, 40),
            "avatar" to clamp(employee.avatar, 300, "/src/assets/images/stylist_jelena_1796821300259.jpg"),
            "active" to employee.active,
            "schedule" to scheduleMap,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("employees").document(id).set(payload).await()
        id
    }

    suspend fun updateEmployeeFields(employeeId: String, fields: Map<String, Any>): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("employees").document(employeeId).update(patch).await()
    }

    suspend fun updateEmployeeSchedule(
        employeeId: String,
        schedule: Map<String, DaySchedule>
    ): Result<Unit> = updateEmployeeFields(
        employeeId,
        mapOf("schedule" to schedule.mapValues { it.value.toFirestoreMap() })
    )

    // ── Materials / Inventory ────────────────────────────────────────────────────────────────

    suspend fun createMaterial(material: MaterialItem): Result<String> = runCatching {
        val id = material.id.takeIf { it.isNotBlank() && isValidFirestoreId(it) }
            ?: "mat-${System.currentTimeMillis().toString(36)}-${(100..999).random()}"
        val payload = mutableMapOf<String, Any>(
            "id" to id,
            "salonId" to material.salonId.ifBlank { BuildConfig.SALON_ID },
            "name" to clamp(material.name, 100, "Artikal"),
            "brand" to clamp(material.brand, 80),
            "category" to clamp(material.category, 60, "Boje za kosu"),
            "quantity" to material.quantity.coerceIn(0.0, 1000000.0),
            "unit" to clamp(material.unit, 20, "kom"),
            "minThreshold" to material.minThreshold.coerceIn(0.0, 100000.0),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        material.purchasePriceBam?.let {
            payload["purchasePriceBam"] = it.coerceIn(0.0, 100000.0)
        }
        material.lastPurchaseDate?.takeIf { it.isNotBlank() }?.let {
            payload["lastPurchaseDate"] = clamp(it, 10)
        }
        material.notes?.takeIf { it.isNotBlank() }?.let {
            payload["notes"] = clamp(it, 400)
        }
        db.collection("materials").document(id).set(payload).await()
        id
    }

    suspend fun updateMaterialQuantity(materialId: String, newQuantity: Double): Result<Unit> = runCatching {
        db.collection("materials").document(materialId).update(
            mapOf(
                "quantity" to (round(newQuantity * 100.0) / 100.0).coerceIn(0.0, 1000000.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateMaterialFields(materialId: String, fields: Map<String, Any>): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("materials").document(materialId).update(patch).await()
    }

    suspend fun deleteMaterial(materialId: String): Result<Unit> = runCatching {
        db.collection("materials").document(materialId).delete().await()
    }

    // ── Settings ─────────────────────────────────────────────────────────────────────────────

    suspend fun updateSettingsFields(
        salonId: String,
        fields: Map<String, Any>
    ): Result<Unit> = runCatching {
        val patch = HashMap<String, Any>(fields)
        patch["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("settings").document(salonId).update(patch).await()
    }

    suspend fun updateLoyaltySettings(salonId: String, loyalty: LoyaltySettings): Result<Unit> =
        updateSettingsFields(
            salonId,
            mapOf(
                "loyaltySettings" to mapOf(
                    "enabled" to loyalty.enabled,
                    "pointsPerVisit" to loyalty.pointsPerVisit,
                    "pointsPer10Bam" to loyalty.pointsPer10Bam,
                    "rewardThresholdPoints" to loyalty.rewardThresholdPoints,
                    "rewardDiscountPercent" to loyalty.rewardDiscountPercent,
                    "regularCustomerDiscountPercent" to loyalty.regularCustomerDiscountPercent,
                    "birthdayDiscountPercent" to loyalty.birthdayDiscountPercent,
                    "specialPerksNote" to clamp(loyalty.specialPerksNote, 300)
                )
            )
        )

    suspend fun updateWorkingHours(
        salonId: String,
        workingHours: Map<String, DaySchedule>
    ): Result<Unit> = updateSettingsFields(
        salonId,
        mapOf("workingHours" to workingHours.mapValues { it.value.toFirestoreMap() })
    )
}
