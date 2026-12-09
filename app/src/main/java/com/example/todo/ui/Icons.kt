package com.example.todo.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SmokeFree
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.todo.data.GoalType

/**
 * 목표 아이콘. 저장 값은 기존과 같은 이모지 문자열을 키로 쓰고(예전 데이터 호환),
 * 화면에는 단순한 선 아이콘으로 그린다.
 */
val GoalIconVectors: Map<String, ImageVector> = linkedMapOf(
    "🏃" to Icons.AutoMirrored.Outlined.DirectionsRun,
    "💪" to Icons.Outlined.FitnessCenter,
    "🧘" to Icons.Outlined.SelfImprovement,
    "🚶" to Icons.AutoMirrored.Outlined.DirectionsWalk,
    "💧" to Icons.Outlined.WaterDrop,
    "🥗" to Icons.Outlined.Restaurant,
    "💊" to Icons.Outlined.Medication,
    "😴" to Icons.Outlined.Hotel,
    "📚" to Icons.AutoMirrored.Outlined.MenuBook,
    "✏️" to Icons.Outlined.Edit,
    "📝" to Icons.Outlined.EditNote,
    "💻" to Icons.Outlined.Computer,
    "🎯" to Icons.Outlined.TrackChanges,
    "🏆" to Icons.Outlined.EmojiEvents,
    "💰" to Icons.Outlined.Savings,
    "🧹" to Icons.Outlined.CleaningServices,
    "🦷" to Icons.Outlined.MedicalServices,
    "🧠" to Icons.Outlined.Psychology,
    "🎵" to Icons.Outlined.MusicNote,
    "🎨" to Icons.Outlined.Palette,
    "🌱" to Icons.Outlined.Eco,
    "☀️" to Icons.Outlined.LightMode,
    "🌙" to Icons.Outlined.DarkMode,
    "☕" to Icons.Outlined.LocalCafe,
    "❤️" to Icons.Outlined.FavoriteBorder,
    "📱" to Icons.Outlined.PhoneAndroid,
    "⏰" to Icons.Outlined.Alarm,
    "📅" to Icons.Outlined.CalendarMonth,
    "🚭" to Icons.Outlined.SmokeFree,
    "🙏" to Icons.Outlined.VolunteerActivism,
)

fun goalIconVector(key: String): ImageVector? = GoalIconVectors[key]

/** 목표 유형 아이콘 */
val GoalType.icon: ImageVector
    get() = when (this) {
        GoalType.CHECK -> Icons.Outlined.CheckCircle
        GoalType.TIMER -> Icons.Outlined.Timer
        GoalType.COUNT -> Icons.Outlined.Pin
        GoalType.VALUE -> Icons.AutoMirrored.Outlined.TrendingUp
        GoalType.CHALLENGE -> Icons.Outlined.Flag
    }
