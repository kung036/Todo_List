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
import com.example.todo.data.Store
import com.example.todo.data.Task
import com.example.todo.data.ko
import java.time.LocalDate

/** 날짜별 할 일. 한 번 하면 끝나는 일이며, 이전 날짜에 못 끝낸 일을 가져올 수 있다. */
@Composable
fun TasksScreen(contentPadding: PaddingValues) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var input by rememberSaveable { mutableStateOf("") }
    var showCopy by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val list = Store.tasksOn(date).sortedWith(compareBy({ it.done }, { it.id }))
    val doneCount = list.count { it.done }
    val candidates = Store.copyCandidates(date)

    fun submit() {
        if (input.isNotBlank()) {
            Store.addTask(input, date)
            input = ""
        }
    }

    if (showCopy) CopyDialog(date, candidates) { showCopy = false }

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
            Text("할 일", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArrowButton("‹") { date = date.minusDays(1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${date.monthValue}월 ${date.dayOfMonth}일 (${date.dayOfWeek.ko()})" + if (date == today) " · 오늘" else "",
                        fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    )
                    Text(
                        if (list.isEmpty()) "할 일이 없어요" else "$doneCount / ${list.size} 완료",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ArrowButton("›") { date = date.plusDays(1) }
            }
            if (date != today) {
                Text(
                    "오늘로 돌아가기",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { date = today }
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
                    placeholder = { Text("할 일 추가") },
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

/** 이전 날짜에 못 끝낸 할 일을 골라서 이 날로 복사 */
@Composable
private fun CopyDialog(date: LocalDate, candidates: List<Task>, onDismiss: () -> Unit) {
    // 바로 전날 것은 기본 선택
    var picked by remember { mutableStateOf(candidates.filter { it.date == date.minusDays(1) }.map { it.id }.toSet()) }
    fun label(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일 (${d.dayOfWeek.ko()})"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("못 끝낸 할 일 가져오기") },
        text = {
            Column {
                Text(
                    "${label(date)}에 추가할 항목을 골라 주세요.",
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
                                Text(label(t.date), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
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
