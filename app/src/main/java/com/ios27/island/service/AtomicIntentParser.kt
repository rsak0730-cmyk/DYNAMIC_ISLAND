package com.ios27.island.service

import com.ios27.island.data.AtomicIntentKind
import java.util.Locale

/** Conservative action-first parser for travel, delivery, calendar and live-score notifications. */
object AtomicIntentParser {
    data class Parsed(val kind: AtomicIntentKind, val title: String, val detail: String, val sideText: String = "")

    private val pnrPattern = Regex("\\b(?:PNR\\s*[:#-]?\\s*)?([A-Z0-9]{10})\\b", RegexOption.IGNORE_CASE)
    private val coachPattern = Regex("\\b(?:coach|car|coach no\\.?)[ :#-]*([A-Z]?[0-9]{1,2})\\b", RegexOption.IGNORE_CASE)
    private val seatPattern = Regex("\\b(?:seat|berth)\\s*(?:no\\.?\\s*)?[:#-]?\\s*([A-Z]?[0-9]{1,3})\\b", RegexOption.IGNORE_CASE)
    private val timePattern = Regex("\\b([0-2]?[0-9]:[0-5][0-9])\\b")
    private val pinPattern = Regex("\\b(?:otp|pin|code|delivery code|ride pin)\\D{0,20}(\\d{4})\\b", RegexOption.IGNORE_CASE)
    private val etaPattern = Regex("\\b(\\d{1,2})\\s*(?:mins?|minutes?)\\b", RegexOption.IGNORE_CASE)
    private val scorePattern = Regex("([A-Za-z][A-Za-z .&'-]{1,24})\\s+(\\d{1,3}(?:/\\d{1,2})?)\\s*(?:\\(([^)]{1,16})\\))?")
    private val minutePattern = Regex("\\b(\\d{1,3})\\s*(?:st|nd|rd|th)?\\s*(?:min|minute|overs?)\\b", RegexOption.IGNORE_CASE)

    fun parse(packageName: String, title: String, body: String): Parsed? {
        val text = "$title $body".trim()
        val lower = text.lowercase(Locale.ROOT)
        val pkg = packageName.lowercase(Locale.ROOT)
        val firstScore = scorePattern.findAll(text).take(2).toList()
        val sportsContext = listOf("cricket", "football", "soccer", "vs", "innings", "overs", "premier league", "ipl", "score").any(lower::contains) ||
            listOf("cricbuzz", "espn", "hotstar", "sports").any(pkg::contains)
        if (sportsContext && firstScore.size >= 2) {
            val left = firstScore[0]
            val right = firstScore[1]
            val matchTime = minutePattern.find(text)?.groupValues?.get(1)?.let { "$it′" } ?: "LIVE"
            return Parsed(AtomicIntentKind.SPORTS, "${left.groupValues[1].trim()} ${left.groupValues[2]}  ·  ${right.groupValues[1].trim()} ${right.groupValues[2]}", "Live match", "${left.groupValues[3].ifBlank { right.groupValues[3] }} $matchTime".trim())
        }
        val deliveryContext = listOf("uber", "ola", "zomato", "swiggy", "blinkit", "delivery", "driver", "ride", "order").any { pkg.contains(it) || lower.contains(it) }
        val pin = pinPattern.find(text)?.groupValues?.get(1)
        val eta = etaPattern.find(text)?.groupValues?.get(1)
        if (deliveryContext && (pin != null || eta != null)) {
            val detail = listOfNotNull(pin?.let { "PIN $it" }, eta?.let { "$it min" }).joinToString(" • ")
            return Parsed(AtomicIntentKind.DELIVERY, "Delivery / Ride", detail, eta?.let { "$it min" }.orEmpty())
        }
        val coach = coachPattern.find(text)?.groupValues?.get(1)
        val seat = seatPattern.find(text)?.groupValues?.get(1)
        val time = timePattern.find(text)?.groupValues?.get(1)
        val travelContext = listOf("pnr", "train", "flight", "ticket", "boarding", "movie", "cinema", "showtime", "booking", "coach", "seat").any(lower::contains) || coach != null || seat != null
        if (travelContext && (coach != null || seat != null || time != null || pnrPattern.find(text) != null)) {
            val detail = listOfNotNull(coach?.let { "Coach $it" }, seat?.let { "Seat $it" }, time).joinToString(" • ")
                .ifBlank { pnrPattern.find(text)?.groupValues?.get(1)?.let { "PNR $it" } ?: title }
            return Parsed(AtomicIntentKind.TICKET, "Ticket / Travel", detail)
        }
        val reminderContext = listOf("starts in", "starting in", "class reminder", "meeting", "calendar", "event reminder", "lecture").any(lower::contains)
        val countdown = Regex("(?:starts?|beginning)\\s+in\\s+([\\w ]{1,18})", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()
        if (reminderContext && (countdown != null || lower.contains("reminder") || lower.contains("meeting"))) {
            return Parsed(AtomicIntentKind.CALENDAR, title.ifBlank { "Upcoming event" }, countdown?.let { "Starts in $it" } ?: body.ifBlank { "Upcoming reminder" }, "SNOOZE_5")
        }
        return null
    }
}
