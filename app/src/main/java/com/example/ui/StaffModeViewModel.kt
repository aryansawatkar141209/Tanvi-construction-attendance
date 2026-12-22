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

data class StaffAttendanceStats(
    val total: Int = 0,
    val present: Int = 0,
    val late: Int = 0,
    val halfDay: Int = 0,
    val absent: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class StaffModeViewModel(private val repository: StaffRepository) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(StaffViewModel.getCurrentMonthString())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    val signedInEmail: String = repository.currentUserEmail().orEmpty()

    val myProfilesState: StateFlow<SyncUiState<StaffMember>> = _retryTrigger
        .flatMapLatest {
            repository.observeMyStaffProfiles()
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
                    emit(SyncUiState.Error(rootError.message ?: "Failed to load your staff profile."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncUiState.Loading
        )

    val myAttendanceState: StateFlow<SyncUiState<AttendanceRecord>> = _retryTrigger
        .flatMapLatest {
            repository.observeMyAttendance()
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
                    emit(SyncUiState.Error(rootError.message ?: "Failed to load your attendance history."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncUiState.Loading
        )

    val myProfiles: StateFlow<List<StaffMember>> = myProfilesState
        .map { state -> (state as? SyncUiState.Success)?.items ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allMyAttendance: StateFlow<List<AttendanceRecord>> = myAttendanceState
        .map { state -> (state as? SyncUiState.Success)?.items ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val monthAttendance: StateFlow<List<AttendanceRecord>> = combine(
        allMyAttendance,
        _selectedMonth
    ) { records, month ->
        records.filter { it.date.startsWith(month) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val stats: StateFlow<StaffAttendanceStats> = monthAttendance
        .map { records ->
            StaffAttendanceStats(
                total = records.size,
                present = records.count { it.status == "Present" },
                late = records.count { it.status == "Late" },
                halfDay = records.count { it.status == "Half-Day" },
                absent = records.count { it.status == "Absent" }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StaffAttendanceStats())

    val syncStatus: StateFlow<SyncStatusSummary> = combine(myProfilesState, myAttendanceState) { profiles, attendance ->
        when {
            profiles is SyncUiState.Error -> SyncStatusSummary(OverallSyncStatus.ERROR, profiles.message)
            attendance is SyncUiState.Error -> SyncStatusSummary(OverallSyncStatus.ERROR, attendance.message)
            profiles is SyncUiState.Loading || attendance is SyncUiState.Loading -> SyncStatusSummary(OverallSyncStatus.LOADING)
            (profiles as SyncUiState.Success).hasPendingWrites || (attendance as SyncUiState.Success).hasPendingWrites ->
                SyncStatusSummary(OverallSyncStatus.SYNCING)
            profiles.isFromCache || attendance.isFromCache -> SyncStatusSummary(OverallSyncStatus.OFFLINE_CACHE)
            else -> SyncStatusSummary(OverallSyncStatus.SYNCED)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SyncStatusSummary(OverallSyncStatus.LOADING))

    fun shiftMonthBy(months: Int) {
        _selectedMonth.value = StaffViewModel.shiftMonth(_selectedMonth.value, months)
    }

    fun jumpToCurrentMonth() {
        _selectedMonth.value = StaffViewModel.getCurrentMonthString()
    }

    fun retrySync() {
        _retryTrigger.value += 1
        _uiMessage.value = "Reconnecting to cloud..."
    }

    fun clearMessage() {
        _uiMessage.value = null
    }
}
