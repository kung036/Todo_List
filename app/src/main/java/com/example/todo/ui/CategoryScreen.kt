package com.example.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import com.example.todo.ui.theme.GoalIcons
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
import com.example.todo.data.Store
import com.example.todo.data.Category
import com.example.todo.ui.theme.GoalColors
import com.example.todo.ui.theme.goalColor
import java.time.LocalDate

/** 카테고리에 속한 목표 수: 기본 카테고리는 그 주기의 목표, 직접 만든 카테고리는 담긴 목표 */
private fun goalCount(c: Category): Int =
    if (c.builtin) Store.goals.count { !it.isChallenge && it.custom == null && it.period == c.period }
    else Store.goalsIn(c.id).size

/** 목표 카테고리 관리 화면 */
@Composable
fun CategoryScreen(onClose: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }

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
            Text("목표 카테고리", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "기본 카테고리(매일~매년) — 같은 반복 주기의 목표 묶음. 색상·순서·숨기기만 바꿀 수 있어요.\n직접 만든 카테고리 — 예) 건강, 공부. 목표를 만들 때 골라서 담아요.\n≡ 를 잡고 끌면 목표 탭의 순서가 바뀌고, 스위치를 끄면 목표 탭에서 숨겨져요.",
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
                            // 아이콘을 골랐으면 아이콘, 아니면 색 점
                            // 같은 폭에 그려서 이름 위치가 줄마다 같게 한다
                            val mark = goalIconVector(c.icon)
                            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                if (mark != null) Icon(
                                    mark, contentDescription = null, tint = goalColor(c.colorIndex),
                                    modifier = Modifier.size(20.dp),
                                ) else Spacer(
                                    Modifier
                                        .width(10.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(goalColor(c.colorIndex))
                                )
                            }
                            Spacer(Modifier.width(10.dp))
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
                                    (if (c.hidden) "숨김 · " else "") +
                                        (if (c.builtin) "${c.period?.label} 반복 · " else "") +
                                        "목표 ${goalCount(c)}개",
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
            onClick = { editing = Category(0L, "", null, 0) },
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
            text = { Text("'${c.name}' 카테고리를 삭제할까요?\n담긴 목표 ${goalCount(c)}개는 지워지지 않고 카테고리만 '없음'이 돼요.") },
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
private fun CategoryDialog(initial: Category, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var color by remember { mutableStateOf(initial.colorIndex) }
    var icon by remember { mutableStateOf(initial.icon) }
    val valid = initial.builtin || name.isNotBlank()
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
                    label = { Text("이름") }, placeholder = { Text("예: 건강, 공부, 회사") },
                    singleLine = true,
                )
                Text(
                    "이 카테고리에 담긴 목표는 아래 색상·아이콘을 함께 써요.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                }
                Text("색상", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 목표와 같은 색 목록을 한 줄에 10개씩
                GoalColors.indices.chunked(10).forEach { row ->
                    Row(
                        Modifier.height(28.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { i ->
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
                // 아이콘은 직접 만든 카테고리만 (목표가 고를 수 있는 카테고리)
                if (!initial.builtin) {
                Text("아이콘", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 맨 앞은 '없음'(목표마다 직접 고름), 나머지는 목표 아이콘과 같은 목록
                val c = goalColor(color)
                (listOf("") + GoalIcons).chunked(8).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { key ->
                            val on = key == icon
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (on) c.copy(alpha = 0.18f) else Color.Transparent)
                                    .border(
                                        if (on) 2.dp else 1.dp,
                                        if (on) c else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { icon = key },
                                contentAlignment = Alignment.Center,
                            ) {
                                val v = goalIconVector(key)
                                if (v != null) Icon(
                                    v, contentDescription = null,
                                    tint = if (on) c else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                ) else Text(
                                    "없음", fontSize = 9.sp,
                                    color = if (on) c else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // 마지막 줄이 짧으면 빈 칸으로 채워 칸 크기를 맞춘다
                        repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                if (initial.builtin) Store.setCategoryColor(initial.id, color)
                else Store.saveCategory(initial.copy(name = name.trim(), colorIndex = color, icon = icon))
                onDismiss()
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}