package me.jbusdriver.modern.ui.movielist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jbusdriver.R
import me.jbusdriver.modern.KLog
import me.jbusdriver.modern.core.coroutine.IoDispatcher
import me.jbusdriver.modern.core.site.SiteConfig
import me.jbusdriver.modern.data.db.ActressDBType
import me.jbusdriver.modern.data.db.MovieDBType
import me.jbusdriver.modern.data.db.entity.LinkItem
import me.jbusdriver.modern.data.db.toILink
import me.jbusdriver.modern.data.parser.stripToPath
import me.jbusdriver.modern.data.parser.wrapImage
import me.jbusdriver.modern.data.repository.CollectRepository
import me.jbusdriver.modern.data.repository.LocalVideoRepository
import me.jbusdriver.modern.data.settings.CollectionUiPrefs
import me.jbusdriver.modern.domain.model.ActressInfo
import me.jbusdriver.modern.domain.model.LocalVideoGroup
import me.jbusdriver.modern.domain.model.Movie
import me.jbusdriver.modern.domain.model.urlPath
import me.jbusdriver.modern.ui.ActressUiModel
import me.jbusdriver.modern.ui.MovieUiModel
import me.jbusdriver.modern.ui.toActressUiModel
import me.jbusdriver.modern.ui.toUiModel
import java.util.Calendar
import javax.inject.Inject

/**
 * 收藏列表页的 UI 状态。
 *
 * [movies] 和 [actresses] 为经过筛选和排序后的展示列表。
 * [movieCount] 和 [actressCount] 为未筛选的总数（用于 tab badge）。
 */
data class CollectionListUiState(
    val movies: List<MovieUiModel> = emptyList(),
    val actresses: List<ActressUiModel> = emptyList(),
    val movieCount: Int = 0,
    val actressCount: Int = 0,
    val isLoading: Boolean = false,
    val error: Int? = null,
    val filterState: CollectionFilterState = CollectionFilterState(),
    val availableYears: AvailableYears = AvailableYears(),
    val availablePublishMonths: Set<Int> = emptySet(),
    val availableCollectMonths: Set<Int> = emptySet(),
    /** 是否已配置本地视频文件夹；未配置时筛选弹窗隐藏「本地视频」一节且该筛选不生效。 */
    val hasLocalVideoFolder: Boolean = false,
    /** 是否在收藏页显示未收藏的本地视频（来自持久化设置）。 */
    val showUncollectedLocal: Boolean = false,
    /** 未收藏的本地视频（仅 showUncollectedLocal 开启 + 影片 tab 时填充）。 */
    val uncollectedVideos: List<MovieUiModel> = emptyList(),
)

/**
 * 收藏列表页 ViewModel。
 *
 * 职责：从本地数据库加载用户收藏，支持筛选和排序。
 * 筛选和排序在内存中完成，不涉及数据库查询变更。
 *
 * @param collectRepository 收藏仓库，负责查询本地收藏数据
 */
