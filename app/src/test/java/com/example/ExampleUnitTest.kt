package com.example

import com.example.data.DemoSessionProvider
import com.example.data.model.ApiVersion
import com.example.data.model.DevinConfig
import com.example.data.model.DevinMessage
import com.example.data.model.DevinModelMode
import com.example.data.model.DevinSession
import com.example.data.model.QuestionOptionParser
import com.example.data.model.SessionStatus
import com.example.data.network.DevinApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun config_autoDetectsApiVersion() {
        assertEquals(ApiVersion.V1, DevinConfig(apiKey = "apk_user_123").resolvedVersion())
        assertEquals(ApiVersion.V3, DevinConfig(apiKey = "cog_abc_456").resolvedVersion())
        assertEquals(
            ApiVersion.V3,
            DevinConfig(apiKey = "custom_key", orgId = "org_123").resolvedVersion()
        )
        assertEquals(
            ApiVersion.V1,
            DevinConfig(apiKey = "cog_abc", orgId = "org_1", apiVersion = ApiVersion.V1).resolvedVersion()
        )
    }

    @Test
    fun modelMode_parsesStandardAndPreviewModes() {
        assertEquals(DevinModelMode.FUSION, DevinModelMode.fromApiValue("fusion"))
        assertEquals(DevinModelMode.FAST_ULTRA, DevinModelMode.fromApiValue("fast-ultra"))
        assertEquals(DevinModelMode.SWE_2_MEDIUM, DevinModelMode.fromApiValue("swe-2-medium"))
        assertEquals(DevinModelMode.SWE_2_HIGH, DevinModelMode.fromApiValue("swe-2-high"))
        assertEquals(DevinModelMode.SWE_2_MAX, DevinModelMode.fromApiValue("swe-2-max"))
        assertEquals(DevinModelMode.CUSTOM, DevinModelMode.fromApiValue("swe-2.1-high"))
        assertEquals(DevinModelMode.DEFAULT, DevinModelMode.fromApiValue(null))

        val cfg = DevinConfig(defaultModel = DevinModelMode.CUSTOM, customModelSlug = "swe-2.1-max")
        assertEquals("swe-2.1-max", cfg.resolveApiMode())
        assertEquals("swe-2-high", cfg.resolveApiMode(DevinModelMode.SWE_2_HIGH))
    }

    @Test
    fun statusMapping_handlesV1AndV3StatusDetailValues() {
        assertEquals(SessionStatus.WORKING, SessionStatus.fromRaw("working"))
        assertEquals(SessionStatus.WORKING, SessionStatus.fromRaw("running"))
        assertEquals(SessionStatus.BLOCKED, SessionStatus.fromRaw("blocked"))
        assertEquals(SessionStatus.BLOCKED, SessionStatus.fromRaw("waiting_for_user"))
        assertEquals(SessionStatus.BLOCKED, SessionStatus.fromRaw("waiting_for_approval"))
        assertEquals(SessionStatus.FINISHED, SessionStatus.fromRaw("completed"))
        assertEquals(SessionStatus.FINISHED, SessionStatus.fromRaw("finished"))
        assertEquals(SessionStatus.PAUSED, SessionStatus.fromRaw("suspended"))
        assertEquals(SessionStatus.STOPPED, SessionStatus.fromRaw("stopped"))
        assertEquals(SessionStatus.ERROR, SessionStatus.fromRaw("out_of_credits"))
    }

    @Test
    fun demoSessions_showcasePreviewModesAndDecisionPrompts() {
        val sessions = DemoSessionProvider.sampleSessions()
        assertTrue(sessions.any { it.modelMode == DevinModelMode.SWE_2_HIGH })
        assertTrue(sessions.any { it.isAwaitingApproval })
        assertTrue(sessions.any { it.attachments.isNotEmpty() })

        val blockedWithOptions = sessions.first { it.id == "devin-demo-a19f02" }
        val prompt = QuestionOptionParser.extract(blockedWithOptions)
        assertNotNull(prompt)
        assertEquals(3, prompt!!.options.size)

        val approvalSession = sessions.first { it.isAwaitingApproval }
        val approvalPrompt = QuestionOptionParser.extract(approvalSession)
        assertNotNull(approvalPrompt)
        assertTrue(approvalPrompt!!.isApprovalGate)

        val customSession = DevinSession(
            id = "s-custom",
            title = "Custom preview",
            status = SessionStatus.WORKING,
            rawStatus = "running",
            modelMode = DevinModelMode.CUSTOM,
            rawModelMode = "swe-2.1-high"
        )
        assertEquals("swe-2.1-high", customSession.effectiveModelLabel())
    }

    @Test
    fun questionOptionParser_extractsNumberedLetteredStructuredAndApprovalOptions() {
        val numberedText = """
            已完成分析，请选择下一步方案：
            1. 直接升级 OkHttp 到 4.12
            2. 保持 4.10 仅修超时参数
            3. 暂停等待人工处理
        """.trimIndent()
        val numberedOpts = QuestionOptionParser.parseOptionsFromText(numberedText)
        assertEquals(3, numberedOpts.size)
        assertEquals("1", numberedOpts[0].key)
        assertEquals("直接升级 OkHttp 到 4.12", numberedOpts[0].label)

        val codeFenceText = """
            Here is the log snippet:
            ```
            1. internal line inside code block
            2. another code line
            ```
            Done.
        """.trimIndent()
        assertEquals(0, QuestionOptionParser.parseOptionsFromText(codeFenceText).size)

        val letteredText = """
            Which approach do you prefer?
            A) Keep existing schema
            B) Add nullable migration column
        """.trimIndent()
        val letteredOpts = QuestionOptionParser.parseOptionsFromText(letteredText)
        assertEquals(2, letteredOpts.size)
        assertEquals("A", letteredOpts[0].key)
        assertEquals("B", letteredOpts[1].key)

        val structuredSession = DevinSession(
            id = "s1",
            title = "Structured",
            status = SessionStatus.BLOCKED,
            rawStatus = "waiting_for_user",
            structuredOutput = """{"choices": ["Approve PR", "Request Changes"]}"""
        )
        val structuredPrompt = QuestionOptionParser.extract(structuredSession)
        assertNotNull(structuredPrompt)
        assertEquals(2, structuredPrompt!!.options.size)
        assertEquals("Approve PR", structuredPrompt.options[0].label)

        val approvalSession = DevinSession(
            id = "s2",
            title = "Safe mode",
            status = SessionStatus.BLOCKED,
            rawStatus = "waiting_for_approval",
            rawStatusDetail = "waiting_for_approval",
            messages = listOf(DevinMessage("m1", "devin", "Run db migration?", 1000L, "12:00"))
        )
        val approvalPrompt = QuestionOptionParser.extract(approvalSession)
        assertNotNull(approvalPrompt)
        assertTrue(approvalPrompt!!.isApprovalGate)
        assertEquals(3, approvalPrompt.options.size)
    }

    @Test
    fun messageSender_distinguishesUserAndDevin() {
        assertTrue(DevinMessage("1", "user", "hi", 0L, "").isFromUser)
        assertTrue(DevinMessage("2", "user_message", "hi", 0L, "").isFromUser)
        assertTrue(DevinMessage("3", "initial_user_message", "start", 0L, "").isFromUser)
        assertFalse(DevinMessage("4", "devin_message", "working on it", 0L, "").isFromUser)
        assertFalse(DevinMessage("5", "devin", "working on it", 0L, "").isFromUser)
    }

    @Test
    fun iso8601Parser_handlesMicrosecondsAndUtcOffsetsOnApi21() {
        val client = DevinApiClient()
        val zuluMs = client.parseIso8601("2026-12-12T14:42:02.804799Z")
        val offsetMs = client.parseIso8601("2026-12-12T14:16:41.654172+00:00")
        val plusTwoMs = client.parseIso8601("2026-12-12T16:16:41.654+02:00")

        assertEquals(804L, zuluMs % 1000L)
        assertEquals(654L, offsetMs % 1000L)
        assertEquals(offsetMs, plusTwoMs)
    }

    @Test
    fun playbooks_andOrgExtractionWorkCorrectly() {
        val playbooks = DemoSessionProvider.samplePlaybooks()
        assertTrue(playbooks.isNotEmpty())
        assertTrue(playbooks.any { it.macro == "!fix-ci" })
        assertTrue(playbooks.all { it.id.isNotBlank() && it.title.isNotBlank() })

        // "user-1234_org-abc999:dummy" base64-encoded = dXNlci0xMjM0X29yZy1hYmM5OTk6ZHVtbXk=
        val client = DevinApiClient()
        assertEquals(
            "org-abc999",
            client.extractOrgIdFromApkKey("apk_user_dXNlci0xMjM0X29yZy1hYmM5OTk6ZHVtbXk=")
        )
        assertEquals(null, client.extractOrgIdFromApkKey("cog_invalid_key"))
    }

    @Test
    fun config_savesAndRemovesCustomModelsWithoutDuplicates() {
        val cfg = DevinConfig()
            .withSavedCustomModel("swe-2.1-high")
            .withSavedCustomModel("swe-2.2-preview")
            .withSavedCustomModel("swe-2.1-high")

        assertEquals(DevinModelMode.CUSTOM, cfg.defaultModel)
        assertEquals("swe-2.1-high", cfg.customModelSlug)
        assertEquals(listOf("swe-2.1-high", "swe-2.2-preview"), cfg.savedCustomModels)

        val afterRemove = cfg.withoutSavedCustomModel("swe-2.1-high")
        assertEquals(listOf("swe-2.2-preview"), afterRemove.savedCustomModels)
        assertEquals("swe-2.2-preview", afterRemove.customModelSlug)
    }

    @Test
    fun formatTextWithAttachments_formatsV1LinesAndKeepsV3Clean() {
        val client = DevinApiClient()
        val urls = listOf(
            "https://api.devin.ai/attachments/screen.png",
            "https://api.devin.ai/attachments/screen.png",
            "https://api.devin.ai/attachments/log.txt"
        )

        val v1Formatted = client.formatTextWithAttachments(
            text = "请看报错截图",
            attachmentUrls = urls,
            version = ApiVersion.V1
        )
        assertEquals(
            "请看报错截图\nATTACHMENT:\"https://api.devin.ai/attachments/screen.png\"\nATTACHMENT:\"https://api.devin.ai/attachments/log.txt\"",
            v1Formatted
        )

        val v1AttachmentOnly = client.formatTextWithAttachments(
            text = "   ",
            attachmentUrls = listOf("https://api.devin.ai/attachments/screen.png"),
            version = ApiVersion.V1
        )
        assertEquals(
            "请查看附件\nATTACHMENT:\"https://api.devin.ai/attachments/screen.png\"",
            v1AttachmentOnly
        )

        val v3Formatted = client.formatTextWithAttachments(
            text = "请看报错截图",
            attachmentUrls = urls,
            version = ApiVersion.V3
        )
        assertEquals("请看报错截图", v3Formatted)
    }

    @Test
    fun attachmentAndLinkRouting_separatesTextFilesFromWebLinksAndBinaries() {
        val client = DevinApiClient()

        // Text-readable files -> preview in-app
        assertTrue(
            client.shouldAttemptInAppTextPreview(
                url = "https://app.devin.ai/sessions/abc/attachments/tls_fix_report.md",
                fileNameHint = "tls_fix_report.md",
                contentTypeHint = "text/markdown"
            )
        )
        assertTrue(
            client.shouldAttemptInAppTextPreview(
                url = "https://cdn.example.com/logs/build.log?token=xyz"
            )
        )
        assertTrue(
            client.shouldAttemptInAppTextPreview(
                url = "https://api.devin.ai/attachments/abc123"
            )
        )

        // Web pages & binary files -> open directly in browser
        assertFalse(
            client.shouldAttemptInAppTextPreview(
                url = "https://github.com/example/watch-client/pull/42"
            )
        )
        assertFalse(
            client.shouldAttemptInAppTextPreview(
                url = "https://app.devin.ai/sessions/demo-a19f02"
            )
        )
        assertFalse(
            client.shouldAttemptInAppTextPreview(
                url = "https://api.devin.ai/attachments/screenshot.png",
                fileNameHint = "screenshot.png",
                contentTypeHint = "image/png"
            )
        )
        assertFalse(
            client.shouldAttemptInAppTextPreview(
                url = "https://example.com/docs/index.html",
                contentTypeHint = "text/html"
            )
        )

        // Binary vs text bytes & HTML payload detection
        assertTrue(client.isReadableTextBytes("line1\nline2\t✅\n".toByteArray(Charsets.UTF_8)))
        assertFalse(client.isReadableTextBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x0D)))
        assertTrue(client.isHtmlWebPage("text/html; charset=utf-8", "hello"))
        assertTrue(client.isHtmlWebPage(null, "  <!DOCTYPE html><html><body>hi</body></html>"))
        assertFalse(client.isHtmlWebPage("text/plain", "# Markdown Title\n- item"))

        // Auth header scoping: only send Bearer token to Devin/configured host
        assertTrue(client.shouldAttachAuthHeader("https://api.devin.ai/v3/attachments/1", "https://api.devin.ai"))
        assertFalse(client.shouldAttachAuthHeader("https://s3.amazonaws.com/bucket/file.txt", "https://api.devin.ai"))
    }
}
