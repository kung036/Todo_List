package com.example.todo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Cycle
import com.example.todo.data.Goal
import com.example.todo.data.Period
import com.example.todo.data.Store
import com.example.todo.data.ko
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

/** 잔디 단계(0~4) -> 색 */
@Composable
fun levelColor(level: Int, base: Color): Color = when (level) {
    0 -> MaterialTheme.colorScheme.surfaceVariant
    1 -> base.copy(alpha = 0.28f)
    2 -> base.copy(alpha = 0.52f)
    3 -> base.copy(alpha = 0.76f)
    else -> base
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun GoalIcon(goal: Goal, size: Dp = 46.dp) {
    val c = goalColor(goal.colorIndex)
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(c.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        val v = goalIconVector(goal.icon)
        if (v != null) Icon(v, contentDescription = null, tint = c, modifier = Modifier.size(size * 0.52f))
        else Text(goal.icon, fontSize = (size.value * 0.5f).sp)
    }
}

/** 칩 형태의 단일 선택 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipRow(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    // 줄바꿈되는 칩 목록 (항목이 많아도 화면 밖으로 숨지 않도록)
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val on = item == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) color else MaterialTheme.colorScheme.surface)
                    .border(1.dp, if (on) color else MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                    .clickable { onSelect(item) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    label(item),
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

/** 상단 주간 날짜 선택 줄 */
@Composable
fun WeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val start = Period.WEEKLY.start(selected)
    val primary = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        ArrowButton("‹") { onSelect(selected.minusWeeks(1)) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0..6) {
                val d = start.plusDays(i.toLong())
                val isSel = d == selected
                val isToday = d == today
                Column(
                    Modifier
                        // 날짜 자릿수(9, 11)와 상관없이 모든 칸을 같은 크기로
                        .width(40.dp)
                        // 선택한 날·오늘 표시 모두 둥근 모양 (오늘은 선택되지 않았을 때 테두리)
                        // 테두리는 잘라내기 전에 그려야 가장자리가 깎이지 않아 네 변 두께가 같다
                        .then(
                            if (isToday && !isSel) Modifier.border(2.dp, primary, RoundedCornerShape(14.dp))
                            else Modifier
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSel) primary else Color.Transparent)
                        .clickable { onSelect(d) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        d.dayOfWeek.ko(),
                        fontSize = 12.sp,
                        color = when {
                            isSel -> Color.White
                            d.dayOfWeek == java.time.DayOfWeek.SUNDAY -> Color(0xFFD9534F)
                            d.dayOfWeek == java.time.DayOfWeek.SATURDAY -> Color(0xFF6F9CEB)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        "${d.dayOfMonth}",
                        fontSize = 16.sp,
                        fontWeight = if (d == today || isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) Color.White else if (isToday) primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        ArrowButton("›") { onSelect(selected.plusWeeks(1)) }
    }
}

@Composable
fun ArrowButton(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * GitHub 스타일 잔디. 열 = 주(일~토), 행 = 요일.
 * end 가 속한 주까지 weeks 개의 주를 그리고, 처음엔 오른쪽 끝(최근)으로 스크롤된다.
 * 화면이 넓으면 오른쪽 끝까지 꽉 차도록 주 수를 늘린다.
 */
@Composable
fun GrassGrid(
    end: LocalDate,
    weeks: Int,
    base: Color,
    level: (LocalDate) -> Int,
    selected: LocalDate? = null,
    onSelect: ((LocalDate) -> Unit)? = null,
    cell: Dp = 13.dp,
    gap: Dp = 3.dp,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 요일 라벨 칸(약 18dp)을 뺀 너비에 들어가는 주 수
        val fit = ((maxWidth - 18.dp + gap) / (cell + gap)).toInt()
        GrassGridBody(end, maxOf(weeks, fit), base, level, selected, onSelect, cell, gap)
    }
}

@Composable
private fun GrassGridBody(
    end: LocalDate,
    weeks: Int,
    base: Color,
    level: (LocalDate) -> Int,
    selected: LocalDate? = null,
    onSelect: ((LocalDate) -> Unit)? = null,
    cell: Dp = 13.dp,
    gap: Dp = 3.dp,
) {
    val first = Period.WEEKLY.start(end).minusWeeks((weeks - 1).toLong())
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = TextStyle(fontSize = 10.sp, color = labelColor)
    val outline = MaterialTheme.colorScheme.onSurface
    val colors = (0..4).map { levelColor(it, base) }
    val density = LocalDensity.current
    val labelH = 16.dp
    val step = cell + gap

    Row {
        // 요일 라벨
        Column(Modifier.padding(top = labelH, end = 4.dp)) {
            com.example.todo.data.WeekStart.days().mapIndexed { i, d -> if (i % 2 == 0) d.ko() else "" }.forEach {
                Box(Modifier.height(step), contentAlignment = Alignment.CenterStart) {
                    Text(it, fontSize = 10.sp, color = labelColor)
                }
            }
        }
        Box(Modifier.horizontalScroll(scroll)) {
            Canvas(
                Modifier
                    .width(step * weeks)
                    .height(labelH + step * 7)
                    .pointerInput(first, weeks, onSelect) {
                        if (onSelect != null) detectTapGestures { pos ->
                            val stepPx = with(density) { step.toPx() }
                            val top = with(density) { labelH.toPx() }
                            val col = (pos.x / stepPx).toInt()
                            val row = ((pos.y - top) / stepPx).toInt()
                            if (pos.y >= top && col in 0 until weeks && row in 0..6) {
                                val d = first.plusDays(col * 7L + row)
                                if (!d.isAfter(end)) onSelect(d)
                            }
                        }
                    }
            ) {
                val stepPx = step.toPx()
                val cellPx = cell.toPx()
                val top = labelH.toPx()
                val r = CornerRadius(3.dp.toPx())
                var lastMonth = -1
                for (w in 0 until weeks) {
                    val weekStart = first.plusWeeks(w.toLong())
                    // 월 라벨: 그 주에 1일이 들어있거나 첫 열일 때
                    val m = weekStart.plusDays(6).monthValue
                    if (m != lastMonth && (w == 0 || weekStart.plusDays(6).dayOfMonth <= 7)) {
                        // 첫 열 라벨은 바로 뒤(2열 안)에 다음 달이 시작하면 겹치므로 생략
                        val crowded = w == 0 && weeks > 2 && first.plusWeeks(2).plusDays(6).monthValue != m
                        if ((w < weeks - 1 || weeks == 1) && !crowded) {
                            drawText(measurer, "${m}월", Offset(w * stepPx, 0f), labelStyle)
                        }
                        lastMonth = m
                    }
                    for (d in 0..6) {
                        val date = weekStart.plusDays(d.toLong())
                        if (date.isAfter(end)) continue
                        val tl = Offset(w * stepPx, top + d * stepPx)
                        drawRoundRect(colors[level(date).coerceIn(0, 4)], tl, Size(cellPx, cellPx), r)
                        if (date == selected) {
                            drawRoundRect(outline, tl, Size(cellPx, cellPx), r, style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
        }
    }
}

/** 주/월/반년/년 목표용 기간 잔디 (최근 기간 n개) */
@Composable
fun PeriodStrip(goal: Goal, today: LocalDate, count: Int) {
    val base = goalColor(goal.colorIndex)
    val p: Cycle = goal.cycle
    val starts = buildList {
        var s = p.start(today)
        repeat(count) { add(s); s = p.prev(s) }
    }.reversed()
    val perRow = when (p) {
        Period.WEEKLY -> 10
        Period.MONTHLY -> 6
        else -> 6
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        starts.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { s ->
                    val lv = Store.periodLevel(goal, s)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(levelColor(lv, base))
                                .then(
                                    if (s == p.start(today)) Modifier.border(
                                        1.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(5.dp)
                                    ) else Modifier
                                )
                        )
                        Text(
                            p.shortLabel(s), fontSize = 9.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 0~4 단계 범례 */
@Composable
fun GrassLegend(base: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("적음", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        for (lv in 0..4) {
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(levelColor(lv, base))
            )
        }
        Spacer(Modifier.width(4.dp))
        Text("많음", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 날짜 표기 YYYY.MM.DD */
fun shortDate(d: LocalDate) = "%04d.%02d.%02d".format(d.year, d.monthValue, d.dayOfMonth)

/**
 * 날짜가 바뀌면(자정을 넘기거나, 며칠 뒤 앱을 다시 열거나 돌아왔을 때) onNewDay(오늘)을 부른다.
 * 마지막으로 본 날은 화면 상태에 저장돼, 앱이 정리됐다가 다시 열려도 비교할 수 있다.
 */
@Composable
fun FollowToday(onNewDay: (LocalDate) -> Unit) {
    var lastSeen by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val callback by rememberUpdatedState(onNewDay)
    fun check() {
        val now = LocalDate.now()
        if (now != lastSeen) {
            lastSeen = now
            callback(now)
        }
    }
    // 앱으로 돌아올 때마다 확인
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) check() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    // 켜 둔 채로 자정을 넘길 때
    LaunchedEffect(Unit) {
        check()
        while (true) {
            delay(30_000)
            check()
        }
    }
}