@HiltViewModel
class CollectionListViewModel @Inject constructor(
    private val collectRepository: CollectRepository,
    private val uiPrefsStore: CollectionUiPrefs,
    private val siteConfig: SiteConfig,
    private val localVideoRepository: LocalVideoRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(CollectionListUiState())
    val uiState: StateFlow<CollectionListUiState> = _uiState.asStateFlow()

    /** 已下载（关联本地视频）的番号集合，用于卡片角标展示 */
    val downloadedCodes: StateFlow<Set<String>> =
        localVideoRepository.observeDownloadedCodes()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** 当前已下载番号集合（来自 localVideoRepository，随索引变化更新） */
    private var currentDownloadedCodes: Set<String> = emptySet()

    /** 当前"显示未收藏本地视频"设置（来自 localVideoRepository 持久化设置）。 */
    private var currentShowUncollected: Boolean = false

    /** 当前被用户排除（不展示）的本地视频 URI 集合。 */
    private var currentExcludedUris: Set<String> = emptySet()

    /** 是否已配置本地视频文件夹（控制筛选弹窗显隐及本地视频筛选是否生效）。 */
    private var currentHasFolder: Boolean = false

    /** 未筛选的原始影片数据 */
    private var allMovies: List<MovieUiModel> = emptyList()

    /**
     * 本会话已成功写库的锁定封面（收藏 key → path），配合 UI 模型的 lockedCover
     * 对成功回调去重，避免缓存命中反复写库；重新 loadCollection 后以库值为准。
     */
    private val lockedCoverWritten = mutableMapOf<String, String>()

    /** 未筛选的原始演员数据 */
    private var allActresses: List<ActressUiModel> = emptyList()
    private var currentDbType: Int = MovieDBType

    /** 按番号分组的全部本地视频（来自 localVideoRepository，用于未收藏分区计算）。 */
    private var allLocalVideoGroups: List<LocalVideoGroup> = emptyList()

    /** 是否已从持久化加载排序设定 */
    private var sortRestored = false

    /** 筛选/排序计算代数：并发触发时只应用最新一次结果（丢弃过期慢任务）。 */
    @Volatile
    private var computeGeneration = 0L

    // 此 init 块必须在 allMovies/allActresses/currentDbType 等属性初始化之后：
    // viewModelScope 默认走 Dispatchers.Main.immediate，构造期间会同步触发 downloadedCodes
    // 的首次 emit → applyFilterAndSort()，若上述属性尚未初始化（null）则 sortedWith 抛 NPE。
    init {
        viewModelScope.launch {
            downloadedCodes.collect { codes ->
                currentDownloadedCodes = codes
                applyFilterAndSort()
            }
        }
        viewModelScope.launch {
            localVideoRepository.observeAllGroupedByCode().collect { groups ->
                allLocalVideoGroups = groups
                applyFilterAndSort()
            }
        }
        viewModelScope.launch {
            localVideoRepository.observeShowUncollectedLocal().collect { show ->
                currentShowUncollected = show
                applyFilterAndSort()
            }
        }
        viewModelScope.launch {
            localVideoRepository.hasFolder().collect { hasFolder ->
                currentHasFolder = hasFolder
                applyFilterAndSort()
            }
        }
        viewModelScope.launch {
            localVideoRepository.observeExcludedUris().collect { uris ->
                currentExcludedUris = uris
                applyFilterAndSort()
            }
        }
    }

    /**
     * 加载指定类型的收藏列表。
     *
     * 同时加载两种类型的数据（用于 tab badge 计数和收藏时间年份提取），
     * 但仅对 [dbType] 对应的列表应用当前筛选。
     */
    fun loadCollection(dbType: Int) {
        currentDbType = dbType
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            // Restore persisted sort option on first load
            if (!sortRestored) {
                val savedSort = try {
                    val store = uiPrefsStore
                    val flow =
                        if (dbType == MovieDBType) store.movieSortOption else store.actressSortOption
                    SortOption.valueOf(flow.first())
                } catch (_: Exception) {
                    SortOption.COLLECT_DESC
                }
                _uiState.update { it.copy(filterState = it.filterState.copy(sortOption = savedSort)) }
                sortRestored = true
            }

            try {
                val movieItems = collectRepository.getCollectedLinkItems(MovieDBType)
                val actressItems = collectRepository.getCollectedLinkItems(ActressDBType)
                val baseUrl = siteConfig.baseUrl

                // Gson 反序列化 + 领域→UI 映射是 CPU 密集工作，下推 IO 调度器避免主线程卡顿
                // （与 SearchViewModel.collectedMovies 的处理一致）。
                withContext(ioDispatcher) {
                    allMovies = movieItems.mapNotNull { item ->
                        ((item.toILink(baseUrl) as? Movie)?.toUiModel())
                            ?.copy(createTime = item.createTime, categoryId = item.categoryId)
                    }
                    allActresses = actressItems.mapNotNull { item ->
                        ((item.toILink(baseUrl) as? ActressInfo)?.toActressUiModel())
                            ?.copy(createTime = item.createTime, categoryId = item.categoryId)
                    }
                }

                updateAvailableYears()
                applyFilterAndSort()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(isLoading = false, error = R.string.collect_load_failed) }
            }
        }
    }

    /**
     * 更新筛选/排序条件，立即重新计算展示列表。
     */
    fun updateFilter(filterState: CollectionFilterState) {
        // Persist sort option if it changed
        val oldSort = _uiState.value.filterState.sortOption
        if (filterState.sortOption != oldSort) {
            viewModelScope.launch {
                uiPrefsStore.setSortOption(currentDbType, filterState.sortOption.name)
            }
        }
        _uiState.update { it.copy(filterState = filterState) }
        applyFilterAndSort()
    }

    /**
     * 从收藏中移除指定电影。
     */
    fun removeMovie(movie: MovieUiModel) {
        viewModelScope.launch {
            try {
                val linkItem = LinkItem(
                    dbType = MovieDBType,
                    key = movie.link.urlPath,
                    jsonStr = "",
                    createTime = System.currentTimeMillis()
                )
                collectRepository.removeCollect(linkItem)
                loadCollection(MovieDBType)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // 本地数据库删除失败时记录日志；列表不会刷新，影片仍保留在收藏中（UI 状态一致）
                KLog.e("removeMovie failed", e)
            }
        }
    }

    /**
     * 更新已收藏影片的分类（长按菜单：标记为有码/无码）。
     *
     * @param categoryId 目标分类 ID（[me.jbusdriver.modern.domain.model.MovieCategory] /
     *                   [me.jbusdriver.modern.domain.model.UncensoredMovieCategory]）
     */
    fun setMovieCategory(movie: MovieUiModel, categoryId: Int) {
        viewModelScope.launch {
            try {
                collectRepository.updateMovieCategory(movie.link.urlPath, categoryId)
                loadCollection(MovieDBType)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                KLog.e("setMovieCategory failed", e)
            }
        }
    }

    /**
     * 封面候选解析成功的写回入口（[me.jbusdriver.modern.ui.components.MovieCoverImage]
     * 经 [me.jbusdriver.modern.ui.components.MovieList] 的 onCoverResolved 回传）。
     *
     * 把首次命中的最终封面持久化为 [Movie.lockedCover]，此后每次渲染（含冷启动）直连
     * 锁定 URL，不再对错误候选做 404 重试。缓存命中会反复回调，按已存值两级去重
     * （UI 模型的 lockedCover + 会话内写库记录），相同则不写库；当前画面已是命中结果，
     * 写库成功也无需刷新列表。
     */
    fun lockMovieCover(movie: MovieUiModel, resolvedUrl: String) {
        val key = movie.link.urlPath
        if (key.isBlank()) return
        val coverPath = resolvedUrl.stripToPath()
        if (coverPath.isBlank()) return
        if (coverPath == movie.lockedCover?.stripToPath() || lockedCoverWritten[key] == coverPath) {
            return
        }
        viewModelScope.launch {
            try {
                if (collectRepository.updateMovieCover(key, coverPath)) {
                    lockedCoverWritten[key] = coverPath
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // 写库失败不打扰用户：下次解析成功会再次尝试
                KLog.e("lockMovieCover failed", e)
            }
        }
    }

    /**
     * 从收藏中移除指定演员。
     */
    fun removeActress(actress: ActressUiModel) {
        viewModelScope.launch {
            try {
                val linkItem = LinkItem(
                    dbType = ActressDBType,
                    key = actress.link.urlPath,
                    jsonStr = "",
                    createTime = System.currentTimeMillis()
                )
                collectRepository.removeCollect(linkItem)
                loadCollection(ActressDBType)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                KLog.e("removeActress failed", e)
            }
        }
    }

    /**
     * 刷新收藏列表。
     */
    fun refresh(dbType: Int) {
        loadCollection(dbType)
    }

    // region 内部方法

    /** 从原始数据中提取可用年份，用于生成筛选 Chip */
    private fun updateAvailableYears() {
        val publishYears = allMovies
            .mapNotNull { it.date.take(4).toIntOrNull() }
            .distinct()
            .sortedDescending()

        val collectYears = (allMovies.map { it.createTime } + allActresses.map { it.createTime })
            .map { it.toYear() }
            .distinct()
            .sortedDescending()

        _uiState.update { it.copy(availableYears = AvailableYears(publishYears, collectYears)) }
    }

    /** 长按未收藏本地视频卡片 → 排除（加入排除集合，从收藏页未收藏分区隐藏）。 */
    fun excludeLocalVideo(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            localVideoRepository.setExcludedUris(
                uris.toSet(),
                excluded = true
            )
        }
    }

    /** 对原始数据应用当前筛选和排序，更新 UI 状态（计算在 IO 调度器执行，避免主线程卡顿） */
    private fun applyFilterAndSort() {
        // 在 Main 线程快照输入（这些字段只被 Main 线程写入），把纯计算下推 ioDispatcher；
        // 用代数丢弃过期结果，避免慢任务晚到覆盖新状态。
        val filter = _uiState.value.filterState
        val years = _uiState.value.availableYears
        val movies = allMovies
        val actresses = allActresses
        val groups = allLocalVideoGroups
        val dbType = currentDbType
        val hasFolder = currentHasFolder
        val downloaded = currentDownloadedCodes
        val showUncollected = currentShowUncollected
        val excludedUris = currentExcludedUris
        computeGeneration += 1
        val generation = computeGeneration
        viewModelScope.launch(ioDispatcher) {
            val result = computeCollectionResult(
                movies = movies,
                actresses = actresses,
                groups = groups,
                filter = filter,
                years = years,
                dbType = dbType,
                hasFolder = hasFolder,
                downloaded = downloaded,
                showUncollected = showUncollected,
                excludedUris = excludedUris,
                baseUrl = siteConfig.baseUrl,
            )
            if (generation != computeGeneration) return@launch
            _uiState.update {
                it.copy(
                    movies = result.movies,
                    actresses = result.actresses,
                    movieCount = result.movieCount,
                    actressCount = result.actressCount,
                    availablePublishMonths = result.availablePublishMonths,
                    availableCollectMonths = result.availableCollectMonths,
                    hasLocalVideoFolder = result.hasLocalVideoFolder,
                    showUncollectedLocal = result.showUncollectedLocal,
                    uncollectedVideos = result.uncollectedVideos,
                    isLoading = false,
                )
            }
        }
    }

    /** 筛选/排序的纯计算结果，由 [applyFilterAndSort] 在后台线程生成。 */
    private data class CollectionComputedResult(
        val movies: List<MovieUiModel>,
        val actresses: List<ActressUiModel>,
        val movieCount: Int,
        val actressCount: Int,
        val availablePublishMonths: Set<Int>,
        val availableCollectMonths: Set<Int>,
        val hasLocalVideoFolder: Boolean,
        val showUncollectedLocal: Boolean,
        val uncollectedVideos: List<MovieUiModel>,
    )

    private fun computeCollectionResult(
        movies: List<MovieUiModel>,
        actresses: List<ActressUiModel>,
        groups: List<LocalVideoGroup>,
        filter: CollectionFilterState,
        years: AvailableYears,
        dbType: Int,
        hasFolder: Boolean,
        downloaded: Set<String>,
        showUncollected: Boolean,
        excludedUris: Set<String>,
        baseUrl: String,
    ): CollectionComputedResult {
        // Compute available publish months for the selected year
        val availableMonths = if (filter.publishYear != null && filter.publishYear > 0) {
            movies
                .filter { it.date.take(4).toIntOrNull() == filter.publishYear }
                .mapNotNull {
                    if (it.date.length >= 7) it.date.substring(5, 7).toIntOrNull() else null
                }
                .toSet()
        } else emptySet()

        // Compute available collect months for the selected collect year, scoped to current db type
        val availableCollectMonths = if (filter.collectYear != null && filter.collectYear > 0) {
            val times = if (dbType == MovieDBType) {
                movies.map { it.createTime }
            } else {
                actresses.map { it.createTime }
            }
            times.filter { it.toYear() == filter.collectYear }.map { it.toMonth() }.toSet()
        } else emptySet()

        // 未配置本地视频文件夹时，本地视频筛选不生效（视作 ALL），避免筛选被「卡住」。
        val effectiveLocalVideoFilter =
            if (hasFolder) filter.localVideoFilter else LocalVideoFilter.ALL

        val filteredMovies = movies
            .filterByCensor(filter.censorFilter)
            .filterByLocalVideo(effectiveLocalVideoFilter, downloaded)
            .filterByPublishYear(filter.publishYear, years.publishYears)
            .filterByPublishMonth(filter.publishMonth)
            .filterByCollectYear(filter.collectYear, years.collectYears) { it.createTime }
            .filterByCollectMonth(filter.collectMonth) { it.createTime }
            .sortedWith(filter.sortOption.toMovieComparator())

        val filteredActresses = actresses
            .filterByCensor(filter.censorFilter)
            .filterByCollectYear(filter.collectYear, years.collectYears) { it.createTime }
            .filterByCollectMonth(filter.collectMonth) { it.createTime }
            .sortedWith(
                if (filter.sortOption in SortOption.actressOptions) filter.sortOption.toActressComparator()
                else SortOption.COLLECT_DESC.toActressComparator()
            )

        // 未收藏分区：仅 showUncollectedLocal 开启 + 影片 tab 时计算。
        // link 必须用 "/$code" 这种绝对路径（与普通 Movie 一致）：收藏入库会走 stripToPath/wrapImage
        // 往返，裸番号 "code" 会被 wrapImage 错误拼成 "baseUrlcode" 导致详情加载失败且无法取消收藏。
        // movieCount 仅含已收藏，不受此分区影响。
        val showUncollectedSection = showUncollected && dbType == MovieDBType
        val collectedCodes = movies.map { it.code.uppercase() }.toSet()
        val uncollectedVideos = if (showUncollectedSection) {
            groups
                .filter { it.code.uppercase() !in collectedCodes }
                .filter { g -> g.files.isEmpty() || g.files.any { it.uri !in excludedUris } }
                .map { g ->
                    MovieUiModel(
                        title = g.title ?: g.files.firstOrNull()?.name ?: g.code,
                        // 与已收藏条目的封面保持一致：按当前站点 baseUrl 重新解析，
                        // 避免清缓存/切换镜像后存库时的旧绝对 URL 无法加载。
                        imageUrl = g.imageUrl.orEmpty().takeIf { it.isNotBlank() }?.stripToPath()
                            ?.wrapImage(baseUrl).orEmpty(),
                        code = g.code,
                        localVideos = g.files,
                        date = g.date.orEmpty(),
                        link = if (g.code.isBlank()) "" else "/${g.code}",
                    )
                }
        } else emptyList()

        return CollectionComputedResult(
            movies = filteredMovies,
            actresses = filteredActresses,
            movieCount = movies.size,
            actressCount = actresses.size,
            availablePublishMonths = availableMonths,
            availableCollectMonths = availableCollectMonths,
            hasLocalVideoFolder = hasFolder,
            showUncollectedLocal = showUncollected,
            uncollectedVideos = uncollectedVideos,
        )
    }

