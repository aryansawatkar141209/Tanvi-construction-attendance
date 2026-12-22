package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AttendanceRecord
import com.example.model.StaffMember

private val CELL_WIDTH = 48.dp
private val NAME_COL_WIDTH = 132.dp

internal fun statusColors(status: String?): Pair<Color, Color> = when (status) {
    "Present" -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
    "Late" -> Color(0xFFFFF3E0) to Color(0xFFE65100)
    "Half-Day" -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
    "Absent" -> Color(0xFFFFEBEE) to Color(0xFFC62828)
    else -> Color(0xFFF3F4F6) to Color(0xFF9E9E9E)
}

internal fun statusShortLabel(status: String?): String = when (status) {
    "Present" -> "P"
    "Late" -> "L"
    "Half-Day" -> "H"
    "Absent" -> "A"
    else -> "·"
}

@Composable
fun MonthlyAttendanceTab(
    staffList: List<StaffMember>,
    monthAttendance: List<AttendanceRecord>,
    selectedMonth: String,
    viewModel: StaffViewModel,
    onOpenStaffCalendar: (StaffMember) -> Unit = {}
) {
    val monthDays = remember(selectedMonth) { StaffViewModel.getMonthDays(selectedMonth) }
    val monthDisplay = remember(selectedMonth) { StaffViewModel.formatMonthDisplay(selectedMonth) }
    val isCurrentMonth = selectedMonth == StaffViewModel.getCurrentMonthString()

    // Key: Pair(staffId, dateStr) -> AttendanceRecord
    val attendanceLookup = remember(monthAttendance) {
        monthAttendance.associateBy { it.staffId to it.date }
    }
    // Key: staffId -> list of records in selected month
    val staffMonthMap = remember(monthAttendance) {
        monthAttendance.groupBy { it.staffId }
    }

    val presentCount = monthAttendance.count { it.status == "Present" }
    val lateCount = monthAttendance.count { it.status == "Late" }
    val halfDayCount = monthAttendance.count { it.status == "Half-Day" }
    val absentCount = monthAttendance.count { it.status == "Absent" }

    var editingTarget by remember { mutableStateOf<Pair<StaffMember, MonthDayInfo>?>(null) }

    val horizontalScrollState = rememberScrollState()
    val density = LocalDensity.current

    // Scroll softly toward today's column when opening the current month
    LaunchedEffect(selectedMonth, staffList.size) {
        val todayIndex = monthDays.indexOfFirst { it.isToday }
        if (todayIndex > 1 && staffList.isNotEmpty()) {
            val targetPx = with(density) { (CELL_WIDTH * (todayIndex - 1)).roundToPx() }
            horizontalScrollState.scrollTo(targetPx.coerceAtLeast(0))
        } else {
            horizontalScrollState.scrollTo(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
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
                        modifier = Modifier.testTag("prev_month_button")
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
                                modifier = Modifier
                                    .heightIn(min = 32.dp)
                                    .testTag("jump_current_month_button")
                            ) {
                                Text("Jump to Current Month", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text(
                                "Monthly Attendance Register",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.shiftMonthBy(1) },
                        modifier = Modifier.testTag("next_month_button")
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    StatBadge("Staff", staffList.size.toString(), MaterialTheme.colorScheme.primary)
                    StatBadge("Present", presentCount.toString(), Color(0xFF2E7D32))
                    StatBadge("Late", lateCount.toString(), Color(0xFFEF6C00))
                    StatBadge("Half", halfDayCount.toString(), Color(0xFF1565C0))
                    StatBadge("Absent", absentCount.toString(), Color(0xFFC62828))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Tap name for calendar • cell to mark",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LegendChip("P", "Present")
                LegendChip("L", "Late")
                LegendChip("H", "Half-Day")
                LegendChip("A", "Absent")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (staffList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.PersonOff,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No staff members added yet.", color = MaterialTheme.colorScheme.outline)
                    Text(
                        "Go to 'Staff' tab to add your staff.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header row: Pinned Staff Name + horizontally scrollable days 1..31
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(NAME_COL_WIDTH)
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "Staff",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        VerticalDivider(
                            modifier = Modifier.height(48.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(horizontalScrollState)
                        ) {
                            monthDays.forEach { info ->
                                Box(
                                    modifier = Modifier
                                        .width(CELL_WIDTH)
                                        .height(48.dp)
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                info.isToday -> MaterialTheme.colorScheme.primary
                                                info.isSunday -> Color(0xFFFFEBEE).copy(alpha = 0.7f)
                                                else -> Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = info.weekdayLetter,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = when {
                                                info.isToday -> MaterialTheme.colorScheme.onPrimary
                                                info.isSunday -> Color(0xFFC62828)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        Text(
                                            text = info.day.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                info.isToday -> MaterialTheme.colorScheme.onPrimary
                                                info.isSunday -> Color(0xFFC62828)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(staffList, key = { it.id }) { staff ->
                            val recordsForStaff = staffMonthMap[staff.id].orEmpty()
                            val p = recordsForStaff.count { it.status == "Present" }
                            val l = recordsForStaff.count { it.status == "Late" }
                            val h = recordsForStaff.count { it.status == "Half-Day" }
                            val a = recordsForStaff.count { it.status == "Absent" }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .width(NAME_COL_WIDTH)
                                        .fillMaxHeight()
                                        .clickable { onOpenStaffCalendar(staff) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("open_calendar_name_${staff.id}"),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = staff.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${p}P ${l}L ${h}H ${a}A",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                VerticalDivider(
                                    modifier = Modifier.height(56.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(horizontalScrollState),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    monthDays.forEach { dayInfo ->
                                        val record = attendanceLookup[staff.id to dayInfo.dateStr]
                                        val (bg, fg) = statusColors(record?.status)
                                        Box(
                                            modifier = Modifier
                                                .size(CELL_WIDTH)
                                                .clickable { editingTarget = staff to dayInfo }
                                                .testTag("cell_${staff.id}_${dayInfo.dateStr}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                modifier = Modifier.size(38.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (record != null) bg else if (dayInfo.isToday) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                } else {
                                                    Color.Transparent
                                                },
                                                border = if (dayInfo.isToday) {
                                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                                } else if (record == null) {
                                                    BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                } else null
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = statusShortLabel(record?.status),
                                                        fontSize = 13.sp,
                                                        fontWeight = if (record != null) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (record != null) fg else MaterialTheme.colorScheme.outline
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }
    }

    editingTarget?.let { (staff, dayInfo) ->
        val record = attendanceLookup[staff.id to dayInfo.dateStr]
        EditAttendanceDialog(
            staff = staff,
            dateStr = dayInfo.dateStr,
            existingRecord = record,
            onDismiss = { editingTarget = null },
            onSave = { status, checkIn, checkOut, notes ->
                viewModel.markAttendance(
                    staffId = staff.id,
                    staffName = staff.name,
                    staffEmail = staff.email,
                    date = dayInfo.dateStr,
                    status = status,
                    checkIn = checkIn,
                    checkOut = checkOut,
                    notes = notes
                )
                editingTarget = null
            }
        )
    }
}

@Composable
private fun LegendChip(short: String, status: String) {
    val (bg, fg) = statusColors(status)
    Surface(color = bg, shape = RoundedCornerShape(4.dp)) {
        Text(
            text = short,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}
