package de.niposch.immersion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import de.niposch.yomitori.Protocol

/** The way to a newer Kikitori or Yomitori. The update itself is NewTube's (`AppUpdates`). */
internal object Updates {
    const val KIKITORI = "https://github.com/niposch/kikitori"
    private const val YOMITORI = "https://github.com/niposch/yomitori"
    /** NewTube's update sheet: opened without extras, it checks and shows what there is */
    const val SHEET = "com.newtube.mobile.ui.update.MobileUpdateActivity"

    /** A debug build has no updates of its own: the page with the releases then */
    fun openKikitori(activity: Activity) {
        val sheet = Intent().setClassName(activity, SHEET)
        if (Yomitori.isDebug(activity) || !start(activity, sheet)) openPage(activity, KIKITORI)
    }

    /** Yomitori's own update page, or where to get it */
    fun openYomitori(activity: Activity, yomitori: Yomitori?) {
        val page = yomitori?.let { Intent(Protocol.CHECK_UPDATE).addCategory(Intent.CATEGORY_DEFAULT).setPackage(it.component.packageName) }
        if (page == null || !start(activity, page)) openPage(activity, YOMITORI)
    }

    private fun openPage(activity: Activity, repository: String) = start(activity, Intent(Intent.ACTION_VIEW, Uri.parse("$repository/releases/latest")))

    private fun start(activity: Activity, intent: Intent) = runCatching { activity.startActivity(intent) }.isSuccess
}

/** Says why a word can't be looked up, with the way out of it. */
internal object UpdateDialog {
    fun goneText(activity: Activity) = if (Dictionaries.remembers(activity)) R.string.dictionaries_gone_text else R.string.dictionaries_gone_empty

    /** No [yomitori]: there's none, or none for the [language], which an update may change. [onStay] if the user doesn't go for the update, [onOther] if another dictionary app is to have the word */
    fun show(activity: Activity, yomitori: Yomitori?, onStay: () -> Unit, language: String = "ja", onOther: (() -> Unit)? = null) {
        if (yomitori == null && language.substringBefore('-') !in Yomitori.NEWEST_KNOWS) {
            AlertDialog.Builder(activity)
                .setTitle(R.string.immersion_no_dictionary_title)
                .setMessage(activity.getString(R.string.immersion_no_other_app, Settings.nameOf(language)))
                .setPositiveButton(android.R.string.ok) { _, _ -> onStay() }
                .setOnCancelListener { onStay() }
                .showRounded(activity)
            return
        }
        val old = if (yomitori == null) Yomitori.inUse(activity)?.takeIf { it.needsUpdateFor(language) } else null
        if (old != null) {
            AlertDialog.Builder(activity)
                .setTitle(R.string.immersion_yomitori_old_title)
                .setMessage(activity.getString(R.string.immersion_yomitori_old_language, Settings.nameOf(language)))
                .setPositiveButton(R.string.immersion_update_yomitori) { _, _ -> Updates.openYomitori(activity, old) }
                .setNegativeButton(R.string.immersion_not_now) { _, _ -> onStay() }
                .setOnCancelListener { onStay() }
                .showRounded(activity)
            return
        }
        if (yomitori == null && Yomitori.own(activity) != null) {
            val gone = Dictionaries.gone(activity)
            AlertDialog.Builder(activity)
                .setTitle(if (gone) R.string.dictionaries_gone else R.string.dictionaries_choose)
                .setMessage(if (gone) goneText(activity) else R.string.dictionaries_choose_text)
                .setPositiveButton(if (gone) R.string.dictionaries_gone_download else R.string.dictionaries_here) { _, _ -> if (Dictionaries.remembers(activity)) Dictionaries.downloadSame(activity) else Settings(activity).let { settings -> Dictionaries.manageHere(activity, settings, settings.learned.filter { it in Yomitori.NEWEST_KNOWS }) } }
                .setNegativeButton(R.string.immersion_get_yomitori) { _, _ -> Updates.openYomitori(activity, null) }
                .setNeutralButton(if (onOther != null) R.string.dictionaries_other_app else R.string.immersion_not_now) { _, _ -> (onOther ?: onStay)() }
                .setOnCancelListener { onStay() }
                .showRounded(activity)
            return
        }
        val own = yomitori?.fit == Yomitori.Fit.KIKITORI_TOO_OLD
        val (title, text, button) = when {
            yomitori == null -> Triple(R.string.immersion_no_dictionary_title, R.string.immersion_no_dictionary, R.string.immersion_get_yomitori)
            own -> Triple(R.string.immersion_kikitori_old_title, R.string.immersion_kikitori_old, R.string.immersion_update_kikitori)
            else -> Triple(R.string.immersion_yomitori_old_title, R.string.immersion_yomitori_old, R.string.immersion_update_yomitori)
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(text)
            .setPositiveButton(button) { _, _ -> if (own) Updates.openKikitori(activity) else Updates.openYomitori(activity, yomitori) }
            .setNegativeButton(R.string.immersion_not_now) { _, _ -> onStay() }
            .setOnCancelListener { onStay() }
            .showRounded(activity)
    }
}

/** Opened by Yomitori, if this app is too old for it. Takes nothing from the intent. */
class CheckUpdateActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Updates.openKikitori(this)
        finish()
    }
}
