package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StaffRepository
import com.example.model.AttendanceRecord
import com.example.model.StaffMember
import com.example.model.SyncedSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed interface SyncUiState<out T> {
    data object Loading : SyncUiState<Nothing>
    data class Success<T>(
        val items: List<T>,
        val isFromCache: Boolean,
        val hasPendingWrites: Boolean
    ) : SyncUiState<T>
    data class Error(val message: String) : SyncUiState<Nothing>
}

enum class OverallSyncStatus {
    LOADING,
    SYNCED,
    SYNCING,
    OFFLINE_CACHE,
    ERROR
}

data class SyncStatusSummary(
    val status: OverallSyncStatus = OverallSyncStatus.LOADING,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class StaffViewModel(private val repository: StaffRepository) : ViewModel() {

    private val _selectedDate = MutableStateFlow(getCurrentDateString())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    val staffState: StateFlow<SyncUiState<StaffMember>> = _retryTrigger
        .flatMapLatest {
            repository.observeStaff()
                .map<SyncedSnapshot<StaffMember>, SyncUiState<StaffMember>> { snapshot ->
                    SyncUiState.Success(
                        items = snapshot.items,
                        isFromCache = snapshot.isFromCache,
                        hasPendingWrites = snapshot.hasPendingWrites
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    emit(SyncUiState.Error(rootError.message ?: "Failed to sync staff list."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncUiState.Loading
        )

    val attendanceState: StateFlow<SyncUiState<AttendanceRecord>> = combine(
        _selectedDate,
        _retryTrigger
    ) { date, _ -> date }
        .flatMapLatest { date ->
            repository.observeAttendanceForDate(date)
                .map<SyncedSnapshot<AttendanceRecord>, SyncUiState<AttendanceRecord>> { snapshot ->
                    SyncUiState.Success(
                        items = snapshot.items,
                        isFromCache = snapshot.isFromCache,
                        hasPendingWrites = snapshot.hasPendingWrites
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    emit(SyncUiState.Error(rootError.message ?: "Failed to sync attendance records."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncUiState.Loading
        )

    val staffListState: StateFlow<List<StaffMember>> = staffState
        .map { state -> (state as? SyncUiState.Success)?.items ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val attendanceListState: StateFlow<List<AttendanceRecord>> = attendanceState
        .map { state -> (state as? SyncUiState.Success)?.items ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val syncStatus: StateFlow<SyncStatusSummary> = combine(staffState, attendanceState) { staff, attendance ->
        when {
            staff is SyncUiState.Error -> SyncStatusSummary(OverallSyncStatus.ERROR, staff.message)
            attendance is SyncUiState.Error -> SyncStatusSummary(OverallSyncStatus.ERROR, attendance.message)
            staff is SyncUiState.Loading || attendance is SyncUiState.Loading -> SyncStatusSummary(OverallSyncStatus.LOADING)
            (staff as SyncUiState.Success).hasPendingWrites || (attendance as SyncUiState.Success).hasPendingWrites ->
                SyncStatusSummary(OverallSyncStatus.SYNCING)
            staff.isFromCache || attendance.isFromCache -> SyncStatusSummary(OverallSyncStatus.OFFLINE_CACHE)
            else -> SyncStatusSummary(OverallSyncStatus.SYNCED)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SyncStatusSummary(OverallSyncStatus.LOADING))

    fun retrySync() {
        _retryTrigger.value += 1
        _uiMessage.value = "Reconnecting to cloud..."
    }

    fun setSelectedDate(date: String): Boolean {
        val trimmed = date.trim()
        return if (StaffRepository.isValidDateFormat(trimmed)) {
            _selectedDate.value = trimmed
            true
        } else {
            _uiMessage.value = "Please use YYYY-MM-DD date format."
            false
        }
    }

    fun shiftDateByDays(days: Int) {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        try {
            val parsed = sdf.parse(_selectedDate.value)
            if (parsed != null) cal.time = parsed
        } catch (_: Exception) {
            // fallback to today
        }
        cal.add(Calendar.DAY_OF_MONTH, days)
        _selectedDate.value = sdf.format(cal.time)
    }

    fun clearMessage() {
        _uiMessage.value = null
    }

    fun addStaff(name: String, role: String, phone: String, email: String, department: String, hourlyRate: Double) {
        viewModelScope.launch {
            val result = repository.addStaff(
                StaffMember(
                    name = name,
                    role = role,
                    phone = phone,
                    email = email,
                    department = department,
                    hourlyRate = hourlyRate
                )
            )
            if (result.isSuccess) {
                _uiMessage.value = "Staff member added & synced!"
            } else {
                _uiMessage.value = "Failed to add staff: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun updateStaff(staffId: String, name: String, role: String, phone: String, email: String, department: String, hourlyRate: Double) {
        viewModelScope.launch {
            val result = repository.updateStaff(staffId, name, role, phone, email, department, hourlyRate)
            if (result.isSuccess) {
                _uiMessage.value = "Staff member updated & synced!"
            } else {
                _uiMessage.value = "Failed to update staff: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun deleteStaff(staffId: String) {
        viewModelScope.launch {
            val result = repository.deleteStaff(staffId)
            if (result.isSuccess) {
                _uiMessage.value = "Staff member deleted."
            } else {
                _uiMessage.value = "Failed to delete staff: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun markAttendance(
        staffId: String,
        staffName: String,
        staffEmail: String = "",
        status: String,
        checkIn: String,
        checkOut: String,
        notes: String
    ) {
        viewModelScope.launch {
            val record = AttendanceRecord(
                staffId = staffId,
                staffName = staffName,
                staffEmail = staffEmail,
                date = _selectedDate.value,
                status = status,
                checkInTime = checkIn,
                checkOutTime = checkOut,
                notes = notes
            )
            val result = repository.saveAttendance(record)
            if (result.isSuccess) {
                _uiMessage.value = "$staffName marked $status."
            } else {
                _uiMessage.value = "Sync failed: ${result.exceptionOrNull()?.localizedMessage ?: "Check connection & permissions"}"
            }
        }
    }

    companion object {
        fun getCurrentDateString(): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return sdf.format(Date())
        }
    }
}