// endregion
}

// region 筛选扩展函数

private fun List<MovieUiModel>.filterByCensor(censor: CensorFilter): List<MovieUiModel> =
    when (censor) {
        CensorFilter.ALL -> this
        CensorFilter.CENSORED -> filter { it.categoryId != 3 }
        CensorFilter.UNCENSORED -> filter { it.categoryId == 3 }
    }

@JvmName("filterActressesByCensor")
private fun List<ActressUiModel>.filterByCensor(censor: CensorFilter): List<ActressUiModel> =
    when (censor) {
        CensorFilter.ALL -> this
        CensorFilter.CENSORED -> filter { it.categoryId != 4 }
        CensorFilter.UNCENSORED -> filter { it.categoryId == 4 }
    }

private fun List<MovieUiModel>.filterByLocalVideo(
    filter: LocalVideoFilter,
    codes: Set<String>
): List<MovieUiModel> = when (filter) {
    LocalVideoFilter.ALL -> this
    LocalVideoFilter.DOWNLOADED -> filter { it.code.uppercase() in codes }
    LocalVideoFilter.NOT_DOWNLOADED -> filter { it.code.uppercase() !in codes }
}

private fun List<MovieUiModel>.filterByPublishYear(
    year: Int?,
    available: List<Int>
): List<MovieUiModel> =
    if (year == null) this
    else filter { m ->
        val mYear = m.date.take(4).toIntOrNull() ?: return@filter false
        if (year == -1) mYear < (available.minOrNull() ?: Int.MAX_VALUE)
        else mYear == year
    }

