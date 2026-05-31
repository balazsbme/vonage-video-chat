package com.vonage.takehome.videochat

import java.util.Base64

private val APPLICATION_ID_REGEX =
    Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")
private val JSON_STRING_FIELD_REGEX_TEMPLATE = "\"%s\"\\s*:\\s*\"([^\"]*)\""
private val JSON_LONG_FIELD_REGEX_TEMPLATE = "\"%s\"\\s*:\\s*(-?\\d+)"

data class CredentialCheckResult(
    val isValid: Boolean,
    val message: String? = null,
)

object VideoSessionCredentialValidator {

    fun validate(
        applicationId: String,
        sessionId: String,
        token: String,
    ): CredentialCheckResult {
        if (!APPLICATION_ID_REGEX.matches(applicationId)) {
            return CredentialCheckResult(
                isValid = false,
                message = "Application ID must be a Vonage application UUID.",
            )
        }

        if (!sessionId.startsWith("1_") && !sessionId.startsWith("2_")) {
            return CredentialCheckResult(
                isValid = false,
                message = "Session ID does not look like a Vonage Video session ID.",
            )
        }

        val tokenPayload = decodeTokenPayload(token) ?: return CredentialCheckResult(
            isValid = false,
            message = "Token is not a valid JWT.",
        )

        val tokenApplicationId = tokenPayload.stringField("application_id")
        if (tokenApplicationId.isNotBlank() && tokenApplicationId != applicationId) {
            return CredentialCheckResult(
                isValid = false,
                message = "Token application_id does not match the Application ID field.",
            )
        }

        val tokenSessionId = tokenPayload.stringField("session_id")
        if (tokenSessionId.isNotBlank() && tokenSessionId != sessionId) {
            return CredentialCheckResult(
                isValid = false,
                message = "Token session_id does not match the Session ID field.",
            )
        }

        val tokenRole = tokenPayload.stringField("role").lowercase()
        if (tokenRole == "subscriber") {
            return CredentialCheckResult(
                isValid = false,
                message = "Subscriber tokens can connect, but this app cannot publish local preview with that role.",
            )
        }

        val expirySeconds = tokenPayload.longField("exp") ?: 0L
        val nowSeconds = System.currentTimeMillis() / 1000L
        if (expirySeconds in 1 until nowSeconds) {
            return CredentialCheckResult(
                isValid = false,
                message = "Token has expired. Generate a fresh token before connecting.",
            )
        }

        return CredentialCheckResult(isValid = true)
    }

    private fun decodeTokenPayload(token: String): DecodedTokenPayload? {
        val parts = token.split('.')
        if (parts.size != 3) {
            return null
        }

        return runCatching {
            DecodedTokenPayload(String(Base64.getUrlDecoder().decode(parts[1])))
        }.getOrNull()
    }
}

private data class DecodedTokenPayload(
    val rawJson: String,
) {
    fun stringField(name: String): String {
        val regex = Regex(JSON_STRING_FIELD_REGEX_TEMPLATE.format(Regex.escape(name)))
        return regex.find(rawJson)?.groupValues?.getOrNull(1).orEmpty()
    }

    fun longField(name: String): Long? {
        val regex = Regex(JSON_LONG_FIELD_REGEX_TEMPLATE.format(Regex.escape(name)))
        return regex.find(rawJson)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }
}
