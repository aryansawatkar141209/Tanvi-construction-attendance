package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.AttendanceRecord
import com.example.model.StaffMember
import com.example.model.SyncedSnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = FirebaseAuth.getInstance().currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

class StaffRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private val idRegex = Regex("^[a-zA-Z0-9_\\-]+$")
    private val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val validStatuses = setOf("Present", "Absent", "Late", "Half-Day")

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google.")
        }
        return uid
    }

    private fun requireVerifiedEmail(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google.")
        if (!user.isEmailVerified) {
            throw IllegalStateException("Your Google email must be verified to view staff records.")
        }
        val email = user.email?.trim()?.lowercase(Locale.ROOT)
        if (email.isNullOrBlank()) {
            throw IllegalStateException("No email address found on this Google account.")
        }
        return email
    }

    fun currentUserEmail(): String? = auth.currentUser?.email?.trim()?.lowercase(Locale.ROOT)

    fun observeMyStaffProfiles(): Flow<SyncedSnapshot<StaffMember>> = flow {
        val uid = requireUserId()
        val email = requireVerifiedEmail()
        val path = "staff"
        emitAll(
            db.collection(path)
                .whereEqualTo("email", email)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        StaffMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase(Locale.ROOT) }
                    SyncedSnapshot(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyAttendance(): Flow<SyncedSnapshot<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val email = requireVerifiedEmail()
        val path = "attendance"
        emitAll(
            db.collection(path)
                .whereEqualTo("staffEmail", email)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.date }
                    SyncedSnapshot(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeStaff(): Flow<SyncedSnapshot<StaffMember>> = flow {
        val uid = requireUserId()
        val path = "staff"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        StaffMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                    SyncedSnapshot(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addStaff(staff: StaffMember): Result<Unit> {
        var docPath = "staff"
        return try {
            val uid = requireUserId()
            val name = staff.name.trim()
            val role = staff.role.trim()
            val phone = staff.phone.trim()
            val email = staff.email.trim().lowercase(Locale.ROOT)
            val department = staff.department.trim()
            require(name.isNotEmpty() && name.length <= 100) { "Name must be 1–100 characters." }
            require(role.isNotEmpty() && role.length <= 50) { "Role must be 1–50 characters." }
            require(phone.length <= 30) { "Phone must be at most 30 characters." }
            require(email.length <= 100) { "Email must be at most 100 characters." }
            require(department.length <= 50) { "Department must be at most 50 characters." }
            require(staff.hourlyRate >= 0.0) { "Hourly rate cannot be negative." }

            val docRef = db.collection("staff").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to name,
                "role" to role,
                "phone" to phone,
                "email" to email,
                "department" to department,
                "hourlyRate" to staff.hourlyRate,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStaff(
        staffId: String,
        name: String,
        role: String,
        phone: String,
        email: String,
        department: String,
        hourlyRate: Double
    ): Result<Unit> {
        var docPath = "staff/$staffId"
        return try {
            requireUserId()
            require(staffId.isNotBlank() && idRegex.matches(staffId)) { "Invalid staff ID." }
            val trimmedName = name.trim()
            val trimmedRole = role.trim()
            val trimmedPhone = phone.trim()
            val trimmedEmail = email.trim().lowercase(Locale.ROOT)
            val trimmedDepartment = department.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 100) { "Name must be 1–100 characters." }
            require(trimmedRole.isNotEmpty() && trimmedRole.length <= 50) { "Role must be 1–50 characters." }
            require(trimmedPhone.length <= 30) { "Phone must be at most 30 characters." }
            require(trimmedEmail.length <= 100) { "Email must be at most 100 characters." }
            require(trimmedDepartment.length <= 50) { "Department must be at most 50 characters." }
            require(hourlyRate >= 0.0) { "Hourly rate cannot be negative." }

            val docRef = db.collection("staff").document(staffId)
            docPath = docRef.path
            val updates = mapOf(
                "name" to trimmedName,
                "role" to trimmedRole,
                "phone" to trimmedPhone,
                "email" to trimmedEmail,
                "department" to trimmedDepartment,
                "hourlyRate" to hourlyRate,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStaff(staffId: String): Result<Unit> {
        var docPath = "staff/$staffId"
        return try {
            requireUserId()
            require(staffId.isNotBlank() && idRegex.matches(staffId)) { "Invalid staff ID." }
            val docRef = db.collection("staff").document(staffId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeAllAttendance(): Flow<SyncedSnapshot<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val path = "attendance"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.date }
                    SyncedSnapshot(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAttendanceForDate(date: String): Flow<SyncedSnapshot<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val path = "attendance"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .whereEqualTo("date", date)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    SyncedSnapshot(
                        items = items,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites()
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAttendance(record: AttendanceRecord): Result<Unit> {
        var docPath = "attendance"
        return try {
            val uid = requireUserId()
            val staffId = record.staffId.trim()
            val staffName = record.staffName.trim()
            val staffEmail = record.staffEmail.trim().lowercase(Locale.ROOT)
            val date = record.date.trim()
            val status = record.status.trim()
            val checkIn = record.checkInTime.trim()
            val checkOut = record.checkOutTime.trim()
            val notes = record.notes.trim()

            require(staffId.isNotEmpty() && idRegex.matches(staffId)) { "Invalid staff ID." }
            require(staffName.isNotEmpty() && staffName.length <= 100) { "Invalid staff name." }
            require(staffEmail.length <= 100) { "Staff email must be at most 100 characters." }
            require(dateRegex.matches(date)) { "Date must be in YYYY-MM-DD format." }
            require(status in validStatuses) { "Invalid attendance status." }
            require(checkIn.length <= 20) { "Check-in time must be at most 20 characters." }
            require(checkOut.length <= 20) { "Check-out time must be at most 20 characters." }
            require(notes.length <= 500) { "Notes must be at most 500 characters." }

            val docId = if (record.id.isNotBlank() && idRegex.matches(record.id)) {
                record.id
            } else {
                "${staffId}_${date}"
            }
            require(docId.length <= 128 && idRegex.matches(docId)) { "Invalid attendance record ID." }

            val docRef = db.collection("attendance").document(docId)
            docPath = docRef.path
            val payload = mapOf(
                "staffId" to staffId,
                "staffName" to staffName,
                "staffEmail" to staffEmail,
                "date" to date,
                "status" to status,
                "checkInTime" to checkIn,
                "checkOutTime" to checkOut,
                "notes" to notes,
                "userId" to uid,
                "timestamp" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        fun isValidDateFormat(date: String): Boolean = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date.trim())
    }
}
