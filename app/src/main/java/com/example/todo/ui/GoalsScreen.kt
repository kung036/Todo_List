package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

// 필터·묶음 키: 전체, 챌린지, 직접 정한 반복. 그 외에는 카테고리 id
private const val ALL = -1L
private const val CHALLENGE = -5L
private const val CUSTOM_CYCLE = -6L

/** 목표가 묶이는 곳: 챌린지 / 직접 정한 반복 / 주기의 기본 카테고리 */
private fun groupOf(g: Goal): Long = when {
    g.isChallenge -> CHALLENGE
    g.custom != null -> CUSTOM_CYCLE
    else -> Store.builtinCategory(g.period)?.id ?: g.period.ordinal.toLong()
}

private fun groupLabel(key: Long): String = when (key) {
    ALL -> "전체"
    CHALLENGE -> "챌린지"
    CUSTOM_CYCLE -> "커스텀"
    else -> Store.category(key)?.name ?: ""
}

@Composable
fun GoalsScreen(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onOpenGoal: (Long) -> Unit,
    onManageCategories: () -> Unit,
    contentPadding: PaddingValues,
) {
    var filter by rememberSaveable { mutableLongStateOf(ALL) }
    // 숨긴 카테고리의 목표는 목표 탭에 보이지 않는다
    val visibleGoals = Store.goals.filter { !Store.isGoalHidden(it) }
    val visibleCats = Store.visibleCategories
    // 고른 필터가 숨겨졌거나 지워졌으면 전체로
    val active = if (filter >= 0 && visibleCats.none { it.id == filter }) ALL else filter
    val inFilter = visibleGoals.filter { g ->
        when (active) {
            ALL -> true
            CHALLENGE, CUSTOM_CYCLE -> groupOf(g) == active
            else -> if (Store.category(active)?.builtin == true) groupOf(g) == active else g.categoryId == active
        }
    }
    // 주·월·년 등 기간 목표를 이번 기간에 이미 달성했으면 -> 맨 아래에 흐리게
    fun periodDone(g: Goal) = !g.isPerDay && !g.isChallenge && Store.isDone(g, date)
    val scheduled = inFilter.filter { it.scheduledOn(date) }
    val shown = scheduled
        .filter { !periodDone(it) && !Store.doneToday(it, date) }
        .sortedBy { it.title }
    // 오늘 몫을 끝낸 목표(요일 지정·주 N회 포함) -> 아래 '오늘 완료'로 흐리게
    val doneTodayList = scheduled.filter { !periodDone(it) && Store.doneToday(it, date) }.sortedBy { it.title }
    val achieved = scheduled.filter { periodDone(it) }.sortedBy { it.title }
    // 요일 지정 목표 중 이 날 예정이 아닌 것 -> 아래에 흐리게
    val resting = inFilter.filter { !it.scheduledOn(date) }.sortedBy { it.title }
    val dailyToday = visibleGoals.filter { it.isPerDay && it.scheduledOn(date) }
    val dailyDone = dailyToday.count { Store.isDone(it, date) }
    // 묶음 순서: 카테고리 관리에서 정한 순서, 그 뒤에 챌린지·직접 정한 반복
    val catOrder = Store.categories.map { it.id }
    fun groupRank(key: Long) = catOrder.indexOf(key).takeIf { it >= 0 } ?: (catOrder.size - key.toInt())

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
                    "${shortDate(date)} ${date.dayOfWeek.ko()}",
                    fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                // 누르면 오늘로 이동
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onDateChange(LocalDate.now()) }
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
            Column {
                ChipRow(
                    items = listOf(ALL) + visibleCats.map { it.id } +
                        (if (visibleGoals.any { it.isChallenge }) listOf(CHALLENGE) else emptyList()) +
                        (if (visibleGoals.any { !it.isChallenge && it.custom != null }) listOf(CUSTOM_CYCLE) else emptyList()),
                    selected = active,
                    label = { id -> groupLabel(id) },
                    onSelect = { filter = it },
                )
                Text(
                    "⚙ 카테고리 관리",
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onManageCategories)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.primary, fontSize = 13.sp,
                )
            }
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    if (Store.goals.isEmpty()) "아직 목표가 없어요.\n아래 + 버튼으로 첫 목표를 만들어 보세요."
                    else if (resting.isEmpty() && achieved.isEmpty() && doneTodayList.isEmpty()) "이 날 해당하는 목표가 없어요."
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
            shown.groupBy { groupOf(it) }.entries.sortedBy { groupRank(it.key) }.forEach { (group, list) ->
                item(key = "h_$group") {
                    val cat = Store.category(group)
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            groupLabel(group), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            color = cat?.let { goalColor(it.colorIndex) } ?: MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.padding(start = 6.dp))
                        Text(
                            when (group) {
                                CHALLENGE -> "날짜 무관 · 누적"
                                CUSTOM_CYCLE -> "직접 정한 반복"
                                else -> (cat?.period ?: Period.DAILY).rangeLabel(date)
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
        if (doneTodayList.isNotEmpty()) {
            item(key = "h_donetoday") {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text("오늘 완료", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.padding(start = 6.dp))
                    Text(
                        "오늘 할 몫을 끝냈어요", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // 버튼은 그대로 둬서 잘못 누른 체크를 되돌릴 수 있게 한다
            items(doneTodayList, key = { "d${it.id}" }) { g ->
                Box(Modifier.alpha(0.55f)) {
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
                    GoalCard(g, date, onOpen = { onOpenGoal(g.id) })
                }
            }
        }
        if (achieved.isNotEmpty()) {
            item(key = "h_achieved") {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text("이번 기간 달성", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.padding(start = 6.dp))
                    Text(
                        "주·월·년 목표를 이미 채웠어요", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // 버튼은 그대로 둬서 잘못 누른 체크를 되돌릴 수 있게 한다
            items(achieved, key = { "a${it.id}" }) { g ->
                Box(Modifier.alpha(0.55f)) {
                    GoalCard(g, date, onOpen = { onOpenGoal(g.id) })
                }
            }
        }
    }
}
