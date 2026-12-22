package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AttendanceRecord
import com.example.model.StaffMember

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerStaffCalendarScreen(
    staff: StaffMember,
    monthAttendance: List<AttendanceRecord>,
    selectedMonth: String,
    viewModel: StaffViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val monthDisplay = remember(selectedMonth) { StaffViewModel.formatMonthDisplay(selectedMonth) }
    val isCurrentMonth = selectedMonth == StaffViewModel.getCurrentMonthString()

    val staffMonthRecords = remember(monthAttendance, staff.id) {
        monthAttendance
            .filter { it.staffId == staff.id }
            .sortedByDescending { it.date }
    }
    val recordByDate = remember(staffMonthRecords) {
        staffMonthRecords.associateBy { it.date }
    }

    val presentCount = staffMonthRecords.count { it.status == "Present" }
    val lateCount = staffMonthRecords.count { it.status == "Late" }
    val halfDayCount = staffMonthRecords.count { it.status == "Half-Day" }
    val absentCount = staffMonthRecords.count { it.status == "Absent" }

    var editingDate by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = staff.name,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(staff.role)
                            if (staff.department.isNotBlank()) {
                                append(" • ")
                                append(staff.department)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("staff_calendar_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.shiftMonthBy(-1) },
                                modifier = Modifier.testTag("single_staff_prev_month")
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = monthDisplay,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (!isCurrentMonth) {
                                    TextButton(
                                        onClick = { viewModel.jumpToCurrentMonth() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 32.dp)
                                    ) {
                                        Text("Current Month", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            IconButton(
                                onClick = { viewModel.shiftMonthBy(1) },
                                modifier = Modifier.testTag("single_staff_next_month")
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            StatBadge("Total", staffMonthRecords.size.toString(), MaterialTheme.colorScheme.primary)
                            StatBadge("Present", presentCount.toString(), Color(0xFF2E7D32))
                            StatBadge("Late", lateCount.toString(), Color(0xFFEF6C00))
                            StatBadge("Half", halfDayCount.toString(), Color(0xFF1565C0))
                            StatBadge("Absent", absentCount.toString(), Color(0xFFC62828))
                        }
                    }
                }
            }

            item {
                Text(
                    "Tap any date to mark or edit attendance",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                MonthlyCalendarGridCard(
                    selectedMonth = selectedMonth,
                    monthAttendance = staffMonthRecords,
                    onDayClick = { dayInfo ->
                        editingDate = dayInfo.dateStr
                    }
                )
            }

            item {
                Text(
                    "$monthDisplay Entries",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (staffMonthRecords.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.EventNote,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "No attendance marked for ${staff.name} in $monthDisplay",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(staffMonthRecords, key = { it.id }) { record ->
                    val (bg, fg) = statusColors(record.status)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingDate = record.date },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    record.date,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            record.status,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = fg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (record.checkInTime.isNotBlank() || record.checkOutTime.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "In: ${record.checkInTime.ifBlank { "--" }}   •   Out: ${record.checkOutTime.ifBlank { "--" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (record.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Note: ${record.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingDate?.let { dateStr ->
        EditAttendanceDialog(
            staff = staff,
            dateStr = dateStr,
            existingRecord = recordByDate[dateStr],
            onDismiss = { editingDate = null },
            onSave = { status, checkIn, checkOut, notes ->
                viewModel.markAttendance(
                    staffId = staff.id,
                    staffName = staff.name,
                    staffEmail = staff.email,
                    date = dateStr,
                    status = status,
                    checkIn = checkIn,
                    checkOut = checkOut,
                    notes = notes
                )
                editingDate = null
            }
        )
    }
}
