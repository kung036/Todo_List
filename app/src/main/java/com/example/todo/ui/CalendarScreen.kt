package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Period
import com.example.todo.data.Store
import com.example.todo.data.ko
import java.time.LocalDate

@Composable
fun CalendarScreen(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onOpenGoal: (Long) -> Unit,
    contentPadding: PaddingValues,
) {
    val today = LocalDate.now()
    val monthStart = date.withDayOfMonth(1)
    val gridStart = Period.WEEKLY.start(monthStart)
    val rows = (com.example.todo.data.WeekStart.offset(monthStart.dayOfWeek) + monthStart.lengthOfMonth() + 6) / 7
    val primary = MaterialTheme.colorScheme.primary
    val goals = Store.goals.filter { it.scheduledOn(date) }.sortedBy { it.period.ordinal }
    val dayTasks = Store.tasksOn(date)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton("‹") { onDateChange(monthStart.minusMonths(1)) }
                    Text(
                        "${monthStart.year}년 ${monthStart.monthValue}월",
                        fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    )
                    ArrowButton("›") { onDateChange(monthStart.plusMonths(1)) }
                    Text(
                        "오늘",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onDateChange(today) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 13.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    com.example.todo.data.WeekStart.days().forEach { dw ->
                        Text(
                            dw.ko(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp,
                            color = when (dw) {
                                java.time.DayOfWeek.SUNDAY -> Color(0xFFD9534F)
                                java.time.DayOfWeek.SATURDAY -> Color(0xFF6F9CEB)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0..6) {
                            val d = gridStart.plusDays((r * 7 + c).toLong())
                            val inMonth = d.month == monthStart.month
                            val level = if (inMonth && !d.isAfter(today)) Store.dayLevel(d) else 0
                            val bg = levelColor(level, primary)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (inMonth) bg else Color.Transparent)
                                    .then(
                                        if (d == date) Modifier.border(
                                            2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(10.dp)
                                        ) else Modifier
                                    )
                                    .clickable(enabled = inMonth) { onDateChange(d) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (inMonth) {
                                    Text(
                                        "${d.dayOfMonth}",
                                        fontSize = 14.sp,
                                        fontWeight = if (d == today) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (level >= 3) Color.White else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${date.monthValue}월 ${date.dayOfMonth}일 (${date.dayOfWeek.ko()})",
                    fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f),
                )
                val done = goals.count { Store.isDone(it, date) }
                Text("달성 $done/${goals.size}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        items(goals, key = { it.id }) { g -> GoalCard(g, date, onOpen = { onOpenGoal(g.id) }) }
        if (dayTasks.isNotEmpty()) {
            item { Text("이 날의 할 일", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
            items(dayTasks, key = { "t${it.id}" }) { t ->
                Text(
                    (if (t.isTop) "" else "      ") + (if (t.done) "✓  " else "○  ") + t.title,
                    color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { Store.toggleTask(t) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                )
            }
        }
        if (goals.isEmpty() && dayTasks.isEmpty()) {
            item {
                Text(
                    "이 날의 목표·할 일이 없어요.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
