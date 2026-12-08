package com.example.todo.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.CustomCycle
import com.example.todo.data.CustomKind
import com.example.todo.data.LAST_DAY
import com.example.todo.data.Period
import com.example.todo.data.ko
import java.time.LocalDate
import java.time.MonthDay

/** 커스텀 반복 입력 상태 */
class CustomCycleForm(initial: CustomCycle?) {
    var kind by mutableStateOf(initial?.kind ?: CustomKind.INTERVAL)
    var every by mutableIntStateOf(initial?.every ?: 2)
    var unit by mutableStateOf(initial?.unitPeriod ?: Period.WEEKLY)
    var anchor by mutableStateOf(initial?.anchor ?: LocalDate.now())
    var monthDays by mutableStateOf(initial?.monthDays ?: setOf(1))
    var yearDates by mutableStateOf(initial?.yearDates ?: listOf(MonthDay.from(LocalDate.now())))

    fun build() = CustomCycle(kind, every, unit, anchor, monthDays, yearDates)
}

private fun unitWord(p: Period) = when (p) {
    Period.DAILY -> "일"
    Period.WEEKLY -> "주"
    Period.MONTHLY -> "개월"
    else -> "년"
}

private fun kindLabel(k: CustomKind) = when (k) {
    CustomKind.INTERVAL -> "N마다"
    CustomKind.MONTH_DAYS -> "매월 날짜"
    CustomKind.YEAR_DATES -> "매년 날짜"
}

private fun showDatePicker(context: android.content.Context, init: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(context, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) }, init.year, init.monthValue - 1, init.dayOfMonth).show()
}

/** 커스텀 반복 편집기: N마다 / 매월 날짜 / 매년 날짜 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomCycleEditor(form: CustomCycleForm, color: Color) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChipRow(CustomKind.entries, form.kind, ::kindLabel, { form.kind = it }, color = color)

        when (form.kind) {
            CustomKind.INTERVAL -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SquareButton("−", filled = false, color = color, size = 36) { form.every = (form.every - 1).coerceAtLeast(1) }
                    Text(
                        "${form.every}", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    SquareButton("+", filled = false, color = color, size = 36) { form.every = (form.every + 1).coerceAtMost(99) }
                    Spacer(Modifier.width(12.dp))
                    ChipRow(
                        CustomCycle.INTERVAL_UNITS, form.unit, { unitWord(it) }, { form.unit = it },
                        modifier = Modifier.weight(1f), color = color,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val a = form.anchor
                    Text(
                        "시작일  ${a.year}.${a.monthValue}.${a.dayOfMonth} (${a.dayOfWeek.ko()})",
                        modifier = Modifier.weight(1f), color = muted,
                    )
                    TextButton(onClick = { showDatePicker(context, form.anchor) { form.anchor = it } }) { Text("변경") }
                }
            }
            CustomKind.MONTH_DAYS -> {
                ((1..31).toList() + LAST_DAY).chunked(7).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { d ->
                            val on = d in form.monthDays
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .background(if (on) color else MaterialTheme.colorScheme.surface)
                                    .border(1.dp, if (on) color else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { form.monthDays = if (on) form.monthDays - d else form.monthDays + d },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (d == LAST_DAY) "말일" else "$d",
                                    fontSize = if (d == LAST_DAY) 11.sp else 13.sp,
                                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text("29~31일이 없는 달에는 그 달 말일로 계산해요.", fontSize = 12.sp, color = muted)
            }
            CustomKind.YEAR_DATES -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    form.yearDates.sorted().forEach { md ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(color.copy(alpha = 0.15f))
                                .clickable { form.yearDates = form.yearDates - md }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${md.monthValue}월 ${md.dayOfMonth}일", color = color, fontWeight = FontWeight.SemiBold)
                            Text("  ×", color = color)
                        }
                    }
                    Text(
                        "+ 날짜 추가",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                            .clickable {
                                showDatePicker(context, LocalDate.now()) { d ->
                                    val md = MonthDay.from(d)
                                    if (md !in form.yearDates) form.yearDates = form.yearDates + md
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text("연도는 무시하고 월·일만 써요. 날짜를 누르면 빠져요.", fontSize = 12.sp, color = muted)
            }
        }

        val c = form.build()
        if (!c.isValid) {
            Text("날짜를 하나 이상 골라 주세요.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        } else {
            // 다가오는 회차 3개 미리보기
            val today = LocalDate.now()
            var s = c.start(today)
            val upcoming = buildList {
                repeat(3) { add(s); s = c.next(s) }
            }
            Text(
                "${c.label} · 회차 시작: " + upcoming.joinToString(", ") { "${it.monthValue}/${it.dayOfMonth}" },
                fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
