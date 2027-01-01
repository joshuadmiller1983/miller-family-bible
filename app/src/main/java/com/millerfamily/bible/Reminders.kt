package com.millerfamily.bible

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.millerfamily.bible.model.Dates
import com.millerfamily.bible.model.ReadingDay
import com.millerfamily.bible.model.ReadingPlans
import com.millerfamily.bible.model.ReadingSlice
import com.millerfamily.bible.model.VerseOfTheDay
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> ReminderScheduler.schedule(context)
            ReminderScheduler.VOTD -> {
                showVerse(context)
                ReminderScheduler.schedule(context)
            }
            ReminderScheduler.PLAN -> {
                showPlan(context)
                ReminderScheduler.schedule(context)
            }
        }
    }

    private fun showVerse(context: Context) {
        val app = context.applicationContext as BibleApp
        val (book, chapter, verse) = VerseOfTheDay.reference(LocalDate.now().dayOfYear)
        val text = runCatching {
            app.scripture.open()
            if (com.millerfamily.bible.BuildConfig.USER_EDITION) app.builtin.open()
            val translation = app.settings.translation
            val bundledId = if (translation == "mft") "bsb" else translation
            val bundled = app.scripture.verse(bundledId, book, chapter, verse)
            val noteEnglish = if (translation != "mft") {
                null
            } else if (com.millerfamily.bible.BuildConfig.USER_EDITION) {
                app.builtin.get(book, chapter, verse)?.englishTranslation
            } else {
                app.notes.get(book, chapter, verse)?.englishTranslation
            }
            com.millerfamily.bible.model.VerseDisplay.text(translation, noteEnglish, bundled)
        }.getOrNull().orEmpty()
        val bookName = com.millerfamily.bible.model.Books.byId(book).cite(chapter, verse)
        notify(context, 71, "Verse of the day", "$bookName  $text", book, chapter, verse)
        VotdWidget.refresh(context)
    }

    private fun showPlan(context: Context) {
        val app = context.applicationContext as BibleApp
        val plan = planFor(app)
        val done = app.notes.planDays(app.settings.activePlan).keys
        val next = plan.firstOrNull { it.index !in done }
        val body = next?.label() ?: "This reading plan is finished."
        notify(context, 72, "Today’s reading", body, next?.slices?.firstOrNull()?.bookId ?: 1, next?.slices?.firstOrNull()?.chapter ?: 1, 1)
    }

    private fun notify(context: Context, id: Int, title: String, body: String, book: Int, chapter: Int, verse: Int) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).setData(android.net.Uri.parse("millerbible://verse/$book/$chapter/$verse")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bible)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    companion object {
        private const val CHANNEL = "reminders"

        fun planFor(app: BibleApp) = when (app.settings.activePlan) {
            "nt-90" -> ReadingPlans.nt90()
            "gospels-30" -> ReadingPlans.gospels30()
            "psalms-proverbs" -> ReadingPlans.psalmsProverbs()
            "custom" -> {
                val parts = app.settings.customPlan.split(",").mapNotNull { it.toIntOrNull() }
                if (parts.size == 3) ReadingPlans.custom(parts[0], parts[1], parts[2]) else ReadingPlans.bibleYear()
            }
            else -> savedPlan(app) ?: ReadingPlans.bibleYear()
        }

        private fun savedPlan(app: BibleApp): List<ReadingDay>? {
            val body = app.notes.savedPlans().firstOrNull { it.first == app.settings.activePlan }?.third ?: return null
            val pack = com.millerfamily.bible.model.PlanShare.parse(body) ?: return null
            return pack.days.mapIndexed { index, day ->
                val slices = day.passages.mapNotNull { passage ->
                    when (val jump = com.millerfamily.bible.model.Books.parseJump(passage)) {
                        is com.millerfamily.bible.model.JumpTarget.Chapter -> ReadingSlice(jump.bookId, jump.chapter)
                        is com.millerfamily.bible.model.JumpTarget.Verse -> ReadingSlice(jump.ref.bookId, jump.ref.chapter)
                        null -> null
                    }
                }
                ReadingDay(index, slices.ifEmpty { listOf(ReadingSlice(1, 1)) })
            }
        }
    }
}

object ReminderScheduler {
    const val VOTD = "com.millerfamily.bible.VOTD"
    const val PLAN = "com.millerfamily.bible.PLAN"

    fun schedule(context: Context) {
        val app = context.applicationContext as BibleApp
        val alarm = context.getSystemService(AlarmManager::class.java)
        if (app.settings.votdEnabled) arm(context, alarm, VOTD, app.settings.votdMinute) else cancel(context, alarm, VOTD)
        if (app.settings.planReminder) arm(context, alarm, PLAN, app.settings.planMinute) else cancel(context, alarm, PLAN)
    }

    private fun arm(context: Context, alarm: AlarmManager, action: String, minute: Int) {
        val whenMs = Dates.nextAlarm(System.currentTimeMillis(), minute)
        val pending = pending(context, action)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pending)
    }

    private fun cancel(context: Context, alarm: AlarmManager, action: String) {
        alarm.cancel(pending(context, action))
    }

    private fun pending(context: Context, action: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        val request = if (action == VOTD) 81 else 82
        return PendingIntent.getBroadcast(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
