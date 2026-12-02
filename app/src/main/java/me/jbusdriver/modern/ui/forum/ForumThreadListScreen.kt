package me.jbusdriver.modern.ui.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.jbusdriver.R
import me.jbusdriver.modern.data.settings.ForumThreadOrder
import me.jbusdriver.modern.data.settings.ForumThreadTimeRange
import me.jbusdriver.modern.domain.model.ForumThread
import me.jbusdriver.modern.ui.RouteForumThreadList
import me.jbusdriver.modern.ui.components.AppAsyncImage
import me.jbusdriver.modern.ui.components.AppPullToRefreshBox
import me.jbusdriver.modern.ui.components.EmptyStateView
import me.jbusdriver.modern.ui.components.LoadingViewCentered
import me.jbusdriver.modern.ui.components.ScrollToTopButton
import me.jbusdriver.modern.ui.components.SelectableDropdownItem
import me.jbusdriver.modern.ui.components.ThemedSnackbarHost
import me.jbusdriver.modern.ui.components.hazeSourceContent
import me.jbusdriver.modern.ui.components.hazeTopBar
import me.jbusdriver.modern.ui.components.rememberAppHazeState
import me.jbusdriver.modern.ui.components.rememberScrollToTopVisibility

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumThreadListScreen(
    fid: Int,
    title: String,
    typeId: Int? = null,
    onThreadClick: (Int) -> Unit,
    /** 点头像进用户中心；账号功能关闭时传 null（与已发布版本一致：头像不可点）。 */
    onOpenUserSpace: ((Int) -> Unit)? = null,
    onBack: () -> Unit
) {
    val viewModel: ForumThreadListViewModel =
        hiltViewModel<ForumThreadListViewModel, ForumThreadListViewModel.Factory>(
            creationCallback = { factory ->
                factory.create(
                    RouteForumThreadList(
                        fid,
                        title,
                        typeId
                    )
                )
            }
        )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshLabel = stringResource(R.string.refresh)
    val showScrollToTop = rememberScrollToTopVisibility(listState)

    LifecycleResumeEffect(Unit) {
        if (state.threads.isNotEmpty()) viewModel.revalidate()
        onPauseOrDispose { }
    }

    val nearEnd by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - 3
        }
    }

    LaunchedEffect(nearEnd) {
        if (nearEnd && state.hasMore && !state.isLoadingMore) {
            viewModel.loadMore()
        }
    }
    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 20
        }
    }

    LaunchedEffect(isAtTop) {
        viewModel.setAtTopForFreshUpdates(isAtTop)
    }

    // 切换分类/排序/回帖时间范围后回到顶部：新列表从头浏览；否则会沿用旧滚动位置
    // 直接落在中部/末尾，nearEnd 不变也不再触发自动加载。
    // 只在身份真正变化时回顶：从帖子详情返回时组合重建、LaunchedEffect 会重新启动，
    // 无条件回顶会清掉 Nav3 恢复的滚动位置。
    val listIdentity = Triple(
        state.currentTypeId,
        state.currentThreadOrder,
        state.currentTimeRange
    )
    var previousListIdentity by remember { mutableStateOf(listIdentity) }
    LaunchedEffect(listIdentity) {
        if (listIdentity != previousListIdentity) {
            previousListIdentity = listIdentity
            listState.requestScrollToItem(0)
        }
    }

    val hazeState = rememberAppHazeState()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                ),
                modifier = Modifier.hazeTopBar(hazeState),
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.arrow_back_24px),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    ThreadSortMenu(
                        currentOrder = state.currentThreadOrder,
                        currentTimeRange = state.currentTimeRange,
                        onOrderChange = { viewModel.setThreadOrder(it) },
                        onTimeRangeChange = { viewModel.setTimeRange(it) }
                    )
                }
            )
        }, snackbarHost = {
            ThemedSnackbarHost(hostState = snackbarHostState)
        }
    ) { innerPadding ->
        // 内容穿透毛玻璃顶栏：不吃顶部 padding，顶高转交列表 contentPadding
        val contentTopPadding = innerPadding.calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                    bottom = innerPadding.calculateBottomPadding()
                )
        ) {
            AppPullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.refresh() },
                // 指示圈下移到玻璃顶栏底缘，避免画在玻璃里
                indicatorInsetTop = contentTopPadding,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSourceContent(hazeState)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Type filter chips
                    val chipListState = rememberLazyListState()
                    val selectedFilterIndex =
                        state.typeFilters.indexOfFirst { it.typeId == state.currentTypeId }
                    LaunchedEffect(state.typeFilters) {
                        if (selectedFilterIndex >= 0) {
                            // +1 because "全部" chip is at index 0
                            chipListState.scrollToItem(selectedFilterIndex + 1)
                        }
                    }
                    val typeFilterChips: (@Composable () -> Unit)? =
                        if (state.typeFilters.isNotEmpty()) {
                            {
                                LazyRow(
                                    state = chipListState,
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item {
                                        FilterChip(
                                            selected = state.currentTypeId == null,
                                            onClick = { viewModel.filterByType(null) },
                                            label = {
                                                Text(
                                                    stringResource(R.string.all),
                                                    fontSize = 12.sp
                                                )
                                            }
                                        )
                                    }
                                    itemsIndexed(
                                        state.typeFilters,
                                        key = { index, _ -> "typeFilter_$index" }) { _, filter ->
                                        FilterChip(
                                            selected = state.currentTypeId == filter.typeId,
                                            onClick = { viewModel.filterByType(filter.typeId) },
                                            label = { Text(filter.name, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        }

                    when {
                        state.threads.isNotEmpty() -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = contentTopPadding + 4.dp,
                                    bottom = 4.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // chips 作为首项随列表滚动，保证内容从毛玻璃顶栏下穿过
                                if (typeFilterChips != null) {
                                    item(key = "typeFilters") { typeFilterChips() }
                                }
                                items(state.threads, key = { it.tid }) { thread ->
                                    ThreadCard(
                                        thread = thread,
                                        onClick = { onThreadClick(thread.tid) },
                                        onUserClick = onOpenUserSpace?.let { open ->
                                            { open(thread.authorUid) }
                                        })
                                }
                                if (state.isLoadingMore) {
                                    item {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // 居中区排除顶部玻璃，转圈落在可见区域中心
                        state.isLoading -> LoadingViewCentered(
                            Modifier.padding(top = contentTopPadding)
                        )

                        else -> Column(modifier = Modifier.fillMaxSize()) {
                            // 空态保留固定 chips，避免结果为空时无法切回其他筛选
                            if (typeFilterChips != null) {
                                Box(modifier = Modifier.padding(top = contentTopPadding)) {
                                    typeFilterChips()
                                }
                            }
                            EmptyStateView(message = state.error?.let { stringResource(it) })
                        }
                    }
                }
            }
            ScrollToTopButton(
                visible = showScrollToTop,
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp)
            )
            val context = LocalContext.current
            LaunchedEffect(viewModel) {
                viewModel.messages.collect { message ->
                    val result = snackbarHostState.showSnackbar(
                        message = message.format(context),
                        actionLabel = if (message.resId == R.string.new_data_available) refreshLabel else null,
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.applyPendingFreshThreads()
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadSortMenu(
    currentOrder: ForumThreadOrder,
    currentTimeRange: ForumThreadTimeRange,
    onOrderChange: (ForumThreadOrder) -> Unit,
    onTimeRangeChange: (ForumThreadTimeRange) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val timeRangeActive = currentTimeRange != ForumThreadTimeRange.ALL
        IconButton(onClick = { expanded = true }) {
            BadgedBox(
                badge = {
                    if (timeRangeActive) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary)
                    }
                }
            ) {
                Icon(
                    painterResource(R.drawable.sort_24px),
                    contentDescription = if (timeRangeActive) {
                        stringResource(
                            R.string.thread_order_with_time_range,
                            timeRangeLabel(currentTimeRange)
                        )
                    } else {
                        stringResource(R.string.thread_order)
                    }
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            ForumThreadOrder.entries.forEach { order ->
                SelectableDropdownItem(
                    label = threadOrderLabel(order),
                    selected = order == currentOrder,
                    onClick = {
                        onOrderChange(order)
                        expanded = false
                    }
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            // 明确限定维度是「回帖时间」：时间窗口由服务端按 lastpost 过滤，与发帖时间排序无关
            Text(
                text = stringResource(R.string.time_range_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp)
            )
            // 时间范围左右并列成 3×2 网格：六个选项一眼可选，不必再展开二级列表
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForumThreadTimeRange.entries.chunked(3).forEach { rowRanges ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowRanges.forEach { range ->
                            TimeRangeCell(
                                label = timeRangeLabel(range),
                                selected = range == currentTimeRange,
                                onClick = {
                                    onTimeRangeChange(range)
                                    expanded = false
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 排序菜单里的时间范围格子：选中态用 secondaryContainer 高亮，未选中为浅色底。 */
@Composable
private fun TimeRangeCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { if (!selected) onClick() }
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun threadOrderLabel(order: ForumThreadOrder): String = when (order) {
    ForumThreadOrder.DATELINE -> stringResource(R.string.thread_order_dateline)
    ForumThreadOrder.LASTPOST -> stringResource(R.string.thread_order_lastpost)
    ForumThreadOrder.HEATS -> stringResource(R.string.thread_order_heats)
    ForumThreadOrder.REPLIES -> stringResource(R.string.thread_order_replies)
    ForumThreadOrder.VIEWS -> stringResource(R.string.thread_order_views)
}

@Composable
private fun timeRangeLabel(range: ForumThreadTimeRange): String = when (range) {
    ForumThreadTimeRange.ALL -> stringResource(R.string.time_range_all)
    ForumThreadTimeRange.ONE_DAY -> stringResource(R.string.time_range_one_day)
    ForumThreadTimeRange.TWO_DAYS -> stringResource(R.string.time_range_two_days)
    ForumThreadTimeRange.ONE_WEEK -> stringResource(R.string.time_range_one_week)
    ForumThreadTimeRange.ONE_MONTH -> stringResource(R.string.time_range_one_month)
    ForumThreadTimeRange.THREE_MONTHS -> stringResource(R.string.time_range_three_months)
}

@Composable
private fun ThreadCard(
    thread: ForumThread,
    onClick: () -> Unit,
    onUserClick: (() -> Unit)? = null
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .pinnedCornerRibbon(thread.isPinned),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // 第一行：头像 + 作者/时间双行
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppAsyncImage(
                    model = thread.authorAvatar,
                    contentDescription = null,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        // uid 缺失(解析兜底 0)时不可点
                        .let { m ->
                            if (onUserClick != null && thread.authorUid > 0) {
                                m.clickable(onClick = onUserClick)
                            } else m
                        },
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        thread.author,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        thread.dateLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            // 第二行：标题（徽标随行；置頂改为卡片右上角斜角丝带）
            val trailingIcons = buildList {
                if (thread.isLocked) {
                    add(
                        ForumInlineIcon(
                            id = "locked",
                            iconRes = R.drawable.lock_24px,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = "closed"
                        )
                    )
                }
                if (thread.isDigest) {
                    add(
                        ForumInlineIcon(
                            id = "digest",
                            iconRes = R.drawable.thumb_up_24px,
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = "recommend"
                        )
                    )
                }
                if (thread.isHot) {
                    add(
                        ForumInlineIcon(
                            id = "hot",
                            iconRes = R.drawable.local_fire_department_24px,
                            tint = MaterialTheme.colorScheme.error,
                            contentDescription = "hot"
                        )
                    )
                }
            }
            ForumThreadTitle(
                title = thread.title,
                typeName = thread.typeName,
                typeColor = thread.typeColor,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                badgeStyle = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                trailingIcons = trailingIcons
            )
            // 第三行：缩略图。固定三等分槽位（80:55），有几张占几个，空槽不绘制——
            // 任意图片数的卡内图块尺寸一致，也避免单张拉满整行导致低分辨率缩略图发糊
            if (thread.images.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(3) { index ->
                        val imgUrl = thread.images.getOrNull(index)
                        if (imgUrl != null) {
                            AppAsyncImage(
                                model = imgUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(80f / 55f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Spacer(modifier = Modifier
                                .weight(1f)
                                .aspectRatio(80f / 55f))
                        }
                    }
                }
            }
            // 第四行：最新回帖用户/时间 + 浏览·回复。本行字段正是静默刷新
            // （ApplyInPlace）就地更新的变更信息——tid 未变时后台 revalidate
            // 只改本行内容，不打断滚动、不弹"有新数据"。
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (thread.lastReplyAuthor.isNotBlank()) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            thread.lastReplyAuthor,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // fill=false：正常时按内容宽，空间不足时才收缩省略，时间始终完整
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            thread.lastReplyTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    forumViewReplyCountText(thread.viewCount, thread.replyCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 置頂帖右上角斜角丝带：primary 色带以 45° 掠过卡片圆角，文字沿带向排布；
 * 超出卡片圆角矩形的部分按卡片形状裁剪，从上/右缘自然收边。
 */
@Composable
private fun Modifier.pinnedCornerRibbon(isPinned: Boolean): Modifier {
    if (!isPinned) return this
    val label = stringResource(R.string.pinned)
    val bandColor = MaterialTheme.colorScheme.primary
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimary
    )
    val textMeasurer = rememberTextMeasurer()
    val textLayout = remember(label, labelStyle) { textMeasurer.measure(label, labelStyle) }
    return drawWithContent {
        drawContent()
        val cardShape = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(12.dp.toPx())))
        }
        clipPath(cardShape) {
            // 色带中心落在距角对角线半臂处：上/右缘各探入 reach/2，两端伸出卡片由裁剪收边
            val reach = 30.dp.toPx()
            val center = Offset(size.width - reach / 2f, reach / 2f)
            rotate(degrees = 45f, pivot = center) {
                val bandHeight = 18.dp.toPx()
                drawRect(
                    color = bandColor,
                    topLeft = Offset(-size.width, center.y - bandHeight / 2f),
                    size = Size(size.width * 3f, bandHeight)
                )
                drawText(
                    textLayoutResult = textLayout,
                    topLeft = Offset(
                        center.x - textLayout.size.width / 2f,
                        center.y - textLayout.size.height / 2f
                    )
                )
            }
        }
    }
}
