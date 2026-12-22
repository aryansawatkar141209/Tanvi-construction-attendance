package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AttendanceRecord

@Composable
internal fun MonthlyCalendarGridCard(
    selectedMonth: String,
    monthAttendance: List<AttendanceRecord>,
    onDayClick: ((MonthDayInfo) -> Unit)? = null
) {
    val monthDays = remember(selectedMonth) { StaffViewModel.getMonthDays(selectedMonth) }
    val firstOffset = remember(selectedMonth) { StaffViewModel.getFirstDayOffsetSundayStart(selectedMonth) }
    val recordByDate = remember(monthAttendance) { monthAttendance.associateBy { it.date } }

    val totalSlots = firstOffset + monthDays.size
    val rows = (totalSlots + 6) / 7
    val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                dayNames.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (idx == 0) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    for (c in 0 until 7) {
                        val slot = r * 7 + c
                        val dayIndex = slot - firstOffset
                        if (dayIndex in monthDays.indices) {
                            val info = monthDays[dayIndex]
                            val record = recordByDate[info.dateStr]
                            val (bg, fg) = statusColors(record?.status)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val cellModifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .let { mod ->
                                        if (onDayClick != null) {
                                            mod
                                                .clickable { onDayClick(info) }
                                                .testTag("calendar_day_${info.dateStr}")
                                        } else {
                                            mod
                                        }
                                    }

                                Surface(
                                    modifier = cellModifier,
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (record != null) bg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = if (info.isToday) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else null
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = info.day.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (record != null) fg else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (record != null) statusShortLabel(record.status) else "",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = fg
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
