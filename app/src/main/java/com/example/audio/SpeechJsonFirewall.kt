package com.example.audio

import com.example.agent.AgentTools

/**
 * Strict TTS JSON & code firewall.
 * Guarantees Omni NEVER reads raw tool-call JSON (e.g. `{"tool":"list_installed_apps",...}`),
 * `<think>` reasoning traces, or fenced code blocks aloud.
 */
object SpeechJsonFirewall {
    private val fencedRegex = Regex("""```[\s\S]*?```""")
    private val thinkRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
    private val urlRegex = Regex("""https?://\S+""")
    private val toolKeyPattern = Regex(""""(?:tool|arguments|args|params|parameters|tool_calls|function)"\s*:""")

    /**
     * Returns true if [raw] contains raw JSON tool payload that should be blocked or scrubbed before speech.
     */
    fun containsToolJson(raw: String): Boolean {
        val noThink = AgentTools.stripThinkingBlocks(raw)
        if (AgentTools.parseToolCall(noThink) != null) return true
        if (toolKeyPattern.containsMatchIn(noThink) && noThink.contains("{") && noThink.contains("}")) return true
        return false
    }

    /**
     * Cleans [raw] for spoken TTS output. Returns empty string if the entire message was raw JSON/code.
     */
    fun sanitizeForSpeech(raw: String): String {
        var text = raw.replace(thinkRegex, " ")
        text = text.replace(fencedRegex, " ")

        // Strip any balanced JSON objects/arrays that look like tool calls or structured payloads
        val candidates = AgentTools.extractBalancedJsonCandidates(text)
        for (cand in candidates) {
            if (toolKeyPattern.containsMatchIn(cand) || (cand.startsWith("{") && cand.contains("\":"))) {
                text = text.replace(cand, " ")
            }
        }

        // Remove leftover inline JSON markers, markdown formatting, and raw URLs
        text = text
            .replace(urlRegex, "link")
            .replace(Regex("""\[(\d+)]"""), " ")
            .replace(Regex("""[#*_>`~|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Final safety net: if leftover text still looks mostly like JSON punctuation, mute it
        val punctCount = text.count { it == '{' || it == '}' || it == '[' || it == ']' }
        if (text.isNotEmpty() && punctCount >= 4 && punctCount.toFloat() / text.length > 0.12f) {
            return ""
        }
        return text
    }
}
