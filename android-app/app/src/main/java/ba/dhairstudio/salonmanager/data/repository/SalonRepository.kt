package ba.dhairstudio.salonmanager.data.repository

import ba.dhairstudio.salonmanager.data.firebase.FirebaseService
import ba.dhairstudio.salonmanager.data.model.*
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class SalonRepository(private val firebase: FirebaseService) {

    private val db = firebase.db

    fun observeAppointments(salonId: String): Flow<List<Appointment>> = callbackFlow {
        val reg: ListenerRegistration = db.collection("appointments")
            .whereEqualTo("salonId", salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Appointment::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeCustomers(salonId: String): Flow<List<Customer>> = callbackFlow {
        val reg = db.collection("customers")
            .whereEqualTo("salonId", salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Customer::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeServices(salonId: String): Flow<List<ServiceItem>> = callbackFlow {
        val reg = db.collection("services")
            .whereEqualTo("salonId", salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ServiceItem::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeEmployees(salonId: String): Flow<List<Employee>> = callbackFlow {
        val reg = db.collection("employees")
            .whereEqualTo("salonId", salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Employee::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeMaterials(salonId: String): Flow<List<MaterialItem>> = callbackFlow {
        val reg = db.collection("materials")
            .whereEqualTo("salonId", salonId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(MaterialItem::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveAppointment(appointment: Appointment): Result<String> = runCatching {
        if (appointment.id.isBlank()) {
            val ref = db.collection("appointments").document()
            ref.set(appointment.copy(id = ref.id)).await()
            ref.id
        } else {
            db.collection("appointments").document(appointment.id).set(appointment).await()
            appointment.id
        }
    }

    suspend fun updateAppointmentStatus(
        appointmentId: String,
        status: AppointmentStatus,
        finalPriceBam: Double? = null,
        treatmentDetails: TreatmentDetails? = null
    ): Result<Unit> = runCatching {
        val updates = mutableMapOf<String, Any>("status" to status.name)
        if (finalPriceBam != null) updates["priceBam"] = finalPriceBam
        if (treatmentDetails != null) updates["treatmentDetails"] = treatmentDetails
        db.collection("appointments").document(appointmentId).update(updates).await()
    }

    suspend fun deleteAppointment(appointmentId: String): Result<Unit> = runCatching {
        db.collection("appointments").document(appointmentId).delete().await()
    }

    suspend fun saveCustomer(customer: Customer): Result<String> = runCatching {
        if (customer.id.isBlank()) {
            val ref = db.collection("customers").document()
            ref.set(customer.copy(id = ref.id)).await()
            ref.id
        } else {
            db.collection("customers").document(customer.id).set(customer).await()
            customer.id
        }
    }

    suspend fun saveService(service: ServiceItem): Result<Unit> = runCatching {
        val ref = if (service.id.isBlank()) db.collection("services").document()
        else db.collection("services").document(service.id)
        ref.set(service.copy(id = ref.id)).await()
    }

    suspend fun saveEmployee(employee: Employee): Result<Unit> = runCatching {
        val ref = if (employee.id.isBlank()) db.collection("employees").document()
        else db.collection("employees").document(employee.id)
        ref.set(employee.copy(id = ref.id)).await()
    }

    suspend fun saveMaterial(material: MaterialItem): Result<Unit> = runCatching {
        val ref = if (material.id.isBlank()) db.collection("materials").document()
        else db.collection("materials").document(material.id)
        ref.set(material.copy(id = ref.id)).await()
    }

    suspend fun fetchUserProfile(uid: String): StaffUser? {
        val snap = db.collection("users").document(uid).get().await()
        return snap.toObject(StaffUser::class.java)
    }
}
