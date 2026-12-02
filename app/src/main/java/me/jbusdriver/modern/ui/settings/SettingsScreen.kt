package me.jbusdriver.modern.ui.settings

import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.jbusdriver.BuildConfig
import me.jbusdriver.R
import me.jbusdriver.modern.core.copy
import me.jbusdriver.modern.data.settings.ForumFloorOrder
import me.jbusdriver.modern.data.settings.ForumThreadOrder
import me.jbusdriver.modern.data.settings.ForumThreadTimeRange
import me.jbusdriver.modern.data.settings.MovieListStyle
import me.jbusdriver.modern.data.settings.MovieLoadMode
import me.jbusdriver.modern.data.settings.ThemeMode
import me.jbusdriver.modern.domain.model.LocalVideo
import me.jbusdriver.modern.domain.model.LocalVideoSummary
import me.jbusdriver.modern.ui.components.SelectableDropdownItem
import me.jbusdriver.modern.ui.components.hazeSourceContent
import me.jbusdriver.modern.ui.components.hazeTopBar
import me.jbusdriver.modern.ui.components.rememberAppHazeState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSiteManager: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val store = viewModel.store
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Appearance state
    val themeMode by store.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by store.dynamicColor.collectAsStateWithLifecycle()
    val showMovieTab by store.showMovieTab.collectAsStateWithLifecycle()
    val showActressTab by store.showActressTab.collectAsStateWithLifecycle()
    val showForumTab by store.showForumTab.collectAsStateWithLifecycle()
    val autoLoadGifs by store.autoLoadGifs.collectAsStateWithLifecycle()
    val forumAccountEnabled by store.forumAccountEnabled.collectAsStateWithLifecycle()
    val forumFloorOrder by store.forumFloorOrder.collectAsStateWithLifecycle()
    val threadSortOrder by store.threadSortOrder.collectAsStateWithLifecycle()
    val threadTimeRange by store.threadTimeRange.collectAsStateWithLifecycle()
    val movieListStyle by store.movieListStyle.collectAsStateWithLifecycle()
    val movieLoadMode by store.movieLoadMode.collectAsStateWithLifecycle()

    // Network state
    val selectedBaseUrl by store.selectedBaseUrl.collectAsStateWithLifecycle()

    // LTX state
    val ltxEnabled by store.ltxEnabled.collectAsStateWithLifecycle()
    val ltxBaseUrl by store.ltxBaseUrl.collectAsStateWithLifecycle()

    // Translation state
    val translateByDefault by store.translateByDefault.collectAsStateWithLifecycle()
    val translationProvider by store.translationProvider.collectAsStateWithLifecycle()
    val translationTargetLang by store.translationTargetLang.collectAsStateWithLifecycle()
    val effectiveTranslationTarget by store.effectiveTranslationTarget.collectAsStateWithLifecycle()
    val youdaoAppKey by store.youdaoAppKey.collectAsStateWithLifecycle()
    val youdaoAppSecret by store.youdaoAppSecret.collectAsStateWithLifecycle()
    val libreBaseUrl by store.libreBaseUrl.collectAsStateWithLifecycle()
    val libreApiKey by store.libreApiKey.collectAsStateWithLifecycle()
    val deeplAuthKey by store.deeplAuthKey.collectAsStateWithLifecycle()
    val microsoftKey by store.microsoftKey.collectAsStateWithLifecycle()
    val microsoftRegion by store.microsoftRegion.collectAsStateWithLifecycle()
    val translationTestRunning by viewModel.translationTestRunning.collectAsStateWithLifecycle()

    val localVideoSummary by viewModel.localVideoSummary.collectAsStateWithLifecycle()
    val excludedVideos by viewModel.excludedVideos.collectAsStateWithLifecycle()

    // App update state
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            Toast.makeText(context, message.format(context), Toast.LENGTH_SHORT).show()
        }
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.setLocalVideoFolder(it) } }

    val hazeState = rememberAppHazeState()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                ),
                modifier = Modifier.hazeTopBar(hazeState),
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.arrow_back_24px),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    // 仅正式包提供检查更新入口
                    if (BuildConfig.UPDATE_CHECK_ENABLED) {
                        IconButton(
                            onClick = viewModel::checkForUpdate,
                            enabled = !updateCheckState.checking
                        ) {
                            if (updateCheckState.checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    painterResource(R.drawable.arrow_circle_up_24px),
                                    contentDescription = stringResource(R.string.check_update)
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSourceContent(hazeState)
                .padding(
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                    bottom = innerPadding.calculateBottomPadding()
                )
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                // 内容穿透毛玻璃顶栏：顶高放在 scroll 之后,随内容滚动提供首项让位
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            // === Appearance ===
            SettingsSection(
                icon = R.drawable.settings_24px,
                title = stringResource(R.string.settings_section_appearance)
            ) {
                AppearanceCard(
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    showMovieTab = showMovieTab,
                    showActressTab = showActressTab,
                    showForumTab = showForumTab,
                    movieListStyle = movieListStyle,
                    movieLoadMode = movieLoadMode,
                    onThemeModeChange = { scope.launch { store.setThemeMode(it) } },
                    onDynamicColorChange = { scope.launch { store.setDynamicColor(it) } },
                    onShowMovieTabChange = { scope.launch { store.setShowMovieTab(it) } },
                    onShowActressTabChange = { scope.launch { store.setShowActressTab(it) } },
                    onShowForumTabChange = { scope.launch { store.setShowForumTab(it) } },
                    onShowForumTabLongClick = viewModel::toggleSensitiveForumContent,
                    onMovieListStyleChange = { scope.launch { store.setMovieListStyle(it) } },
                    onMovieLoadModeChange = { scope.launch { store.setMovieLoadMode(it) } }
                )
            }

            // === Forum — 非外观类论坛功能设置，跟随论坛 tab 显隐：关论坛 tab 时整节隐藏 ===
            AnimatedVisibility(visible = showForumTab) {
                SettingsSection(
                    icon = R.drawable.forum_24px,
                    title = stringResource(R.string.forum_settings)
                ) {
                    ForumSettingsCard(
                        autoLoadGifs = autoLoadGifs,
                        forumAccountEnabled = forumAccountEnabled,
                        forumFloorOrder = forumFloorOrder,
                        threadSortOrder = threadSortOrder,
                        threadTimeRange = threadTimeRange,
                        onAutoLoadGifsChange = { scope.launch { store.setAutoLoadGifs(it) } },
                        onForumAccountEnabledChange = viewModel::setForumAccountEnabled,
                        onForumFloorOrderChange = { scope.launch { store.setForumFloorOrder(it) } },
                        onThreadSortOrderChange = { scope.launch { store.setThreadSortOrder(it) } },
                        onThreadTimeRangeChange = { scope.launch { store.setThreadTimeRange(it) } }
                    )
                }
            }

            // === Network（含 LTX 資料庫设置） ===
            SettingsSection(
                icon = R.drawable.public_24px,
                title = stringResource(R.string.select_url)
            ) {
                NetworkCard(
                    selectedBaseUrl = selectedBaseUrl,
                    ltxEnabled = ltxEnabled,
                    ltxBaseUrl = ltxBaseUrl,
                    onLtxEnabledChange = { viewModel.setLtxEnabled(it) },
                    onLtxBaseUrlSave = { viewModel.setLtxBaseUrl(it) },
                    onOpenSiteManager = onOpenSiteManager
                )
            }

            // === Translation ===
            SettingsSection(
                icon = R.drawable.translate_24px,
                title = stringResource(R.string.settings_translation_section)
            ) {
                TranslationSettingsCard(
                    translateByDefault = translateByDefault,
                    provider = translationProvider,
                    targetLang = translationTargetLang,
                    effectiveTargetLang = effectiveTranslationTarget,
                    youdaoAppKey = youdaoAppKey,
                    youdaoAppSecret = youdaoAppSecret,
                    libreBaseUrl = libreBaseUrl,
                    libreApiKey = libreApiKey,
                    deeplAuthKey = deeplAuthKey,
                    microsoftKey = microsoftKey,
                    microsoftRegion = microsoftRegion,
                    testRunning = translationTestRunning,
                    onTranslateByDefaultChange = { viewModel.setTranslateByDefault(it) },
                    onProviderChange = { viewModel.setTranslationProvider(it) },
                    onTargetLangChange = { viewModel.setTranslationTargetLang(it) },
                    onSaveYoudao = { k, s -> viewModel.setYoudaoCredentials(k, s) },
                    onSaveLibre = { u, k -> viewModel.setLibreCredentials(u, k) },
                    onSaveDeepl = { viewModel.setDeeplAuthKey(it) },
                    onSaveMicrosoft = { k, r -> viewModel.setMicrosoftCredentials(k, r) },
                    onTest = { viewModel.testTranslation(it) }
                )
            }

            // === Local Video ===
            val showUncollectedLocal by viewModel.showUncollectedLocal.collectAsStateWithLifecycle()
            SettingsSection(
                icon = R.drawable.folder_24px,
                title = stringResource(R.string.local_video)
            ) {
                LocalVideoCard(
                    summary = localVideoSummary,
                    showUncollectedLocal = showUncollectedLocal,
                    excludedVideos = excludedVideos,
                    onRestoreExcluded = { viewModel.restoreExcludedVideos(it) },
                    onRestoreAllExcluded = { viewModel.restoreAllExcludedVideos() },
                    onToggleShowUncollectedLocal = { viewModel.setShowUncollectedLocal(it) },
                    onPickFolder = { pickFolderLauncher.launch(null) },
                    onClearFolder = { viewModel.clearLocalVideoFolder() },
                )
            }
        }
    }

    // 更新提示弹框；下载与安装引导由 ViewModel 驱动，结果经 messages 以 Toast 呈现
    updateCheckState.availableUpdate?.let { update ->
        AppUpdateDialog(
            update = update,
            onDismiss = viewModel::dismissUpdateDialog,
            onConfirmDownload = { viewModel.startUpdateDownload(update) }
        )
    }
}

