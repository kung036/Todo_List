package com.example.todo.data

import java.time.DayOfWeek
import java.time.LocalDate

/** 반복 주기. 목표(습관)와 할 일 카테고리 모두 이 단위로 묶인다. */
enum class Period(val label: String, val unit: String, val taskLabel: String, val prevLabel: String) {
    DAILY("매일", "일", "오늘", "어제"),
    WEEKLY("매주", "주", "이번 주", "지난주"),
    MONTHLY("매월", "달", "이번 달", "지난달"),
    HALF_YEAR("반년", "반기", "이번 반기", "지난 반기"),
    YEARLY("매년", "년", "올해", "작년");

    /** d 가 속한 기간의 시작일 (주는 일요일 시작) */
    fun start(d: LocalDate): LocalDate = when (this) {
        DAILY -> d
        WEEKLY -> d.minusDays((d.dayOfWeek.value % 7).toLong())
        MONTHLY -> d.withDayOfMonth(1)
        HALF_YEAR -> LocalDate.of(d.year, if (d.monthValue <= 6) 1 else 7, 1)
        YEARLY -> LocalDate.of(d.year, 1, 1)
    }

    fun next(start: LocalDate): LocalDate = when (this) {
        DAILY -> start.plusDays(1)
        WEEKLY -> start.plusWeeks(1)
        MONTHLY -> start.plusMonths(1)
        HALF_YEAR -> start.plusMonths(6)
        YEARLY -> start.plusYears(1)
    }

    fun prev(start: LocalDate): LocalDate = when (this) {
        DAILY -> start.minusDays(1)
        WEEKLY -> start.minusWeeks(1)
        MONTHLY -> start.minusMonths(1)
        HALF_YEAR -> start.minusMonths(6)
        YEARLY -> start.minusYears(1)
    }

    fun end(d: LocalDate): LocalDate = next(start(d)).minusDays(1)

    fun rangeLabel(d: LocalDate): String {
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

    /** 잔디 칸 아래에 붙는 짧은 라벨 */
    fun shortLabel(start: LocalDate): String = when (this) {
        DAILY -> "${start.dayOfMonth}"
        WEEKLY -> "${start.monthValue}/${start.dayOfMonth}"
        MONTHLY -> "${start.monthValue}월"
        HALF_YEAR -> "${start.year % 100}${if (start.monthValue == 1) "상" else "하"}"
        YEARLY -> "${start.year}"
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
    return when {
        h > 0 && m > 0 -> "${h}시간 ${m}분"
        h > 0 -> "${h}시간"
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
    /** 카테고리 id. 0 = 없음 */
    val categoryId: Long = 0L,
    /** 매주/매월 N회. 0 이면 N회 방식이 아님 */
    val times: Int = 0,
) {
    val isChallenge: Boolean get() = type == GoalType.CHALLENGE

    val mode: ScheduleMode
        get() = when {
            isChallenge -> ScheduleMode.ALL
            period == Period.DAILY -> ScheduleMode.DAY
            period == Period.WEEKLY || period == Period.MONTHLY -> when {
                weekdays.isNotEmpty() -> ScheduleMode.WEEKDAYS
                times > 0 -> ScheduleMode.TIMES
                else -> ScheduleMode.TOTAL
            }
            else -> ScheduleMode.TOTAL
        }

    /** 하루 단위로 평가하는 목표인가 (매일, 요일 지정) */
    val isPerDay: Boolean get() = mode == ScheduleMode.DAY || mode == ScheduleMode.WEEKDAYS

    /** 기록 단위로 환산한 목표량 */
    val goalAmount: Long get() = if (type == GoalType.TIMER) target * 60 else target

    fun scheduledOn(d: LocalDate): Boolean =
        mode != ScheduleMode.WEEKDAYS || d.dayOfWeek.value in weekdays

    private val periodWord: String get() = if (period == Period.MONTHLY) "월" else "주"

    fun scheduleLabel(): String = when (mode) {
        ScheduleMode.ALL -> "챌린지"
        ScheduleMode.DAY -> "매일"
        ScheduleMode.WEEKDAYS -> "${period.label} " + sortedWeekdays().joinToString("·") { DayOfWeek.of(it).ko() }
        ScheduleMode.TIMES -> "$periodWord ${times}${if (type == GoalType.CHECK) "회" else "일"}"
        ScheduleMode.TOTAL -> period.label
    }

    /** 일요일부터 정렬 */
    fun sortedWeekdays(): List<Int> = weekdays.sortedBy { it % 7 }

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
            mode == ScheduleMode.TOTAL && period != Period.DAILY -> "합계 $base"
            else -> base
        }
    }
}
/**
 * 사용자가 관리하는 카테고리.
 * period 가 있으면 그 주기마다 할 일 목록이 새로 생긴다. 예) 매년: 연말정산, 건강검진
 * period 가 null 이면 기간 구분 없는 큰 목록이며, 목표도 이 카테고리에 담을 수 있다. 예) 건강, 회사
 */
data class TaskCategory(
    val id: Long,
    val name: String,
    val period: Period?,
    val colorIndex: Int = 0,
) {
    val isCustom: Boolean get() = period == null
    val periodLabel: String get() = period?.let { "${it.label} 반복" } ?: "주기 없음"
}

/** 주기 없는 카테고리의 할 일이 쓰는 고정 시작일 */
val NO_PERIOD: LocalDate = LocalDate.of(2000, 1, 1)

/** 일회성 할 일. 카테고리의 한 기간(start = 기간 시작일)에 속한다. */
data class Task(
    val id: Long,
    val title: String,
    val categoryId: Long,
    val start: LocalDate,
    val done: Boolean = false,
    val doneAt: LocalDate? = null,
)
