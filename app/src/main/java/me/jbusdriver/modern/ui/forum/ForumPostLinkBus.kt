package me.jbusdriver.modern.ui.forum

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 帖内链接/番号点击的屏幕级轻量事件总线。
 *
 * 帖子正文的 [androidx.compose.ui.text.LinkAnnotation] 会被 Compose 无障碍
 * URLSpanCache 长期持有（单 Activity 下缓存与 App 同寿命），listener 捕获的任何
 * 对象都会被钉住；直接捕获屏幕闭包（viewModel/listState/楼层内容）会把整个帖子
 * 详情屏钉进缓存（LeakCanary 实测 35MB+ 且随浏览线程数增长）。因此 listener 只
 * 捕获本总线实例，重路由逻辑由屏幕在 LaunchedEffect 中收集执行，屏幕销毁即停止
 * 收集，缓存最多钉住一个空总线。每屏 remember 独立实例，叠加的详情屏不会串台。
 */
internal class ForumPostLinkBus {

    private val _linkTaps = MutableSharedFlow<String>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val linkTaps: SharedFlow<String> = _linkTaps.asSharedFlow()

    private val _movieCodeTaps = MutableSharedFlow<String>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val movieCodeTaps: SharedFlow<String> = _movieCodeTaps.asSharedFlow()

    fun tapLink(url: String) {
        _linkTaps.tryEmit(url)
    }

    fun tapMovieCode(code: String) {
        _movieCodeTaps.tryEmit(code)
    }
}
