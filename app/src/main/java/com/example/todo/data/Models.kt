package com.example.todo.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit

/**
 * 반복 주기의 공통 동작. 기본 주기(Period)와 사용자 커스텀 주기(CustomCycle)가 구현한다.
 * 하나의 '기간'은 start(d) 부터 next(start) 전날까지.
 */
interface Cycle {
    val label: String
    /** 연속 기록 단위 (예: 일, 주, 회) */
    val unit: String
    /** 현재 기간을 부르는 말 (예: 이번 주) */
    val taskLabel: String
    /** 직전 기간을 부르는 말 (예: 지난주) */
    val prevLabel: String
    fun start(d: LocalDate): LocalDate
    fun next(start: LocalDate): LocalDate
    fun prev(start: LocalDate): LocalDate
    fun end(d: LocalDate): LocalDate = next(start(d)).minusDays(1)
    fun rangeLabel(d: LocalDate): String
    /** 잔디 칸 아래에 붙는 짧은 라벨 */
    fun shortLabel(start: LocalDate): String
}

/** 기본 반복 주기 */
enum class Period(
    override val label: String,
    override val unit: String,
    override val taskLabel: String,
    override val prevLabel: String,
) : Cycle {
    DAILY("매일", "일", "오늘", "어제"),
    WEEKLY("매주", "주", "이번 주", "지난주"),
    MONTHLY("매월", "달", "이번 달", "지난달"),
    HALF_YEAR("반년", "반기", "이번 반기", "지난 반기"),
    YEARLY("매년", "년", "올해", "작년");

    /** d 가 속한 기간의 시작일 (주는 설정의 시작 요일부터) */
    override fun start(d: LocalDate): LocalDate = when (this) {
        DAILY -> d
        WEEKLY -> d.minusDays(WeekStart.offset(d.dayOfWeek).toLong())
        MONTHLY -> d.withDayOfMonth(1)
        HALF_YEAR -> LocalDate.of(d.year, if (d.monthValue <= 6) 1 else 7, 1)
        YEARLY -> LocalDate.of(d.year, 1, 1)
    }

    override fun next(start: LocalDate): LocalDate = when (this) {
        DAILY -> start.plusDays(1)
        WEEKLY -> start.plusWeeks(1)
        MONTHLY -> start.plusMonths(1)
        HALF_YEAR -> start.plusMonths(6)
        YEARLY -> start.plusYears(1)
    }

    override fun prev(start: LocalDate): LocalDate = when (this) {
        DAILY -> start.minusDays(1)
        WEEKLY -> start.minusWeeks(1)
        MONTHLY -> start.minusMonths(1)
        HALF_YEAR -> start.minusMonths(6)
        YEARLY -> start.minusYears(1)
    }

    override fun rangeLabel(d: LocalDate): String {
        val s = start(d)
        return when (this) {
            DAILY -> "${s.monthValue}월 ${s.dayOfMonth}일 (${s.dayOfWeek.ko()})"
            WEEKLY -> {
                val e = end(d)
                "${s.monthValue}/${s.dayOfMonth} ~ ${e.monthValue}/${e.dayOfMonth}"
            }
            MONTHLY -> "${s.year}년 ${s.monthValue}월"
            HALF_YEAR -> "${s.year}년 ${if (s.monthValue == 1) "상반기" else "하반기"}"
            YEARLY -> "${s.year}년"
        }
    }

    override fun shortLabel(start: LocalDate): String = when (this) {
        DAILY -> "${start.dayOfMonth}"
        WEEKLY -> "${start.monthValue}/${start.dayOfMonth}"
        MONTHLY -> "${start.monthValue}월"
        HALF_YEAR -> "${start.year % 100}${if (start.monthValue == 1) "상" else "하"}"
        YEARLY -> "${start.year}"
    }
}

/** 커스텀 반복 종류 */
enum class CustomKind { INTERVAL, MONTH_DAYS, YEAR_DATES }

/** 매월 날짜에서 '말일'을 나타내는 값 */
const val LAST_DAY = 32

