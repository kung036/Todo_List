package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Cycle
import com.example.todo.data.NO_PERIOD
import com.example.todo.data.Period
import com.example.todo.data.Store
import com.example.todo.data.Task
import com.example.todo.data.TaskCategory
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

/** 카테고리별 할 일. 카테고리마다 주기(매일~매년)가 있고, 지난 기간 할 일을 복사해 올 수 있다. */
@Composable
fun TasksScreen(contentPadding: PaddingValues, onManageCategories: () -> Unit, onOpenGoal: (Long) -> Unit) {
    var catId by rememberSaveable { mutableLongStateOf(0L) }
    // 숨긴 카테고리는 할 일 화면에서 칩도 내용도 보이지 않는다
    val visibleCats = Store.visibleCategories
    val cat = Store.category(catId)?.takeIf { !it.hidden } ?: visibleCats.firstOrNull()
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var input by rememberSaveable { mutableStateOf("") }
    var showCopy by remember { mutableStateOf(false) }
    // 주기 없는 카테고리는 기간 이동 없이 하나의 목록
    val cyc: Cycle? = cat?.cycle
    val custom = cyc == null
    val period: Cycle = cyc ?: Period.DAILY
    val start = if (custom) NO_PERIOD else period.start(anchor)
    val isCurrent = custom || start == period.start(LocalDate.now())
    val catGoals = if (cat != null && custom) Store.goalsIn(cat.id) else emptyList()
    val list = cat?.let { c -> Store.tasksFor(c.id, start).sortedWith(compareBy({ it.done }, { it.id })) } ?: emptyList()
    val doneCount = list.count { it.done }
    val candidates = cat?.let { Store.copyCandidates(it.id, start) } ?: emptyList()

    fun submit() {
        if (cat != null && input.isNotBlank()) {
            Store.addTask(input, cat.id, anchor)
            input = ""
        }
    }

    if (showCopy && cat != null) CopyDialog(cat, start, candidates) { showCopy = false }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("할 일", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onManageCategories) { Text("⚙ 카테고리 관리") }
            }
        }
        item {
            ChipRow(
                items = visibleCats,
                selected = cat,
                label = { it?.name ?: "" },
                onSelect = { catId = it?.id ?: 0L; anchor = LocalDate.now() },
            )
        }
        if (cat == null) {
            item {
                Text(
                    if (Store.categories.isEmpty()) "카테고리가 없어요. 카테고리 관리에서 추가해 주세요."
                    else "모든 카테고리를 숨겼어요. 카테고리 관리에서 다시 켜 주세요.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@LazyColumn
        }


        if (custom) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(cat.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    "주기 없음 · 목표 ${catGoals.size}개 · " +
                        if (list.isEmpty()) "할 일 없음" else "할 일 $doneCount / ${list.size} 완료",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (catGoals.isNotEmpty()) {
            item { Text("목표", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            items(catGoals, key = { "g${it.id}" }) { g ->
                GoalCard(g, LocalDate.now(), onOpen = { onOpenGoal(g.id) })
            }
            item { Text("할 일", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        if (!custom) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArrowButton("‹") { anchor = period.prev(start) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(period.rangeLabel(start), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "${cat.name} · " + if (list.isEmpty()) "할 일이 없어요" else "$doneCount / ${list.size} 완료",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ArrowButton("›") { anchor = period.next(start) }
            }
            if (!isCurrent) {
                Text(
                    "${period.taskLabel}로 돌아가기",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { anchor = LocalDate.now() }
                        .padding(4.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                )
            }
        }
        if (candidates.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "못 끝낸 할 일 ${candidates.size}개를 가져올 수 있어요",
                            modifier = Modifier.weight(1f), fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        TextButton(onClick = { showCopy = true }) { Text("가져오기", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("${cat.name} 할 일 추가") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = ::submit, enabled = input.isNotBlank(), shape = RoundedCornerShape(14.dp)) {
                    Text("추가")
                }
            }
        }
        items(list, key = { it.id }) { t -> TaskRow(t) }
    }
}

@Composable
private fun TaskRow(t: Task) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .clickable { Store.toggleTask(t) }
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = t.done,
                onCheckedChange = { Store.toggleTask(t) },
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
            )
            Text(
                t.title,
                modifier = Modifier.weight(1f),
                textDecoration = if (t.done) TextDecoration.LineThrough else null,
                color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            ArrowButton("×") { Store.deleteTask(t) }
        }
    }
}

/** 이전 기간 할 일을 골라서 현재 기간으로 복사 */
@Composable
private fun CopyDialog(cat: TaskCategory, start: LocalDate, candidates: List<Task>, onDismiss: () -> Unit) {
    val period = cat.cycle ?: return
    val prevStart = period.prev(start)
    // 바로 이전 기간 것은 기본 선택
    var picked by remember { mutableStateOf(candidates.filter { it.start == prevStart }.map { it.id }.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("못 끝낸 할 일 가져오기") },
        text = {
            Column {
                Text(
                    "${period.rangeLabel(start)}에 추가할 항목을 골라 주세요.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    TextButton(onClick = { picked = candidates.map { it.id }.toSet() }) { Text("전체 선택") }
                    TextButton(onClick = { picked = emptySet() }) { Text("선택 해제") }
                }
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    candidates.forEach { t ->
                        val on = t.id in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { picked = if (on) picked - t.id else picked + t.id }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = { picked = if (on) picked - t.id else picked + t.id })
                            Column(Modifier.weight(1f)) {
                                Text(t.title)
                                Text(
                                    period.rangeLabel(t.start) + if (t.done) " · 완료" else "",
                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty(), onClick = {
                Store.copyTasks(candidates.filter { it.id in picked }, cat.id, start)
                onDismiss()
            }) { Text("${picked.size}개 가져오기") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 할 일 카테고리 관리 화면 */
@Composable
fun CategoryScreen(onClose: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf<TaskCategory?>(null) }
    var deleting by remember { mutableStateOf<TaskCategory?>(null) }

    // ≡ 손잡이 드래그로 순서 변경: 끄는 동안은 임시 순서(order)로 보여주고, 놓으면 저장
    val listState = rememberLazyListState()
    var order by remember { mutableStateOf<List<Long>?>(null) }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val shown = order?.mapNotNull { Store.category(it) } ?: Store.categories.toList()

    fun endDrag() {
        order?.let { Store.reorderCategories(it) }
        order = null; dragId = null; dragOffset = 0f
    }

    /** 끌고 있는 항목의 가운데가 이웃 항목의 가운데를 넘으면 자리를 바꾼다 */
    fun trySwap() {
        val ids = order ?: return
        val id = dragId ?: return
        val i = ids.indexOf(id)
        val visible = listState.layoutInfo.visibleItemsInfo
        val cur = visible.firstOrNull { it.key == id } ?: return
        if (cur.index != i) return // 직전 교환이 아직 화면에 반영되지 않음
        val center = cur.offset + dragOffset + cur.size / 2f
        if (dragOffset > 0 && i < ids.lastIndex) {
            val next = visible.firstOrNull { it.key == ids[i + 1] } ?: return
            if (center > next.offset + next.size / 2f) {
                order = ids.toMutableList().apply { add(i + 1, removeAt(i)) }
                dragOffset -= (next.offset + next.size) - (cur.offset + cur.size)
            }
        } else if (dragOffset < 0 && i > 0) {
            val prev = visible.firstOrNull { it.key == ids[i - 1] } ?: return
            if (center < prev.offset + prev.size / 2f) {
                order = ids.toMutableList().apply { add(i - 1, removeAt(i)) }
                dragOffset -= prev.offset - cur.offset
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArrowButton("‹", onClose)
            Text("할 일 카테고리", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "주기 있음 — 예) 매년: 연말정산, 건강검진 → 해마다 목록이 새로 생겨요.\n주기 없음 — 예) 건강, 회사 → 목표와 할 일을 기간 상관없이 한곳에 모아요.\n기본 카테고리(매일~매년)는 색상 변경, 순서 변경, 숨기기만 할 수 있어요.\n≡ 를 잡고 끌면 순서가 바뀌고, 스위치를 끄면 할 일 화면에서 숨겨져요.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            Modifier.weight(1f),
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown, key = { it.id }) { c ->
                val dragging = dragId == c.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = if (dragging) 8.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (dragging) Modifier
                                .zIndex(1f)
                                .graphicsLayer { translationY = dragOffset }
                            else Modifier.animateItem()
                        ),
                ) {
                    Row(
                        Modifier
                            // 탭하면 수정 (기본 카테고리는 색상만)
                            .clickable { editing = c }
                            .padding(start = 0.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // ≡ 손잡이(왼쪽): 잡고 위아래로 끌어 순서 변경
                        Box(
                            Modifier
                                .size(44.dp)
                                .pointerInput(c.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            order = Store.categories.map { it.id }
                                            dragId = c.id
                                            dragOffset = 0f
                                        },
                                        onDragEnd = { endDrag() },
                                        onDragCancel = { endDrag() },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            trySwap()
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "≡", fontSize = 22.sp,
                                color = if (dragging) goalColor(c.colorIndex) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            Modifier
                                .weight(1f)
                                .alpha(if (c.hidden) 0.45f else 1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(
                                Modifier
                                    .width(10.dp)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(goalColor(c.colorIndex))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.name, fontWeight = FontWeight.SemiBold)
                                    if (c.builtin) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "기본", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                                Text(
                                    (if (c.hidden) "숨김 · " else "") + c.periodLabel +
                                        (if (c.isCustom) " · 목표 ${Store.goalsIn(c.id).size}개" else "") +
                                        " · 할 일 ${Store.taskCount(c.id)}개",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // 켜짐 = 할 일 화면에 보임, 꺼짐 = 숨김
                        Switch(
                            checked = !c.hidden,
                            onCheckedChange = { Store.toggleCategoryHidden(c.id) },
                            colors = SwitchDefaults.colors(checkedTrackColor = goalColor(c.colorIndex)),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        if (!c.builtin) ArrowButton("×") { deleting = c }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { editing = TaskCategory(0L, "", null, 0) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(16.dp),
        ) { Text("+ 카테고리 추가") }
    }

    editing?.let { c -> CategoryDialog(c) { editing = null } }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("카테고리 삭제") },
            text = { Text("'${c.name}' 카테고리와 그 안의 할 일 ${Store.taskCount(c.id)}개를 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = { Store.deleteCategory(c.id); deleting = null }) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun CategoryDialog(initial: TaskCategory, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    // -1 = 주기 없음, 0..4 = 기본 주기, 5 = 커스텀
    var code by remember {
        mutableStateOf(if (initial.custom != null) 5 else initial.period?.ordinal ?: -1)
    }
    val form = remember { CustomCycleForm(initial.custom) }
    var color by remember { mutableStateOf(initial.colorIndex) }
    val newPeriod = if (code in 0..4) Period.entries[code] else null
    val newCustom = if (code == 5) form.build() else null
    val newCycle = newCustom ?: newPeriod
    val valid = name.isNotBlank() && (newCustom == null || newCustom.isValid)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    initial.id == 0L -> "카테고리 추가"
                    initial.builtin -> "'${initial.name}' 색상 변경"
                    else -> "카테고리 수정"
                }
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (initial.builtin) {
                    // 기본 카테고리: 이름·주기는 고정, 색상만 바꿀 수 있음
                    Text(
                        "기본 카테고리라 이름과 주기는 바꿀 수 없어요. 색상만 바꿀 수 있어요.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(15) },
                    label = { Text("이름") }, placeholder = { Text("예: 매년, 카드값, 회사") },
                    singleLine = true,
                )
                Text("반복 주기", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipRow(
                    (-1..5).toList(), code,
                    { when (it) { -1 -> "주기 없음"; 5 -> "커스텀"; else -> Period.entries[it].label } },
                    { code = it },
                    color = goalColor(color),
                )
                if (code == 5) CustomCycleEditor(form, goalColor(color))
                Text(
                    when {
                        newCycle == null -> "기간 구분 없이 하나의 큰 목록으로 관리해요. 목표도 이 카테고리에 담을 수 있어요."
                        newCustom != null -> "지정한 날부터 다음 날짜 전까지가 한 회차예요. 이전 회차에 못 끝낸 할 일을 가져올 수 있어요."
                        else -> "${newCycle.label} 새 할 일 목록이 생기고, 이전 기간에 못 끝낸 할 일을 가져올 수 있어요."
                    },
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (initial.id != 0L && newCycle != initial.cycle) {
                    Text(
                        "주기를 바꾸면 기존 할 일이 새 주기의 기간으로 옮겨져요.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                    )
                }
                }
                Text("색상", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0 until 10).forEach { i ->
                        Spacer(
                            Modifier
                                .weight(1f)
                                .height(if (i == color) 26.dp else 18.dp)
                                .clip(RoundedCornerShape(50))
                                .background(goalColor(i))
                                .clickable { color = i }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                if (initial.builtin) Store.setCategoryColor(initial.id, color)
                else Store.saveCategory(initial.copy(name = name.trim(), period = newPeriod, custom = newCustom, colorIndex = color))
                onDismiss()
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}