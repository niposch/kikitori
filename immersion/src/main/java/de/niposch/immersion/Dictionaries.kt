package de.niposch.immersion

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import de.niposch.yomitori.MainActivity
import de.niposch.yomitori.Protocol
import de.niposch.yomitori.downloads.Downloads
import de.niposch.yomitori.downloads.DownloadsActivity
import de.niposch.yomitori.handover.HandOver
import de.niposch.yomitori.handover.HandOverActivity
import de.niposch.yomitori.handover.Sharing
import kotlin.concurrent.thread

/** Whose dictionaries, settings and Anki setup Kikitori uses: Yomitori's, or its own (docs/immersion/dictionaries.md) */
internal object Dictionaries {
    /** What the home screen asks about, once each time it comes to be so */
    enum class Notice {
        NOTHING,
        /** Nothing looks words up: there's no Yomitori, or no longer */
        NONE,
        /** Kikitori has its own, and now there's Yomitori too */
        BOTH,
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var mirroring = false

    fun notice(shared: Boolean?, installed: Boolean, inUse: Boolean) = when {
        shared == false -> if (installed) Notice.BOTH else Notice.NOTHING
        inUse -> Notice.NOTHING
        else -> Notice.NONE
    }

    private fun notice(context: Context) =
        if (Yomitori.own(context) == null) Notice.NOTHING else notice(Sharing.chosen(context), Yomitori.installed(context) != null, Yomitori.inUse(context) != null)

    /** The user was just asked, or chose */
    fun asked(context: Context) { Settings(context).noticed = notice(context).name }

    /** The home screen is in front: says what's new about the two apps, and keeps up the copy of Yomitori's settings */
    fun homeShown(activity: Activity) {
        val app = activity.applicationContext
        thread(name = "dictionaries") {
            val now = notice(app)
            val settings = Settings(app)
            when (Yomitori.inUse(app)?.own) {
                true -> settings.withYomitori = false
                false -> settings.withYomitori = true
                null -> Unit
            }
            if (now.name != settings.noticed) main.post {
                // It counts as said only if it was seen: a video may have been opened in the meantime
                val inFront = (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: !activity.isFinishing
                if (inFront && now.name != settings.noticed) {
                    settings.noticed = now.name
                    tell(activity, now)
                }
            }
            if (!mirroring && Yomitori.own(app) != null && Sharing.chosen(app) != false && Yomitori.installed(app) != null && Sharing.mirrorDue(app)) {
                mirroring = true // once, if it doesn't answer
                runCatching { HandOver.mirror(app) }.onFailure { Log.w(ImmersionSession.TAG, "Couldn't copy Yomitori's settings", it) }
            }
        }
    }

    private fun tell(activity: Activity, notice: Notice) {
        when (notice) {
            Notice.NOTHING -> Unit
            // The first start wasn't gone through
            Notice.NONE -> if (!Settings(activity).learningPicked) FirstStartActivity.open(activity)
                else if (Settings(activity).learned.any { it in Yomitori.NEWEST_KNOWS }) FirstStartActivity.open(activity, dictionaries = true)
            Notice.BOTH -> AlertDialog.Builder(activity)
                .setTitle(R.string.dictionaries_both)
                .setMessage(R.string.dictionaries_both_text)
                .setPositiveButton(R.string.dictionaries_share) { _, _ -> DictionariesActivity.open(activity) }
                .setNegativeButton(R.string.dictionaries_keep_separate, null)
                .showRounded(activity)
        }
    }

    /** Whether a word in [language] has nowhere to go, though Kikitori could have a dictionary for it: before another app gets it, the user is asked */
    fun missing(context: Context, language: String) =
        language.substringBefore('-') in Yomitori.NEWEST_KNOWS && !Settings(context).otherApp && Yomitori.own(context) != null && Yomitori.inUse(context) == null

    /** Whether Yomitori was shared and is gone, so that Kikitori has its settings, and knows which dictionaries it had */
    fun remembers(context: Context) = Yomitori.own(context) != null && Sharing.wanted(context).isNotEmpty() && Yomitori.installed(context) == null && !Yomitori.ownSetUp(context)

    /** Whether words went to Yomitori until it was uninstalled */
    fun gone(context: Context) = Yomitori.own(context) != null && Yomitori.installed(context) == null && !Yomitori.ownSetUp(context) && (Settings(context).withYomitori || Sharing.wanted(context).isNotEmpty())

    fun downloadSame(activity: Activity) {
        separate(activity)
        DownloadsActivity.askToNotify(activity)
        Downloads.start(activity, Sharing.wanted(activity))
        if (activity !is PageActivity) DictionariesActivity.open(activity)
    }

    /** Kikitori gets dictionaries of its own for [languages]: the same as Yomitori had, if it was uninstalled, or those picked */
    fun manageHere(activity: Activity, settings: Settings, languages: List<String>) {
        if (!remembers(activity)) return choose(activity, settings, languages)
        AlertDialog.Builder(activity)
            .setTitle(R.string.dictionaries_same)
            .setMessage(R.string.dictionaries_same_text)
            .setPositiveButton(R.string.dictionaries_same_download) { _, _ -> downloadSame(activity) }
            .setNegativeButton(R.string.dictionaries_same_choose) { _, _ -> choose(activity, settings, languages) }
            .showRounded(activity)
    }

    private fun choose(activity: Activity, settings: Settings, languages: List<String>) {
        separate(activity)
        Lookup.setUp(activity, Yomitori.own(activity) ?: return, languages, settings.translation)
    }

    fun separate(context: Context) {
        Sharing.choose(context, own = true)
        asked(context)
    }

    fun share(context: Context) {
        Sharing.choose(context, own = false)
        asked(context)
    }

    /** Which it is, in a few words */
    fun mode(context: Context) = when (Yomitori.inUse(context)?.own) {
        true -> R.string.dictionaries_separate
        false -> R.string.dictionaries_shared
        null -> if (gone(context)) R.string.dictionaries_gone else R.string.dictionaries_none
    }

    /** What that means, in a sentence */
    fun about(context: Context) = when (Yomitori.inUse(context)?.own) {
        true -> R.string.dictionaries_separate_now
        false -> R.string.dictionaries_shared_now
        null -> if (gone(context)) R.string.dictionaries_gone_now else R.string.dictionaries_none_now
    }

    fun summary(context: Context): String = context.getString(R.string.dictionaries_summary, context.getString(mode(context)), context.getString(about(context)))
}

/**
 * The page that says whether Kikitori shares Yomitori's dictionaries, settings and Anki setup or manages its
 * own, and changes it. Yomitori's settings open it too.
 */
class DictionariesActivity : PageActivity() {
    private val settings by lazy { Settings(this) }
    private val yomitori get() = Yomitori.installed(this)
    private val languages get() = settings.learned.filter { it in Yomitori.NEWEST_KNOWS }
    private var asked = 0
    /** What was tapped before it was known what the two have, which takes a moment if Yomitori has to be started */
    private var waiting: ((Found) -> Unit)? = null

