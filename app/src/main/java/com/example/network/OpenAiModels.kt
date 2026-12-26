package com.example.network

sealed interface StreamEvent {
    data class ThinkingDelta(val text: String) : StreamEvent
    data class ContentDelta(val text: String) : StreamEvent
    data class Completed(val fullContent: String, val fullThinking: String) : StreamEvent
    data class Error(val message: String) : StreamEvent
}

data class ChatPromptMessage(
    val role: String,
    val content: String,
    val imageBase64: String? = null,
)
