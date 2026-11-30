package me.jbusdriver.modern.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import coil.compose.AsyncImagePainter
import me.jbusdriver.modern.data.parser.toThumbCoverCandidates

/**
 * 列表封面图，带大图 → 缩略图的失败回退链，支持锁定封面直连。
 *
 * 收藏/本地视频快照存的是详情大图（`/pics/cover/`，左右双联宽图）；转缩略图时
 * 有码为 `/pics/thumb/`、无码为 `/pics/thumbs/`，仅凭 URL 无法提前感知影片类型，
 * 故按 [toThumbCoverCandidates] 生成的候选依次加载：缩略图失败切下一档，
 * 全部失败回退原大图（居中显示兜底）。
 *
 * [lockedCover] 非空时排候选首位：收藏页在首次解析成功后把最终命中的 URL
 * 持久化回写（见 [onResolved]），此后每次渲染（含冷启动）直接加载锁定 URL，
 * 不再对错误候选做 404 重试；锁定 URL 自身失效时回退链照常下移并回报新值（自愈）。
 *
 * [onResolved] 在任一候选加载成功时回报该候选 URL（缓存命中也会回报，重复回报
 * 由调用方按已存值去重）；不接线的调用点保持纯展示，无写回。
 *
 * 非大图 URL（列表缩略图、外站图）候选只有自身，行为与 [AppAsyncImage] 一致。
 */
@Composable
fun MovieCoverImage(
    model: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    lockedCover: String? = null,
    onResolved: ((String) -> Unit)? = null,
) {
    var attempt by remember(model, lockedCover) { mutableIntStateOf(0) }
    val candidates = remember(model, lockedCover) {
        val chain = model.toThumbCoverCandidates()
        if (lockedCover.isNullOrBlank()) chain else (listOf(lockedCover) + chain).distinct()
    }
    AppAsyncImage(
        model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
        contentDescription = contentDescription,
        modifier = modifier,
        onState = { state ->
            when (state) {
                // 当前候选加载失败切下一个；到最后一个（原大图）后不再切换
                is AsyncImagePainter.State.Error ->
                    if (attempt < candidates.lastIndex) attempt++
                // 命中即回报当前候选，供调用方锁定最终封面
                is AsyncImagePainter.State.Success ->
                    onResolved?.invoke(candidates[attempt.coerceAtMost(candidates.lastIndex)])
                else -> Unit
            }
        },
    )
}
