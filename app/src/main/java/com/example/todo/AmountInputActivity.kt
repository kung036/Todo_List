package com.example.todo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.todo.data.Store
import com.example.todo.data.ThemeMode
import com.example.todo.ui.AmountDialog
import com.example.todo.ui.theme.Todo_ListTheme
import java.time.LocalDate

/** 알림의 + 버튼: 앱을 열지 않고 목표치·챌린지·타이머(분)의 양을 바로 입력하는 창 */
class AmountInputActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        val goal = Store.goal(intent.getLongExtra(EXTRA_ID, 0L))
        if (goal == null) {
            finish()
            return
        }
        setContent {
            val dark = when (Store.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            Todo_ListTheme(darkTheme = dark) {
                AmountDialog(goal, LocalDate.now()) { finish() }
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
    }
}