    private class Found(val theirs: HandOver.Offer?, val here: HandOver.Offer?, val coming: Boolean)

    override fun onResume() {
        super.onResume()
        look()
    }

    override fun onPause() {
        super.onPause()
        asked++
    }

    private fun look() {
        val question = ++asked
        if (page.childCount == 0) show(null)
        worker.execute {
            val own = Yomitori.own(applicationContext)
            val found = Found(
                if (own == null) null else HandOver.offer(applicationContext),
                if (own == null) null else HandOver.here(applicationContext),
                own?.dictionaryFor(applicationContext, "") == Yomitori.Dictionary.COMING,
            )
            runOnUiThread {
                if (question != asked || isDestroyed) return@runOnUiThread
                show(found)
                waiting?.let { waiting = null; it(found) }
                if (found.coming) page.postDelayed({ if (question == asked) look() }, AGAIN_MS)
            }
        }
    }

    private fun show(found: Found?) {
        val inUse = Yomitori.inUse(this)
        // The mode is what this page is about, so it's the title
        start(getString(when (inUse?.own) { true -> R.string.dictionaries_separate_title; false -> R.string.dictionaries_shared_title; null -> R.string.dictionaries_title }), above = getString(R.string.dictionaries_title).takeIf { inUse != null })
        val installed = yomitori
        val own = Yomitori.own(this)
        text(getString(if (inUse != null) R.string.dictionaries_text else if (Dictionaries.gone(this)) R.string.dictionaries_gone_now else R.string.dictionaries_none_text), size = 16f, top = 8)
        choice(
            R.string.dictionaries_shared, getString(if (installed == null) R.string.dictionaries_shared_missing else R.string.dictionaries_shared_text),
            found?.theirs?.takeIf { installed != null }?.let(::describe), on = inUse?.own == false,
        ) { if (inUse?.own != false) once(found, ::share) }
        choice(
            R.string.dictionaries_separate, getString(if (own == null) R.string.dictionaries_separate_old else R.string.dictionaries_separate_text),
            found?.here?.takeIf { it.titles.isNotEmpty() || inUse?.own == true }?.let { if (found.coming) getString(R.string.dictionaries_downloading) else describe(it) }, on = inUse?.own == true,
        ) { if (own != null && inUse?.own != true) once(found, ::separate) }
        when (inUse?.own) {
            true -> {
                val empty = found != null && !found.coming && found.here?.words != true
                if (empty) button(R.string.first_choose_dictionaries, main = true) { Dictionaries.manageHere(this, settings, languages) }
                button(R.string.dictionaries_settings, main = !empty) { startActivity(Intent(this, MainActivity::class.java)) }
            }
            false -> {
                button(R.string.first_open_yomitori, main = true) { packageManager.getLaunchIntentForPackage(inUse.component.packageName)?.let(::startActivity) }
                val left = found?.here?.takeIf { it.titles.isNotEmpty() }
                if (left != null) button(R.string.dictionaries_delete_offer, main = false) { offerToDelete(left, found.theirs) }
            }
            null -> Unit
        }
    }