private fun List<MovieUiModel>.filterByPublishMonth(month: Int?): List<MovieUiModel> =
    if (month == null) this
    else filter { m ->
        m.date.length >= 7 && m.date.substring(5, 7).toIntOrNull() == month
    }

private fun <T> List<T>.filterByCollectYear(
    year: Int?,
    available: List<Int>,
    getTime: (T) -> Long
): List<T> =
    if (year == null) this
    else filter { item ->
        val itemYear = getTime(item).toYear()
        if (year == -1) itemYear < (available.minOrNull() ?: Int.MAX_VALUE)
        else itemYear == year
    }

private fun <T> List<T>.filterByCollectMonth(
    month: Int?,
    getTime: (T) -> Long
): List<T> =
    if (month == null) this
    else filter { getTime(it).toMonth() == month }

private fun SortOption.toMovieComparator(): Comparator<MovieUiModel> = when (this) {
    SortOption.COLLECT_DESC -> compareByDescending { it.createTime }
    SortOption.COLLECT_ASC -> compareBy { it.createTime }
    SortOption.PUBLISH_DESC -> compareByDescending { it.date }
    SortOption.PUBLISH_ASC -> compareBy { it.date }
    SortOption.CODE_ASC -> Comparator { a, b -> compareNatural(a.code, b.code) }
    SortOption.CODE_DESC -> Comparator { a, b -> compareNatural(b.code, a.code) }
}

