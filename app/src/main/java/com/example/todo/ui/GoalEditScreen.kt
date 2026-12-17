package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.CustomKind
import com.example.todo.data.Goal
import com.example.todo.data.formatDuration
import com.example.todo.data.GoalType
import com.example.todo.data.Period
import com.example.todo.data.ScheduleMode
import com.example.todo.data.Store
import com.example.todo.ui.theme.GoalColors
import com.example.todo.ui.theme.GoalIcons
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

private fun defaultTarget(t: GoalType) = when (t) {
    GoalType.CHECK -> 1L
    GoalType.TIMER -> 30L
    GoalType.COUNT -> 8L
    GoalType.VALUE -> 10000L
    GoalType.CHALLENGE -> 1000000L
}

private fun defaultUnit(t: GoalType) = when (t) {
    GoalType.VALUE -> "보"
    GoalType.CHALLENGE -> "원"
    else -> ""
}

/** 목표 만들기 / 수정 (한 화면) */
@Composable
fun GoalEditScreen(goalId: Long?, onClose: () -> Unit) {
    val existing = goalId?.let { Store.goal(it) }
    var title by rememberSaveable { mutableStateOf(existing?.title ?: "") }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: GoalType.CHECK) }
    var period by rememberSaveable { mutableStateOf(existing?.period ?: Period.DAILY) }
    var targetText by rememberSaveable { mutableStateOf((existing?.target ?: defaultTarget(type)).toString()) }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: defaultUnit(type)) }
    var colorIdx by rememberSaveable { mutableStateOf(existing?.colorIndex ?: 0) }
    var icon by rememberSaveable { mutableStateOf(existing?.icon ?: GoalIcons.first()) }
    var weekdays by rememberSaveable { mutableStateOf(existing?.weekdays?.toList() ?: emptyList()) }
    var categoryId by rememberSaveable { mutableLongStateOf(existing?.categoryId ?: 0L) }
    // 매주/매월 반복 방식: 0 = N회, 1 = 요일 지정, 2 = 기간 합계
    var freqState by rememberSaveable {
        mutableStateOf(
            when (existing?.mode) {
                ScheduleMode.WEEKDAYS -> 1
                ScheduleMode.TOTAL ->
                    if (existing.custom != null || existing.period == Period.WEEKLY || existing.period == Period.MONTHLY) 2 else 0
                else -> 0
            }
        )
    }
    var times by rememberSaveable { mutableStateOf(existing?.times?.takeIf { it > 0 } ?: if (existing?.custom != null) 1 else 3) }
    // 커스텀 반복 사용 여부와 입력값
    var useCustom by rememberSaveable { mutableStateOf(existing?.custom != null) }
    val form = remember { CustomCycleForm(existing?.custom) }
    // 카테고리를 고르면 색·아이콘은 카테고리를 따른다 (카테고리 아이콘이 '없음'이면 아이콘만 직접 고름)
    // '직접 고르기'를 체크하면 카테고리가 있어도 직접 정한다
    var ownStyle by rememberSaveable { mutableStateOf(existing?.ownStyle ?: false) }
    var keepRunning by rememberSaveable { mutableStateOf(existing?.keepRunning ?: false) }
    val selCat = Store.category(categoryId)?.takeIf { !it.builtin }
    val followCat = selCat != null && !ownStyle
    val colorLocked = followCat
    val iconLocked = followCat && selCat!!.icon.isNotEmpty()
    val effColorIdx = if (followCat) selCat!!.colorIndex else colorIdx
    val effIcon = if (iconLocked) selCat!!.icon else icon
    val color = goalColor(effColorIdx)
    val isCustom = type != GoalType.CHALLENGE && useCustom
    val intervalCustom = isCustom && form.kind == CustomKind.INTERVAL
    val weekOrMonth = type != GoalType.CHALLENGE && !isCustom && (period == Period.WEEKLY || period == Period.MONTHLY)
    // N회 / 요일 / 합계 중 고를 수 있는 경우 (매주·매월, 또는 커스텀 N마다)
    val hasFreq = weekOrMonth || intervalCustom
    val freq = when {
        type == GoalType.CHECK && freqState == 2 -> 0
        intervalCustom && freqState == 1 -> 0 // N마다에는 요일 지정이 없음
        else -> freqState
    }
    val maxTimes = when {
        intervalCustom -> 99
        period == Period.MONTHLY -> 31
        else -> 7
    }
    val target = if (type == GoalType.CHECK) 1L else targetText.toLongOrNull() ?: 0L
    val valid = title.isNotBlank() && target > 0 && (type != GoalType.COUNT || target >= 2) &&
        (!weekOrMonth || freq != 1 || weekdays.isNotEmpty()) &&
        (!isCustom || form.build().isValid)
    // 하루 목표를 정하는 방식인가 (매일 / N회 / 요일 지정 / 커스텀 날짜)
    val perDayTarget = (!isCustom && period == Period.DAILY) || (hasFreq && freq != 2) || (isCustom && !intervalCustom)
    val targetWord = if (perDayTarget) "하루" else if (isCustom) "회차" else period.taskLabel

    val preview = Goal(
        id = existing?.id ?: 0L,
        title = title.ifBlank { "목표 이름" },
        colorIndex = effColorIdx,
        icon = effIcon,
        type = type,
        period = period,
        target = target.coerceAtLeast(1),
        unit = if (type == GoalType.VALUE || type == GoalType.CHALLENGE) unit.trim() else "",
        weekdays = if (weekOrMonth && freq == 1) weekdays.toSet() else emptySet(),
        times = if (hasFreq && freq == 0) times.coerceIn(1, maxTimes) else 0,
        custom = if (isCustom) form.build() else null,
        categoryId = categoryId.takeIf { id -> Store.category(id)?.builtin == false } ?: 0L,
        createdAt = existing?.createdAt ?: LocalDate.now(),
        ownStyle = selCat != null && ownStyle,
        keepRunning = type == GoalType.TIMER && keepRunning,
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArrowButton("‹", onClose)
            Text(
                if (existing == null) "새 목표" else "목표 수정",
                fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(30) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("예: 운동하기, 독서, 물 마시기") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )

            Label("카테고리")
            val userCats = Store.userCategories
            if (userCats.isEmpty()) {
                Text(
                    "목표 탭 → ⚙ 카테고리 관리에서 건강·공부 같은 카테고리를 만들면 목표를 묶을 수 있어요.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ChipRow(
                    listOf(0L) + userCats.map { it.id }, categoryId,
                    { id -> Store.category(id)?.name ?: "없음" },
                    { id ->
                        categoryId = id
                        // 카테고리를 '없음'으로 돌리면 카테고리 색·아이콘을 이어받아 직접 고칠 수 있게 한다
                        if (id == 0L) { colorIdx = effColorIdx; icon = effIcon }
                    },
                    color = color,
                )
                if (selCat != null) {
                    // 체크하면 카테고리와 다른 색·아이콘을 고를 수 있다 (지금 보이는 값에서 시작)
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (!ownStyle) { colorIdx = effColorIdx; icon = effIcon }
                                ownStyle = !ownStyle
                            }
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = ownStyle, onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = color),
                            modifier = Modifier.padding(8.dp),
                        )
                        Text("색상·아이콘 직접 고르기", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Label("목표 타입")
            if (existing == null) {
                GoalType.entries.forEach { t ->
                    TypeCard(t, selected = t == type, color = color) {
                        if (t != type) {
                            type = t
                            targetText = defaultTarget(t).toString()
                            unit = defaultUnit(t)
                        }
                    }
                }
            } else {
                TypeCard(type, selected = true, color = color) {}
                Text(
                    "기록 단위가 달라서 만든 뒤에는 타입을 바꿀 수 없어요.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (type != GoalType.CHALLENGE) {
                Label("반복 주기")
                // 기본 주기 5개 + 커스텀(null)
                ChipRow(
                    Period.entries + listOf<Period?>(null), if (useCustom) null else period,
                    { it?.label ?: "커스텀" },
                    { if (it == null) useCustom = true else { useCustom = false; period = it } },
                    color = color,
                )
                if (isCustom) CustomCycleEditor(form, color)
            }

            if (hasFreq) {
                val unitWord = when {
                    intervalCustom -> "한 회차"
                    period == Period.MONTHLY -> "한 달"
                    else -> "일주일"
                }
                Label("반복 방식")
                ChipRow(
                    when {
                        intervalCustom -> if (type == GoalType.CHECK) listOf(0) else listOf(0, 2)
                        type == GoalType.CHECK -> listOf(0, 1)
                        else -> listOf(0, 1, 2)
                    }, freq,
                    { when (it) { 0 -> "N회"; 1 -> "요일 지정"; else -> "기간 합계" } },
                    { freqState = it }, color = color,
                )
                when (freq) {
                    0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${unitWord}에", modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SquareButton("−", filled = false, color = color, size = 40) { times = (times - 1).coerceIn(1, maxTimes) }
                        Text(
                            "${times.coerceIn(1, maxTimes)}${if (type == GoalType.CHECK) "회" else "일"}",
                            fontWeight = FontWeight.Bold, fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        SquareButton("+", filled = false, color = color, size = 40) { times = (times + 1).coerceIn(1, maxTimes) }
                    }
                    1 -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            com.example.todo.data.WeekStart.days().map { it.value }.forEach { v ->
                                val on = v in weekdays
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (on) color else MaterialTheme.colorScheme.surface)
                                        .border(1.dp, if (on) color else MaterialTheme.colorScheme.outline, CircleShape)
                                        .clickable { weekdays = if (on) weekdays - v else weekdays + v },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "월화수목금토일"[v - 1].toString(),
                                        color = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        if (weekdays.isEmpty()) Text(
                            "요일을 하나 이상 골라 주세요.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                        )
                    }
                    else -> Text(
                        "${unitWord} 동안의 기록을 합쳐서 목표를 채워요. 예) 일주일에 합계 150분",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (type) {
                GoalType.CHECK -> {}
                GoalType.COUNT -> {
                    Label("$targetWord 목표 횟수")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SquareButton("−", filled = false, color = color, size = 40) {
                            targetText = ((target - 1).coerceAtLeast(2)).toString()
                        }
                        Text(
                            "${target}회", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        SquareButton("+", filled = false, color = color, size = 40) {
                            targetText = ((target + 1).coerceIn(2, 99)).toString()
                        }
                    }
                }
                GoalType.TIMER -> {
                    Label("$targetWord 목표 시간")
                    // 시간·분 두 칸 (저장은 분 단위)
                    val mins = targetText.toLongOrNull() ?: 0L
                    Row {
                        Box(Modifier.weight(1f)) {
                            NumberField(if (mins >= 60) (mins / 60).toString() else "", { h ->
                                targetText = ((h.toLongOrNull() ?: 0L).coerceAtMost(99) * 60 + mins % 60).toString()
                            }, "시간")
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            NumberField(if (mins % 60 > 0) (mins % 60).toString() else "", { m ->
                                targetText = (mins / 60 * 60 + (m.toLongOrNull() ?: 0L).coerceAtMost(59)).toString()
                            }, "분")
                        }
                    }
                    ChipRow(
                        listOf("10", "30", "60", "90", "120"), targetText,
                        { formatDuration(it.toLong() * 60) }, { targetText = it }, color = color,
                    )
                    Label("목표 시간이 되면")
                    // 어느 쪽이든 달성 알림은 온다
                    ChipRow(
                        listOf(false, true), keepRunning,
                        { if (it) "계속 진행" else "타이머 멈추기" }, { keepRunning = it }, color = color,
                    )
                    Text(
                        if (keepRunning) "알림만 오고 타이머는 계속 돌아요. 멈출 때 기록돼요."
                        else "알림이 오고 타이머가 멈춰 완료로 기록돼요.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GoalType.VALUE, GoalType.CHALLENGE -> {
                    // 제목 줄도 칸과 같은 비율로 나눠 '단위'가 오른쪽 칸 바로 위에 오게
                    Row {
                        Box(Modifier.weight(2f)) { Label(if (type == GoalType.CHALLENGE) "최종 목표치 (누적)" else "$targetWord 목표치") }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) { Label("단위") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(2f)) { NumberField(targetText, { targetText = it }, unit) }
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it.take(6) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("예: 보") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                }
            }

            Label("색상")
            if (colorLocked) LockNote("'${selCat!!.name}' 카테고리 색상을 따라요. 위에서 '직접 고르기'를 체크하면 바꿀 수 있어요.")
            // 한 줄에 10개씩 2줄 (좁은 정사각형 칸)
            GoalColors.indices.chunked(10).forEach { row ->
                Row(Modifier.fillMaxWidth().alpha(if (colorLocked) 0.45f else 1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoalColors[i])
                                .then(
                                    if (i == effColorIdx) Modifier.border(
                                        2.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)
                                    ) else Modifier
                                )
                                .clickable(enabled = !colorLocked) { colorIdx = i },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (i == effColorIdx) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            Label("아이콘")
            if (iconLocked) LockNote("'${selCat!!.name}' 카테고리 아이콘을 따라요. 위에서 '직접 고르기'를 체크하면 바꿀 수 있어요.")
            GoalIcons.chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth().alpha(if (iconLocked) 0.45f else 1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { e ->
                        val on = e == effIcon
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (on) color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface)
                                .border(
                                    if (on) 2.dp else 1.dp,
                                    if (on) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable(enabled = !iconLocked) { icon = e },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                goalIconVector(e) ?: Icons.Outlined.TrackChanges, contentDescription = null,
                                tint = if (on) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            Label("미리보기")
            GoalCard(preview, LocalDate.now(), onOpen = null, interactive = false)
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = {
                Store.saveGoal(preview.copy(title = title.trim()))
                onClose()
            },
            enabled = valid,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(if (existing == null) "목표 만들기" else "저장", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TypeCard(t: GoalType, selected: Boolean, color: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) color.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(t.icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.label, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(t.desc, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(t.example, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
        if (selected) Text("✓", color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, suffix: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(12)) },
        modifier = Modifier.fillMaxWidth(),
        suffix = { Text(suffix) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 10.dp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 카테고리를 따라 고칠 수 없는 칸 아래 안내 */
@Composable
private fun LockNote(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
