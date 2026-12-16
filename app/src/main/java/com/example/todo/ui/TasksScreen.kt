package com.example.todo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.todo.data.Store
import com.example.todo.data.Task
import com.example.todo.data.ko
import com.example.todo.ui.theme.GoalColors
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

/** 형광펜 색 (반투명으로 칠해 라이트·다크 모두에서 글자가 보이게) */
val TaskHighlights = listOf(
    Color(0xFFFFEB3B), // 노랑
    Color(0xFF66BB6A), // 초록
    Color(0xFFF06292), // 분홍
    Color(0xFF42A5F5), // 파랑
    Color(0xFFFFA726), // 주황
    // 추가 (뒤에 붙여 기존 번호 유지)
    Color(0xFFBA68C8), // 보라
    Color(0xFF4DD0E1), // 하늘
    Color(0xFFAED581), // 연두
    Color(0xFFEF5350), // 빨강
    Color(0xFFBDBDBD), // 회색
)

/** 할 일 글자 색으로 고를 수 있는 목표 색 번호 (파랑·청록·초록·남색·보라·분홍·빨강·주황·갈색). 기본 글자색과 비슷한 어두운 색은 뺌 */
private val TaskTextColors = listOf(0, 1, 2, 3, 4, 5, 6, 7, 17)

private fun highlightColor(i: Int) = TaskHighlights[i.mod(TaskHighlights.size)].copy(alpha = 0.45f)

/** 화면에 그릴 한 줄 */
private data class TaskLine(val task: Task, val depth: Int)

/**
 * 날짜별 할 일. 상위·하위 2단계이며, 하위를 모두 끝내면 상위가 완료된다.
 * 편집 모드에서 삭제·순서 변경·서식(글자 색/형광펜/굵게)을 바꾼다.
 */
