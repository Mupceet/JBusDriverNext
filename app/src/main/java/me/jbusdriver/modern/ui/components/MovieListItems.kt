package me.jbusdriver.modern.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.jbusdriver.R
import me.jbusdriver.modern.ui.MovieUiModel
import kotlin.math.roundToInt

/**
 * “已下載”三角形角标：左上角绿色三角形 + 白色下载图标（旋转 -45°）。
 * 仅在影片番号关联到本地视频时显示于列表/网格卡片封面上。
 */
@Composable
private fun DownloadedBadge(modifier: Modifier = Modifier, side: Dp = 40.dp) {
    val badgeColor = MaterialTheme.colorScheme.primary
    val iconColor = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = modifier
            .size(side)
            .drawBehind {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path = path, color = badgeColor)
            }
    ) {
        Icon(
            painter = painterResource(R.drawable.download_24px),
            contentDescription = stringResource(R.string.local_video_downloaded),
            tint = iconColor,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = side * 0.1f, y = side * 0.1f)
                .size(side * 0.4f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieItem(
    movie: MovieUiModel,
    onClick: (MovieUiModel) -> Unit,
    modifier: Modifier = Modifier,
    isDownloaded: Boolean = false,
    /**
     * 长按菜单 slot：提供时启用长按（振动 + 记录锚点 + 弹出下拉菜单），调用方在 slot 体内渲染 [DropdownMenuItem]；
     * 不提供（null）时卡片仅响应点击，行为不变。
     */
    longPressMenu: (@Composable (MovieUiModel, () -> Unit) -> Unit)? = null,
    /** 封面候选加载成功时回报最终 URL，供收藏页写回锁定封面；见 [MovieCoverImage]。 */
    onCoverResolved: ((String) -> Unit)? = null,
) {
    if (longPressMenu == null) {
        Card(
            onClick = { onClick(movie) },
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            MovieItemContent(movie, isDownloaded, onCoverResolved)
        }
        return
    }

    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick(movie) },
                        onLongPress = { offset ->
                            pressOffset = offset
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenu = true
                        }
                    )
                },
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            MovieItemContent(movie, isDownloaded, onCoverResolved)
        }

        // 将菜单锚点放到长按位置：一个 0 尺寸的 Box 作为 DropdownMenu 的父级，
        // 这样无论向上还是向下展开，菜单都从手指位置出发（DropdownMenu 的 offset 在翻转方向上参考点不同，
        // 无法用单一偏移兼顾上下两个方向）。
        Box(
            modifier = Modifier.offset {
                IntOffset(pressOffset.x.roundToInt(), pressOffset.y.roundToInt())
            }
        ) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                longPressMenu(movie) { showMenu = false }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MovieItemContent(
    movie: MovieUiModel,
    isDownloaded: Boolean,
    onCoverResolved: ((String) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .height(90.dp)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(4.dp))
        ) {
            MovieCoverImage(
                model = movie.imageUrl,
                contentDescription = movie.title,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .graphicsLayer { scaleX = 1.05f; scaleY = 1.05f },
                lockedCover = movie.lockedCover,
                onResolved = onCoverResolved
            )
            if (isDownloaded) {
                DownloadedBadge(Modifier.align(Alignment.TopStart))
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .height(90.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = movie.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (movie.tags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // 首 tag 高亮（tertiaryContainer）：首个 tag 是排序键等关键数据
                    // （如 LTX 评分），与背景和其余 tag 都拉开区分度
                    movie.tags.forEachIndexed { index, tag ->
                        val container = if (index == 0) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                        val content = if (index == 0) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.bodySmall,
                            color = content,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(container)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = movie.code,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (movie.date.isNotBlank()) {
                    Text(
                        text = movie.date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * 网格模式下的影片卡片（竖排，上图下文）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieGridItem(
    movie: MovieUiModel,
    onClick: (MovieUiModel) -> Unit,
    modifier: Modifier = Modifier,
    isDownloaded: Boolean = false,
    /** 见 [MovieItem.longPressMenu]。 */
    longPressMenu: (@Composable (MovieUiModel, () -> Unit) -> Unit)? = null,
    /** 见 [MovieItem.onCoverResolved]。 */
    onCoverResolved: ((String) -> Unit)? = null,
) {
    if (longPressMenu == null) {
        Card(
            onClick = { onClick(movie) },
            shape = RoundedCornerShape(8.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            MovieGridItemContent(movie, isDownloaded, onCoverResolved)
        }
        return
    }

    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Card(
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick(movie) },
                        onLongPress = { offset ->
                            pressOffset = offset
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenu = true
                        }
                    )
                },
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            MovieGridItemContent(movie, isDownloaded, onCoverResolved)
        }

        // 将菜单锚点放到长按位置：一个 0 尺寸的 Box 作为 DropdownMenu 的父级，
        // 这样无论向上还是向下展开，菜单都从手指位置出发（DropdownMenu 的 offset 在翻转方向上参考点不同，
        // 无法用单一偏移兼顾上下两个方向）。
        Box(
            modifier = Modifier.offset {
                IntOffset(pressOffset.x.roundToInt(), pressOffset.y.roundToInt())
            }
        ) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                longPressMenu(movie) { showMenu = false }
            }
        }
    }
}

@Composable
private fun MovieGridItemContent(
    movie: MovieUiModel,
    isDownloaded: Boolean,
    onCoverResolved: ((String) -> Unit)? = null,
) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
        ) {
            MovieCoverImage(
                model = movie.imageUrl,
                contentDescription = movie.title,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .graphicsLayer { scaleX = 1.05f; scaleY = 1.05f },
                lockedCover = movie.lockedCover,
                onResolved = onCoverResolved
            )
            if (isDownloaded) {
                DownloadedBadge(Modifier.align(Alignment.TopStart))
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = movie.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = movie.code,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = movie.date.ifBlank { " " },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 首 tag 高亮（tertiaryContainer）：首个 tag 是排序键等关键数据
                // （如 LTX 评分），与列表卡的首 tag 规则一致
                val tagColors = listOf(
                    MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
                    MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                )
                (0..1).forEach { index ->
                    val tag = movie.tags.getOrNull(index)
                    if (tag != null) {
                        val (bg, fg) = tagColors[index]
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(bg)
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactMovieItem(
    movie: MovieUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCollected: Boolean = false,
    onToggleCollect: (() -> Unit)? = null,
    /** 见 [MovieItem.onCoverResolved]。 */
    onCoverResolved: ((String) -> Unit)? = null
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MovieCoverImage(
                model = movie.imageUrl,
                contentDescription = movie.title,
                modifier = Modifier
                    .width(52.dp)
                    .height(70.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                lockedCover = movie.lockedCover,
                onResolved = onCoverResolved
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = movie.code,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (movie.date.isNotBlank()) {
                        Text(
                            text = movie.date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (movie.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        // 首 tag 高亮：与 MovieItem/MovieGridItem 的首 tag 规则一致
                        movie.tags.take(3).forEachIndexed { index, tag ->
                            val container = if (index == 0) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                            val content = if (index == 0) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = content,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(container)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            if (onToggleCollect != null) {
                IconButton(
                    onClick = onToggleCollect,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            if (isCollected) R.drawable.favorite_fill_24px else R.drawable.favorite_24px
                        ),
                        contentDescription = if (isCollected) stringResource(R.string.uncollect_action) else stringResource(
                            R.string.collect
                        ),
                        tint = if (isCollected) Color(0xFFFFD700) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
