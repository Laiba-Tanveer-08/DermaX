package com.example.dermax.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmServiceTest {

    private val service = LlmService("fake-key", "fake-model")

    @Test
    fun notConfiguredWithoutKey() {
        assertFalse(LlmService("", "m").isConfigured)
        assertTrue(service.isConfigured)
    }

    @Test
    fun requestHasSystemPromptAndAlternatingRoles() {
        val history = listOf(
            LlmService.Turn(true, "Can I use retinol?"),
            LlmService.Turn(false, "Yes, at night.")
        )
        val json = JSONObject(service.requestJson("RULES", history, "And with glycolic acid?"))

        assertEquals("fake-model", json.getString("model"))
        val messages = json.getJSONArray("messages")
        assertEquals(4, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("RULES", messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
        assertEquals("user", messages.getJSONObject(3).getString("role"))
        assertEquals("And with glycolic acid?", messages.getJSONObject(3).getString("content"))
    }

    @Test
    fun requestMergesTwoUserMessagesInARow() {
        // An earlier question that never got an answer is followed by a new question.
        val history = listOf(LlmService.Turn(true, "first"))
        val messages = JSONObject(service.requestJson("R", history, "second")).getJSONArray("messages")
        assertEquals(2, messages.length()) // system + one merged user message
        assertEquals("first\nsecond", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun requestNeverStartsWithTheAssistant() {
        val history = listOf(LlmService.Turn(false, "stray answer"))
        val messages = JSONObject(service.requestJson("R", history, "hi")).getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("user", messages.getJSONObject(1).getString("role"))
    }

    @Test
    fun reasoningSettingIsOnlySentToGptOssModels() {
        val other = JSONObject(service.requestJson("R", emptyList(), "hi"))
        assertFalse(other.has("reasoning_effort"))

        val oss = JSONObject(LlmService("k", "openai/gpt-oss-120b").requestJson("R", emptyList(), "hi"))
        assertEquals("low", oss.getString("reasoning_effort"))
    }

    @Test
    fun parsesNormalAnswer() {
        val body = """{"choices":[{"index":0,"message":{"role":"assistant","content":"Use sunscreen."},"finish_reason":"stop"}]}"""
        assertEquals(LlmService.Result.Success("Use sunscreen."), service.parseReply(body))
    }

    @Test
    fun emptyAnswerWithContentFilterGivesFriendlyMessage() {
        val body = """{"choices":[{"index":0,"message":{"role":"assistant","content":""},"finish_reason":"content_filter"}]}"""
        assertEquals(LlmService.Result.Failure(LlmService.MSG_BLOCKED), service.parseReply(body))
    }

    @Test
    fun brokenOrEmptyJsonGivesGenericMessage() {
        assertEquals(LlmService.Result.Failure(LlmService.MSG_GENERIC), service.parseReply("not json"))
        assertEquals(LlmService.Result.Failure(LlmService.MSG_GENERIC), service.parseReply("{}"))
    }
}