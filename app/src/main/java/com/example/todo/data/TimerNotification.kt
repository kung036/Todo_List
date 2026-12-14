package com.example.todo.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import com.example.todo.MainActivity
import com.example.todo.R

/**
 * 타이머가 도는 동안 휴대폰 알림창(상태바)에 띄우는 진행 중 알림.
 * 시간은 시스템 크로노미터가 직접 세므로 앱이 꺼져 있어도 알림창에서 계속 흘러간다.
 */
object TimerNotification {
    private const val CHANNEL_ID = "timer"
    private const val NOTIFICATION_ID = 1001
    const val ACTION_STOP = "com.example.todo.action.STOP_TIMER"

    /** 현재 타이머 상태에 맞춰 알림을 띄우거나 지운다 */
    fun sync(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val goal = Store.goal(Store.runningGoalId)
        if (goal == null) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        if (!canPost(context)) return
        ensureChannel(nm)

        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, TimerStopReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 카드와 같게 '그날 누적 + 진행 중' 시간을 보여준다
        val base = Store.runningStartedAt() - Store.runningDayRecorded() * 1000

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(goal.title)
            .setContentText("목표 ${formatDuration(goal.goalAmount)}")
            .setWhen(base)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_stat_timer), "정지", stop,
                ).build()
            )
        // Android 16+: 상태바 칩·잠금화면에 실시간 알림으로 올려 달라고 요청
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) builder.setRequestPromotedOngoing(true)

        nm.notify(NOTIFICATION_ID, builder.build())
    }

    /** Android 13+ 에서는 알림 권한이 있어야 한다 */
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "타이머", NotificationManager.IMPORTANCE_LOW).apply {
                description = "타이머가 도는 동안 알림창에 경과 시간을 표시"
                setShowBadge(false)
            }
        )
    }
}

/** 알림의 '정지' 버튼 */
class TimerStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TimerNotification.ACTION_STOP) return
        Store.init(context.applicationContext)
        Store.stopTimer()
    }
}
