package com.example.todo.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.net.Uri
import com.example.todo.AmountInputActivity
import com.example.todo.MainActivity
import com.example.todo.R
import java.time.LocalDate

/**
 * 오늘 알림: 오늘 아직 안 한 목표·할 일을 하나씩 알림으로 띄우고, 알림의 버튼으로 바로 처리한다.
 * - 버튼은 앱의 목표 카드와 같다: 완료 체크·할 일 ☐ / 횟수 − + / 타이머 + ▶ / 목표치·챌린지 +
 * - + (직접 입력)는 앱을 열지 않고 입력 창만 띄운다
 * - 끝낸 것은 알림을 지운다. 타이머가 도는 목표는 타이머 알림이 따로 있어 여기서는 뺀다
 */
object TodayNotification {
    private const val CHANNEL_ID = "today"
    /** 이 알림들의 태그 앞부분 (지울 알림을 찾을 때) */
    private const val TAG_PREFIX = "today"
    private const val GOAL_TAG = "today:g:"
    private const val TASK_TAG = "today:t:"
    const val ACTION_GOAL = "com.example.todo.action.TODAY_GOAL"
    const val ACTION_TASK = "com.example.todo.action.TODAY_TASK"
    const val ACTION_MINUS = "com.example.todo.action.TODAY_MINUS"
    const val EXTRA_ID = "id"

    /** 알림에 보일 내용. 바뀌었는지 비교하는 데도 쓴다 */
    fun key(): String {
        if (!Store.todayNotif) return ""
        val d = LocalDate.now()
        val goals = pendingGoals(d).joinToString { "${it.id}:${it.title}:${Store.progressLabel(it, d)}" }
        val tasks = pendingTasks(d).joinToString { "${it.id}:${it.title}:${Store.childrenOf(it.id).count { c -> c.done }}" }
        return "$d|$goals|$tasks"
    }

    private fun pendingGoals(d: LocalDate): List<Goal> =
        Store.goals.filter {
            !Store.isGoalHidden(it) && it.scheduledOn(d) && !Store.doneToday(it, d) &&
                it.id != Store.runningGoalId && it.id != Store.pausedGoalId
        }

    private fun pendingTasks(d: LocalDate): List<Task> = Store.topTasksOn(d).filter { !it.done }

    fun sync(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val d = LocalDate.now()
        val goals = if (Store.todayNotif) pendingGoals(d) else emptyList()
        val tasks = if (Store.todayNotif) pendingTasks(d) else emptyList()

        // 이제 안 보여줄 것(끝냈거나 지운 것)의 알림을 지운다
        val keep = goals.map { GOAL_TAG + it.id }.toSet() + tasks.map { TASK_TAG + it.id }
        nm.activeNotifications
            .filter { it.packageName == context.packageName && it.tag?.startsWith(TAG_PREFIX) == true && it.tag !in keep }
            .forEach { nm.cancel(it.tag, it.id) }
        if (goals.isEmpty() && tasks.isEmpty()) return
        if (!TimerNotification.canPost(context)) return
        ensureChannel(nm)

        goals.forEach { g ->
            val sub = Store.progressLabel(g, d).takeIf { !(g.type == GoalType.CHECK && g.isPerDay) } ?: "오늘 할 목표"
            // 앱의 목표 카드와 같은 버튼: 완료 체크 ☐ / 횟수 − + / 타이머 + ▶ / 목표치·챌린지 +
            val input = Btn(R.drawable.ic_notif_plus, "직접 입력", inputScreen(context, g.id))
            val (second, main) = when (g.type) {
                GoalType.CHECK -> null to Btn(R.drawable.ic_notif_box, "완료", action(context, ACTION_GOAL, g.id))
                GoalType.COUNT -> Btn(R.drawable.ic_notif_minus, "1 빼기", action(context, ACTION_MINUS, g.id)) to
                    Btn(R.drawable.ic_notif_plus, "1 더하기", action(context, ACTION_GOAL, g.id))
                GoalType.TIMER -> input to Btn(R.drawable.ic_notif_play, "시작", action(context, ACTION_GOAL, g.id))
                else -> null to input
            }
            nm.notify(GOAL_TAG + g.id, 0, base(context, GOAL_TAG + g.id, g.title, sub, main, second).build())
        }
        tasks.forEach { t ->
            val kids = Store.childrenOf(t.id)
            val sub = if (kids.isEmpty()) "오늘 할 일" else "오늘 할 일 · 하위 ${kids.count { it.done }}/${kids.size}"
            val main = Btn(R.drawable.ic_notif_box, "완료", action(context, ACTION_TASK, t.id))
            nm.notify(TASK_TAG + t.id, 0, base(context, TASK_TAG + t.id, t.title, sub, main, null).build())
        }
    }

