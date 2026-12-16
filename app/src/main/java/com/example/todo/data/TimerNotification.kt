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
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.todo.MainActivity
import com.example.todo.R

/**
 * 타이머 알림. 도는 동안에는 경과 시간과 멈춤 버튼을, 알림에서 멈춘 뒤에는 멈춘 시간과 재생 버튼을 보여준다.
 * 시간은 본문의 Chronometer 를 시스템이 직접 세므로 앱이 꺼져 있어도 알림창에서 계속 흘러간다.
 */
object TimerNotification {
    private const val CHANNEL_ID = "timer"
    private const val NOTIFICATION_ID = 1001
    const val ACTION_PAUSE = "com.example.todo.action.PAUSE_TIMER"
    const val ACTION_RESUME = "com.example.todo.action.RESUME_TIMER"
    const val ACTION_DISMISS = "com.example.todo.action.DISMISS_TIMER"

    /** 현재 타이머 상태에 맞춰 알림을 띄우거나 지운다 */
    fun sync(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val running = Store.goal(Store.runningGoalId)
        val goal = running ?: Store.goal(Store.pausedGoalId)
        if (goal == null) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        if (!canPost(context)) return
        ensureChannel(nm)
        val isRunning = running != null

        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = broadcast(context, 1, if (isRunning) ACTION_PAUSE else ACTION_RESUME)

        // 카드와 같게 '그날 누적 (+ 진행 중)' 시간을 보여준다
        val chronoBase = if (isRunning) {
            val base = Store.runningStartedAt() - Store.runningDayRecorded() * 1000
            // Chronometer 는 부팅 후 경과 시간 기준이라 벽시계 시각을 옮겨 준다
            SystemClock.elapsedRealtime() - (System.currentTimeMillis() - base)
        } else {
            SystemClock.elapsedRealtime() - Store.pausedDayRecorded() * 1000
        }
        // 본문: "00:10 / 30:00" (1시간 이상이면 1:00:00 형식)
        val goalClock = formatClock(goal.goalAmount)

        val content = RemoteViews(context.packageName, R.layout.notification_timer).apply {
            setTextViewText(R.id.title, goal.title)
            setChronometer(R.id.chronometer, chronoBase, "%s / $goalClock", isRunning)
            // 멈춘 Chronometer 는 형식을 적용하지 않으므로 글자를 직접 넣는다
            if (!isRunning) {
                setTextViewText(R.id.chronometer, "${formatClock(Store.pausedDayRecorded())} / $goalClock")
            }
            setImageViewResource(R.id.toggle, if (isRunning) R.drawable.ic_notif_pause else R.drawable.ic_notif_play)
            setContentDescription(R.id.toggle, if (isRunning) "멈춤" else "재생")
            setOnClickPendingIntent(R.id.toggle, toggle)
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            // 커스텀 레이아웃을 못 그리는 곳(잠금화면 요약 등)에서 쓸 기본 문구
            .setContentTitle(goal.title)
            .setContentText("목표 $goalClock")
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(content)
            .setShowWhen(false)
            // 도는 중에는 밀어서 지울 수 없고, 멈춘 뒤에는 지울 수 있다
            .setOngoing(isRunning)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp)
        if (!isRunning) builder.setDeleteIntent(broadcast(context, 2, ACTION_DISMISS))

        nm.notify(NOTIFICATION_ID, builder.build())
    }

    private fun broadcast(context: Context, code: Int, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, TimerActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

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

/** 알림의 멈춤·재생 버튼, 멈춘 알림을 밀어서 지웠을 때 */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context.applicationContext)
        when (intent.action) {
            TimerNotification.ACTION_PAUSE -> Store.pauseTimer()
            TimerNotification.ACTION_RESUME -> Store.resumeTimer()
            TimerNotification.ACTION_DISMISS -> Store.dismissPaused()
        }
    }
}
