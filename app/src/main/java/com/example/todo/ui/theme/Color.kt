package com.example.todo.ui.theme

import androidx.compose.ui.graphics.Color

val Grass = Color(0xFF6F9CEB) // 파스텔 파랑
val GrassDark = Color(0xFF82A8FF)

/** 목표에 지정할 수 있는 색상 */
val GoalColors = listOf(
    Color(0xFF6F9CEB), // 파랑 (파스텔)
    Color(0xFF2BA39A), // 청록
    Color(0xFF2F9E55), // 초록
    Color(0xFF6E5BD6), // 남색
    Color(0xFFA25BD6), // 보라
    Color(0xFFD6589E), // 분홍
    Color(0xFFE5534B), // 빨강
    Color(0xFFF0883E), // 주황
    Color(0xFFD4A72C), // 노랑
    Color(0xFF6E7781), // 회색
)

fun goalColor(index: Int): Color = GoalColors[index.mod(GoalColors.size)]

val GoalIcons = listOf(
    "🏃", "💪", "🧘", "🚶", "💧", "🥗",
    "💊", "😴", "📚", "✏️", "📝", "💻",
    "🎯", "🏆", "💰", "🧹", "🦷", "🧠",
    "🎵", "🎨", "🌱", "☀️", "🌙", "☕",
    "❤️", "📱", "⏰", "📅", "🚭", "🙏",
)
