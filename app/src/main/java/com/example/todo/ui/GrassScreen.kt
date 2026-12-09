package com.example.todo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Cycle
import com.example.todo.data.Goal
import com.example.todo.data.Period
import com.example.todo.data.Store
import com.example.todo.data.ko
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

@Composable
fun GrassScreen(contentPadding: PaddingValues, onOpenGoal: (Long) -> Unit) {
    val today = LocalDate.now()
    var selected by rememberSaveable { mutableStateOf(today) }
    val primary = MaterialTheme.colorScheme.primary

    // 최근 1년 통계
    val days = (0 until 365).map { today.minusDays(it.toLong()) }
    val active = days.map { Store.dayScore(it) > 0 }
    val activeDays = active.count { it }
    val current = run {
        val from = if (active[0]) 0 else 1
        var n = 0
        for (i in from until active.size) if (active[i]) n++ else break
        n
    }
    val longest = run {
        var best = 0; var run = 0
        for (a in active) { run = if (a) run + 1 else 0; if (run > best) best = run }
        best
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("잔디", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("최근 1년", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    GrassLegend(primary)
                }
                Spacer(Modifier.height(12.dp))
                GrassGrid(
                    end = today, weeks = 53, base = primary,
                    level = Store::dayLevel,
                    selected = selected, onSelect = { selected = it },
                )
                Spacer(Modifier.height(12.dp))
                val goalsDone = Store.goals.count { Store.countOn(it.id, selected) > 0 }
                val tasksDone = Store.tasks.count { it.done && it.doneAt == selected }
                Text(
                    "${selected.monthValue}월 ${selected.dayOfMonth}일 (${selected.dayOfWeek.ko()}) · " +
                        "목표 ${goalsDone}개 · 할 일 ${tasksDone}개 완료",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.padding(top = 4.dp)) {
                    Stat("기록한 날", "${activeDays}일", Modifier.weight(1f))
                    Stat("현재 연속", "${current}일", Modifier.weight(1f))
                    Stat("최장 연속", "${longest}일", Modifier.weight(1f))
                }
            }
        }
        if (Store.goals.isNotEmpty()) {
            item { Text("목표별 잔디", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp)) }
        }
        items(Store.goals.sortedBy { if (it.isChallenge) 9 else if (it.custom != null) 8 else it.period.ordinal }, key = { it.id }) { g ->
            GoalGrassCard(g, today, Modifier.clickable { onOpenGoal(g.id) })
        }
    }
}

@Composable
fun GoalGrassCard(g: Goal, today: LocalDate, modifier: Modifier = Modifier) {
    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GoalIcon(g, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, fontWeight = FontWeight.SemiBold)
                Text(
                    "${g.scheduleLabel()} · ${g.targetLabel()}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (g.isChallenge) {
                Text(
                    "${(Store.progress(g, today) * 100 / g.goalAmount).coerceAtMost(100)}%",
                    fontWeight = FontWeight.Bold, color = goalColor(g.colorIndex),
                )
            } else {
                // 올해 달성 수 / 올해 할 수 있는 수 (예: 매일 120/365, 매주 30/52)
                val (done, total) = Store.yearStat(g, today.year)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${today.year}년", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text("$done/$total", fontWeight = FontWeight.Bold, color = goalColor(g.colorIndex))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (g.isPerDay || g.isChallenge) {
            GrassGrid(
                end = today, weeks = 20, base = goalColor(g.colorIndex),
                level = { Store.goalDayLevel(g, it) },
            )
        } else {
            PeriodStrip(g, today, recentCount(g.cycle))
        }
    }
}

fun recentCount(p: Cycle): Int = when (p) {
    Period.DAILY -> 30
    Period.WEEKLY -> 20
    Period.MONTHLY -> 12
    Period.HALF_YEAR -> 6
    Period.YEARLY -> 6
    else -> 12
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
