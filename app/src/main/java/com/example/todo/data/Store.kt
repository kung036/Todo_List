package com.example.todo.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.MonthDay

/**
 * 앱 전체 상태 + JSON 파일 저장소.
 * 기록: 목표id -> (날짜 -> 그날 기록량). 내부 맵은 불변이며 변경 시 통째로 교체한다.
 * 주/월/반년/년 진행도는 기간 안의 날짜별 기록을 합산, 챌린지는 전체 합산.
 */
object Store {
    private var file: File? = null
    private var appContext: Context? = null
    private var lastId = 0L

    val goals = mutableStateListOf<Goal>()
    val tasks = mutableStateListOf<Task>()
    val categories = mutableStateListOf<Category>()
    private val records = mutableStateMapOf<Long, Map<LocalDate, Long>>()

    // 실행 중인 타이머 (하나만)
    /** 한 주의 시작 요일 (기본 월요일) */
    fun setWeekStartMonday(on: Boolean) {
        if (WeekStart.monday == on) return
        WeekStart.monday = on
        save()
    }

    /** 화면 모드 (설정) */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM); private set

    fun setTheme(m: ThemeMode) {
        if (themeMode == m) return
        themeMode = m
        save()
    }

    /** 알림창에 오늘 목표·할 일 표시 (설정) */
    var todayNotif by mutableStateOf(true); private set

    fun setTodayNotification(on: Boolean) {
        if (todayNotif == on) return
        todayNotif = on
        save()
    }

    var runningGoalId by mutableLongStateOf(0L); private set
    private var runningSince = 0L
    private var runningDate: LocalDate = LocalDate.now()
    /** 알림창에서 멈춘 타이머: 알림이 남아 있어 다시 재생할 수 있다 (0 = 없음) */
    var pausedGoalId by mutableLongStateOf(0L); private set
    private var pausedDate: LocalDate = LocalDate.now()

    // 잔디 계산 캐시: 데이터가 바뀔 때마다 version 증가 -> 다음 조회 때 한 번만 재계산
    private var version by mutableIntStateOf(0)
    private var cacheVersion = -1
    private var scoreCache: Map<LocalDate, Int> = emptyMap()

    fun init(context: Context) {
        if (file != null) return
        appContext = context.applicationContext
        file = File(context.filesDir, "todo_data.json")
        load()
        if (ensureDefaultCategories() || migratedOnLoad) save()
        refreshTimerNotification()
    }

    /** 불러오면서 기본 카테고리를 지정·추가해 다시 저장해야 하는가 */
    private var migratedOnLoad = false

    /**
     * 기본 카테고리(매일~매년)가 항상 하나씩 있도록 한다.
     * 예전 데이터는 이름·주기가 기본값 그대로인 카테고리를 기본으로 지정하고, 없으면 새로 만든다.
     * @return 바뀐 게 있으면 true
     */
    private fun ensureDefaultCategories(): Boolean {
        var changed = false
        Period.entries.forEach { p ->
            if (categories.any { it.builtin && it.period == p }) return@forEach
            categories.add(Category(newId(), p.label, p, p.ordinal, builtin = true))
            changed = true
        }
        return changed
    }

    private fun newId(): Long {
        val now = System.currentTimeMillis()
        lastId = if (now > lastId) now else lastId + 1
        return lastId
    }

    // ================= 목표 =================

    fun goal(id: Long): Goal? = goals.firstOrNull { it.id == id }

    fun saveGoal(g: Goal): Goal {
        val goal = styledByCategory(if (g.id == 0L) g.copy(id = newId()) else g)
        val idx = goals.indexOfFirst { it.id == goal.id }
        if (idx >= 0) goals[idx] = goal else goals.add(goal)
        save()
        return goal
    }

    fun deleteGoal(id: Long) {
        if (runningGoalId == id) runningGoalId = 0L
        if (pausedGoalId == id) pausedGoalId = 0L
        goals.removeAll { it.id == id }
        records.remove(id)
        save()
    }

    fun countOn(goalId: Long, d: LocalDate): Long = records[goalId]?.get(d) ?: 0L

    /** 하루 목표를 채운 날인가 */
    fun dayDone(g: Goal, d: LocalDate): Boolean = countOn(g.id, d) >= g.goalAmount

    private fun sumIn(g: Goal, s: LocalDate, e: LocalDate): Long {
        var sum = 0L
        for ((day, v) in records[g.id].orEmpty()) if (!day.isBefore(s) && !day.isAfter(e)) sum += v
        return sum
    }

    private fun doneDaysIn(g: Goal, s: LocalDate, e: LocalDate): Long =
        records[g.id].orEmpty().count { (day, v) -> !day.isBefore(s) && !day.isAfter(e) && v >= g.goalAmount }.toLong()

    /** 오늘 할 몫을 끝냈는가. 주 N회처럼 하루 목표가 있는 목표는 그날 하루 목표를 채우면 끝 */
    fun doneToday(g: Goal, d: LocalDate): Boolean =
        isDone(g, d) || (g.mode == ScheduleMode.TIMES && dayDone(g, d))

    /**
     * 주 N회 + 횟수·시간 목표의 진행 바 비율: 기간 동안 날마다 채운 양(하루 목표까지만) / (N × 하루 목표).
     * 예) 주 2회·하루 10회에 오늘 5회 → 5 / 20 = 25%. extraOnD: d 날에 더할 아직 저장 안 된 양(도는 타이머)
     */
    fun timesFill(g: Goal, d: LocalDate, extraOnD: Long = 0L): Float {
        val s = g.cycle.start(d)
        val e = g.cycle.end(d)
        val days = records[g.id].orEmpty().filterKeys { !it.isBefore(s) && !it.isAfter(e) }.toMutableMap()
        if (extraOnD > 0) days[d] = (days[d] ?: 0L) + extraOnD
        val filled = days.values.sumOf { minOf(it, g.goalAmount) }
        val total = g.times.toLong() * g.goalAmount
        return if (total <= 0) 0f else (filled.toFloat() / total).coerceIn(0f, 1f)
    }

    /**
     * d 기준 진행도. periodTarget 과 짝을 이룬다.
     * 하루 단위: 그날 기록 / N회: 하루 목표를 채운 날 수 / 합계: 기간 합 / 챌린지: 전체 합
     */
    fun progress(g: Goal, d: LocalDate): Long = when (g.mode) {
        ScheduleMode.DAY, ScheduleMode.WEEKDAYS, ScheduleMode.DATES -> countOn(g.id, d)
        ScheduleMode.TIMES -> doneDaysIn(g, g.cycle.start(d), g.cycle.end(d))
        ScheduleMode.TOTAL -> sumIn(g, g.cycle.start(d), g.cycle.end(d))
        ScheduleMode.ALL -> records[g.id].orEmpty().values.sum()
    }

    fun periodTarget(g: Goal): Long = if (g.mode == ScheduleMode.TIMES) g.times.toLong() else g.goalAmount

    fun isDone(g: Goal, d: LocalDate): Boolean = progress(g, d) >= periodTarget(g)

    /** 진행도 표시 문구 */
    fun progressLabel(g: Goal, d: LocalDate): String {
        val p = progress(g, d)
        return if (g.mode == ScheduleMode.TIMES) {
            val word = g.cycle.taskLabel
            val today = if (g.type == GoalType.CHECK) "" else "오늘 ${g.fmt(countOn(g.id, d))} · "
            "$today$word $p/${g.times}${if (g.type == GoalType.CHECK) "회" else "일"}"
        } else g.fmt(p)
    }

    private fun setAmount(id: Long, d: LocalDate, v: Long) {
        val m = records[id].orEmpty().toMutableMap()
        if (v <= 0) m.remove(d) else m[d] = v
        if (m.isEmpty()) records.remove(id) else records[id] = m
    }

    /** 완료 체크: 토글 / 횟수 카운트: +1 */
    fun tap(g: Goal, d: LocalDate) {
        val total = g.mode == ScheduleMode.TOTAL || g.mode == ScheduleMode.ALL
        when (g.type) {
            GoalType.CHECK ->
                if (total) { if (isDone(g, d)) clearPeriod(g, d) else setAmount(g.id, d, 1) }
                else setAmount(g.id, d, if (dayDone(g, d)) 0 else 1)
            else -> {
                val canAdd = if (total) progress(g, d) < g.goalAmount else countOn(g.id, d) < g.goalAmount
                if (canAdd) setAmount(g.id, d, countOn(g.id, d) + 1)
            }
        }
        save()
    }

    /** 횟수 -1. 선택한 날 기록이 우선, 합계 방식이면 같은 기간의 가장 최근 기록에서 뺀다. */
    fun minus(g: Goal, d: LocalDate) {
        val target = if (countOn(g.id, d) > 0) d
        else if (g.mode == ScheduleMode.TOTAL) records[g.id].orEmpty().keys
            .filter { !it.isBefore(g.cycle.start(d)) && !it.isAfter(g.cycle.end(d)) }
            .maxOrNull()
        else null
        target ?: return
        setAmount(g.id, target, countOn(g.id, target) - 1)
        save()
    }

    /** 직접 입력 (목표치/챌린지/타이머 분 입력) */
    fun addAmount(g: Goal, d: LocalDate, delta: Long) {
        setAmount(g.id, d, (countOn(g.id, d) + delta).coerceAtLeast(0))
        save()
    }

    fun clearDay(g: Goal, d: LocalDate) {
        setAmount(g.id, d, 0)
        save()
    }

    private fun clearPeriod(g: Goal, d: LocalDate) {
        val s = g.cycle.start(d)
        val e = g.cycle.end(d)
        val m = records[g.id].orEmpty().filterKeys { it.isBefore(s) || it.isAfter(e) }
        if (m.isEmpty()) records.remove(g.id) else records[g.id] = m
    }

    // ---------- 타이머 ----------

    fun startTimer(g: Goal, d: LocalDate) {
        if (runningGoalId != 0L) stopTimer()
        pausedGoalId = 0L
        runningGoalId = g.id
        runningSince = System.currentTimeMillis()
        runningDate = d
        save()
    }

    fun stopTimer() {
        val id = runningGoalId
        if (id == 0L) return
        val sec = elapsedSec()
        runningGoalId = 0L
        if (sec > 0) setAmount(id, runningDate, countOn(id, runningDate) + sec)
        save()
    }

    /** 알림창의 멈춤: 기록은 저장하고, 알림은 재생 버튼과 함께 남긴다 */
    fun pauseTimer() {
        val id = runningGoalId
        if (id == 0L) return
        // stopTimer() 를 쓰면 중간 저장에서 알림이 지워졌다 다시 뜨므로, 상태를 한 번에 바꾸고 한 번만 저장한다
        val sec = elapsedSec()
        runningGoalId = 0L
        if (sec > 0) setAmount(id, runningDate, countOn(id, runningDate) + sec)
        pausedGoalId = id
        pausedDate = runningDate
        save()
    }

    /** 알림창의 재생: 멈췄던 목표·날짜로 다시 시작 */
    fun resumeTimer() {
        val g = goal(pausedGoalId)
        if (g == null) dismissPaused() else startTimer(g, pausedDate)
    }

    /** 멈춘 알림을 치웠을 때 */
    fun dismissPaused() {
        if (pausedGoalId == 0L) return
        pausedGoalId = 0L
        save()
    }

    /** 멈춘 타이머 목표의, 그날 저장된 기록(초) */
    fun pausedDayRecorded(): Long = if (pausedGoalId == 0L) 0L else countOn(pausedGoalId, pausedDate)

    fun elapsedSec(): Long =
        if (runningGoalId == 0L) 0L else ((System.currentTimeMillis() - runningSince) / 1000).coerceAtLeast(0)

    /** 실행 중인 타이머를 시작한 시각(ms) */
    fun runningStartedAt(): Long = runningSince

    /** 실행 중인 타이머 목표의, 타이머를 시작한 날에 이미 저장된 기록(초) */
    fun runningDayRecorded(): Long = if (runningGoalId == 0L) 0L else countOn(runningGoalId, runningDate)

    // 알림창 타이머 알림: 내용이 바뀔 때만 다시 띄운다
    private var notifiedKey: String? = null

    private fun syncTimerNotification() {
        val ctx = appContext ?: return
        val g = goal(runningGoalId)
        val p = goal(pausedGoalId)
        val key = when {
            g != null -> "${g.id}|${g.title}|${g.goalAmount}|$runningSince|${runningDayRecorded()}"
            p != null -> "p|${p.id}|${p.title}|${p.goalAmount}|${pausedDayRecorded()}"
            else -> ""
        }
        if (key == notifiedKey) return
        notifiedKey = key
        TimerNotification.sync(ctx)
    }

    // 알림창 오늘 알림: 내용이 바뀔 때만 다시 띄운다
    private var todayKey: String? = null

    private fun syncTodayNotification() {
        val ctx = appContext ?: return
        val key = TodayNotification.key()
        if (key == todayKey) return
        todayKey = key
        TodayNotification.sync(ctx)
    }

    /** 오늘 알림을 무조건 다시 맞춘다 (앱을 열 때, 알림 버튼을 누른 뒤) */
    fun refreshTodayNotification() {
        todayKey = null
        syncTodayNotification()
    }

    /** 알림을 무조건 다시 맞춘다 (알림 권한을 받았을 때, 지운 알림을 앱을 다시 열 때 되살릴 때) */
    fun refreshTimerNotification() {
        notifiedKey = null
        syncTimerNotification()
        refreshTodayNotification()
    }

    // ---------- 통계 ----------

    /** 연속 기록. 하루 단위 목표는 예정된 날 기준(일), 나머지는 기간 기준. 진행 중인 오늘/이번 기간은 미달성이어도 끊지 않는다. */
    fun streak(g: Goal, today: LocalDate): Int {
        if (g.isChallenge) return 0
        val step: Cycle = if (g.isPerDay) Period.DAILY else g.cycle
        val floor = step.start(g.createdAt)
        var s = step.start(today)
        if (!isDone(g, s)) s = step.prev(s)
        var n = 0
        var guard = 0
        while (!s.isBefore(floor) && guard++ < 3000) {
            if (g.isPerDay && !g.scheduledOn(s)) { s = step.prev(s); continue }
            if (isDone(g, s)) n++ else break
            s = step.prev(s)
        }
        return n
    }

    fun streakUnit(g: Goal): String = if (g.isPerDay) "일" else g.cycle.unit

    /** 달성한 날(하루 단위) 또는 기간의 총 개수 */
    fun totalDone(g: Goal, today: LocalDate): Int {
        if (g.isChallenge) return if (isDone(g, today)) 1 else 0
        if (g.isPerDay) return records[g.id].orEmpty().count { (d, v) -> v >= g.goalAmount && g.scheduledOn(d) }
        val p = g.cycle
        val floor = p.start(g.createdAt)
        var s = p.start(today)
        var n = 0
        var guard = 0
        while (!s.isBefore(floor) && guard++ < 3000) {
            if (isDone(g, s)) n++
            s = p.prev(s)
        }
        return n
    }


    /**
     * 올해(1/1~12/31) 달성 수와 올해 할 수 있는 최대 수.
     * 하루 단위 목표: 올해 예정된 날 수(매일이면 365), 나머지: 올해 시작하는 기간 수(매주 52, 매월 12 …)
     */
    fun yearStat(g: Goal, year: Int): Pair<Int, Int> {
        val first = LocalDate.of(year, 1, 1)
        val last = LocalDate.of(year, 12, 31)
        if (g.isPerDay) {
            var done = 0
            var total = 0
            var d = first
            while (!d.isAfter(last)) {
                if (g.scheduledOn(d)) {
                    total++
                    if ((records[g.id]?.get(d) ?: 0L) >= g.goalAmount) done++
                }
                d = d.plusDays(1)
            }
            return done to total
        }
        val p = g.cycle
        var s = p.start(last)
        var done = 0
        var total = 0
        var guard = 0
        while (!s.isBefore(first) && guard++ < 1000) {
            total++
            if (isDone(g, s)) done++
            s = p.prev(s)
        }
        return done to total
    }
    // ================= 잔디 =================

    private fun ensureCache() {
        val v = version // 상태 읽기 -> 화면이 변경을 구독
        if (cacheVersion == v) return
        val m = HashMap<LocalDate, Int>()
        records.values.forEach { days -> days.forEach { (d, a) -> if (a > 0) m[d] = (m[d] ?: 0) + 1 } }
        tasks.forEach { t -> if (t.done && t.doneAt != null) m[t.doneAt] = (m[t.doneAt] ?: 0) + 1 }

        scoreCache = m
        cacheVersion = v
    }

    /** 그날 기록한 목표 수 + 그날 완료한 할 일 수 */
    fun dayScore(d: LocalDate): Int {
        ensureCache()
        return scoreCache[d] ?: 0
    }

    /** 0~4 단계. 그날 예정된 하루 단위 목표 수 대비 활동량 */
    fun dayLevel(d: LocalDate): Int {
        val score = dayScore(d)
        if (score == 0) return 0
        val r = score.toFloat() / goals.count { it.isPerDay && it.scheduledOn(d) }.coerceAtLeast(1)
        return ratioLevel(r)
    }

    private fun ratioLevel(r: Float) = when {
        r < 0.34f -> 1
        r < 0.67f -> 2
        r < 1f -> 3
        else -> 4
    }

    fun goalDayLevel(g: Goal, d: LocalDate): Int {
        val c = countOn(g.id, d)
        if (c == 0L) return 0
        return if (g.isPerDay || g.mode == ScheduleMode.TIMES) ratioLevel(c.toFloat() / g.goalAmount) else 3
    }

    fun periodLevel(g: Goal, start: LocalDate): Int {
        val p = progress(g, start)
        if (p == 0L) return 0
        return ratioLevel(p.toFloat() / periodTarget(g))
    }
    // ================= 목표 카테고리 =================

    fun category(id: Long): Category? = categories.firstOrNull { it.id == id }

    /** 기본 주기 카테고리 (매일~매년) */
    fun builtinCategory(p: Period): Category? = categories.firstOrNull { it.builtin && it.period == p }

    /** 직접 만든 카테고리 */
    val userCategories: List<Category> get() = categories.filter { !it.builtin }

    fun goalsIn(categoryId: Long): List<Goal> = goals.filter { it.categoryId == categoryId }

    /** 직접 만든 카테고리만 추가·이름 변경 가능 */
    fun saveCategory(c: Category) {
        val cat = c.copy(id = if (c.id == 0L) newId() else c.id, period = null, builtin = false)
        val idx = categories.indexOfFirst { it.id == cat.id }
        if (idx >= 0) {
            val old = categories[idx]
            if (old.builtin) return // 기본 카테고리는 setCategoryColor 만 가능
            categories[idx] = cat.copy(hidden = old.hidden)
            applyCategoryStyle(categories[idx])
        } else categories.add(cat)
        save()
    }

    /** 카테고리에 담긴 목표는 카테고리의 색·아이콘을 따른다 (아이콘 '없음'이면 목표 아이콘은 그대로) */
    private fun applyCategoryStyle(c: Category) {
        goals.indices.forEach { i ->
            val g = goals[i]
            if (g.categoryId != c.id || g.ownStyle) return@forEach
            val styled = g.copy(colorIndex = c.colorIndex, icon = c.icon.ifEmpty { g.icon })
            if (styled != g) goals[i] = styled
        }
    }

    /** 목표 저장 전: 카테고리가 있으면 그 색·아이콘으로 맞춘다 */
    fun styledByCategory(g: Goal): Goal {
        if (g.ownStyle) return g
        val c = category(g.categoryId)?.takeIf { !it.builtin } ?: return g
        return g.copy(colorIndex = c.colorIndex, icon = c.icon.ifEmpty { g.icon })
    }

    /** 직접 만든 카테고리 삭제. 담겨 있던 목표는 '없음'으로 */
    fun deleteCategory(id: Long) {
        if (category(id)?.builtin != false) return
        categories.removeAll { it.id == id }
        goals.indices.forEach { i -> if (goals[i].categoryId == id) goals[i] = goals[i].copy(categoryId = 0L) }
        save()
    }

    /** 색상만 변경 (기본 카테고리도 가능) */
    fun setCategoryColor(id: Long, colorIndex: Int) {
        val i = categories.indexOfFirst { it.id == id }
        if (i < 0 || categories[i].colorIndex == colorIndex) return
        categories[i] = categories[i].copy(colorIndex = colorIndex)
        save()
    }

    fun toggleCategoryHidden(id: Long) {
        val i = categories.indexOfFirst { it.id == id }
        if (i < 0) return
        categories[i] = categories[i].copy(hidden = !categories[i].hidden)
        save()
    }

    /** 목표 탭에 보이는 카테고리 */
    val visibleCategories: List<Category> get() = categories.filter { !it.hidden }

    /** 목표가 목표 탭에서 숨겨졌는가 (주기 카테고리나 담긴 카테고리가 숨김) */
    fun isGoalHidden(g: Goal): Boolean {
        if (category(g.categoryId)?.hidden == true) return true
        if (g.isChallenge || g.custom != null) return false
        return builtinCategory(g.period)?.hidden == true
    }

    /** 드래그로 정한 순서대로 카테고리를 다시 늘어놓는다 (목록에 없는 건 뒤에 그대로) */
    fun reorderCategories(ids: List<Long>) {
        val byId = categories.associateBy { it.id }
        val sorted = ids.mapNotNull { byId[it] } + categories.filter { it.id !in ids }
        if (sorted == categories.toList()) return
        categories.clear()
        categories.addAll(sorted)
        save()
    }

    // ================= 할 일 =================

    /** 그날의 할 일 (상위·하위 모두, 저장된 순서대로) */
    fun tasksOn(d: LocalDate): List<Task> = tasks.filter { it.date == d }

    /** 그날의 상위 할 일 */
    fun topTasksOn(d: LocalDate): List<Task> = tasks.filter { it.date == d && it.isTop }

    fun childrenOf(parentId: Long): List<Task> = tasks.filter { it.parentId == parentId }

    fun task(id: Long): Task? = tasks.firstOrNull { it.id == id }

    /** 상위 할 일 추가 (parentId=0) 또는 하위 할 일 추가 */
    fun addTask(title: String, date: LocalDate, parentId: Long = 0L) {
        val t = Task(newId(), title.trim(), date, parentId = parentId)
        if (parentId == 0L) tasks.add(t)
        else {
            // 하위 할 일은 그 상위의 마지막 하위 바로 뒤에 넣는다
            val last = tasks.indexOfLast { it.id == parentId || it.parentId == parentId }
            tasks.add(last + 1, t)
            syncParent(parentId)
        }
        save()
    }

    /**
     * 체크 토글.
     * - 하위 할 일이 있는 상위: 모두 끝났으면 모두 해제, 아니면 남은 것을 모두 체크
     * - 그 외: 뒤집고, 하위면 상위 상태를 다시 계산
     */
    fun toggleTask(t: Task) {
        val today = LocalDate.now()
        val kids = if (t.isTop) childrenOf(t.id) else emptyList()
        if (kids.isNotEmpty()) {
            val allDone = kids.all { it.done }
            kids.forEach { k ->
                val i = tasks.indexOfFirst { it.id == k.id }
                if (allDone) tasks[i] = k.copy(done = false, doneAt = null)
                else if (!k.done) tasks[i] = k.copy(done = true, doneAt = today)
            }
            syncParent(t.id)
        } else {
            val idx = tasks.indexOfFirst { it.id == t.id }
            if (idx < 0) return
            val done = !tasks[idx].done
            tasks[idx] = tasks[idx].copy(done = done, doneAt = if (done) today else null)
            if (!t.isTop) syncParent(t.parentId)
        }
        save()
    }

    /** 하위 할 일이 있으면 상위의 완료 여부 = 하위 모두 완료 */
    private fun syncParent(parentId: Long) {
        val i = tasks.indexOfFirst { it.id == parentId }
        if (i < 0) return
        val kids = childrenOf(parentId)
        if (kids.isEmpty()) return
        val done = kids.all { it.done }
        val p = tasks[i]
        val doneAt = if (done) kids.mapNotNull { it.doneAt }.maxOrNull() ?: LocalDate.now() else null
        if (p.done != done || p.doneAt != doneAt) tasks[i] = p.copy(done = done, doneAt = doneAt)
    }

    /** 삭제. 상위를 지우면 하위도 함께 */
    fun deleteTask(t: Task) {
        tasks.removeAll { it.id == t.id || it.parentId == t.id }
        if (!t.isTop) syncParent(t.parentId)
        save()
    }

    /** 날짜 옮기기. 상위 할 일은 하위 할 일과 함께 옮기고, 옮긴 날의 맨 아래에 둔다 */
    fun moveTask(id: Long, date: LocalDate) {
        val moving = tasks.filter { it.id == id || it.parentId == id }
        if (moving.isEmpty() || moving.first { it.id == id }.date == date) return
        tasks.removeAll { it.id == id || it.parentId == id }
        tasks.addAll(moving.map { it.copy(date = date) })
        save()
    }

    /** 이름·서식 변경 */
    fun updateTask(t: Task) {
        val i = tasks.indexOfFirst { it.id == t.id }
        if (i < 0) return
        tasks[i] = t
        save()
    }

    /**
     * 형제끼리 순서 바꾸기. ids 는 같은 상위(또는 같은 날의 상위들)를 원하는 순서로 나열한 것.
     * 상위 할 일은 하위 묶음째 움직인다.
     */
    fun reorderTasks(ids: List<Long>) {
        val idSet = ids.toSet()
        val first = tasks.firstOrNull { it.id in idSet } ?: return
        // 움직일 블록: 각 항목 + (상위면) 그 하위들
        val blocks = ids.map { id -> tasks.filter { it.id == id || (first.isTop && it.parentId == id) } }
        val moving = blocks.flatten().map { it.id }.toSet()
        val anchor = tasks.indexOfFirst { it.id in moving }
        val rest = tasks.filter { it.id !in moving }
        // anchor 앞에 있던 나머지 항목 수만큼 앞에 두고, 그 자리에 새 순서로 넣는다
        val before = tasks.take(anchor).count { it.id !in moving }
        val result = rest.take(before) + blocks.flatten() + rest.drop(before)
        if (result.map { it.id } == tasks.map { it.id }) return
        tasks.clear()
        tasks.addAll(result)
        save()
    }

    /**
     * 가져오기 후보: 이전 날짜의 못 끝낸 상위 할 일 중, 그 뒤로 이 날까지
     * 다시 가져온(같은 원본) 적도, 같은 이름의 할 일도 없는 것.
     * 이어진 할 일은 가장 최근 것만 본다
     * (예: 12/7에 못 끝내 12/8로 가져와 끝냈다면 이름을 바꿨어도 12/9에는 후보가 아님)
     */
    fun copyCandidates(date: LocalDate): List<Task> {
        val tops = tasks.filter { it.isTop && !it.date.isAfter(date) }
        // 원본·이름별로 가장 늦은 날짜
        val latestByRoot = HashMap<Long, LocalDate>()
        val latestByTitle = HashMap<String, LocalDate>()
        tops.forEach { t ->
            latestByRoot.merge(t.rootId, t.date) { a, b -> maxOf(a, b) }
            latestByTitle.merge(t.title.trim(), t.date) { a, b -> maxOf(a, b) }
        }
        return tops
            .filter { t ->
                !t.done && !t.dropped && t.date.isBefore(date) &&
                    latestByRoot[t.rootId] == t.date &&
                    latestByTitle[t.title.trim()] == t.date
            }
            .sortedByDescending { it.date }
            .distinctBy { it.title.trim() }
    }

    /** 가져오기 후보에서 빼거나(더는 안 할 일) 되돌린다 */
    fun setDropped(id: Long, dropped: Boolean) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0 || tasks[i].dropped == dropped) return
        tasks[i] = tasks[i].copy(dropped = dropped)
        save()
    }

    /** 상위 할 일을 하위(체크 상태 포함)까지 그대로 복사. 생성일·체크일·서식도 유지 */
    fun copyTasks(list: List<Task>, date: LocalDate) {
        list.forEach { p ->
            val newParent = newId()
            tasks.add(p.copy(id = newParent, date = date, imported = true, originId = p.rootId))
            childrenOf(p.id).forEach { k ->
                tasks.add(k.copy(id = newId(), date = date, parentId = newParent, imported = true, originId = k.rootId))
            }
        }
        save()
    }

    // ================= 저장 / 불러오기 =================

    private fun save() {
        version++
        syncTimerNotification()
        syncTodayNotification()
        val f = file ?: return
        val root = JSONObject()
        root.put("v", 3)
        root.put("goals", JSONArray().apply {
            goals.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("color", g.colorIndex)
                    put("icon", g.icon)
                    if (g.ownStyle) put("ownStyle", true)
                    if (g.keepRunning) put("keepRunning", true)
                    put("type", g.type.name)
                    put("period", g.period.name)
                    put("target", g.target)
                    put("unit", g.unit)
                    put("weekdays", JSONArray(g.weekdays.toList()))
                    put("created", g.createdAt.toString())
                    put("times", g.times)
                    if (g.categoryId != 0L) put("cat", g.categoryId)
                    g.custom?.let { put("custom", customToJson(it)) }
                })
            }
        })
        root.put("categories", JSONArray().apply {
            categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("name", c.name); put("period", c.period?.name ?: ""); put("color", c.colorIndex)
                    if (c.icon.isNotEmpty()) put("icon", c.icon)
                    if (c.builtin) put("builtin", true)
                    if (c.hidden) put("hidden", true)
                })
            }
        })
        root.put("tasks", JSONArray().apply {
            tasks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("date", t.date.toString())
                    put("done", t.done)
                    t.doneAt?.let { put("doneAt", it.toString()) }
                    if (t.parentId != 0L) put("parent", t.parentId)
                    if (t.createdAt != t.date) put("created", t.createdAt.toString())
                    if (t.imported) put("imported", true)
                    if (t.originId != 0L) put("origin", t.originId)
                    if (t.dropped) put("dropped", true)
                    if (t.textColor >= 0) put("color", t.textColor)
                    if (t.highlight >= 0) put("hl", t.highlight)
                    if (t.bold) put("bold", true)
                })
            }
        })
        if (themeMode != ThemeMode.SYSTEM) root.put("theme", themeMode.name)
        if (!WeekStart.monday) root.put("weekStartSunday", true)
        if (!todayNotif) root.put("todayNotif", false)
        root.put("records", JSONObject().apply {
            records.forEach { (id, days) ->
                put(id.toString(), JSONObject().apply { days.forEach { (d, v) -> put(d.toString(), v) } })
            }
        })
        if (runningGoalId != 0L) {
            root.put("timer", JSONObject().apply {
                put("goal", runningGoalId); put("since", runningSince); put("date", runningDate.toString())
            })
        }
        if (pausedGoalId != 0L) {
            root.put("pausedTimer", JSONObject().apply {
                put("goal", pausedGoalId); put("date", pausedDate.toString())
            })
        }
        val text = root.toString()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) {
            f.writeText(text)
            tmp.delete()
        }
    }

    private fun customToJson(c: CustomCycle) = JSONObject().apply {
        put("kind", c.kind.name)
        put("every", c.every)
        put("unit", c.unitPeriod.name)
        put("anchor", c.anchor.toString())
        put("days", JSONArray(c.monthDays.toList()))
        put("dates", JSONArray(c.yearDates.map { "%02d-%02d".format(it.monthValue, it.dayOfMonth) }))
    }

    private fun customFromJson(o: JSONObject): CustomCycle? = runCatching {
        val days = o.optJSONArray("days")
        val dates = o.optJSONArray("dates")
        CustomCycle(
            kind = CustomKind.valueOf(o.getString("kind")),
            every = o.optInt("every", 1),
            unitPeriod = Period.valueOf(o.optString("unit", "WEEKLY")),
            anchor = LocalDate.parse(o.optString("anchor", LocalDate.now().toString())),
            monthDays = buildSet { if (days != null) for (i in 0 until days.length()) add(days.getInt(i)) },
            yearDates = buildList {
                if (dates != null) for (i in 0 until dates.length()) {
                    val (m, d) = dates.getString(i).split('-').map(String::toInt)
                    add(MonthDay.of(m, d))
                }
            },
        )
    }.getOrNull()?.takeIf { it.isValid }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val root = JSONObject(f.readText())
            goals.clear(); tasks.clear(); records.clear(); categories.clear()
            root.optJSONArray("goals")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val wd = o.optJSONArray("weekdays")
                    val target = o.optLong("target", 1)
                    // v1 데이터: type 없음 -> target>1 이면 횟수형
                    val type = o.optString("type", "").takeIf { it.isNotEmpty() }?.let(GoalType::valueOf)
                        ?: if (target > 1) GoalType.COUNT else GoalType.CHECK
                    var period = Period.valueOf(o.getString("period"))
                    var weekdays: Set<Int> = buildSet { if (wd != null) for (j in 0 until wd.length()) add(wd.getInt(j)) }
                    var times = o.optInt("times", -1)
                    var goalType = type
                    var goalTarget = target
                    if (times < 0) { // 이전 형식 변환
                        times = 0
                        if (period == Period.DAILY && weekdays.isNotEmpty() && weekdays.size < 7) {
                            period = Period.WEEKLY // 매일+요일 -> 매주 요일 지정
                        } else if (period == Period.DAILY) {
                            weekdays = emptySet()
                        } else if (period == Period.WEEKLY || period == Period.MONTHLY) {
                            weekdays = emptySet()
                            if (goalType == GoalType.CHECK) times = 1
                            else if (goalType == GoalType.COUNT) { goalType = GoalType.CHECK; times = goalTarget.toInt(); goalTarget = 1 }
                        }
                    }
                    goals.add(
                        Goal(
                            id = o.getLong("id"),
                            title = o.getString("title"),
                            colorIndex = o.optInt("color"),
                            icon = o.optString("icon", "🎯"),
                            type = goalType,
                            period = period,
                            target = goalTarget,
                            unit = o.optString("unit", ""),
                            weekdays = weekdays,
                            times = times,
                            categoryId = o.optLong("cat", 0L),
                            createdAt = LocalDate.parse(o.getString("created")),
                            custom = o.optJSONObject("custom")?.let(::customFromJson),
                            ownStyle = o.optBoolean("ownStyle"),
                            keepRunning = o.optBoolean("keepRunning"),
                        )
                    )
                }
            }
            // v2 까지의 카테고리는 할 일용이었다: 할 일 변환을 위해 '매일 주기' 카테고리 id 를 기억
            val dailyTaskCats = HashSet<Long>()
            root.optJSONArray("categories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getLong("id")
                    val name = o.getString("name")
                    val p = o.optString("period", "").takeIf { it.isNotEmpty() }?.let(Period::valueOf)
                    val hasCustom = o.has("custom")
                    if (p == Period.DAILY && !hasCustom) dailyTaskCats += id
                    // 기본 카테고리: 저장된 표시가 있거나, 예전 데이터에서 이름·주기가 기본값 그대로인 것
                    val builtin = p != null && !hasCustom && categories.none { it.builtin && it.period == p } &&
                        (o.optBoolean("builtin") || name == p.label)
                    categories.add(
                        Category(
                            id, name, if (builtin) p else null, o.optInt("color"),
                            builtin = builtin,
                            hidden = o.optBoolean("hidden"),
                            icon = o.optString("icon", ""),
                        )
                    )
                }
            }
            if (ensureDefaultCategories()) migratedOnLoad = true
            val today = LocalDate.now()
            root.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val done = o.optBoolean("done")
                    val doneAt = o.optString("doneAt", "").takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
                    val date = if (o.has("date")) LocalDate.parse(o.getString("date")) else {
                        // v2 이하: 카테고리별 기간 목록 -> 날짜별 목록으로 변환
                        migratedOnLoad = true
                        val daily = if (o.has("cat")) o.getLong("cat") in dailyTaskCats
                        else o.optString("period") == Period.DAILY.name
                        val start = LocalDate.parse(o.getString("start"))
                        when {
                            daily -> start
                            done -> doneAt ?: start // 끝낸 일은 끝낸 날의 기록으로
                            else -> today // 못 끝낸 일은 오늘 할 일로
                        }
                    }
                    tasks.add(
                        Task(
                            o.getLong("id"), o.getString("title"), date, done, doneAt,
                            parentId = o.optLong("parent", 0L),
                            createdAt = o.optString("created", "").takeIf { it.isNotEmpty() }?.let(LocalDate::parse) ?: date,
                            imported = o.optBoolean("imported"),
                            originId = o.optLong("origin", 0L),
                            dropped = o.optBoolean("dropped"),
                            textColor = o.optInt("color", -1),
                            highlight = o.optInt("hl", -1),
                            bold = o.optBoolean("bold"),
                        )
                    )
                }
            }
            // 목표가 가리키는 카테고리가 없거나 기본 카테고리면 '없음'으로
            goals.indices.forEach { i ->
                val c = category(goals[i].categoryId)
                if (goals[i].categoryId != 0L && (c == null || c.builtin)) goals[i] = goals[i].copy(categoryId = 0L)
            }
            root.optJSONObject("records")?.let { obj ->
                val tmp = HashMap<Long, HashMap<LocalDate, Long>>()
                obj.keys().forEach { k ->
                    if (k.contains('|')) { // v1: "id|date": n
                        val (id, d) = k.split('|')
                        tmp.getOrPut(id.toLong()) { HashMap() }[LocalDate.parse(d)] = obj.getLong(k)
                    } else {
                        val days = obj.getJSONObject(k)
                        val m = tmp.getOrPut(k.toLong()) { HashMap() }
                        days.keys().forEach { d -> m[LocalDate.parse(d)] = days.getLong(d) }
                    }
                }
                tmp.forEach { (id, m) -> records[id] = m }
            }
            themeMode = root.optString("theme", "").let { n -> ThemeMode.entries.firstOrNull { it.name == n } } ?: ThemeMode.SYSTEM
            WeekStart.monday = !root.optBoolean("weekStartSunday", false)
            todayNotif = root.optBoolean("todayNotif", true)
            root.optJSONObject("timer")?.let { t ->
                runningGoalId = t.getLong("goal")
                runningSince = t.getLong("since")
                runningDate = LocalDate.parse(t.getString("date"))
            }
            root.optJSONObject("pausedTimer")?.let { t ->
                pausedGoalId = t.getLong("goal")
                pausedDate = LocalDate.parse(t.getString("date"))
            }
            lastId = (goals.map { it.id } + tasks.map { it.id } + categories.map { it.id }).maxOrNull() ?: 0L
        }
    }
}