/**
 * 사용자 커스텀 반복.
 * - INTERVAL: anchor 부터 every 개의 unit(DAILY/WEEKLY/MONTHLY/YEARLY)마다. 예) 2주마다, 3개월마다
 * - MONTH_DAYS: 매월 지정 날짜 (LAST_DAY = 말일, 31일처럼 없는 날은 그 달 말일)
 * - YEAR_DATES: 매년 지정 날짜 (2/29 는 평년에 2/28)
 * MONTH_DAYS / YEAR_DATES 의 기간은 '지정한 날 ~ 다음 지정일 전날'.
 */
data class CustomCycle(
    val kind: CustomKind,
    val every: Int = 1,
    val unitPeriod: Period = Period.WEEKLY,
    val anchor: LocalDate = LocalDate.now(),
    val monthDays: Set<Int> = emptySet(),
    val yearDates: List<MonthDay> = emptyList(),
) : Cycle {

    private val unitWord: String
        get() = when (unitPeriod) {
            Period.DAILY -> "일"
            Period.WEEKLY -> "주"
            Period.MONTHLY -> "개월"
            else -> "년"
        }

    override val label: String
        get() = when (kind) {
            CustomKind.INTERVAL -> "${every}${unitWord}마다"
            CustomKind.MONTH_DAYS -> "매월 " + monthDays.sorted().joinToString("·") { if (it == LAST_DAY) "말일" else "${it}일" }
            CustomKind.YEAR_DATES -> "매년 " + yearDates.sorted().joinToString("·") { "${it.monthValue}/${it.dayOfMonth}" }
        }
    override val unit: String get() = "회"
    override val taskLabel: String get() = "이번 회차"
    override val prevLabel: String get() = "지난 회차"

    val isValid: Boolean
        get() = when (kind) {
            CustomKind.INTERVAL -> every >= 1 && unitPeriod in INTERVAL_UNITS
            CustomKind.MONTH_DAYS -> monthDays.isNotEmpty()
            CustomKind.YEAR_DATES -> yearDates.isNotEmpty()
        }

    /** 그 날이 지정일인가 (날짜 지정형에서만 의미 있음) */
    fun matches(d: LocalDate): Boolean = kind != CustomKind.INTERVAL && start(d) == d

    private fun monthOccurrences(year: Int, month: Int): List<LocalDate> {
        val first = LocalDate.of(year, month, 1)
        val len = first.lengthOfMonth()
        return monthDays.map { first.withDayOfMonth(if (it == LAST_DAY) len else it.coerceAtMost(len)) }
            .distinct().sorted()
    }

    private fun yearOccurrences(year: Int): List<LocalDate> =
        yearDates.map { md -> md.atYear(year) }.distinct().sorted()

    private fun unitsBetween(from: LocalDate, to: LocalDate): Long = when (unitPeriod) {
        Period.DAILY -> ChronoUnit.DAYS.between(from, to)
        Period.WEEKLY -> Math.floorDiv(ChronoUnit.DAYS.between(from, to), 7L)
        Period.MONTHLY -> (to.year * 12L + to.monthValue) - (from.year * 12L + from.monthValue)
        else -> (to.year - from.year).toLong()
    }

    private fun plusUnits(d: LocalDate, n: Long): LocalDate = when (unitPeriod) {
        Period.DAILY -> d.plusDays(n)
        Period.WEEKLY -> d.plusWeeks(n)
        Period.MONTHLY -> d.plusMonths(n)
        else -> d.plusYears(n)
    }

    override fun start(d: LocalDate): LocalDate = if (!isValid) d else when (kind) {
        CustomKind.INTERVAL -> {
            val a0 = unitPeriod.start(anchor)
            val k = Math.floorDiv(unitsBetween(a0, unitPeriod.start(d)), every.toLong())
            plusUnits(a0, k * every)
        }
        CustomKind.MONTH_DAYS -> {
            var ym = d.withDayOfMonth(1)
            var found: LocalDate? = monthOccurrences(ym.year, ym.monthValue).lastOrNull { !it.isAfter(d) }
            while (found == null) {
                ym = ym.minusMonths(1)
                found = monthOccurrences(ym.year, ym.monthValue).lastOrNull()
            }
            found
        }
        CustomKind.YEAR_DATES ->
            yearOccurrences(d.year).lastOrNull { !it.isAfter(d) } ?: yearOccurrences(d.year - 1).last()
    }

    override fun next(start: LocalDate): LocalDate = if (!isValid) start.plusDays(1) else when (kind) {
        CustomKind.INTERVAL -> plusUnits(start, every.toLong())
        CustomKind.MONTH_DAYS -> {
            var ym = start.withDayOfMonth(1)
            var found: LocalDate? = monthOccurrences(ym.year, ym.monthValue).firstOrNull { it.isAfter(start) }
            while (found == null) {
                ym = ym.plusMonths(1)
                found = monthOccurrences(ym.year, ym.monthValue).firstOrNull()
            }
            found
        }
        CustomKind.YEAR_DATES ->
            yearOccurrences(start.year).firstOrNull { it.isAfter(start) } ?: yearOccurrences(start.year + 1).first()
    }

    override fun prev(start: LocalDate): LocalDate = if (!isValid) start.minusDays(1) else when (kind) {
        CustomKind.INTERVAL -> plusUnits(start, -every.toLong())
        else -> start(start.minusDays(1))
    }

    override fun rangeLabel(d: LocalDate): String {
        val s = start(d)
        val e = end(d)
        fun fmt(x: LocalDate) = if (x.year == LocalDate.now().year) "${x.monthValue}/${x.dayOfMonth}" else "${x.year}.${x.monthValue}.${x.dayOfMonth}"
        return if (s == e) "${s.monthValue}월 ${s.dayOfMonth}일" else "${fmt(s)} ~ ${fmt(e)}"
    }

    override fun shortLabel(start: LocalDate): String = "${start.monthValue}/${start.dayOfMonth}"

    companion object {
        val INTERVAL_UNITS = listOf(Period.DAILY, Period.WEEKLY, Period.MONTHLY, Period.YEARLY)
    }
}
fun DayOfWeek.ko(): String = "월화수목금토일"[value - 1].toString()