    private fun once(found: Found?, then: (Found) -> Unit) = if (found == null) waiting = then else then(found)

    private fun describe(offer: HandOver.Offer): String {
        val dictionaries = if (offer.titles.isEmpty()) getString(R.string.dictionaries_empty)
        else resources.getQuantityString(R.plurals.dictionaries_count, offer.titles.size, offer.titles.size, Formatter.formatShortFileSize(this, offer.bytes))
        return dictionaries + "\n" + (offer.anki?.let { getString(R.string.dictionaries_deck, it) } ?: getString(R.string.dictionaries_no_deck))
    }

    /** One of the two, with whether it's the one [on] */
    private fun choice(title: Int, about: String, has: String?, on: Boolean, pick: () -> Unit) {
        add(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(20), dp(16))
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(colors.ink.alpha(40)),
                rounded(if (on) colors.now else colors.card, dp(20)).apply { if (on) setStroke(dp(2), this@DictionariesActivity.colors.blue) }, null,
            )
            isSelected = on
            addView(RadioButton(context).apply {
                setText(title)
                textSize = 20f
                isChecked = on
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                setTextColor(colors.ink)
                buttonTintList = android.content.res.ColorStateList.valueOf(if (on) colors.blue else colors.sub)
            })
            fun line(text: String, color: Int) = addView(TextView(context).apply {
                this.text = text
                textSize = 14f
                setTextColor(color)
                setPadding(dp(32), dp(4), 0, 0)
            })
            if (on) line(getString(R.string.dictionaries_in_use), colors.blue)
            line(about, colors.sub)
            if (has != null) line(has, colors.ink)
            setOnClickListener { pick() }
        }, top = 16)
    }

    /** Yomitori's from now on. If only Kikitori has any, Yomitori takes them over */
    private fun share(found: Found) {
        val yomitori = yomitori ?: return Updates.openYomitori(this, null)
        if (yomitori.fit != Yomitori.Fit.FITS) return UpdateDialog.show(this, yomitori, {})
        val here = found.here?.takeIf { it.titles.isNotEmpty() }
        // Yomitori could only take over half of them
        if (found.coming && found.theirs?.words != true) return Toast.makeText(this, R.string.dictionaries_wait, Toast.LENGTH_LONG).show()
        if (here?.words == true && found.theirs?.words != true) {
            val taking = Intent(Protocol.TAKE_OVER).setPackage(yomitori.component.packageName)
            // One from before it could take over
            if (found.theirs == null || runCatching { startActivity(taking) }.isFailure) Updates.openYomitori(this, yomitori)
            return
        }
        Dictionaries.share(this)
        show(found)
        if (found.theirs?.words == false) Lookup.setUp(this, yomitori, languages, settings.translation) else if (here != null) offerToDelete(here, found.theirs)
    }

    /** What Kikitori had for itself only takes up storage now */
    private fun offerToDelete(here: HandOver.Offer, theirs: HandOver.Offer?) {
        val only = here.titles - theirs?.titles.orEmpty().toSet()
        val text = getString(R.string.dictionaries_delete_text, Formatter.formatShortFileSize(this, here.bytes)) +
            if (only.isEmpty()) "" else "\n\n" + getString(R.string.dictionaries_delete_only, only.joinToString(", "))
        AlertDialog.Builder(this)
            .setTitle(R.string.dictionaries_delete)
            .setMessage(text)
            .setPositiveButton(R.string.dictionaries_delete_do) { _, _ ->
                worker.execute {
                    runCatching { HandOver.deleteHere(applicationContext) }.onFailure { Log.w(ImmersionSession.TAG, "Couldn't delete the dictionaries", it) }
                    runOnUiThread { if (!isDestroyed) look() }
                }
            }
            .setNegativeButton(R.string.dictionaries_delete_keep, null)
            .showRounded(this)
    }

    /** Kikitori's own from now on: those it still has, a copy of Yomitori's, or others */
    private fun separate(found: Found) {
        when {
            found.here?.words == true -> { Dictionaries.separate(this); look() }
            found.theirs?.words == true -> @Suppress("DEPRECATION") startActivityForResult(HandOverActivity.intent(this), COPY)
            else -> Dictionaries.manageHere(this, settings, languages)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != COPY) return
        if (resultCode == RESULT_OK) Dictionaries.separate(this)
        else if (resultCode == HandOverActivity.RESULT_SEPARATE) Dictionaries.manageHere(this, settings, languages)
    }

    internal companion object {
        private const val COPY = 1
        private const val AGAIN_MS = 2000L

        fun open(activity: Activity) = activity.startActivity(Intent(activity, DictionariesActivity::class.java))
    }
}
