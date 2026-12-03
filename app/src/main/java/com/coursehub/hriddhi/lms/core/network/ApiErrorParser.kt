package com.coursehub.hriddhi.lms.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException

/**
 * Extracts clean, human-readable error messages from Retrofit HttpExceptions
 * and Supabase Kotlin SDK exceptions while stripping raw URLs, Headers, and Bearer JWTs.
 */
fun Throwable.toReadableApiMessage(fallback: String = "Request failed. Please try again."): String {
    if (this is HttpException) {
        val code = code()
        val rawBody = runCatching { response()?.errorBody()?.string() }.getOrNull()
        if (!rawBody.isNullOrBlank()) {
            val extracted = runCatching {
                val obj = Json.parseToJsonElement(rawBody).jsonObject
                obj["error"]?.jsonPrimitive?.content
                    ?: obj["message"]?.jsonPrimitive?.content
            }.getOrNull()
            if (!extracted.isNullOrBlank()) {
                return "$extracted (HTTP $code)"
            }
        }
        return "Server error (HTTP $code)"
    }

    val raw = message.orEmpty().trim()
    if (raw.isBlank()) return fallback

    // Strip Supabase Ktor/RestException verbose URL & Authorization header dumps
    val sanitized = raw
        .substringBefore("\nURL:")
        .substringBefore("URL:")
        .substringBefore("Headers:")
        .substringBefore("Authorization=")
        .trim()
        .lines()
        .firstOrNull { it.isNotBlank() }
        ?.trim()
        .orEmpty()

    if (sanitized.contains("row-level security policy", ignoreCase = true)) {
        return if (raw.contains("course-thumbnails", ignoreCase = true)) {
            "Thumbnail upload blocked by Supabase Storage RLS policy. Run the course-thumbnails SQL policy in Supabase SQL Editor."
        } else {
            "Action blocked by Supabase security policy (RLS). Check your admin permissions or SQL policies."
        }
    }

    return sanitized.take(220).ifBlank { fallback }
}
