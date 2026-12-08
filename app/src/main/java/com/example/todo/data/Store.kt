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
    private var lastId = 0L

    val goals = mutableStateListOf<Goal>()
    val tasks = mutableStateListOf<Task>()
    val categories = mutableStateListOf<Category>()
    private val records = mutableStateMapOf<Long, Map<LocalDate, Long>>()

    // 실행 중인 타이머 (하나만)
    var runningGoalId by mutableLongStateOf(0L); private set
    private var runningSince = 0L
    private var runningDate: LocalDate = LocalDate.now()

    // 잔디 계산 캐시: 데이터가 바뀔 때마다 version 증가 -> 다음 조회 때 한 번만 재계산
    private var version by mutableIntStateOf(0)
    private var cacheVersion = -1
    private var scoreCache: Map<LocalDate, Int> = emptyMap()

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "todo_data.json")
        load()
        if (ensureDefaultCategories() || migratedOnLoad) save()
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
        val goal = if (g.id == 0L) g.copy(id = newId()) else g
        val idx = goals.indexOfFirst { it.id == goal.id }
        if (idx >= 0) goals[idx] = goal else goals.add(goal)
        save()
        return goal
    }

    fun deleteGoal(id: Long) {
        if (runningGoalId == id) runningGoalId = 0L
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

    fun elapsedSec(): Long =
        if (runningGoalId == 0L) 0L else ((System.currentTimeMillis() - runningSince) / 1000).coerceAtLeast(0)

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
        } else categories.add(cat)
        save()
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

    /** 그날의 할 일 */
    fun tasksOn(d: LocalDate): List<Task> = tasks.filter { it.date == d }

    fun addTask(title: String, date: LocalDate) {
        tasks.add(Task(newId(), title.trim(), date))
        save()
    }

    fun toggleTask(t: Task) {
        val idx = tasks.indexOfFirst { it.id == t.id }
        if (idx < 0) return
        val done = !t.done
        tasks[idx] = t.copy(done = done, doneAt = if (done) LocalDate.now() else null)
        save()
    }

    fun deleteTask(t: Task) {
        tasks.removeAll { it.id == t.id }
        save()
    }

    /**
     * 이전 날짜에 못 끝낸 할 일 중 이 날에 없는 것.
     * 같은 이름은 가장 최근 날짜 것만 보고, 그게 아직 못 끝낸 일일 때만 후보로
     * (예: 12/7에 못 끝내 12/8로 가져와 끝냈다면 12/9에는 후보가 아님)
     */
    fun copyCandidates(date: LocalDate): List<Task> {
        val existing = tasksOn(date).map { it.title.trim() }.toSet()
        return tasks
            .filter { it.date.isBefore(date) }
            .sortedByDescending { it.date }
            .distinctBy { it.title.trim() }
            .filter { !it.done && it.title.trim() !in existing }
    }

    fun copyTasks(list: List<Task>, date: LocalDate) {
        list.forEach { tasks.add(Task(newId(), it.title, date)) }
        save()
    }

    // ================= 저장 / 불러오기 =================

    private fun save() {
        version++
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
                })
            }
        })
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
                    tasks.add(Task(o.getLong("id"), o.getString("title"), date, done, doneAt))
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
            root.optJSONObject("timer")?.let { t ->
                runningGoalId = t.getLong("goal")
                runningSince = t.getLong("since")
                runningDate = LocalDate.parse(t.getString("date"))
            }
            lastId = (goals.map { it.id } + tasks.map { it.id } + categories.map { it.id }).maxOrNull() ?: 0L
        }
    }
}
