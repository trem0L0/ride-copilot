package com.ridecopilot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class LocalFeedbackMessage(
    val id: String,
    val timestampMs: Long,
    val category: String, // "BUG", "QUESTION", "IDEA", "PARSE_ISSUE"
    val body: String,
    val includedLogs: Boolean,
    val delivered: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestamp_ms", timestampMs)
        put("category", category)
        put("body", body)
        put("included_logs", includedLogs)
        put("delivered", delivered)
    }

    companion object {
        fun fromJson(obj: JSONObject): LocalFeedbackMessage? = runCatching {
            LocalFeedbackMessage(
                id = obj.optString("id", UUID.randomUUID().toString()),
                timestampMs = obj.optLong("timestamp_ms", System.currentTimeMillis()),
                category = obj.optString("category", "QUESTION"),
                body = obj.optString("body", ""),
                includedLogs = obj.optBoolean("included_logs", false),
                delivered = obj.optBoolean("delivered", false)
            )
        }.getOrNull()?.takeIf { it.body.isNotBlank() }
    }
}

data class ThreadMessageItem(
    val id: String,
    val timestampMs: Long,
    val fromTeam: Boolean,
    val author: String,
    val category: String,
    val body: String,
    val statusLabel: String
)

class FeedbackStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSentMessages(): List<LocalFeedbackMessage> {
        val raw = prefs.getString(KEY_SENT_JSON, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<LocalFeedbackMessage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            LocalFeedbackMessage.fromJson(obj)?.let { out.add(it) }
        }
        return out
    }

    fun addSentMessage(category: String, body: String, includedLogs: Boolean): LocalFeedbackMessage {
        val item = LocalFeedbackMessage(
            id = "fb_${UUID.randomUUID().toString().take(10)}",
            timestampMs = System.currentTimeMillis(),
            category = category,
            body = body.trim(),
            includedLogs = includedLogs,
            delivered = false
        )
        val updated = (getSentMessages() + item).takeLast(MAX_MESSAGES)
        saveSentMessages(updated)
        return item
    }

    fun markDelivered(id: String) {
        val updated = getSentMessages().map { if (it.id == id) it.copy(delivered = true) else it }
        saveSentMessages(updated)
    }

    fun seenReplyIds(): Set<String> =
        prefs.getStringSet(KEY_SEEN_REPLIES, emptySet()) ?: emptySet()

    fun markRepliesSeen(replyIds: Collection<String>) {
        if (replyIds.isEmpty()) return
        val updated = LinkedHashSet(seenReplyIds())
        updated.addAll(replyIds)
        prefs.edit().putStringSet(KEY_SEEN_REPLIES, updated).apply()
    }

    fun notifiedReplyIds(): Set<String> =
        prefs.getStringSet(KEY_NOTIFIED_REPLIES, emptySet()) ?: emptySet()

    fun markReplyNotified(replyId: String) {
        val updated = LinkedHashSet(notifiedReplyIds())
        updated.add(replyId)
        prefs.edit().putStringSet(KEY_NOTIFIED_REPLIES, updated).apply()
    }

    fun unreadReplyCount(replies: List<FeedbackReply>): Int {
        val seen = seenReplyIds()
        return replies.count { it.id !in seen }
    }

    fun buildMergedThread(
        replies: List<FeedbackReply>,
        lang: String,
        driverLabel: String
    ): List<ThreadMessageItem> {
        val items = mutableListOf<ThreadMessageItem>()

        for (r in replies) {
            val ts = runCatching { Instant.parse(r.timestampIso).toEpochMilli() }.getOrDefault(0L)
            val txt = r.message
            if (txt.isNotBlank()) {
                items.add(
                    ThreadMessageItem(
                        id = r.id,
                        timestampMs = ts,
                        fromTeam = true,
                        author = r.author,
                        category = "TEAM",
                        body = txt,
                        statusLabel = if (ts > 0L) formatDateTime(ts) else ""
                    )
                )
            }
        }

        for (m in getSentMessages()) {
            val delivery = if (m.delivered) {
                AppStrings.feedbackStatusSent(lang)
            } else {
                AppStrings.feedbackStatusQueued(lang)
            }
            val logsTag = if (m.includedLogs) " · logs" else ""
            items.add(
                ThreadMessageItem(
                    id = m.id,
                    timestampMs = m.timestampMs,
                    fromTeam = false,
                    author = driverLabel,
                    category = m.category,
                    body = m.body,
                    statusLabel = "${formatDateTime(m.timestampMs)} · $delivery$logsTag"
                )
            )
        }

        return items.sortedBy { it.timestampMs }
    }

    private fun saveSentMessages(items: List<LocalFeedbackMessage>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SENT_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "ride_copilot_feedback"
        private const val KEY_SENT_JSON = "sent_messages_json"
        private const val KEY_SEEN_REPLIES = "seen_reply_ids"
        private const val KEY_NOTIFIED_REPLIES = "notified_reply_ids"
        private const val MAX_MESSAGES = 80
        private val TIME_FMT = DateTimeFormatter.ofPattern("dd/MM HH:mm")

        fun formatDateTime(timestampMs: Long): String =
            Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).format(TIME_FMT)
    }
}
