package com.example.data

import com.example.data.model.DevinMessage
import com.example.data.model.DevinModelMode
import com.example.data.model.DevinPlaybook
import com.example.data.model.DevinPullRequest
import com.example.data.model.DevinSession
import com.example.data.model.SessionStatus

object DemoSessionProvider {

    fun samplePlaybooks(): List<DevinPlaybook> = listOf(
        DevinPlaybook(
            id = "pb-demo-ci",
            title = "CI 失败自动排查",
            macro = "!fix-ci",
            body = "拉取最新失败日志，定位单测或编译错误并提交最小修复 PR。"
        ),
        DevinPlaybook(
            id = "pb-demo-review",
            title = "安全与性能代码审查",
            macro = "!audit-pr",
            body = "重点排查 API 21 兼容性、内存泄漏与权限合规问题。"
        ),
        DevinPlaybook(
            id = "pb-demo-tests",
            title = "补全单元测试",
            macro = "!unit-test",
            body = "为新增或修改的核心模块编写边界单元测试并验证通过。"
        )
    )

    fun sampleSessions(): List<DevinSession> {
        val now = System.currentTimeMillis()
        return listOf(
            DevinSession(
                id = "devin-demo-a19f02",
                title = "修复 Android 5.0 TLS 握手超时与 Token 刷新",
                status = SessionStatus.BLOCKED,
                rawStatus = "waiting_for_user",
                rawStatusDetail = "waiting_for_user",
                modelMode = DevinModelMode.SWE_2_HIGH,
                rawModelMode = "swe-2-high",
                url = "https://app.devin.ai/sessions/demo-a19f02",
                updatedAtMs = now - 120_000L,
                displayUpdatedAt = "2m",
                acusConsumed = 0.8,
                pullRequests = listOf(
                    com.example.data.model.DevinPullRequest("https://github.com/example/watch-client/pull/42", "open")
                ),
                attachments = listOf(
                    com.example.data.model.DevinAttachment(
                        id = "att-demo-1",
                        name = "tls_fix_report.md",
                        url = "https://app.devin.ai/sessions/demo-a19f02/attachments/tls_fix_report.md",
                        contentType = "text/markdown",
                        source = "devin"
                    )
                ),
                tags = listOf("android5", "hotfix"),
                messages = listOf(
                    DevinMessage(
                        id = "m1",
                        sender = "initial_user_message",
                        text = "排查 Android 5.0 手表上 OkHttp 连接偶发超时问题并补全单测。",
                        timestampMs = now - 600_000L,
                        displayTime = "00:16"
                    ),
                    DevinMessage(
                        id = "m2",
                        sender = "devin",
                        text = "已定位连接池与 ISO 日期解析问题。接下来希望怎么处理 PR #42？\n" +
                            "1. 直接推送修复并更新 PR #42\n" +
                            "2. 仅本地保留提交，等我确认后再推\n" +
                            "3. 先补全 Android 5.0 回归测试再提交",
                        timestampMs = now - 120_000L,
                        displayTime = "00:24"
                    )
                )
            ),
            DevinSession(
                id = "devin-demo-b48c11",
                title = "优化方形手表 OLED 首页渲染帧率",
                status = SessionStatus.WORKING,
                rawStatus = "working",
                rawStatusDetail = "working",
                modelMode = DevinModelMode.FUSION,
                rawModelMode = "fusion",
                url = "https://app.devin.ai/sessions/demo-b48c11",
                updatedAtMs = now - 35_000L,
                displayUpdatedAt = "35s",
                acusConsumed = 0.4,
                pullRequests = emptyList(),
                messages = listOf(
                    DevinMessage(
                        id = "m3",
                        sender = "user",
                        text = "减少列表重组开销，确保 512MB 内存手表流畅滑动。",
                        timestampMs = now - 300_000L,
                        displayTime = "00:21"
                    ),
                    DevinMessage(
                        id = "m4",
                        sender = "devin",
                        text = "正在精简无用依赖并将 LazyColumn key 绑定至稳定 session_id，当前正在运行编译检查…",
                        timestampMs = now - 35_000L,
                        displayTime = "00:25"
                    )
                )
            ),
            DevinSession(
                id = "devin-demo-e71d09",
                title = "执行生产数据库索引迁移脚本",
                status = SessionStatus.BLOCKED,
                rawStatus = "waiting_for_approval",
                rawStatusDetail = "waiting_for_approval",
                modelMode = DevinModelMode.SWE_2_MAX,
                rawModelMode = "swe-2-max",
                url = "https://app.devin.ai/sessions/demo-e71d09",
                updatedAtMs = now - 180_000L,
                displayUpdatedAt = "3m",
                acusConsumed = 0.6,
                pullRequests = emptyList(),
                messages = listOf(
                    DevinMessage(
                        id = "m7",
                        sender = "devin",
                        text = "Safe Mode 拦截：准备在 staging 环境执行 `migrate_sessions_idx.sql`，请确认是否批准运行？",
                        timestampMs = now - 180_000L,
                        displayTime = "00:22"
                    )
                )
            ),
            DevinSession(
                id = "devin-demo-c92e77",
                title = "Nightly memory refinement",
                status = SessionStatus.FINISHED,
                rawStatus = "finished",
                rawStatusDetail = "finished",
                modelMode = DevinModelMode.ULTRA,
                rawModelMode = "ultra",
                url = "https://app.devin.ai/sessions/demo-c92e77",
                updatedAtMs = now - 3_600_000L,
                displayUpdatedAt = "1h",
                acusConsumed = 1.2,
                pullRequests = listOf(
                    DevinPullRequest("https://github.com/example/watch-client/pull/39", "merged")
                ),
                messages = listOf(
                    DevinMessage(
                        id = "m5",
                        sender = "devin",
                        text = "已完成内存优化与历史会话缓存清理，PR #39 已合并。",
                        timestampMs = now - 3_600_000L,
                        displayTime = "23:26"
                    )
                )
            )
        )
    }

    fun sampleAttachmentText(nameOrUrl: String): String {
        val cleanName = nameOrUrl.substringBefore('?').substringAfterLast('/')
        return """
            # $cleanName

            ## 诊断摘要
            - 目标平台: Android 5.0+ (API 21+) 方形大圆角手表
            - 修复项: TLS 1.2 SocketFactory 显式启用 + ISO-8601 微秒时间戳兼容

            ## 变更清单
            1. `DevinApiClient.kt`: 为 API 21-22 设备注入 `Tls12SocketFactory`
            2. `parseIso8601()`: 替换 `java.time.Instant` 为 `GregorianCalendar` UTC 解析
            3. `ExampleUnitTest.kt`: 补充时区偏移与微秒解析单元测试

            ## 验证结果
            - `./gradlew :app:testDebugUnitTest` : PASSED
            - `./gradlew assembleDebug` : PASSED
        """.trimIndent()
    }
}
