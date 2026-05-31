package com.vonage.takehome.videochat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class VideoSessionCredentialValidatorTest {

    @Test
    fun acceptsValidPublisherTokenThatMatchesInputs() {
        val applicationId = "00000000-0000-4000-8000-000000000001"
        val sessionId = "1_MX40"
        val token = buildToken(
            applicationId = applicationId,
            sessionId = sessionId,
            role = "publisher",
            exp = (System.currentTimeMillis() / 1000L) + 3600,
        )

        val result = VideoSessionCredentialValidator.validate(applicationId, sessionId, token)

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsSubscriberOnlyToken() {
        val token = buildToken(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "1_MX40",
            role = "subscriber",
            exp = (System.currentTimeMillis() / 1000L) + 3600,
        )

        val result = VideoSessionCredentialValidator.validate(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "1_MX40",
            token = token,
        )

        assertFalse(result.isValid)
        assertTrue(result.message.orEmpty().contains("Subscriber tokens"))
    }

    @Test
    fun rejectsExpiredToken() {
        val token = buildToken(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "1_MX40",
            role = "publisher",
            exp = (System.currentTimeMillis() / 1000L) - 10,
        )

        val result = VideoSessionCredentialValidator.validate(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "1_MX40",
            token = token,
        )

        assertFalse(result.isValid)
        assertTrue(result.message.orEmpty().contains("expired"))
    }

    @Test
    fun rejectsTokenSessionMismatch() {
        val token = buildToken(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "1_MX40",
            role = "publisher",
            exp = (System.currentTimeMillis() / 1000L) + 3600,
        )

        val result = VideoSessionCredentialValidator.validate(
            applicationId = "00000000-0000-4000-8000-000000000001",
            sessionId = "2_MX41",
            token = token,
        )

        assertFalse(result.isValid)
        assertTrue(result.message.orEmpty().contains("session_id"))
    }

    private fun buildToken(
        applicationId: String,
        sessionId: String,
        role: String,
        exp: Long,
    ): String {
        val header = """{"alg":"RS256","typ":"JWT"}"""
        val payload = """{"application_id":"$applicationId","session_id":"$sessionId","role":"$role","exp":$exp}"""
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return buildString {
            append(encoder.encodeToString(header.toByteArray()))
            append('.')
            append(encoder.encodeToString(payload.toByteArray()))
            append(".signature")
        }
    }
}
