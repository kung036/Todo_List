package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Goal
import com.example.todo.data.GoalType
import com.example.todo.data.Period
import com.example.todo.data.ScheduleMode
import com.example.todo.data.Store
import com.example.todo.data.formatClock
import com.example.todo.ui.theme.goalColor
import kotlinx.coroutines.delay
import java.time.LocalDate

/** 목표 카드. date 가 속한 기간 기준으로 진행도를 보여준다. */
@Composable
fun GoalCard(
    goal: Goal,
    date: LocalDate,
    onOpen: (() -> Unit)?,
    interactive: Boolean = true,
) {
    val color = goalColor(goal.colorIndex)
    val running = goal.type == GoalType.TIMER && Store.runningGoalId == goal.id
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        while (running) {
            elapsed = Store.elapsedSec()
            delay(1000)
        }
        elapsed = 0L
    }
    val times = goal.mode == ScheduleMode.TIMES
    // 진행 중인 타이머는 아직 저장 전이므로 화면에서만 더해 보여준다 (N회 방식은 날 수라 제외)
    val progress = Store.progress(goal, date) + if (running && !times) elapsed else 0L
    val target = Store.periodTarget(goal)
    val done = progress >= target
    // 버튼 상태: N회 방식은 '이 날'을 채웠는지, 나머지는 기간 달성 여부
    val dayAmount = Store.countOn(goal.id, date) + if (running) elapsed else 0L
    val btnDone = if (times) dayAmount >= goal.goalAmount else done
    var showInput by remember { mutableStateOf(false) }

    val category = Store.category(goal.categoryId)
    val sub = buildString {
        append(goal.scheduleLabel())
        append(" · ")
        append(goal.targetLabel())
        if (!goal.isChallenge && !goal.isPerDay) append(" · ").append(goal.cycle.rangeLabel(date))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GoalIcon(goal)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    goal.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 카테고리: 카테고리 색의 작은 칩
                    category?.let { cat ->
                        val catColor = goalColor(cat.colorIndex)
                        Text(
                            cat.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = catColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 90.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(catColor.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (goal.type != GoalType.CHECK || times) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            // 주 N회 + 횟수·시간: 날 수가 아니라 채운 양만큼 차오른다 (주 2회·10회에 오늘 5회 → 25%)
                            progress = {
                                if (times && goal.type != GoalType.CHECK) Store.timesFill(goal, date, if (running) elapsed else 0L)
                                else (progress.toFloat() / target).coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp),
                            color = color,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (running) "⏱ ${formatClock(dayAmount)}" else Store.progressLabel(goal, date),
                            fontSize = 12.sp, color = color, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            if (interactive) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (goal.type) {
                        GoalType.CHECK ->
                            SquareButton(if (btnDone) "✓" else "", filled = btnDone, color = color) { Store.tap(goal, date) }
                        GoalType.COUNT -> {
                            val canMinus = if (goal.mode == ScheduleMode.TOTAL) progress > 0 else dayAmount > 0
                            if (canMinus) SquareButton("−", filled = false, color = color) { Store.minus(goal, date) }
                            SquareButton(if (btnDone) "✓" else "+", filled = btnDone, color = color) { Store.tap(goal, date) }
                        }
                        GoalType.TIMER -> {
                            SquareButton("+", filled = false, color = color) { showInput = true }
                            SquareButton(if (running) "■" else "▶", filled = running || btnDone, color = color) {
                                if (running) Store.stopTimer() else Store.startTimer(goal, date)
                            }
                        }
                        GoalType.VALUE, GoalType.CHALLENGE ->
                            SquareButton(if (btnDone) "✓" else "+", filled = btnDone, color = color) { showInput = true }
                    }
                }
            }
        }
    }

    if (showInput) AmountDialog(goal, date) { showInput = false }
}

/** 목표치·챌린지·타이머 기록 직접 입력 */
@Composable
fun AmountDialog(goal: Goal, date: LocalDate, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val isTimer = goal.type == GoalType.TIMER
    val unitLabel = if (isTimer) "분" else goal.unit
    // 타이머는 분 단위 소수 입력 (1.5 = 1분 30초)
    val amount = if (isTimer) Math.round((text.toDoubleOrNull() ?: 0.0) * 60) else text.toLongOrNull() ?: 0L
    val today = Store.countOn(goal.id, date)

    AlertDialog(
        onDismissRequest = onDismiss,
        // 주기·목표는 제목 줄 오른쪽 끝에
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(goal.title, Modifier.weight(1f))
                Text(
                    "${goal.scheduleLabel()} · ${goal.targetLabel()}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                )
            }
        },
        text = {
            Column {
                Text(
                    "진행: ${Store.progressLabel(goal, date)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                )
                Text(
                    "${date.monthValue}월 ${date.dayOfMonth}일 기록: ${goal.fmt(today)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = text,
                    onValueChange = { v ->
                        text = if (isTimer) {
                            // 숫자와 소수점 하나만
                            val t = v.filter { c -> c.isDigit() || c == '.' }
                            val i = t.indexOf('.')
                            (if (i < 0) t else t.substring(0, i + 1) + t.substring(i + 1).replace(".", "")).take(12)
                        } else v.filter { c -> c.isDigit() }.take(12)
                    },
                    label = { Text("추가할 양") },
                    suffix = { Text(unitLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (isTimer) KeyboardType.Decimal else KeyboardType.Number),
                    supportingText = if (isTimer) {
                        { Text(if (amount > 0) "= ${goal.fmt(amount)}" else "소수점으로 초까지: 1.5 = 1분 30초") }
                    } else null,
                )
                if (today > 0) {
                    TextButton(onClick = { Store.clearDay(goal, date); onDismiss() }) {
                        Text("이날 기록 지우기", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = amount > 0, onClick = { Store.addAmount(goal, date, amount); onDismiss() }) {
                Text("추가")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
fun SquareButton(text: String, filled: Boolean, color: Color, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) color else Color.Transparent)
            .border(2.dp, color.copy(alpha = if (filled) 1f else 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (filled) Color.White else color,
            fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold,
        )
    }
}
