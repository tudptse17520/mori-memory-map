package com.mori.memorymap.feature.auth

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Debug-only passive accessibility tool for the dedicated AVD. Focus/click actions let real TalkBack announce a node;
 * `speech` reads TalkBack's own "Display speech output" overlay window (what TalkBack actually spoke).
 * Never logs editable values: evidence contains labels, lengths, flags and action results only. The speech overlay is
 * logged verbatim, so runs use synthetic inputs only.
 */
class AccessibilityProbe : AccessibilityService() {
    override fun onServiceConnected() { active = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() { active = null; super.onDestroy() }

    private fun AccessibilityNodeInfo.all(into: MutableList<AccessibilityNodeInfo> = mutableListOf()):
        MutableList<AccessibilityNodeInfo> {
        into += this
        for (i in 0 until childCount) getChild(i)?.all(into)
        return into
    }

    /** Texts in windows TalkBack owns (its "Display speech output" overlay shows the current utterance). */
    private fun speechTexts(): List<String> = windows.mapNotNull { it.root }
        .filter { it.packageName?.startsWith("com.google.android.marvin") == true }
        .flatMap { it.all() }.mapNotNull { it.text?.toString() }

    /** Accessible label of an editor: its own description, else the description/text of its non-editable children. */
    private fun AccessibilityNodeInfo.label(): String? = contentDescription?.toString()
        ?: (0 until childCount).mapNotNull { getChild(it) }.filter { !it.isEditable }
            .firstNotNullOfOrNull { (it.contentDescription ?: it.text)?.toString() }

    private fun AccessibilityNodeInfo.describe(): String {
        val sensitive = if (Build.VERSION.SDK_INT >= 34) isAccessibilityDataSensitive else null
        val children = (0 until childCount).mapNotNull { getChild(it) }
            .joinToString(",") { "{cd=${it.contentDescription} text=${if (it.isEditable) "<editor>" else it.text}}" }
        return "label=${label()} ownCd=$contentDescription hint=$hintText editable=$isEditable password=$isPassword " +
            "sensitive=$sensitive enabled=$isEnabled clickable=$isClickable length=${text?.length} masked=${text?.let { t -> t.isNotEmpty() && t.all { it == '•' } }} focused=$isFocused a11yFocused=$isAccessibilityFocused " +
            "error=${error != null} children=[$children]"
    }

    fun command(intent: Intent) {
        val action = intent.getStringExtra("action") ?: "focus"
        if (action == "speech") {
            speechTexts().forEach { Log.i(TAG, "speech text=$it") }
            return
        }
        if (action == "watch") {
            // Samples the overlay every 100 ms for `ms` (default 3000) and logs each new utterance once, so short
            // utterances replaced by the next one (e.g. by the usage hint) are not missed.
            val until = android.os.SystemClock.uptimeMillis() + intent.getIntExtra("ms", 3_000)
            val seen = mutableListOf<String>()
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            fun sample() {
                speechTexts().filter { it != "TalkBack" && it !in seen }.forEach { seen += it; Log.i(TAG, "speech text=$it") }
                if (android.os.SystemClock.uptimeMillis() < until) handler.postDelayed(::sample, 100)
                else Log.i(TAG, "watch done")
            }
            sample()
            return
        }
        val nodes = rootInActiveWindow?.all().orEmpty()
        if (action == "order") {
            // Accessibility tree order (pre-order) of the stops a screen reader makes: a focus root (screen-reader
            // focusable or clickable) with the labels it combines, or a labelled node outside any focus root.
            // Roles and states only; editable values are never logged.
            fun AccessibilityNodeInfo.own(): String? =
                (contentDescription ?: if (isEditable) null else text)?.toString()
            fun AccessibilityNodeInfo.root(): Boolean =
                (android.os.Build.VERSION.SDK_INT >= 28 && isScreenReaderFocusable) || isClickable
            fun AccessibilityNodeInfo.insideRoot(): Boolean {
                var p = parent
                while (p != null) { if (p.root()) return true; p = p.parent }
                return false
            }
            var i = 0
            nodes.filter { it.isVisibleToUser && !it.insideRoot() && (it.root() || it.own() != null) }.forEach { n ->
                val label = if (n.root()) n.all().mapNotNull { it.own() }.joinToString(" | ") else n.own()
                Log.i(TAG, "order ${i++} \"$label\" class=${n.className?.toString()?.substringAfterLast('.')} " +
                    "clickable=${n.isClickable} enabled=${n.isEnabled} selected=${n.isSelected} heading=${android.os.Build.VERSION.SDK_INT >= 28 && n.isHeading}")
            }
            return
        }
        nodes.filter { it.isEditable }.forEach { Log.i(TAG, "editor ${it.describe()}") }
        val label = intent.getStringExtra("label").orEmpty()
        var node = nodes.firstOrNull {
            if (intent.getBooleanExtra("editor", false)) it.isEditable && it.label() == label
            else !it.isEditable && (it.text?.toString() == label || it.contentDescription?.toString() == label)
        }
        // "click" and "focusbutton" act on the clickable node a TalkBack user lands on, not on its label child.
        if (action == "click" || action == "focusbutton") {
            while (node != null && !node.isClickable) node = node.parent
        }
        val args = Bundle()
        val code = when (action) {
            "click" -> AccessibilityNodeInfo.ACTION_CLICK
            "input" -> {
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    intent.getStringExtra("value"))
                AccessibilityNodeInfo.ACTION_SET_TEXT
            }
            "selection" -> {
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 2)
                AccessibilityNodeInfo.ACTION_SET_SELECTION
            }
            "tree" -> null
            "equals" -> {
                // Compares the exposed text with an expected synthetic value; logs only the boolean.
                Log.i(TAG, "equals label=$label match=${node?.text?.toString() == intent.getStringExtra("value")}")
                null
            }
            else -> AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS
        }
        val result = if (code == null) null else node?.performAction(code, args) ?: false
        node?.refresh()
        Log.i(TAG, "action=$action label=$label found=${node != null} result=$result " +
            "${node?.describe()} selection=${node?.textSelectionStart}:${node?.textSelectionEnd}")
    }

    companion object {
        private const val TAG = "MoriA11yProbe"
        var active: AccessibilityProbe? = null
            private set
    }
}

/** Only packaged in debug; exported solely for explicit ADB test commands on the dedicated AVD. */
class AccessibilityProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { AccessibilityProbe.active?.command(intent) }
}
