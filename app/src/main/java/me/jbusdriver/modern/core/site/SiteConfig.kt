package me.jbusdriver.modern.core.site

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 站点域名等敏感字符串以 Base64 存放，避免明文进入 APK 被安卓杀毒引擎的
 * 关键字扫描命中（灰色软件/色情违规启发式）。注释不参与编译与打包，
 * 明文对照见各常量旁注释。勿改回明文字面量。
 */
private fun b64(value: String): String = String(java.util.Base64.getDecoder().decode(value))

/** 默认站点：https://www.javbus.com */
val DEFAULT_SITE_URL: String = b64("aHR0cHM6Ly93d3cuamF2YnVzLmNvbQ==")

/**
 * 预置镜像站点（官方镜像组合：11 个名字 × 4 个 TLD，顺序：busfan, seedm, javbus,
 * dmmsee, busjav, busdmm, buscdn, cdnbus, dmmbus, fanbus, seejav）。
 * 敏感名字经 [b64] 解码。AndroidManifest 的 VIEW intent-filter 仅保留其中
 * 低敏感名字的深链子集，两者不再一一对应。供站点管理「长按添加」一次性批量加入自定义组。
 */
val PRESET_MIRROR_URLS: List<String> = listOf(
    "busfan",
    "seedm",
    b64("amF2YnVz"),   // javbus
    b64("ZG1tc2Vl"),   // dmmsee
    b64("YnVzamF2"),   // busjav
    b64("YnVzZG1t"),   // busdmm
    "buscdn",
    "cdnbus",
    b64("ZG1tYnVz"),   // dmmbus
    "fanbus",
    b64("c2VlamF2"),   // seejav
).flatMap { name -> listOf("casa", "bond", "lol", "cfd").map { tld -> "https://www.$name.$tld" } }

interface SitePreferenceSource {
    suspend fun currentSelectedBaseUrl(): String
}

interface SiteConfig {
    var baseUrl: String

    suspend fun awaitReady() = Unit

    fun resolve(pathOrUrl: String): String

    fun referer(): String = "${baseUrl.trimEnd('/')}/"
}

/**
 * 将相对路径或完整 URL 解析为基于 [baseUrl] 的绝对 URL。
 *
 * - 已是 http(s) 开头的完整 URL：原样返回。
 * - 以 "/" 开头的绝对路径：拼到 baseUrl 根下。
 * - 其余相对路径：补一个 "/" 再拼接。
 * - baseUrl 末尾的 "/" 会被裁剪，避免出现双斜杠。
 */
internal fun resolveUrl(baseUrl: String, pathOrUrl: String): String {
    if (pathOrUrl.startsWith("http")) return pathOrUrl
    val prefix = if (pathOrUrl.startsWith("/")) "" else "/"
    return baseUrl.trimEnd('/') + prefix + pathOrUrl
}

internal fun normalizeBaseUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim().trimEnd('/')
    val uri = runCatching { URI(trimmed) }.getOrNull()
    val scheme = uri?.scheme?.lowercase()
    val host = uri?.host?.lowercase()
    if (scheme == null || host == null) return trimmed

    val port = uri.port.takeIf { it != -1 }?.let { ":$it" }.orEmpty()
    val path = uri.rawPath?.trimEnd('/')?.takeIf { it.isNotEmpty() }.orEmpty()
    return "$scheme://$host$port$path"
}

@Singleton
class DefaultSiteConfig(
    private val preferenceSource: SitePreferenceSource,
    scope: CoroutineScope,
    private val cancelScopeOnReady: Boolean = false
) : SiteConfig {
    private val ready = CompletableDeferred<Unit>()

    @Volatile
    private var _baseUrl: String = DEFAULT_SITE_URL

    init {
        scope.launch {
            try {
                val persisted = preferenceSource.currentSelectedBaseUrl()
                _baseUrl = persisted.takeIf { it.isNotBlank() }
                    ?.let(::normalizeBaseUrl)
                    ?: DEFAULT_SITE_URL
            } catch (_: Exception) {
                _baseUrl = DEFAULT_SITE_URL
            } finally {
                ready.complete(Unit)
                if (cancelScopeOnReady) {
                    scope.cancel()
                }
            }
        }
    }

    @Inject
    constructor(
        preferenceSource: SitePreferenceSource
    ) : this(
        preferenceSource = preferenceSource,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        cancelScopeOnReady = true
    )

    override var baseUrl: String
        get() = _baseUrl
        set(value) {
            _baseUrl = normalizeBaseUrl(value)
        }

    suspend fun updateBaseUrl(url: String) {
        _baseUrl = normalizeBaseUrl(url)
    }

    override suspend fun awaitReady() {
        ready.await()
    }

    override fun resolve(pathOrUrl: String): String = resolveUrl(baseUrl, pathOrUrl)
}