private fun SortOption.toActressComparator(): Comparator<ActressUiModel> = when (this) {
    SortOption.COLLECT_DESC -> compareByDescending { it.createTime }
    SortOption.COLLECT_ASC -> compareBy { it.createTime }
    else -> compareByDescending { it.createTime }
}

/**
 * 番號自然序比較：連續數字段按數值比（IPX-2 排在 IPX-10 前），其餘字符忽略大小寫逐位比；
 * 數字段先比長度再逐位，避免轉數值溢出。
 */
private fun compareNatural(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        if (a[i].isDigit() && b[j].isDigit()) {
            var i2 = i
            var j2 = j
            while (i2 < a.length && a[i2].isDigit()) i2++
            while (j2 < b.length && b[j2].isDigit()) j2++
            val lenA = i2 - i
            val lenB = j2 - j
            if (lenA != lenB) return lenA.compareTo(lenB)
            for (k in 0 until lenA) {
                val byDigit = a[i + k].compareTo(b[j + k])
                if (byDigit != 0) return byDigit
            }
            i = i2
            j = j2
        } else {
            val byChar = a[i].uppercaseChar().compareTo(b[j].uppercaseChar())
            if (byChar != 0) return byChar
            i++
            j++
        }
    }
    return (a.length - i).compareTo(b.length - j)
}

/** 将毫秒时间戳转换为年份 */
private fun Long.toYear(): Int =
    Calendar.getInstance().apply { timeInMillis = this@toYear }.get(Calendar.YEAR)

/** 将毫秒时间戳转换为月份（1-12） */
private fun Long.toMonth(): Int =
    Calendar.getInstance().apply { timeInMillis = this@toMonth }.get(Calendar.MONTH) + 1

// endregion
