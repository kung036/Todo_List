package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import com.example.todo.data.Goal
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Period
import com.example.todo.data.Store
import com.example.todo.data.ko
import java.time.LocalDate

private fun groupLabel(g: Int) = when (g) {
    -1 -> "전체"
    5 -> "챌린지"
    6 -> "커스텀"
    else -> Period.entries[g].label
}

@Composable
fun GoalsScreen(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onOpenGoal: (Long) -> Unit,
    contentPadding: PaddingValues,
) {
    // -1 = 전체, 0..4 = Period.ordinal, 5 = 챌린지, 그 외 = 커스텀 카테고리 id
    var filter by rememberSaveable { mutableLongStateOf(-1L) }
    fun groupOf(g: Goal) = if (g.isChallenge) 5 else if (g.custom != null) 6 else g.period.ordinal
    val inFilter = Store.goals.filter {
        when {
            filter == -1L -> true
            filter in 0L..6L -> groupOf(it).toLong() == filter
            else -> it.categoryId == filter
        }
    }
    val shown = inFilter
        .filter { it.scheduledOn(date) }
        .sortedWith(compareBy({ Store.isDone(it, date) }, { it.title }))
    // 요일 지정 목표 중 이 날 예정이 아닌 것 -> 아래에 흐리게
    val resting = inFilter.filter { !it.scheduledOn(date) }.sortedBy { it.title }
    val dailyToday = Store.goals.filter { it.isPerDay && it.scheduledOn(date) }
    val dailyDone = dailyToday.count { Store.isDone(it, date) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${date.monthValue}월 ${date.dayOfMonth}일",
                    fontSize = 32.sp, fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    "${date.dayOfWeek.ko()}요일" + if (date == LocalDate.now()) " · 오늘" else "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        "오늘 할 목표 $dailyDone / ${dailyToday.size} 달성",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        item { WeekStrip(date, onDateChange) }
        item {
            ChipRow(
                items = listOf(-1L) + Store.customCategories.map { it.id } + (0L..5L).toList() +
                    (if (Store.goals.any { it.custom != null }) listOf(6L) else emptyList()),
                selected = filter,
                label = { id -> if (id in -1L..6L) groupLabel(id.toInt()) else "📁 " + (Store.category(id)?.name ?: "") },
                onSelect = { filter = it },
            )
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    if (Store.goals.isEmpty()) "아직 목표가 없어요.\n아래 + 버튼으로 첫 목표를 만들어 보세요."
                    else if (resting.isEmpty()) "이 날 해당하는 목표가 없어요."
                    else "오늘 할 목표는 없어요.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            // 주기별로 묶어서 보여주기
            shown.groupBy { groupOf(it) }.toSortedMap().forEach { (group, list) ->
                item(key = "h_$group") {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                        Text(groupLabel(group), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(Modifier.padding(start = 6.dp))
                        Text(
                            when (group) {
                                5 -> "날짜 무관 · 누적"
                                6 -> "직접 정한 반복"
                                else -> Period.entries[group].rangeLabel(date)
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { g ->
                    GoalCard(g, date, onOpen = { onOpenGoal(g.id) })
                }
            }
        }
        if (resting.isNotEmpty()) {
            item(key = "h_rest") {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text("오늘은 쉬는 날", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.padding(start = 6.dp))
                    Text(
                        "요일·날짜를 지정한 목표", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(resting, key = { "r${it.id}" }) { g ->
                Box(Modifier.alpha(0.55f)) {
                    GoalCard(g, date, onOpen = { onOpenGoal(g.id) }, interactive = false)
                }
            }
        }
    }
}
