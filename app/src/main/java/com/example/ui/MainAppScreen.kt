package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.StaffRepository
import com.example.model.AttendanceRecord
import com.example.model.StaffMember
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainFeatureScreen(
    currentUserId: String,
    onSwitchToStaffMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val viewModel: StaffViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                StaffViewModel(StaffRepository(appContext))
            }
        }
    )

    val credentialManager = remember { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Attendance, 1: Staff, 2: Reports, 3: Manager

    val staffList by viewModel.staffListState.collectAsStateWithLifecycle()
    val attendanceList by viewModel.attendanceListState.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiMessage) {
        uiMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val userEmail = Firebase.auth.currentUser?.email ?: "Manager"

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "TANVI CONSTRUCTION",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    "MANAGER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            userEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.retrySync() },
                        modifier = Modifier.testTag("sync_refresh_button")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = "Refresh Cloud Sync")
                    }
                    IconButton(
                        onClick = { signOut(credentialManager, scope) },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign Out")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.CheckCircle, contentDescription = "Attendance") },
                    label = { Text("Attendance") },
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Group, contentDescription = "Staff") },
                    label = { Text("Staff") },
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports") },
                    label = { Text("Reports") },
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = "Manager") },
                    label = { Text("Manager") },
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            SyncStatusBanner(syncStatus = syncStatus, onRetry = { viewModel.retrySync() })
            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> AttendanceTab(staffList, attendanceList, selectedDate, viewModel)
                    1 -> StaffDirectoryTab(staffList, viewModel)
                    2 -> ReportsTab(staffList, attendanceList, selectedDate, syncStatus, onRetry = { viewModel.retrySync() })
                    3 -> ManagerProfileTab(currentUserId, userEmail, onSwitchToStaffMode = onSwitchToStaffMode)
                }
            }
        }
    }
}

