package com.example.todo

import com.example.todo.data.CustomCycle
import com.example.todo.data.CustomKind
import com.example.todo.data.LAST_DAY
import com.example.todo.data.Period
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay

class CustomCycleTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun 격주_시작일_기준() {
        // 2026-12-08(화) 시작 -> 그 주 일요일 12-06 부터 2주 단위
        val c = CustomCycle(CustomKind.INTERVAL, every = 2, unitPeriod = Period.WEEKLY, anchor = d("2026-12-08"))
        assertEquals(d("2026-12-06"), c.start(d("2026-12-19")))
        assertEquals(d("2026-12-20"), c.start(d("2026-12-20")))
        assertEquals(d("2026-12-20"), c.next(d("2026-12-06")))
        assertEquals(d("2026-11-22"), c.prev(d("2026-12-06")))
        assertEquals(d("2026-11-22"), c.start(d("2026-11-30"))) // 시작일 이전도 계산
        assertEquals("2주마다", c.label)
    }

    @Test
    fun 사흘마다() {
        val c = CustomCycle(CustomKind.INTERVAL, every = 3, unitPeriod = Period.DAILY, anchor = d("2026-12-01"))
        assertEquals(d("2026-12-04"), c.start(d("2026-12-05")))
        assertEquals(d("2026-12-06"), c.end(d("2026-12-05")))
        assertEquals(d("2026-11-28"), c.start(d("2026-11-30")))
    }

    @Test
    fun 분기_3개월마다() {
        val c = CustomCycle(CustomKind.INTERVAL, every = 3, unitPeriod = Period.MONTHLY, anchor = d("2026-01-15"))
        assertEquals(d("2026-04-01"), c.start(d("2026-05-03")))
        assertEquals(d("2026-06-30"), c.end(d("2026-05-03")))
    }

    @Test
    fun 매월_1일_15일_말일() {
        val c = CustomCycle(CustomKind.MONTH_DAYS, monthDays = setOf(1, 15, LAST_DAY))
        assertEquals(d("2026-02-15"), c.start(d("2026-02-20")))
        assertEquals(d("2026-02-28"), c.next(d("2026-02-15")))
        assertEquals(d("2026-03-01"), c.next(d("2026-02-28")))
        assertEquals(d("2026-02-28"), c.prev(d("2026-03-01")))
        assertTrue(c.matches(d("2026-02-28")))
        assertFalse(c.matches(d("2026-02-27")))
        assertEquals("매월 1일·15일·말일", c.label)
    }

    @Test
    fun 매월_31일은_짧은달에_말일() {
        val c = CustomCycle(CustomKind.MONTH_DAYS, monthDays = setOf(31))
        assertEquals(d("2026-02-28"), c.next(d("2026-01-31")))
        assertEquals(d("2026-01-31"), c.start(d("2026-02-27")))
    }

    @Test
    fun 매년_날짜_해넘김() {
        val c = CustomCycle(CustomKind.YEAR_DATES, yearDates = listOf(MonthDay.of(12, 25), MonthDay.of(5, 31)))
        assertEquals(d("2026-05-31"), c.start(d("2026-12-08")))
        assertEquals(d("2026-12-25"), c.next(d("2026-05-31")))
        assertEquals(d("2025-12-25"), c.start(d("2026-01-10")))
        assertEquals(d("2027-05-31"), c.next(d("2026-12-25")))
        assertEquals("매년 5/31·12/25", c.label)
    }

    @Test
    fun 윤일은_평년에_2월28일() {
        val c = CustomCycle(CustomKind.YEAR_DATES, yearDates = listOf(MonthDay.of(2, 29)))
        assertTrue(c.matches(d("2027-02-28")))
        assertTrue(c.matches(d("2028-02-29")))
    }

    @Test
    fun 날짜를_안_고르면_예외없이_하루단위() {
        val c = CustomCycle(CustomKind.MONTH_DAYS, monthDays = emptySet())
        assertFalse(c.isValid)
        assertEquals(d("2026-12-08"), c.start(d("2026-12-08")))
    }

    @Test
    fun 기본_주기는_그대로() {
        assertEquals(d("2026-12-06"), Period.WEEKLY.start(d("2026-12-08")))
        assertEquals(d("2026-07-01"), Period.HALF_YEAR.start(d("2026-12-08")))
    }
}
