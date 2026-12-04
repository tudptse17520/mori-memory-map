package com.mori.memorymap.feature.friends

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Links in chat text (owner 2026-12-03: "bạn bè gửi link, ấn vô sẽ điều hướng đến trang/app theo đường link"). Finds
 * web addresses ("https://…", "www.…", "shopee.vn/…"), e-mail is left as text. Ranges end before trailing punctuation.
 * Pure.
 */
internal fun chatLinks(text: String): List<Pair<IntRange, String>> {
    if (text.length < 4) return emptyList()
    val out = mutableListOf<Pair<IntRange, String>>()
    for (match in LINK.findAll(text)) {
        var value = match.value
        var end = match.range.last
        while (value.isNotEmpty() && value.last() in ".,!?;:)]}'\"…") {
            if (value.last() == ')' && value.count { it == '(' } >= value.count { it == ')' }) break
            value = value.dropLast(1); end--
        }
        val start = match.range.first
        if (start > 0 && text[start - 1] == '@') continue
        if (!value.contains('.') || value.length < 4) continue
        val host = value.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
        if (!value.contains("://") && !value.startsWith("www.", ignoreCase = true) && host.substringAfterLast('.') !in TLDS) continue
        val url = if (value.contains("://")) value else "https://$value"
        out += (start..end) to url
    }
    return out
}

private val LINK = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+|\b[a-z0-9][a-z0-9-]*(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:/[^\s<>"]*)?""")
private val TLDS = setOf("com", "vn", "net", "org", "io", "app", "dev", "me", "co", "info", "edu", "gov", "tv", "ly", "gl", "be",
    "to", "ai", "xyz", "store", "shop", "online", "site", "link", "page", "uk", "us", "jp", "kr", "sg", "asia")

/** Opens [url] in the app that handles it (YouTube, Facebook, Shopee…), else the browser; nothing when none can. */
internal fun openChatLink(context: Context, url: String) {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return
    val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
}

/** [text] with every link underlined and tappable; the rest unchanged. */
internal fun AnnotatedString.Builder.appendLinked(text: String, ink: Color, context: Context) {
    var at = 0
    for ((range, url) in chatLinks(text)) {
        if (range.first > at) append(text.substring(at, range.first))
        val style = TextLinkStyles(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
            pressedStyle = SpanStyle(color = ink, background = ink.copy(alpha = .18f), textDecoration = TextDecoration.Underline))
        pushLink(LinkAnnotation.Url(url, style) { openChatLink(context, url) })
        append(text.substring(range.first, range.last + 1))
        pop()
        at = range.last + 1
    }
    if (at < text.length) append(text.substring(at))
}
