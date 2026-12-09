package com.example.todo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

enum class Tab(val label: String, val icon: ImageVector) {
    GOALS("목표", Icons.Outlined.TrackChanges),
    TASKS("할 일", Icons.Outlined.Checklist),
    GRASS("잔디", Icons.Outlined.GridView),
    CALENDAR("달력", Icons.Outlined.CalendarMonth),
}

private enum class Mode { MAIN, EDIT, DETAIL, CATEGORIES, SETTINGS }

@Composable
fun TodoApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.GOALS) }
    var mode by rememberSaveable { mutableStateOf(Mode.MAIN) }
    // EDIT: 0 이면 새 목표. DETAIL: 보고 있는 목표
    var goalId by rememberSaveable { mutableLongStateOf(0L) }
    var editReturnsToDetail by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }

    // 자정이 지나면 '오늘'을 보고 있던 경우 새 날짜로 이동
    LaunchedEffect(Unit) {
        var today = LocalDate.now()
        while (true) {
            delay(30_000)
            val now = LocalDate.now()
            if (now != today) {
                if (date == today) date = now
                today = now
            }
        }
    }

    val openGoal: (Long) -> Unit = { goalId = it; mode = Mode.DETAIL }

    when (mode) {
        Mode.EDIT -> {
            val close = { mode = if (editReturnsToDetail) Mode.DETAIL else Mode.MAIN }
            BackHandler(onBack = close)
            GoalEditScreen(goalId.takeIf { it != 0L }, onClose = close)
        }
        Mode.DETAIL -> {
            BackHandler { mode = Mode.MAIN }
            GoalDetailScreen(
                goalId,
                onClose = { mode = Mode.MAIN },
                onEdit = { editReturnsToDetail = true; mode = Mode.EDIT },
            )
        }
        Mode.CATEGORIES -> {
            BackHandler { mode = Mode.MAIN }
            CategoryScreen(onClose = { mode = Mode.MAIN })
        }
        Mode.SETTINGS -> {
            BackHandler { mode = Mode.MAIN }
            SettingsScreen(onClose = { mode = Mode.MAIN })
        }
        Mode.MAIN -> Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            // 모든 탭 공통 상단 줄: 앱 이름 + 설정(⚙)
            topBar = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        // 스크롤해도 아래 내용이 비치지 않도록 배경을 칠한 고정 줄
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "``TODO``", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { mode = Mode.SETTINGS },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Settings, contentDescription = "설정", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            },
            floatingActionButton = {
                if (tab == Tab.GOALS || tab == Tab.CALENDAR) {
                    FloatingActionButton(
                        onClick = { goalId = 0L; editReturnsToDetail = false; mode = Mode.EDIT },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(18.dp),
                    ) { Text("+", fontSize = 28.sp) }
                }
            },
        ) { padding ->
            when (tab) {
                Tab.GOALS -> GoalsScreen(date, { date = it }, openGoal, onManageCategories = { mode = Mode.CATEGORIES }, contentPadding = padding)
                Tab.TASKS -> TasksScreen(padding)
                Tab.GRASS -> GrassScreen(padding, openGoal)
                Tab.CALENDAR -> CalendarScreen(date, { date = it }, openGoal, padding)
            }
        }
    }
}
