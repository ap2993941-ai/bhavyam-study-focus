package com.bhavyam.assistant

import com.bhavyam.assistant.study.AiProvider
import com.bhavyam.assistant.study.AiRequest
import com.bhavyam.assistant.study.AiResult
import com.bhavyam.assistant.study.MultiProviderAiClient
import com.bhavyam.assistant.study.PaidCallGuard
import com.bhavyam.assistant.study.Sm2Scheduler
import com.bhavyam.assistant.study.StudyAnalytics
import com.bhavyam.assistant.study.StudyFlashcard
import com.bhavyam.assistant.study.StudyLanguage
import com.bhavyam.assistant.study.StudyPromptBuilder
import com.bhavyam.assistant.study.StudyTaskMode
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyAndAiTests {

    @Test
    fun paidCallGuardBlocksUnapprovedPaidProvidersAndAllowsGeminiDefault() {
        assertTrue(PaidCallGuard.canSend(AiProvider.GEMINI, explicitPaidCallApproved = false).first)
        assertFalse(PaidCallGuard.canSend(AiProvider.OPENAI, explicitPaidCallApproved = false).first)
        assertFalse(PaidCallGuard.canSend(AiProvider.CLAUDE, explicitPaidCallApproved = false).first)
        assertFalse(PaidCallGuard.canSend(AiProvider.DEEPSEEK, explicitPaidCallApproved = false).first)
        assertTrue(PaidCallGuard.canSend(AiProvider.OPENAI, explicitPaidCallApproved = true).first)

        val client = MultiProviderAiClient()
        val blocked = client.generate(
            AiRequest(
                provider = AiProvider.CLAUDE,
                systemPrompt = "sys",
                userPrompt = "hi",
                apiKey = "fake-key",
                explicitPaidCallApproved = false
            )
        )
        assertTrue(blocked is AiResult.BlockedApprovalRequired)
    }

    @Test
    fun allFourModelAdaptersWorkAgainstLocalMockWebServer() {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("").toString().trimEnd('/')
            val client = MultiProviderAiClient()

            // 1. Gemini (default, with image inline_data)
            server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"Gemini reply"}]}}]}"""))
            val gemRes = client.generate(
                AiRequest(AiProvider.GEMINI, "sys", "explain", imageBase64 = "AAAA", endpointOverride = baseUrl, apiKey = "k1")
            )
            assertEquals("Gemini reply", (gemRes as AiResult.Success).text)
            val gemReq = server.takeRequest()
            assertTrue(gemReq.path!!.contains("generateContent?key=k1"))
            assertTrue(gemReq.body.readUtf8().contains("inline_data"))

            // 2. OpenAI (approved)
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"OpenAI reply"}}]}"""))
            val oaRes = client.generate(
                AiRequest(AiProvider.OPENAI, "sys", "explain", endpointOverride = baseUrl, apiKey = "k2", explicitPaidCallApproved = true)
            )
            assertEquals("OpenAI reply", (oaRes as AiResult.Success).text)
            assertEquals("Bearer k2", server.takeRequest().getHeader("Authorization"))

            // 3. Claude (approved)
            server.enqueue(MockResponse().setBody("""{"content":[{"text":"Claude reply"}]}"""))
            val clRes = client.generate(
                AiRequest(AiProvider.CLAUDE, "sys", "explain", endpointOverride = baseUrl, apiKey = "k3", explicitPaidCallApproved = true)
            )
            assertEquals("Claude reply", (clRes as AiResult.Success).text)
            assertEquals("k3", server.takeRequest().getHeader("x-api-key"))

            // 4. DeepSeek (approved)
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"DeepSeek reply"}}]}"""))
            val dsRes = client.generate(
                AiRequest(AiProvider.DEEPSEEK, "sys", "explain", endpointOverride = baseUrl, apiKey = "k4", explicitPaidCallApproved = true)
            )
            assertEquals("DeepSeek reply", (dsRes as AiResult.Success).text)
            assertEquals("/chat/completions", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun sm2SchedulerRevisionPlanMockTestAndHinglishPromptsWork() {
        val today = LocalDate.of(2026, 12, 22)
        val c0 = StudyFlashcard(subject = "DSA", question = "Q", answer = "A", nextReviewIso = today.toString())
        val r1 = Sm2Scheduler.review(c0, 5, today)
        assertEquals(1, r1.intervalDays)
        val r2 = Sm2Scheduler.review(r1, 5, today.plusDays(1))
        assertEquals(6, r2.intervalDays)
        val reset = Sm2Scheduler.review(r2, 1, today.plusDays(7))
        assertEquals(0, reset.repetitions)
        assertEquals(1, reset.intervalDays)

        assertEquals(1, Sm2Scheduler.dueCards(listOf(c0, r2), today).size)

        val plan = StudyAnalytics.buildRevisionPlan(listOf("T1", "T2", "T3", "T4", "T5"), daysAvailable = 3, startDate = today)
        assertEquals(3, plan.size)
        assertEquals(listOf("T1", "T4"), plan[0].topics)

        val score = StudyAnalytics.gradeMockTest(
            StudyAnalytics.starterQuiz,
            mapOf(0 to 1, 1 to 2, 2 to 0)
        )
        assertEquals(2, score.correctCount)
        assertEquals(listOf(2), score.wrongIndexes)

        val hinglish = StudyPromptBuilder.buildSystemPrompt(StudyLanguage.HINGLISH, StudyTaskMode.STEP_BY_STEP)
        assertTrue(hinglish.contains("Hinglish"))
        assertTrue(hinglish.contains("step by step"))
    }
}