enum class GoalType(val label: String, val desc: String, val example: String, val emoji: String) {
    CHECK("완료 체크", "했는지 안 했는지 체크", "예) 약 먹기", "✅"),
    TIMER("시간 타이머", "정한 시간만큼 했는지 측정", "예) 30분 산책, 1시간 영어 공부", "⏱️"),
    COUNT("횟수 카운트", "정해진 횟수를 카운트", "예) 물 8잔 마시기", "🔢"),
    VALUE("목표치 달성", "기간마다 채울 목표치를 정해 도전", "예) 10,000보 걷기", "📈"),
    CHALLENGE("챌린지", "날짜와 상관없이 누적 목표에 도전", "예) 100만원 모으기, 10kg 감량", "🏁"),
}

fun fmtNum(v: Long): String = String.format("%,d", v)

fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return when {
        h > 0 && m > 0 -> "${h}시간 ${m}분"
        h > 0 -> "${h}시간"
        // 1시간 미만은 초까지 (소수점으로 초를 입력할 수 있으므로)
        m > 0 && s > 0 -> "${m}분 ${s}초"
        m > 0 -> "${m}분"
        else -> "${sec}초"
    }
}

fun formatClock(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** 목표를 언제/얼마나 하는지 */
enum class ScheduleMode {
    /** 매일: 하루 단위로 평가 */
    DAY,
    /** 매주/매월 + 요일 지정: 지정한 요일마다 하루 단위로 평가 */
    WEEKDAYS,
    /** 매주/매월 N회: 하루 목표를 채운 날이 기간 안에 N일 이상 */
    TIMES,
    /** 기간 합계: 기간 동안의 기록 합이 목표 이상 (반년/매년, 또는 매주/매월 합계) */
    TOTAL,
    /** 커스텀 날짜 지정(매월/매년 날짜): 지정일마다 하루 단위로 평가 */
    DATES,
    /** 챌린지: 날짜 무관 전체 누적 */
    ALL,
}

/**
 * 목표.
 * target: 하루(또는 TOTAL/ALL 이면 기간·전체) 목표량. CHECK=1, TIMER=분, COUNT=회, VALUE/CHALLENGE=수치.
 * 기록은 TIMER 만 초 단위, 나머지는 target 과 같은 단위.
 */
data class Goal(
    val id: Long,
    val title: String,
    val colorIndex: Int,
    val icon: String,
    val type: GoalType = GoalType.CHECK,
    val period: Period = Period.DAILY,
    val target: Long = 1,
    val unit: String = "",
    /** 매주/매월 요일 지정. DayOfWeek.value(1=월 … 7=일) */
    val weekdays: Set<Int> = emptySet(),
    val createdAt: LocalDate = LocalDate.now(),
    /** 직접 만든 카테고리 id. 0 = 없음 */
    val categoryId: Long = 0L,
    /** 매주/매월(또는 N마다) N회. 0 이면 N회 방식이 아님 */
    val times: Int = 0,
    /** 커스텀 반복. null 이면 period(기본 주기) 사용 */
    val custom: CustomCycle? = null,
    /** 카테고리가 있어도 색·아이콘을 직접 정함 (카테고리 수정에 따라가지 않음) */
    val ownStyle: Boolean = false,
    /** 타이머: 목표 시간이 되어도 멈추지 않고 계속 잰다 (기본은 멈춤) */
    val keepRunning: Boolean = false,
) {
    /** 실제로 쓰는 반복 주기 */
    val cycle: Cycle get() = custom ?: period
    val isChallenge: Boolean get() = type == GoalType.CHALLENGE

    val mode: ScheduleMode
        get() = when {
            isChallenge -> ScheduleMode.ALL
            custom != null -> when {
                custom.kind != CustomKind.INTERVAL -> ScheduleMode.DATES
                times > 0 -> ScheduleMode.TIMES
                else -> ScheduleMode.TOTAL
            }
            period == Period.DAILY -> ScheduleMode.DAY
            period == Period.WEEKLY || period == Period.MONTHLY -> when {
                weekdays.isNotEmpty() -> ScheduleMode.WEEKDAYS
                times > 0 -> ScheduleMode.TIMES
                else -> ScheduleMode.TOTAL
            }
            else -> ScheduleMode.TOTAL
        }

    /** 하루 단위로 평가하는 목표인가 (매일, 요일 지정) */
    val isPerDay: Boolean get() = mode == ScheduleMode.DAY || mode == ScheduleMode.WEEKDAYS || mode == ScheduleMode.DATES

    /** 기록 단위로 환산한 목표량 */
    val goalAmount: Long get() = if (type == GoalType.TIMER) target * 60 else target

    fun scheduledOn(d: LocalDate): Boolean = when (mode) {
        ScheduleMode.WEEKDAYS -> d.dayOfWeek.value in weekdays
        ScheduleMode.DATES -> custom?.matches(d) == true
        else -> true
    }

    private val periodWord: String
        get() = when {
            custom != null -> custom.label
            period == Period.MONTHLY -> "월"
            else -> "주"
        }

    fun scheduleLabel(): String = when (mode) {
        ScheduleMode.ALL -> "챌린지"
        ScheduleMode.DAY -> "매일"
        ScheduleMode.WEEKDAYS -> "${period.label} " + sortedWeekdays().joinToString("·") { DayOfWeek.of(it).ko() }
        ScheduleMode.TIMES -> "$periodWord ${times}${if (type == GoalType.CHECK) "회" else "일"}"
        ScheduleMode.TOTAL -> cycle.label
        ScheduleMode.DATES -> cycle.label
    }

    /** 일요일부터 정렬 */
    fun sortedWeekdays(): List<Int> = weekdays.sortedBy { WeekStart.offset(DayOfWeek.of(it)) }

    /** 기록값 표시 */
    fun fmt(v: Long): String = when (type) {
        GoalType.CHECK -> if (v > 0) "완료" else "미완료"
        GoalType.TIMER -> formatDuration(v)
        GoalType.COUNT -> "${v}회"
        GoalType.VALUE, GoalType.CHALLENGE -> "${fmtNum(v)}$unit"
    }

    fun targetLabel(): String {
        val base = when (type) {
            GoalType.CHECK -> "완료 체크"
            GoalType.TIMER -> formatDuration(target * 60)
            GoalType.COUNT -> "${target}회"
            GoalType.VALUE -> "${fmtNum(target)}$unit"
            GoalType.CHALLENGE -> "누적 ${fmtNum(target)}$unit"
        }
        return when {
            type == GoalType.CHECK || type == GoalType.CHALLENGE -> base
            mode == ScheduleMode.TIMES -> "하루 $base"
            mode == ScheduleMode.TOTAL -> "합계 $base"
            else -> base
        }
    }
}
/**
 * 목표 카테고리.
 * - 기본 카테고리(builtin, period 있음): 매일~매년. 그 반복 주기의 목표 묶음이며 색상·순서·숨기기만 바꿀 수 있다.
 * - 직접 만든 카테고리(period 없음): 건강·공부처럼 목표를 담는 묶음. 목표는 이 중 하나에 속할 수 있다.
 * 목표 탭의 칩·묶음 순서와 숨김은 이 목록을 따른다. 할 일과는 관계없다.
 */
data class Category(
    val id: Long,
    val name: String,
    /** 기본 카테고리의 반복 주기. 직접 만든 카테고리는 null */
    val period: Period?,
    val colorIndex: Int = 0,
    val builtin: Boolean = false,
    /** 숨김: 목표 탭에서 카테고리와 그 목표를 보이지 않게 함 */
    val hidden: Boolean = false,
    /** 아이콘 키 (목표 아이콘과 같은 목록). 빈 문자열 = 아이콘 없음 */
    val icon: String = "",
)

/**
 * 할 일: 특정 날짜에 한 번 하면 끝나는 일. 상위·하위 2단계.
 * 하위 할 일이 있는 상위 할 일은 하위를 모두 끝내면 자동으로 완료된다.
 * 목록 순서는 Store.tasks 안의 순서를 따른다.
 */
data class Task(
    val id: Long,
    val title: String,
    val date: LocalDate,
    val done: Boolean = false,
    val doneAt: LocalDate? = null,
    /** 상위 할 일 id. 0 = 상위 할 일 */
    val parentId: Long = 0L,
    /** 처음 만든 날. 가져오기로 복사해도 유지 */
    val createdAt: LocalDate = date,
    /** 이전 날짜에서 가져온 할 일인가 */
    val imported: Boolean = false,
    /** 가져오기로 복사한 경우 맨 처음 원본의 id. 0 = 원본 */
    val originId: Long = 0L,
    /** 더는 안 할 일: 가져오기 후보에서 뺌 (원래 날짜의 기록은 그대로) */
    val dropped: Boolean = false,
    /** 글자 색 (GoalColors 인덱스, -1 = 기본) */
    val textColor: Int = -1,
    /** 형광펜 (TaskHighlights 인덱스, -1 = 없음) */
    val highlight: Int = -1,
    val bold: Boolean = false,
) {
    val isTop: Boolean get() = parentId == 0L
    /** 가져오기로 이어진 같은 할 일들이 공유하는 키 */
    val rootId: Long get() = if (originId != 0L) originId else id
}

/** 화면 모드. 기본은 휴대폰 설정을 따른다 */
enum class ThemeMode(val label: String, val desc: String) {
    SYSTEM("시스템 설정 따르기", "휴대폰의 다크 모드 설정에 맞춰요"),
    LIGHT("라이트 모드", "항상 밝은 화면"),
    DARK("다크 모드", "항상 어두운 화면"),
}

/** 한 주의 시작 요일 (설정). 화면에서 읽으면 바뀔 때 다시 그려진다 */
object WeekStart {
    var monday by androidx.compose.runtime.mutableStateOf(true)

    /** 주 시작일로부터 며칠째인가 (0~6) */
    fun offset(d: DayOfWeek): Int = if (monday) d.value - 1 else d.value % 7

    /** 주 시작부터 차례대로 7개 요일 */
    fun days(): List<DayOfWeek> = (0..6).map { if (monday) DayOfWeek.of(it + 1) else DayOfWeek.of(if (it == 0) 7 else it) }
}
