package com.example.todo.data

import android.Manifest
import android.app.AlarmManager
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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.media.AudioManager
import android.media.RingtoneManager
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

    const val ACTION_REACHED = "com.example.todo.action.TIMER_REACHED"
    private const val DONE_CHANNEL_ID = "timer_done_v2"
    private const val DONE_NOTIFICATION_ID = 1003

    /** 현재 타이머 상태에 맞춰 알림을 띄우거나 지운다 */
    fun sync(context: Context) {
        scheduleReached(context)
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
            setInt(R.id.toggle, "setColorFilter", iconTint(context))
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

    /**
     * 도는 타이머가 오늘 목표 시간에 닿는 순간 알람을 맞춘다 (앱이 꺼져 있어도 울리도록 AlarmManager).
     * 멈췄거나 이미 목표를 채운 뒤 시작했으면 알람을 지운다.
     */
    private fun scheduleReached(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = broadcast(context, 3, ACTION_REACHED)
        val g = Store.goal(Store.runningGoalId)
        val remainSec = g?.let { it.goalAmount - Store.runningDayRecorded() } ?: 0L
        if (g == null || remainSec <= 0) {
            am.cancel(pi)
            return
        }
        val at = Store.runningStartedAt() + remainSec * 1000
        // 정확한 알람 권한이 없으면 조금 늦을 수 있는 알람으로 대신한다
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** 목표 시간 도달: 알림(소리 또는 진동)을 주고, 목표 설정에 따라 타이머를 멈춰 완료로 기록한다 */
    fun onReached(context: Context) {
        val g = Store.goal(Store.runningGoalId) ?: return
        // 알람이 늦거나 일찍 와도 실제로 채웠을 때만 처리
        if (Store.runningDayRecorded() + Store.elapsedSec() < g.goalAmount - 5) {
            scheduleReached(context)
            return
        }
        // 목표에서 고른 대로: 멈춰서 완료로 기록(기본) 또는 알림만 주고 계속 진행
        if (!g.keepRunning) Store.stopTimer()
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!canPost(context)) return
        if (nm.getNotificationChannel(DONE_CHANNEL_ID) == null) {
            // 이전 버전의 채널(소리 고정)은 지운다
            nm.deleteNotificationChannel("timer_done")
            nm.createNotificationChannel(
                NotificationChannel(DONE_CHANNEL_ID, "타이머 목표 달성", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "타이머가 목표 시간에 닿으면 알림 (소리 모드면 소리, 무음·진동 모드면 진동)"
                    // 소리·진동은 휴대폰 모드를 보고 아래에서 직접 낸다
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
        alert(context)
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("${g.title} 목표 달성")
            .setContentText(
                if (g.keepRunning) "${formatClock(g.goalAmount)} 채웠어요. 타이머는 계속 돌아요."
                else "${formatClock(g.goalAmount)} 채웠어요. 타이머를 멈추고 완료로 기록했어요."
            )
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        nm.notify(DONE_NOTIFICATION_ID, n)
    }

    /**
     * 알림 버튼 아이콘 색. 알림 배경은 휴대폰 다크 모드를 따르지만 아이콘은 앱 테마(라이트)를 따라
     * 다크 모드에서 검정으로 묻히므로, 휴대폰 모드를 보고 직접 칠한다
     */
    fun iconTint(context: Context): Int {
        val night = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return if (night) 0xFFFFFFFF.toInt() else 0xDE000000.toInt()
    }

    /** 휴대폰이 소리 모드면 알림음, 무음·진동 모드면 진동 */
    private fun alert(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        } else {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        }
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

/** 알림의 멈춤·재생 버튼, 멈춘 알림을 밀어서 지웠을 때, 목표 시간에 닿았을 때 */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context.applicationContext)
        when (intent.action) {
            TimerNotification.ACTION_PAUSE -> Store.pauseTimer()
            TimerNotification.ACTION_RESUME -> Store.resumeTimer()
            TimerNotification.ACTION_DISMISS -> Store.dismissPaused()
            TimerNotification.ACTION_REACHED -> TimerNotification.onReached(context)
        }
    }
}