    /** 알림 오른쪽의 아이콘 버튼 */
    private class Btn(val icon: Int, val desc: String, val intent: PendingIntent)

    /**
     * 알림 하나: 접힌 상태에서도 버튼을 바로 누를 수 있게 본문을 직접 그린다.
     * 타이머 알림처럼 하나하나 따로 뜨게 한다.
     */
    private fun base(context: Context, key: String, title: String, text: String, main: Btn, second: Btn?) =
        Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            // 알림마다 다른 그룹: 시스템이 앱 알림을 하나로 자동 묶지 않게 한다
            .setGroup(key)
            // 커스텀 본문을 못 그리는 곳에서 쓸 기본 문구
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(RemoteViews(context.packageName, R.layout.notification_today_item).apply {
                setTextViewText(R.id.title, title)
                setTextViewText(R.id.sub, text)
                fun bind(id: Int, b: Btn) {
                    setViewVisibility(id, View.VISIBLE)
                    setImageViewResource(id, b.icon)
                    setInt(id, "setColorFilter", TimerNotification.iconTint(context))
                    setContentDescription(id, b.desc)
                    setOnClickPendingIntent(id, b.intent)
                }
                bind(R.id.action, main)
                second?.let { bind(R.id.action2, it) }
            })
            // 끝낼 때까지 밀어서 지울 수 없다 (끄려면 설정에서)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** + (직접 입력): 앱을 열지 않고 입력 창만 띄운다 */
    private fun inputScreen(context: Context, goalId: Long): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, AmountInputActivity::class.java)
            .setData(Uri.parse("todo://input/$goalId"))
            .putExtra(AmountInputActivity.EXTRA_ID, goalId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 알림마다 다른 PendingIntent 가 되도록 data 에 id 를 넣는다 */
    private fun action(context: Context, act: String, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, TodayActionReceiver::class.java)
                .setAction(act)
                .setData(Uri.parse("todo://$act/$id"))
                .putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "오늘 목표·할 일", NotificationManager.IMPORTANCE_LOW).apply {
                description = "오늘 아직 안 한 목표와 할 일을 알림창에서 보고 처리"
                setShowBadge(false)
            }
        )
    }
}

/** 오늘 알림의 체크·+·재생 버튼 */
class TodayActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context.applicationContext)
        val id = intent.getLongExtra(TodayNotification.EXTRA_ID, 0L)
        val today = LocalDate.now()
        when (intent.action) {
            TodayNotification.ACTION_GOAL -> {
                val g = Store.goal(id) ?: return
                if (g.type == GoalType.TIMER) Store.startTimer(g, today)
                // 이미 끝낸 것을 다시 눌러 체크가 풀리지 않게 한다
                else if (!Store.isDone(g, today)) Store.tap(g, today)
            }
            TodayNotification.ACTION_MINUS -> Store.goal(id)?.let { Store.minus(it, today) }
            TodayNotification.ACTION_TASK -> Store.task(id)?.takeIf { !it.done }?.let { Store.toggleTask(it) }
        }
        Store.refreshTodayNotification()
    }
}
