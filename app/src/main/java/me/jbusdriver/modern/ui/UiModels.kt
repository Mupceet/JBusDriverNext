package me.jbusdriver.modern.ui

import androidx.compose.runtime.Immutable
import me.jbusdriver.modern.data.db.entity.LinkItem
import me.jbusdriver.modern.data.db.toILink
import me.jbusdriver.modern.domain.model.ActressInfo
import me.jbusdriver.modern.domain.model.Genre
import me.jbusdriver.modern.domain.model.GenreGroup
import me.jbusdriver.modern.domain.model.LocalVideo
import me.jbusdriver.modern.domain.model.LtxEntry
import me.jbusdriver.modern.domain.model.LtxLink
import me.jbusdriver.modern.domain.model.LtxLinkType
import me.jbusdriver.modern.domain.model.Magnet
import me.jbusdriver.modern.domain.model.Movie
import me.jbusdriver.modern.domain.model.MovieDetail
import me.jbusdriver.modern.domain.model.UncensoredMovieCategory

/**
 * 职责：UI 层的 Immutable 数据模型，从 domain model 转换而来
 *
 * 使用场景：ViewModel 将 domain model 转换为 UiModel 后暴露给 Composable，
 * 确保状态不可变，Compose 可正确进行 recomposition 比较
 */

/** 电影列表项的 UI 模型 */
@Immutable
data class MovieUiModel(
    val title: String,
    val imageUrl: String,
    val code: String,
    val date: String,
    val link: String,
    val tags: List<String> = emptyList(),
    val createTime: Long = 0L,
    val categoryId: Int = 1,
    /** 未收藏本地视频卡片携带的本地视频（用于直接播放/长按排除）。 */
    val localVideos: List<LocalVideo> = emptyList(),
    /**
     * 已解析锁定的列表封面（绝对 URL，读取时已按当前站点还原；null=尚未解析）。
     * 仅收藏数据可能携带；[me.jbusdriver.modern.ui.components.MovieCoverImage]
     * 优先加载它，首次成功后经收藏页写回。
     */
    val lockedCover: String? = null,
)

/** 电影详情页的 UI 模型 */
@Immutable
data class MovieDetailUiModel(
    val title: String,
    val content: String,
    val cover: String,
    val headers: List<HeaderUiModel>,
    val genres: List<GenreUiModel>,
    val actresses: List<ActressUiModel>,
    val imageSamples: List<ImageSampleUiModel>,
    val relatedMovies: List<MovieUiModel>
)

/** 详情页信息行的 UI 模型 */
@Immutable
data class HeaderUiModel(val name: String, val value: String, val link: String = "")

/** 类别标签的 UI 模型 */
@Immutable
@androidx.annotation.Keep
data class GenreUiModel(val name: String = "", val link: String = "")

/** 演员的 UI 模型 */
@Immutable
data class ActressUiModel(
    val name: String,
    val avatar: String,
    val link: String,
    val createTime: Long = 0L,
    val categoryId: Int = 2
)

/** 截图画册的 UI 模型 */
@Immutable
data class ImageSampleUiModel(val title: String, val thumb: String, val image: String)

/** 磁力链接的 UI 模型 */
@Immutable
data class MagnetUiModel(val name: String, val size: String, val date: String, val link: String)

// region Domain → UI 转换扩展

/** Movie domain model → UI model */
fun Movie.toUiModel() =
    MovieUiModel(title, imageUrl, code, date, link, tags.orEmpty(), lockedCover = lockedCover)

/** 该收藏影片是否为无码（categoryId == [UncensoredMovieCategory].id == 3）。与收藏页 filterByCensor 同一规则。 */
val MovieUiModel.isUncensoredCollected: Boolean
    get() = categoryId == (UncensoredMovieCategory.id ?: 3)

/**
 * 将收藏的 [LinkItem]（dbType=Movie）映射为可渲染的 [MovieUiModel]，
 * 保留 [LinkItem.createTime] 与 [LinkItem.categoryId]（供排序与审查类型判断）。
 * 反序列化失败（jsonStr 损坏）时返回 null。
 */
fun LinkItem.toMovieUiModel(baseUrl: String): MovieUiModel? =
    ((toILink(baseUrl) as? Movie)?.toUiModel())
        ?.copy(createTime = createTime, categoryId = categoryId)

/**
 * MovieDetail domain model → UI model
 *
 * 处理逻辑：
 * - 过滤掉"類別"信息行（改用 genres 列表展示）
 * - "描述"行去掉番号前缀，只保留描述文本
 */
fun MovieDetail.toUiModel(): MovieDetailUiModel {
    return MovieDetailUiModel(
        title = title,
        content = content,
        cover = cover,
        headers = headers
            .filter { it.name != "類別" }
            .map {
                HeaderUiModel(it.name, it.value, it.link)
            },
        genres = genres.map { GenreUiModel(it.name, it.link) },
        actresses = actress.map { ActressUiModel(it.name, it.avatar, it.link) },
        imageSamples = imageSamples.map { ImageSampleUiModel(it.title, it.thumb, it.image) },
        relatedMovies = relatedMovies.map { it.toUiModel() }
    )
}

/** Magnet → UI model */
fun Magnet.toUiModel() = MagnetUiModel(name, size, date, link)

/** LTX 站点提供的一条下载链接的 UI 模型（详情页磁力弹窗 LTX 分组）。 */
@Immutable
data class LtxLinkUiModel(
    val type: LtxLinkType,
    /** 展示文件名；ed2k/magnet 未携带时为 null，UI 按类型回退展示。 */
    val name: String? = null,
    /** 体积（字节）；未知为 null，UI 端用 Formatter 格式化。 */
    val sizeBytes: Long? = null,
    /** 完整链接 uri（ed2k 或 magnet，含 tracker）。 */
    val link: String,
    /** 是否来自待确认列表。 */
    val isPending: Boolean = false,
)

/**
 * LtxEntry → 已确认链接 + 待确认链接的扁平 UI 列表（未收录返回空列表）。
 *
 * 按 URI 去重兜底：上游可能在 links 与 pending_links 中重复携带同一链接（且磁盘
 * 缓存中存有修复前的旧数据），而磁力弹窗以 `"ltx-" + uri` 作为 LazyColumn key，
 * 重复 key 会直接崩溃。distinctBy 保留首个（已确认优先）。
 */
fun LtxEntry?.toLtxLinkUiModels(): List<LtxLinkUiModel> = this?.let { entry ->
    (entry.links.map { it.toLtxLinkUiModel(isPending = false) } +
            entry.pendingLinks.map { it.toLtxLinkUiModel(isPending = true) })
        .distinctBy { it.link }
} ?: emptyList()

private fun LtxLink.toLtxLinkUiModel(isPending: Boolean) =
    LtxLinkUiModel(
        type = type,
        name = fileName,
        sizeBytes = sizeBytes,
        link = uri,
        isPending = isPending
    )

/** ActressInfo → ActressUiModel */
fun ActressInfo.toActressUiModel() = ActressUiModel(name, avatar, link)

fun Genre.toUiModel() = GenreUiModel(name, link)

fun GenreGroup.toUiModel() = GenreCategory(title, genres.map { it.toUiModel() })
// endregion

/** 演员详情页的 UI 模型 */
@Immutable
data class ActressDetailUiModel(
    val name: String,
    val avatar: String,
    val info: List<String>
)

/** 类别分组（按大类如题材、场景等分组） */
@androidx.annotation.Keep
data class GenreCategory(val title: String = "", val genres: List<GenreUiModel>? = emptyList())
