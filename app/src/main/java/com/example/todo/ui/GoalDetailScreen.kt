package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Period
import com.example.todo.data.ScheduleMode
import com.example.todo.data.Store
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

@Composable
fun GoalDetailScreen(goalId: Long, onClose: () -> Unit, onEdit: () -> Unit) {
    val goal = Store.goal(goalId)
    if (goal == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val today = LocalDate.now()
    val color = goalColor(goal.colorIndex)
    var confirmDelete by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(today) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArrowButton("‹", onClose)
            Spacer(Modifier.weight(1f))
            TopAction("수정", MaterialTheme.colorScheme.onSurface, onEdit)
            TopAction("삭제", MaterialTheme.colorScheme.error) { confirmDelete = true }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                GoalIcon(goal, 72.dp)
                Spacer(Modifier.height(8.dp))
                Text(goal.title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${goal.scheduleLabel()} · ${goal.targetLabel()}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SectionCard {
                val p = Store.progress(goal, today)
                Row {
                    if (goal.isChallenge) {
                        Stat("누적", goal.fmt(p), Modifier.weight(1f))
                        Stat("목표", goal.targetLabel().removePrefix("누적 "), Modifier.weight(1f))
                        Stat("달성률", "${(p * 100 / goal.goalAmount).coerceAtMost(100)}%", Modifier.weight(1f))
                    } else {
                        Stat("현재 연속", "${Store.streak(goal, today)}${Store.streakUnit(goal)}", Modifier.weight(1f))
                        Stat("총 달성", "${Store.totalDone(goal, today)}${if (goal.isPerDay) "일" else "회"}", Modifier.weight(1f))
                        Stat(if (goal.isPerDay) "오늘" else goal.period.taskLabel, if (goal.mode == ScheduleMode.TIMES) "$p/${goal.times}" else goal.fmt(p), Modifier.weight(1f))
                    }
                }
            }
            GoalCard(goal, today, onOpen = null)

            if (!goal.isChallenge && !goal.isPerDay) {
                SectionCard {
                    Text("기간별 달성", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    PeriodStrip(goal, today, recentCount(goal.period))
                }
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("일별 기록 (최근 1년)", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    GrassLegend(color)
                }
                Spacer(Modifier.height(10.dp))
                GrassGrid(
                    end = today, weeks = 53, base = color,
                    level = { Store.goalDayLevel(goal, it) },
                    selected = selected, onSelect = { selected = it },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${selected.monthValue}월 ${selected.dayOfMonth}일 · ${goal.fmt(Store.countOn(goal.id, selected))}",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("목표 삭제") },
            text = { Text("'${goal.title}' 목표와 모든 기록을 삭제할까요?\n되돌릴 수 없어요.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    Store.deleteGoal(goal.id)
                    onClose()
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun TopAction(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
