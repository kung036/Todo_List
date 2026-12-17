package com.example.todo.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.todo.data.Store
import com.example.todo.data.ThemeMode

/** 설정: 화면 모드 (시스템 설정 따르기 + 해/달 토글) */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val followSystem = Store.themeMode == ThemeMode.SYSTEM
    val dark = when (Store.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArrowButton("‹", onClose)
            Text("설정", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "화면 모드", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("시스템 설정 따르기", fontWeight = FontWeight.SemiBold)
                            Text(
                                "휴대폰의 다크 모드 설정에 맞춰요",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = followSystem,
                            // 끄면 지금 보이는 모드로 고정
                            onCheckedChange = { on ->
                                Store.setTheme(if (on) ThemeMode.SYSTEM else if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    // 시스템 설정을 따르는 동안은 흐리게 하고 바꿀 수 없음
                    Row(
                        Modifier
                            .alpha(if (followSystem) 0.4f else 1f)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (dark) "다크 모드" else "라이트 모드", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (followSystem) "시스템 설정 따르기를 끄면 직접 고를 수 있어요" else "직접 고른 모드예요",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SunMoonToggle(dark, enabled = !followSystem) {
                            Store.setTheme(if (dark) ThemeMode.LIGHT else ThemeMode.DARK)
                        }
                    }
                }
            }

            Text(
                "날짜", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("한 주의 시작", fontWeight = FontWeight.SemiBold)
                        Text(
                            "주간 목표·달력·잔디의 주 구분",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ChipRow(
                        listOf(true, false), com.example.todo.data.WeekStart.monday,
                        { if (it) "월요일" else "일요일" }, { Store.setWeekStartMonday(it) },
                        // ChipRow 는 가로를 꽉 채우므로 칩 너비만큼만 차지하게 해 오른쪽 끝에 붙인다
                        modifier = Modifier.width(IntrinsicSize.Max),
                    )
                }
            }

            Text(
                "알림", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("알림창에 오늘 목표·할 일", fontWeight = FontWeight.SemiBold)
                        Text(
                            "알림창에서 보고 바로 체크할 수 있어요",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = Store.todayNotif, onCheckedChange = { Store.setTodayNotification(it) })
                }
            }
        }
    }
}

/** 해(라이트) / 달(다크) 토글 */
@Composable
private fun SunMoonToggle(dark: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val trackWidth = 76.dp
    val thumb = 32.dp
    val pad = 4.dp
    val x by animateDpAsState(if (dark) trackWidth - thumb - pad else pad, label = "thumb")
    val track by animateColorAsState(if (dark) Color(0xFF1E2A4A) else Color(0xFF8EC5FF), label = "track")
    Box(
        Modifier
            .width(trackWidth)
            .height(thumb + pad * 2)
            .clip(RoundedCornerShape(50))
            .background(track)
            .clickable(enabled = enabled, onClick = onToggle),
    ) {
        // 반대편 자리에 흐린 아이콘 (눌렀을 때 바뀔 모드)
        Icon(
            if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, contentDescription = null,
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier
                .align(if (dark) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 10.dp)
                .size(16.dp),
        )
        Box(
            Modifier
                .offset(x = x, y = pad)
                .size(thumb)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(if (dark) Color(0xFF2E3B60) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, contentDescription = null,
                tint = if (dark) Color(0xFFD6E2FF) else Color(0xFFF2A93B),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