@Composable
fun SyncStatusBanner(syncStatus: SyncStatusSummary, onRetry: () -> Unit) {
    val (bgColor, contentColor, icon, text) = when (syncStatus.status) {
        OverallSyncStatus.LOADING -> Quad(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.CloudSync,
            "Connecting to cloud..."
        )
        OverallSyncStatus.SYNCED -> Quad(
            Color(0xFFE8F5E9),
            Color(0xFF2E7D32),
            Icons.Default.CloudDone,
            "Cloud synced"
        )
        OverallSyncStatus.SYNCING -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.CloudUpload,
            "Syncing changes..."
        )
        OverallSyncStatus.OFFLINE_CACHE -> Quad(
            Color(0xFFFFF3E0),
            Color(0xFFE65100),
            Icons.Default.CloudOff,
            "Offline — showing saved data (pending sync)"
        )
        OverallSyncStatus.ERROR -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.ErrorOutline,
            "Sync error: ${syncStatus.errorMessage ?: "Unable to connect"}"
        )
    }

    Surface(
        color = bgColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (syncStatus.status == OverallSyncStatus.ERROR || syncStatus.status == OverallSyncStatus.OFFLINE_CACHE) {
                TextButton(onClick = onRetry, modifier = Modifier.testTag("retry_sync_button")) {
                    Text("Retry", color = contentColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun AttendanceTab(
    staffList: List<StaffMember>,
    attendanceList: List<AttendanceRecord>,
    selectedDate: String,
    viewModel: StaffViewModel
) {
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var editingStaffForAttendance by remember { mutableStateOf<StaffMember?>(null) }

    val attendanceMap = remember(attendanceList) { attendanceList.associateBy { it.staffId } }

    val presentCount = attendanceList.count { it.status == "Present" }
    val absentCount = attendanceList.count { it.status == "Absent" }
    val lateCount = attendanceList.count { it.status == "Late" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Date", style = MaterialTheme.typography.labelMedium)
                        Text(selectedDate, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.shiftDateByDays(-1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Day")
                        }
                        IconButton(onClick = { showDatePickerDialog = true }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date")
                        }
                        IconButton(onClick = { viewModel.shiftDateByDays(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next Day")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    StatBadge("Total", staffList.size.toString(), MaterialTheme.colorScheme.primary)
                    StatBadge("Present", presentCount.toString(), Color(0xFF2E7D32))
                    StatBadge("Late", lateCount.toString(), Color(0xFFEF6C00))
                    StatBadge("Absent", absentCount.toString(), Color(0xFFC62828))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("Daily Attendance Sheet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        if (staffList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PersonOff, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No staff members added yet.", color = MaterialTheme.colorScheme.outline)
                    Text("Go to 'Staff' tab to add your staff.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(staffList, key = { it.id }) { staff ->
                    val record = attendanceMap[staff.id]
                    val status = record?.status
                    val checkIn = record?.checkInTime ?: "09:00 AM"
                    val checkOut = record?.checkOutTime ?: "05:00 PM"

                    StaffAttendanceCard(
                        staff = staff,
                        status = status,
                        checkIn = checkIn,
                        checkOut = checkOut,
                        onStatusChanged = { newStatus ->
                            viewModel.markAttendance(
                                staffId = staff.id,
                                staffName = staff.name,
                                staffEmail = staff.email,
                                status = newStatus,
                                checkIn = checkIn,
                                checkOut = checkOut,
                                notes = record?.notes ?: ""
                            )
                        },
                        onEditClicked = {
                            editingStaffForAttendance = staff
                        }
                    )
                }
            }
        }
    }

    if (showDatePickerDialog) {
        DatePickerModal(
            currentDate = selectedDate,
            onDismiss = { showDatePickerDialog = false },
            onDateSelected = { dateStr ->
                if (viewModel.setSelectedDate(dateStr)) {
                    showDatePickerDialog = false
                }
            }
        )
    }

    editingStaffForAttendance?.let { staff ->
        val record = attendanceMap[staff.id]
        EditAttendanceDialog(
            staff = staff,
            existingRecord = record,
            onDismiss = { editingStaffForAttendance = null },
            onSave = { status, checkIn, checkOut, notes ->
                viewModel.markAttendance(
                    staffId = staff.id,
                    staffName = staff.name,
                    staffEmail = staff.email,
                    status = status,
                    checkIn = checkIn,
                    checkOut = checkOut,
                    notes = notes
                )
                editingStaffForAttendance = null
            }
        )
    }
}

@Composable
fun StatBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffAttendanceCard(
    staff: StaffMember,
    status: String?,
    checkIn: String,
    checkOut: String,
    onStatusChanged: (String) -> Unit,
    onEditClicked: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(staff.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${staff.role}${if (staff.department.isNotBlank()) " • ${staff.department}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (status == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            "Not marked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(onClick = onEditClicked) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Attendance", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Present", "Late", "Half-Day", "Absent").forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { onStatusChanged(s) },
                        label = { Text(s, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }
            if (status != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("In: $checkIn", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Out: $checkOut", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun StaffDirectoryTab(staffList: List<StaffMember>, viewModel: StaffViewModel) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var deletingStaff by remember { mutableStateOf<StaffMember?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Staff Directory", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_staff_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Staff")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (staffList.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("No staff added yet. Tap 'Add Staff' to begin.", color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(staffList, key = { it.id }) { staff ->
                        StaffMemberCard(
                            staff = staff,
                            onEdit = { editingStaff = staff },
                            onDelete = { deletingStaff = staff }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        StaffFormDialog(
            title = "Add Staff Member",
            staff = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, role, phone, email, dept, rate ->
                viewModel.addStaff(name, role, phone, email, dept, rate)
                showAddDialog = false
            }
        )
    }

    editingStaff?.let { staff ->
        StaffFormDialog(
            title = "Edit Staff Member",
            staff = staff,
            onDismiss = { editingStaff = null },
            onSave = { name, role, phone, email, dept, rate ->
                viewModel.updateStaff(staff.id, name, role, phone, email, dept, rate)
                editingStaff = null
            }
        )
    }

    deletingStaff?.let { staff ->
        AlertDialog(
            onDismissRequest = { deletingStaff = null },
            title = { Text("Remove Staff Member") },
            text = { Text("Remove ${staff.name} from the staff directory?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteStaff(staff.id)
                        deletingStaff = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStaff = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun StaffMemberCard(staff: StaffMember, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(staff.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Role: ${staff.role}${if (staff.department.isNotBlank()) " | Dept: ${staff.department}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (staff.phone.isNotBlank()) {
                    Text("Phone: ${staff.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (staff.email.isNotBlank()) {
                    Text("Staff Login: ${staff.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun ReportsTab(
    staffList: List<StaffMember>,
    attendanceList: List<AttendanceRecord>,
    selectedDate: String,
    syncStatus: SyncStatusSummary,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Attendance Summary Reports", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Summary for $selectedDate", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Total Registered Staff: ${staffList.size}")
                Text("Marked Entries: ${attendanceList.size}")
                Text("Not Marked: ${(staffList.size - attendanceList.size).coerceAtLeast(0)}")
                Spacer(modifier = Modifier.height(6.dp))
                Text("Present: ${attendanceList.count { it.status == "Present" }}", color = Color(0xFF2E7D32))
                Text("Late: ${attendanceList.count { it.status == "Late" }}", color = Color(0xFFEF6C00))
                Text("Half-Day: ${attendanceList.count { it.status == "Half-Day" }}")
                Text("Absent: ${attendanceList.count { it.status == "Absent" }}", color = Color(0xFFC62828))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Cloud Sync Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                val statusDetail = when (syncStatus.status) {
                    OverallSyncStatus.LOADING -> "Connecting to Firebase Firestore..."
                    OverallSyncStatus.SYNCED -> "Connected and synced with Firebase Firestore in real time."
                    OverallSyncStatus.SYNCING -> "Uploading local changes to Firebase Firestore..."
                    OverallSyncStatus.OFFLINE_CACHE -> "Currently offline. Changes are saved on this device and will upload automatically once back online."
                    OverallSyncStatus.ERROR -> "Sync error: ${syncStatus.errorMessage ?: "Unknown error"}"
                }
                Text(statusDetail, color = if (syncStatus.status == OverallSyncStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onRetry) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sync Now")
                }
            }
        }
    }
}

@Composable
fun ManagerProfileTab(
    currentUserId: String,
    userEmail: String,
    onSwitchToStaffMode: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Manager Profile & Access", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Logged in as Manager", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(userEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Staff Mode (Read-Only)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "To let a staff member view their own attendance, add their exact Google email in the Staff tab. They can install this app, choose Staff, and sign in with Google.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSwitchToStaffMode,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_to_staff_mode_button")
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Preview Staff Mode")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Giving Access to Other Devices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "To allow other managers or devices to manage attendance, sign in with this same Google manager account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Manager UID:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(currentUserId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
fun StaffFormDialog(
    title: String,
    staff: StaffMember?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Double) -> Unit
) {
    var name by remember { mutableStateOf(staff?.name ?: "") }
    var role by remember { mutableStateOf(staff?.role ?: "") }
    var phone by remember { mutableStateOf(staff?.phone ?: "") }
    var email by remember { mutableStateOf(staff?.email ?: "") }
    var department by remember { mutableStateOf(staff?.department ?: "") }
    var hourlyRateStr by remember { mutableStateOf(staff?.hourlyRate?.toString() ?: "0.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role / Designation *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text("Department") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Email (for Staff Mode)") },
                    supportingText = { Text("Staff can sign in with this exact email to view their attendance.") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = hourlyRateStr, onValueChange = { hourlyRateStr = it }, label = { Text("Hourly Rate") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = hourlyRateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    if (name.isNotBlank() && role.isNotBlank()) {
                        onSave(name.trim(), role.trim(), phone.trim(), email.trim(), department.trim(), rate)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditAttendanceDialog(
    staff: StaffMember,
    existingRecord: AttendanceRecord?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var status by remember { mutableStateOf(existingRecord?.status ?: "Present") }
    var checkIn by remember { mutableStateOf(existingRecord?.checkInTime ?: "09:00 AM") }
    var checkOut by remember { mutableStateOf(existingRecord?.checkOutTime ?: "05:00 PM") }
    var notes by remember { mutableStateOf(existingRecord?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attendance: ${staff.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Status:", style = MaterialTheme.typography.bodyMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Present", "Late", "Half-Day", "Absent").forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s, fontSize = 12.sp, maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(value = checkIn, onValueChange = { checkIn = it }, label = { Text("Check-In Time") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = checkOut, onValueChange = { checkOut = it }, label = { Text("Check-Out Time") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Remarks") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(status, checkIn.trim(), checkOut.trim(), notes.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DatePickerModal(currentDate: String, onDismiss: () -> Unit, onDateSelected: (String) -> Unit) {
    var dateInput by remember { mutableStateOf(currentDate) }
    val isValid = StaffRepository.isValidDateFormat(dateInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Date (YYYY-MM-DD)") },
        text = {
            Column {
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    label = { Text("Date") },
                    isError = !isValid,
                    supportingText = if (!isValid) {
                        { Text("Use format YYYY-MM-DD (e.g. ${StaffViewModel.getCurrentDateString()})") }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { dateInput = StaffViewModel.getCurrentDateString() }) {
                    Text("Jump to Today")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (isValid) onDateSelected(dateInput.trim()) },
                enabled = isValid
            ) {
                Text("Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