/**
 * 设置页分区：M3 标准样式，小号次级色标题在卡片之外，卡片内只放行项目。
 * 标题与卡片间距收紧（6dp）。
 *
 * 分区间距（12dp）放在分区自身底部 padding 而非父级 spacedBy：論壇分区随 tab 显隐包在
 * AnimatedVisibility 里，若间距由父级 spacedBy 提供，收起动画结束后节点移除的瞬间会
 * 残留一次 12dp 的间距跳变；放进分区内部则随收起动画一起平滑消失。
 */
@Composable
private fun SettingsSection(
    icon: Int,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            // labelLarge 默认 Medium(500)：与 16sp 行标题拉开字号差即可分层，加粗到 600
            // 会形成"更小更重压更大更轻"的倒挂，并与行内 14sp 值文字抢层级
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}

/**
 * 设置分组容器:M3 分组列表标准(Pixel 设置风格)——色调面 surfaceContainerLow、16dp 圆角、
 * 无阴影无描边;分区标题由 [SettingsSection] 承载在容器之外,容器内只放行项目。
 */
@Composable
internal fun SettingsGroupContainer(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        content()
    }
}

//region Appearance Card

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    showMovieTab: Boolean,
    showActressTab: Boolean,
    showForumTab: Boolean,
    movieListStyle: MovieListStyle,
    movieLoadMode: MovieLoadMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onShowMovieTabChange: (Boolean) -> Unit,
    onShowActressTabChange: (Boolean) -> Unit,
    onShowForumTabChange: (Boolean) -> Unit,
    onShowForumTabLongClick: () -> Unit,
    onMovieListStyleChange: (MovieListStyle) -> Unit,
    onMovieLoadModeChange: (MovieLoadMode) -> Unit
) {
    SettingsGroupContainer {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            // Theme mode — full-width clickable, content padded
            var themeExpanded by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { themeExpanded = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.theme_mode),
                    style = MaterialTheme.typography.bodyLarge
                )
                Box {
                    Text(
                        themeModeLabel(themeMode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    DropdownMenu(
                        expanded = themeExpanded,
                        onDismissRequest = { themeExpanded = false }
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            SelectableDropdownItem(
                                label = themeModeLabel(mode),
                                selected = mode == themeMode,
                                onClick = {
                                    onThemeModeChange(mode)
                                    themeExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Movie list layout
            MovieListStyleRow(movieListStyle, onMovieListStyleChange)

            // Movie default loading mode
            MovieLoadModeRow(movieLoadMode, onMovieLoadModeChange)

            // Dynamic color
            DynamicColorRow(dynamicColor, onDynamicColorChange)

            // Movie tab
            SwitchRow(stringResource(R.string.show_movie_tab), showMovieTab, onShowMovieTabChange)

            // Actress tab
            SwitchRow(stringResource(R.string.show_actress_tab), showActressTab, onShowActressTabChange)

            // Forum tab — 长按为隐藏开关：切换敏感分类（性息等）的显示
            SwitchRow(
                stringResource(R.string.show_forum_tab),
                showForumTab,
                onShowForumTabChange,
                onShowForumTabLongClick
            )
        }
    }
}

//region Forum Card

/** 论坛功能设置卡：非外观类论坛配置，随论坛 tab 显隐（整节由调用方 AnimatedVisibility 控制）。 */
@Composable
private fun ForumSettingsCard(
    autoLoadGifs: Boolean,
    forumAccountEnabled: Boolean,
    forumFloorOrder: ForumFloorOrder,
    threadSortOrder: ForumThreadOrder,
    threadTimeRange: ForumThreadTimeRange,
    onAutoLoadGifsChange: (Boolean) -> Unit,
    onForumAccountEnabledChange: (Boolean) -> Unit,
    onForumFloorOrderChange: (ForumFloorOrder) -> Unit,
    onThreadSortOrderChange: (ForumThreadOrder) -> Unit,
    onThreadTimeRangeChange: (ForumThreadTimeRange) -> Unit
) {
    SettingsGroupContainer {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            SwitchRow(stringResource(R.string.auto_load_gif), autoLoadGifs, onAutoLoadGifsChange)
            SwitchRow(
                stringResource(R.string.forum_account_switch),
                forumAccountEnabled,
                onForumAccountEnabledChange
            )
            FloorOrderRow(forumFloorOrder, onForumFloorOrderChange)
            ThreadSortOrderRow(threadSortOrder, onThreadSortOrderChange)
            ThreadTimeRangeRow(threadTimeRange, onThreadTimeRangeChange)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = { onCheckedChange(!checked) },
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable { onCheckedChange(!checked) }
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.scale(SwitchScale)
            )
        }
    }
}

@Composable
private fun DynamicColorRow(
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit
) {
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (supportsDynamicColor)
                    Modifier.clickable { onDynamicColorChange(!dynamicColor) }
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.dynamic_color),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = if (supportsDynamicColor) Modifier else Modifier.alpha(0.38f)
                )
                if (!supportsDynamicColor) {
                    Text(
                        stringResource(R.string.dynamic_color_android12_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(0.6f)
                    )
                }
            }
            Switch(
                checked = dynamicColor,
                onCheckedChange = null,
                enabled = supportsDynamicColor,
                modifier = Modifier.scale(SwitchScale)
            )
        }
    }
}