@Composable
fun TasksScreen(contentPadding: PaddingValues) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    // 날짜가 바뀌면(자정, 며칠 뒤 다시 열기) 오늘 할 일로
    FollowToday { date = it }
    var input by rememberSaveable { mutableStateOf("") }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var showCopy by remember { mutableStateOf(false) }
    // + 를 눌러 하위 할 일 입력 줄을 연 상위 할 일
    var addingUnder by remember { mutableStateOf<Long?>(null) }
    var styling by remember { mutableStateOf<Task?>(null) }
    val today = LocalDate.now()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    // 입력 칸들의 화면 위치 (이 안을 탭하면 포커스 유지)
    val fieldRects = remember { mutableMapOf<String, Rect>() }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }

    // ≡ 드래그: 같은 상위 아래 형제끼리(또는 상위끼리) 임시 순서로 보여주고 놓으면 저장
    val listState = rememberLazyListState()
    var order by remember { mutableStateOf<List<Long>?>(null) }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragParent by remember { mutableStateOf(0L) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    /** 상위 → 그 하위 순으로 펼친 줄. 상위를 끄는 동안은 하위를 접는다 */
    fun buildLines(): List<TaskLine> {
        val o = order
        var tops = Store.topTasksOn(date)
        if (o != null && dragParent == 0L) tops = tops.sortedBy { o.indexOf(it.id) }
        return buildList {
            tops.forEach { top ->
                add(TaskLine(top, 0))
                if (dragId != null && dragParent == 0L) return@forEach
                var kids = Store.childrenOf(top.id)
                if (o != null && dragParent == top.id) kids = kids.sortedBy { o.indexOf(it.id) }
                kids.forEach { add(TaskLine(it, 1)) }
            }
        }
    }

    val lines = buildLines()
    val tops = lines.filter { it.depth == 0 }.map { it.task }
    val doneCount = tops.count { it.done }
    val candidates = Store.copyCandidates(date)

    fun submit() {
        if (input.isNotBlank()) {
            Store.addTask(input, date)
            input = ""
        }
    }

    fun startDrag(t: Task) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        dragParent = t.parentId
        order = (if (t.isTop) Store.topTasksOn(date) else Store.childrenOf(t.parentId)).map { it.id }
        dragId = t.id
        dragOffset = 0f
    }

    fun endDrag() {
        order?.let { Store.reorderTasks(it) }
        order = null; dragId = null; dragOffset = 0f
    }

    /** 끌고 있는 줄의 가운데가 이웃 형제의 가운데를 넘으면 자리를 바꾼다 */
    fun trySwap() {
        val ids = order ?: return
        val id = dragId ?: return
        val i = ids.indexOf(id)
        val visible = listState.layoutInfo.visibleItemsInfo
        val cur = visible.firstOrNull { it.key == id } ?: return
        // 직전 교환이 아직 화면에 반영되지 않았으면 기다린다 (맨 위 머리글 1줄 다음부터 할 일 줄)
        if (cur.index != 1 + buildLines().indexOfFirst { it.task.id == id }) return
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

    if (showCopy) CopyDialog(date, candidates) { showCopy = false }
    styling?.let { t -> TaskStyleDialog(t) { styling = null } }

    // 입력 칸 밖을 탭하면 포커스를 푼다 → 입력 칸이 내용을 저장하거나(있으면) 닫힌다(없으면).
    // Compose 는 빈 곳을 눌러도 포커스가 그대로라 직접 처리. 스크롤(끌기)은 무시.
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOffset = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                    if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                    val p = down.position + rootOffset
                    if (fieldRects.values.none { it.contains(p) }) focusManager.clearFocus()
                }
            }
    ) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 머리글은 한 항목으로 묶는다 (드래그 계산에서 할 일 줄의 위치를 알기 쉽게)
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("할 일", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { date = today }) {
                        Text("오늘", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { editMode = !editMode }) {
                        Text(if (editMode) "완료" else "편집", fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton("‹") { date = date.minusDays(1) }
                    // 날짜·완료 수는 항상 둥근 테두리 상자. 오늘이면 배경색을 채우고 날짜를 파란색으로
                    val isToday = date == today
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isToday) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "${shortDate(date)} ${date.dayOfWeek.ko()}",
                            fontWeight = FontWeight.Bold, fontSize = 17.sp,
                            color = if (date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            if (tops.isEmpty()) "할 일이 없어요" else "$doneCount / ${tops.size} 완료",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ArrowButton("›") { date = date.plusDays(1) }
                }
                if (editMode) {
                    Text(
                        "≡ 를 끌어 순서를 바꾸고, 할 일을 누르면 이름·날짜·글자 색·형광펜·굵게를 바꿀 수 있어요.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    var topFocused by remember { mutableStateOf(false) }
                    Row(
                        Modifier.onGloballyPositioned { fieldRects["top"] = it.boundsInRoot() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier
                                .weight(1f)
                                // 다른 곳을 눌러 포커스가 빠지면 적은 내용은 저장
                                .onFocusChanged { st ->
                                    if (topFocused && !st.isFocused) submit()
                                    topFocused = st.isFocused
                                },
                            placeholder = { Text("할 일 추가") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                        )
                        Spacer(Modifier.width(8.dp))
                        // 입력칸과 같은 높이의 정사각형 + 버튼
                        Button(
                            onClick = ::submit,
                            enabled = input.isNotBlank(),
                            modifier = Modifier.size(OutlinedTextFieldDefaults.MinHeight),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "추가")
                        }
                        Spacer(Modifier.width(6.dp))
                        // 못 끝낸 할 일 가져오기. 가져올 게 없으면 흐리게
                        OutlinedButton(
                            onClick = { showCopy = true },
                            enabled = candidates.isNotEmpty(),
                            modifier = Modifier.height(OutlinedTextFieldDefaults.MinHeight),
                            shape = RoundedCornerShape(14.dp),
                            // 눈에 띄는 선 테두리 (가져올 게 없으면 흐린 선)
                            border = BorderStroke(
                                1.5.dp,
                                if (candidates.isNotEmpty()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                if (candidates.isEmpty()) "가져오기" else "가져오기 ${candidates.size}",
                                fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
        lines.forEachIndexed { idx, line ->
            item(key = line.task.id) {
                val t = line.task
                val dragging = dragId == t.id
                Box(
                    Modifier
                        .padding(start = if (line.depth == 1) 28.dp else 0.dp)
                        .then(
                            if (dragging) Modifier
                                .zIndex(1f)
                                .graphicsLayer { translationY = dragOffset }
                            else Modifier.animateItem()
                        )
                ) {
                    TaskRow(
                        t = t,
                        editMode = editMode,
                        dragging = dragging,
                        onAddChild = { addingUnder = t.id },
                        onStyle = { styling = t },
                        handle = Modifier.pointerInput(t.id) {
                            detectDragGestures(
                                onDragStart = { startDrag(t) },
                                onDragEnd = { endDrag() },
                                onDragCancel = { endDrag() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    trySwap()
                                },
                            )
                        },
                    )
                }
            }
            // + 를 누른 상위 할 일: 그 하위 목록 끝에 바로 입력 줄
            val p = addingUnder
            if (!editMode && p != null) {
                val endOfGroup = lines.getOrNull(idx + 1)?.depth != 1
                val groupTop = if (line.depth == 0) line.task.id else line.task.parentId
                if (endOfGroup && groupTop == p) item(key = "add_$p") {
                    InlineChildInput(
                        p,
                        onBounds = { r -> if (r == null) fieldRects.remove("inline") else fieldRects["inline"] = r },
                        onClose = { if (addingUnder == p) addingUnder = null },
                    )
                }
            }
        }
    }
    }
}

/**
 * 상위 할 일 아래에 바로 나타나는 하위 할 일 입력 줄.
 * Enter: 적은 내용 추가 후 계속 입력(빈 칸이면 닫기). 다른 곳을 누르면 적은 내용은 저장하고 닫기, 비어 있으면 그냥 닫기.
 * × 는 적은 내용 없이 닫기.
 */
@Composable
private fun InlineChildInput(parentId: Long, onBounds: (Rect?) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var hadFocus by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(parentId) { focus.requestFocus() }
    DisposableEffect(Unit) { onDispose { onBounds(null) } }
    fun save() {
        val p = Store.task(parentId)
        if (p != null && text.isNotBlank()) Store.addTask(text, p.date, parentId)
        text = ""
    }
    fun submit() {
        if (text.isBlank()) onClose() else save()
    }
    Row(
        Modifier
            .padding(start = 28.dp)
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onFocusChanged { st ->
                    if (hadFocus && !st.isFocused) {
                        save()
                        onClose()
                    }
                    hadFocus = st.isFocused
                },
            placeholder = { Text("하위 할 일 입력 후 Enter") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        ArrowButton("×") {
            text = ""
            onClose()
        }
    }
}

/** 서식(글자 색·형광펜·굵게)을 입힌 할 일 제목 */
@Composable
private fun StyledTitle(t: Task, modifier: Modifier = Modifier) {
    val base = if (t.textColor >= 0) goalColor(t.textColor) else MaterialTheme.colorScheme.onSurface
    Text(
        t.title,
        modifier = modifier
            .then(
                if (t.highlight >= 0) Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(highlightColor(t.highlight))
                    .padding(horizontal = 3.dp)
                else Modifier
            ),
        fontWeight = if (t.bold) FontWeight.Bold else FontWeight.Normal,
        textDecoration = if (t.done) TextDecoration.LineThrough else null,
        color = if (t.done) base.copy(alpha = 0.5f) else base,
    )
}

@Composable
private fun TaskRow(
    t: Task,
    editMode: Boolean,
    dragging: Boolean,
    onAddChild: () -> Unit,
    onStyle: () -> Unit,
    handle: Modifier,
) {
    val kids = if (t.isTop) Store.childrenOf(t.id) else emptyList()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (dragging) 8.dp else 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .clickable { if (editMode) onStyle() else Store.toggleTask(t) }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editMode) {
                Box(Modifier.size(40.dp).then(handle), contentAlignment = Alignment.Center) {
                    Text(
                        "≡", fontSize = 22.sp,
                        color = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Checkbox(
                    checked = t.done,
                    onCheckedChange = { Store.toggleTask(t) },
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                )
            }
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                StyledTitle(t)
                // 가져온 할 일: 처음 만든 날과 체크한 날
                val meta = buildList {
                    if (t.imported) add("생성 ${shortDate(t.createdAt)}")
                    if (t.imported && t.done && t.doneAt != null) add("체크 ${shortDate(t.doneAt)}")
                    if (kids.isNotEmpty()) add("하위 ${kids.count { it.done }}/${kids.size}")
                }
                if (meta.isNotEmpty()) {
                    Text(meta.joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (editMode) {
                ArrowButton("×") { Store.deleteTask(t) }
            } else if (t.isTop) {
                ArrowButton("+", onAddChild)
            }
        }
    }
}

/** 편집: 이름, 날짜, 글자 색, 형광펜, 굵게 */
@Composable
private fun TaskStyleDialog(initial: Task, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(initial.title) }
    var textColor by remember { mutableStateOf(initial.textColor) }
    var highlight by remember { mutableStateOf(initial.highlight) }
    var bold by remember { mutableStateOf(initial.bold) }
    var date by remember { mutableStateOf(initial.date) }
    val context = LocalContext.current
    val preview = initial.copy(title = title.ifBlank { initial.title }, textColor = textColor, highlight = highlight, bold = bold, done = false)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("할 일 편집") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("이름") }, singleLine = true)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(12.dp)
                ) { StyledTitle(preview) }

                // 날짜: 하위 할 일은 상위를 따라가므로 상위 할 일만 바꾼다
                if (initial.isTop) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("날짜", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "${date.year}.${date.monthValue}.${date.dayOfMonth} (${date.dayOfWeek.ko()})",
                            fontSize = 15.sp, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            android.app.DatePickerDialog(
                                context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                                date.year, date.monthValue - 1, date.dayOfMonth,
                            ).show()
                        }) { Text("변경") }
                    }
                    if (Store.childrenOf(initial.id).isNotEmpty()) {
                        Text("하위 할 일도 함께 옮겨요.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Text("글자 색", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 없음 + 글씨로 읽기 좋은 9색 → 한 줄
                SwatchGrid(listOf(null) + TaskTextColors.map { goalColor(it) }, TaskTextColors.indexOf(textColor) + 1) {
                    textColor = if (it == 0) -1 else TaskTextColors[it - 1]
                }
                Text("형광펜", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 없음 + 10색 → 한 줄
                SwatchGrid(listOf(null) + TaskHighlights.indices.map { highlightColor(it) }, highlight + 1) { highlight = it - 1 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("굵게", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Switch(checked = bold, onCheckedChange = { bold = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                Store.task(initial.id)?.let {
                    Store.updateTask(it.copy(title = title.trim(), textColor = textColor, highlight = highlight, bold = bold))
                }
                Store.moveTask(initial.id, date)
                onDismiss()
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/**
 * 색 고르기 칸 묶음. 한 줄에 11칸씩, 칸 크기는 창 너비에 맞춰 줄어들어 화면을 넘지 않는다.
 * selected 는 colors 안의 위치(0 = 첫 칸)
 */
@Composable
private fun SwatchGrid(colors: List<Color?>, selected: Int, onPick: (Int) -> Unit) {
    val perRow = 11
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.indices.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { i ->
                    Swatch(colors[i], selected == i, Modifier.weight(1f)) { onPick(i) }
                }
                // 마지막 줄이 덜 찼으면 빈 칸으로 채워 칸 크기를 맞춘다
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 색 고르기 동그라미. color 가 null 이면 '없음' */
@Composable
private fun Swatch(color: Color?, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(color ?: MaterialTheme.colorScheme.surface)
            .border(
                if (selected) 2.5.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (color == null) Text("✕", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** 이전 날짜에 못 끝낸 상위 할 일을 골라 하위(체크 상태 포함)까지 이 날로 복사 */
@Composable
private fun CopyDialog(date: LocalDate, candidates: List<Task>, onDismiss: () -> Unit) {
    // 바로 전날 것은 기본 선택
    var picked by remember { mutableStateOf(candidates.filter { it.date == date.minusDays(1) }.map { it.id }.toSet()) }
    // 방금 후보에서 뺀 할 일 (되돌리기용)
    var lastDropped by remember { mutableStateOf<Task?>(null) }
    fun label(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일 (${d.dayOfWeek.ko()})"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("못 끝낸 할 일 가져오기") },
        text = {
            Column {
                Text(
                    "${label(date)}에 추가할 항목을 골라 주세요. 하위 할 일과 체크 상태도 그대로 가져와요.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    TextButton(onClick = { picked = candidates.map { it.id }.toSet() }) { Text("전체 선택") }
                    TextButton(onClick = { picked = emptySet() }) { Text("선택 해제") }
                }
                lastDropped?.let { d ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "'${d.title}'을(를) 목록에서 뺐어요",
                            Modifier.weight(1f),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = {
                            Store.setDropped(d.id, false)
                            lastDropped = null
                        }) { Text("되돌리기") }
                    }
                }
                if (candidates.isEmpty()) {
                    Text(
                        "가져올 할 일이 없어요.",
                        Modifier.padding(vertical = 12.dp),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    candidates.forEach { t ->
                        val on = t.id in picked
                        val kids = Store.childrenOf(t.id)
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
                                StyledTitle(t)
                                Text(
                                    label(t.date) + if (kids.isNotEmpty()) " · 하위 ${kids.count { it.done }}/${kids.size} 완료" else "",
                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                kids.forEach { k ->
                                    Text(
                                        (if (k.done) "  ✓ " else "  ○ ") + k.title,
                                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            // 더는 안 할 일: 가져오기 후보에서 빼기
                            TextButton(onClick = {
                                picked = picked - t.id
                                Store.setDropped(t.id, true)
                                lastDropped = t
                            }) { Text("빼기", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty(), onClick = {
                Store.copyTasks(candidates.filter { it.id in picked }, date)
                onDismiss()
            }) { Text("${picked.size}개 가져오기") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
