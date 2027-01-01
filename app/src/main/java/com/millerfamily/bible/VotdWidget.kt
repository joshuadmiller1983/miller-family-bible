package com.millerfamily.bible

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.millerfamily.bible.model.Books
import com.millerfamily.bible.model.VerseOfTheDay
import java.time.LocalDate

class VotdWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> manager.updateAppWidget(id, views(context)) }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, VotdWidget::class.java))
            if (ids.isEmpty()) return
            val built = views(context)
            ids.forEach { manager.updateAppWidget(it, built) }
        }

        private fun views(context: Context): RemoteViews {
            val (book, chapter, verse) = VerseOfTheDay.reference(LocalDate.now().dayOfYear)
            val reference = Books.byId(book).cite(chapter, verse)
            val text = runCatching {
                val app = context.applicationContext as BibleApp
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
            }.getOrNull() ?: "Open Miller Family Bible"
            val views = RemoteViews(context.packageName, R.layout.widget_votd)
            views.setTextViewText(R.id.widget_ref, reference)
            views.setTextViewText(R.id.widget_verse, text)
            val open = Intent(Intent.ACTION_VIEW, Uri.parse("millerbible://verse/$book/$chapter/$verse")).setPackage(context.packageName)
            val pending = PendingIntent.getActivity(context, 90, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            return views
        }
    }
}
