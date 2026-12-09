package com.example.todo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import com.example.todo.data.Store
import com.example.todo.data.ThemeMode
import com.example.todo.ui.TodoApp
import com.example.todo.ui.theme.Todo_ListTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            // 설정의 화면 모드. 기본은 휴대폰 설정(시스템)을 따른다
            val dark = when (Store.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 상태바·내비게이션 바 아이콘 색도 앱 모드에 맞춘다 (시스템과 다르게 골랐을 때 안 보이는 문제 방지)
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }
            Todo_ListTheme(darkTheme = dark) {
                TodoApp()
            }
        }
    }

    private companion object {
        // androidx.activity 기본값과 같은 반투명 내비게이션 바 색
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
