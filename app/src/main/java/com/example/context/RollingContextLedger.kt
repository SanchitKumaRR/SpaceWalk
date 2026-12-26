package com.example.context

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContextLedgerEntry(
    val id: Long = 0L,
    val dayKey: String,
    val role: String, // "user", "assistant", "tool", "screen", "app", "system"
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ContextLedgerSnapshot(
    val dayKey: String,
    val entries: List<ContextLedgerEntry>,
    val renderedText: String,
    val charCount: Int,
    val maxChars: Int = RollingContextLedger.MAX_CONTEXT_CHARS,
    val wasResetReason: String? = null,
)

/**
 * Pure JVM-testable Daily + 5,000-character Rolling Context Ledger.
 *
 * Guarantees Omni ALWAYS knows everything that happened across chats, tool executions,
 * app switches, and screen reads — resetting automatically when:
 * 1. The calendar day changes (`YYYY-MM-DD`), OR
 * 2. Total accumulated ledger characters exceed [MAX_CONTEXT_CHARS] (5,000).
 */
object RollingContextLedger {

    const val MAX_CONTEXT_CHARS = 5_000

    fun currentDayKey(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(nowMs))
    }

    fun formatLine(entry: ContextLedgerEntry): String {
        val tag = when (entry.role.lowercase()) {
            "user" -> "USER"
            "assistant" -> "OMNI"
            "tool" -> "TOOL"
            "screen" -> "SCREEN"
            "app" -> "APP"
            else -> "NOTE"
        }
        val compact = entry.summary
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(420)
        return "[$tag] $compact"
    }

    /**
     * Evaluates whether the ledger should reset given the stored day key and current entries.
     * Returns null if no reset is needed, or a concise human reason ("new_day" / "char_limit").
     */
    fun checkResetReason(
        storedDayKey: String,
        todayKey: String,
        currentCharCount: Int,
        incomingChars: Int = 0,
        maxChars: Int = MAX_CONTEXT_CHARS,
    ): String? = when {
        storedDayKey.isNotBlank() && storedDayKey != todayKey -> "new_day"
        (currentCharCount + incomingChars) > maxChars -> "char_limit"
        else -> null
    }

    /**
     * Pure functional append with automatic daily and 5,000-char reset semantics.
     */
    fun append(
        existing: List<ContextLedgerEntry>,
        storedDayKey: String,
        role: String,
        summary: String,
        nowMs: Long = System.currentTimeMillis(),
        maxChars: Int = MAX_CONTEXT_CHARS,
    ): ContextLedgerSnapshot {
        val today = currentDayKey(nowMs)
        val cleanSummary = summary.replace(Regex("\\s+"), " ").trim().take(600)
        if (cleanSummary.isEmpty()) {
            val rendered = render(existing)
            return ContextLedgerSnapshot(today, existing, rendered, rendered.length, maxChars, null)
        }

        val incoming = ContextLedgerEntry(
            dayKey = today,
            role = role,
            summary = cleanSummary,
            timestampMs = nowMs,
        )
        val currentRendered = render(existing)
        val incomingLine = formatLine(incoming)
        val reason = checkResetReason(
            storedDayKey = storedDayKey,
            todayKey = today,
            currentCharCount = currentRendered.length,
            incomingChars = incomingLine.length + 1,
            maxChars = maxChars,
        )

        val nextEntries = if (reason != null) {
            listOf(incoming)
        } else {
            existing + incoming
        }
        val rendered = render(nextEntries).take(maxChars)
        return ContextLedgerSnapshot(
            dayKey = today,
            entries = nextEntries,
            renderedText = rendered,
            charCount = rendered.length,
            maxChars = maxChars,
            wasResetReason = reason,
        )
    }

    fun render(entries: List<ContextLedgerEntry>): String =
        entries.joinToString("\n") { formatLine(it) }

    fun buildPromptSection(
        dayKey: String,
        entries: List<ContextLedgerEntry>,
        maxChars: Int = MAX_CONTEXT_CHARS,
    ): String {
        if (entries.isEmpty()) return ""
        val body = render(entries).takeLast(maxChars)
        return buildString {
            appendLine("=== DAILY CONTEXT LEDGER ($dayKey • ${body.length}/$maxChars chars) ===")
            appendLine("Everything that happened earlier today (auto-resets daily or at $maxChars chars):")
            appendLine(body)
            appendLine("=== END DAILY CONTEXT LEDGER ===")
        }.trim()
    }
}