@Composable
private fun FloorOrderRow(
    forumFloorOrder: ForumFloorOrder,
    onForumFloorOrderChange: (ForumFloorOrder) -> Unit
) {
    var floorExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { floorExpanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.floor_order), style = MaterialTheme.typography.bodyLarge)
        Box {
            Text(
                floorOrderLabel(forumFloorOrder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(
                expanded = floorExpanded,
                onDismissRequest = { floorExpanded = false }
            ) {
                ForumFloorOrder.entries.forEach { order ->
                    SelectableDropdownItem(
                        label = floorOrderLabel(order),
                        selected = order == forumFloorOrder,
                        onClick = {
                            onForumFloorOrderChange(order)
                            floorExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MovieListStyleRow(
    movieListStyle: MovieListStyle,
    onMovieListStyleChange: (MovieListStyle) -> Unit
) {
    var styleExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { styleExpanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.movie_list_style), style = MaterialTheme.typography.bodyLarge)
        Box {
            Text(
                movieListStyleLabel(movieListStyle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(
                expanded = styleExpanded,
                onDismissRequest = { styleExpanded = false }
            ) {
                MovieListStyle.entries.forEach { style ->
                    SelectableDropdownItem(
                        label = movieListStyleLabel(style),
                        selected = style == movieListStyle,
                        onClick = {
                            onMovieListStyleChange(style)
                            styleExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MovieLoadModeRow(
    movieLoadMode: MovieLoadMode,
    onMovieLoadModeChange: (MovieLoadMode) -> Unit
) {
    var modeExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { modeExpanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.movie_load_mode), style = MaterialTheme.typography.bodyLarge)
        Box {
            Text(
                movieLoadModeLabel(movieLoadMode),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(
                expanded = modeExpanded,
                onDismissRequest = { modeExpanded = false }
            ) {
                MovieLoadMode.entries.forEach { mode ->
                    SelectableDropdownItem(
                        label = movieLoadModeLabel(mode),
                        selected = mode == movieLoadMode,
                        onClick = {
                            onMovieLoadModeChange(mode)
                            modeExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> stringResource(R.string.theme_mode_system)
    ThemeMode.LIGHT -> stringResource(R.string.theme_mode_light)
    ThemeMode.DARK -> stringResource(R.string.theme_mode_dark)
}

@Composable
private fun floorOrderLabel(order: ForumFloorOrder): String = when (order) {
    ForumFloorOrder.REGULAR -> stringResource(R.string.floor_order_regular)
    ForumFloorOrder.REVERSE -> stringResource(R.string.floor_order_reverse)
}

@Composable
private fun ThreadSortOrderRow(
    threadSortOrder: ForumThreadOrder,
    onThreadSortOrderChange: (ForumThreadOrder) -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { sortExpanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.thread_order), style = MaterialTheme.typography.bodyLarge)
        Box {
            Text(
                threadSortOrderLabel(threadSortOrder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(
                expanded = sortExpanded,
                onDismissRequest = { sortExpanded = false }
            ) {
                ForumThreadOrder.entries.forEach { order ->
                    SelectableDropdownItem(
                        label = threadSortOrderLabel(order),
                        selected = order == threadSortOrder,
                        onClick = {
                            onThreadSortOrderChange(order)
                            sortExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreadTimeRangeRow(
    threadTimeRange: ForumThreadTimeRange,
    onThreadTimeRangeChange: (ForumThreadTimeRange) -> Unit
) {
    var rangeExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { rangeExpanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.time_range_filter), style = MaterialTheme.typography.bodyLarge)
        Box {
            Text(
                threadTimeRangeLabel(threadTimeRange),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(
                expanded = rangeExpanded,
                onDismissRequest = { rangeExpanded = false }
            ) {
                // 与其他设置项一致的竖向列表（设置页不使用列表页的 3×2 网格）
                ForumThreadTimeRange.entries.forEach { range ->
                    SelectableDropdownItem(
                        label = threadTimeRangeLabel(range),
                        selected = range == threadTimeRange,
                        onClick = {
                            onThreadTimeRangeChange(range)
                            rangeExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun threadTimeRangeLabel(range: ForumThreadTimeRange): String = when (range) {
    ForumThreadTimeRange.ALL -> stringResource(R.string.time_range_all)
    ForumThreadTimeRange.ONE_DAY -> stringResource(R.string.time_range_one_day)
    ForumThreadTimeRange.TWO_DAYS -> stringResource(R.string.time_range_two_days)
    ForumThreadTimeRange.ONE_WEEK -> stringResource(R.string.time_range_one_week)
    ForumThreadTimeRange.ONE_MONTH -> stringResource(R.string.time_range_one_month)
    ForumThreadTimeRange.THREE_MONTHS -> stringResource(R.string.time_range_three_months)
}

@Composable
private fun threadSortOrderLabel(order: ForumThreadOrder): String = when (order) {
    ForumThreadOrder.DATELINE -> stringResource(R.string.thread_order_dateline)
    ForumThreadOrder.LASTPOST -> stringResource(R.string.thread_order_lastpost)
    ForumThreadOrder.HEATS -> stringResource(R.string.thread_order_heats)
    ForumThreadOrder.REPLIES -> stringResource(R.string.thread_order_replies)
    ForumThreadOrder.VIEWS -> stringResource(R.string.thread_order_views)
}

/** Settings switches render slightly smaller than the default Material3 size. */
private const val SwitchScale = 0.85f

@Composable
private fun movieListStyleLabel(style: MovieListStyle) = when (style) {
    MovieListStyle.GRID -> stringResource(R.string.grid)
    MovieListStyle.LIST -> stringResource(R.string.list_view)
}

@Composable
private fun movieLoadModeLabel(mode: MovieLoadMode) = when (mode) {
    MovieLoadMode.WITH_MAGNET -> stringResource(R.string.movie_load_mode_with_magnet)
    MovieLoadMode.ALL -> stringResource(R.string.movie_load_mode_all)
}

//endregion

//region Network Card

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NetworkCard(
    selectedBaseUrl: String,
    ltxEnabled: Boolean,
    ltxBaseUrl: String,
    onLtxEnabledChange: (Boolean) -> Unit,
    onLtxBaseUrlSave: (String) -> Unit,
    onOpenSiteManager: () -> Unit
) {
    var showLtxUrlDialog by remember { mutableStateOf(false) }
    SettingsGroupContainer {
        // 水平边距由各行自行设置，保证可点击行的涟漪铺满整行
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            // 当前站点：点击进入站点管理页；长按复制网址
            val context = LocalContext.current
            val copiedText = stringResource(R.string.copied)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onOpenSiteManager,
                        onLongClick = {
                            context.copy(selectedBaseUrl)
                            Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.site_current_url),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        selectedBaseUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // === LTX 資料庫（并入網址设置；未启用时不显示網址行） ===
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                stringResource(R.string.ltx_enable),
                ltxEnabled,
                onLtxEnabledChange,
            )
            if (ltxEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { showLtxUrlDialog = true },
                            // 长按复制 LTX 网址（与网址行一致）
                            onLongClick = {
                                context.copy(ltxBaseUrl)
                                Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                            }
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            stringResource(R.string.ltx_base_url),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            ltxBaseUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (showLtxUrlDialog) {
                var urlText by remember(ltxBaseUrl) { mutableStateOf(ltxBaseUrl) }
                AlertDialog(
                    onDismissRequest = { showLtxUrlDialog = false },
                    title = { Text(stringResource(R.string.ltx_base_url)) },
                    text = {
                        OutlinedTextField(
                            value = urlText,
                            onValueChange = { urlText = it },
                            singleLine = true,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (urlText.isNotBlank()) onLtxBaseUrlSave(urlText)
                            showLtxUrlDialog = false
                        }) {
                            Text(stringResource(R.string.save))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLtxUrlDialog = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                )
            }
        }
    }
}

//endregion

//region Local Video Card

@Composable
private fun LocalVideoCard(
    summary: LocalVideoSummary,
    showUncollectedLocal: Boolean,
    onToggleShowUncollectedLocal: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onClearFolder: () -> Unit,
    excludedVideos: List<LocalVideo>,
    onRestoreExcluded: (Set<String>) -> Unit,
    onRestoreAllExcluded: () -> Unit,
) {
    val context = LocalContext.current
    val linkedCountText = context.resources.getQuantityString(
        R.plurals.local_video_linked_count,
        summary.linkedCount,
        summary.linkedCount,
    )
    var showExcludedDialog by remember { mutableStateOf(false) }
    SettingsGroupContainer {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            // 当前文件夹（点击选择/更换）— 整行可点，水波纹横向填满
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickFolder)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.local_video_folder),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        summary.folderDisplayName
                            ?: stringResource(R.string.local_video_folder_not_set),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.folderDisplayName != null) {
                    OutlinedButton(onClick = onClearFolder) {
                        Text(stringResource(R.string.local_video_clear_folder))
                    }
                }
            }

            // 未选文件夹时显示命名/放置提示；已选文件夹时显示扫描时间 + 关联数
            if (summary.folderDisplayName == null) {
                Text(
                    stringResource(R.string.local_video_naming_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        linkedCountText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    summary.lastScannedAt?.let { ts ->
                        Text(
                            stringResource(R.string.local_video_last_scan, formatTime(ts)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 显示未收藏的本地视频（整行点击切换，Switch 缩放）
            SwitchRow(
                stringResource(R.string.local_video_show_uncollected),
                showUncollectedLocal,
                onToggleShowUncollectedLocal,
            )

            // 已排除的本地视频（长按未收藏卡片 → 排除；此处可恢复）
            if (excludedVideos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.local_video_excluded_count, excludedVideos.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showExcludedDialog = true }) {
                        Text(stringResource(R.string.local_video_manage_excluded))
                    }
                }
                if (showExcludedDialog) {
                    AlertDialog(
                        onDismissRequest = { showExcludedDialog = false },
                        title = { Text(stringResource(R.string.local_video_excluded_title)) },
                        text = {
                            LazyColumn {
                                items(excludedVideos, key = { it.uri }) { video ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                video.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                Formatter.formatShortFileSize(context, video.size),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(onClick = { onRestoreExcluded(setOf(video.uri)) }) {
                                            Text(stringResource(R.string.local_video_restore))
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                onRestoreAllExcluded()
                                showExcludedDialog = false
                            }) {
                                Text(stringResource(R.string.local_video_restore_all))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showExcludedDialog = false }) {
                                Text(stringResource(R.string.close))
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun formatTime(epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
        .format(Date(epochMs))


//endregion
