package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val role: String = "",
    val phone: String = "",
    val email: String = "",
    val department: String = "",
    val hourlyRate: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val staffEmail: String = "",
    val date: String = "",
    val status: String = "Present",
    val checkInTime: String = "09:00 AM",
    val checkOutTime: String = "05:00 PM",
    val notes: String = "",
    val userId: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AppRole {
    MANAGER,
    STAFF
}

data class SyncedSnapshot<T>(
    val items: List<T> = emptyList(),
    val isFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false
)
