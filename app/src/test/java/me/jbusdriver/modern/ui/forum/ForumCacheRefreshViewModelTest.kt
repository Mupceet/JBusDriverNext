package me.jbusdriver.modern.ui.forum

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.jbusdriver.R
import me.jbusdriver.modern.core.cache.CacheEntry
import me.jbusdriver.modern.core.cache.CacheSource
import me.jbusdriver.modern.core.cache.CachedLoadEvent
import me.jbusdriver.modern.data.repository.ForumRepository
import me.jbusdriver.modern.data.settings.ForumFloorOrder
import me.jbusdriver.modern.data.settings.ForumSettingsReader
import me.jbusdriver.modern.data.settings.ForumThreadOrder
import me.jbusdriver.modern.data.settings.ForumThreadTimeRange
import me.jbusdriver.modern.domain.model.ForumCommentPageResult
import me.jbusdriver.modern.domain.model.ForumHomeData
import me.jbusdriver.modern.domain.model.ForumThreadDetail
import me.jbusdriver.modern.domain.model.ForumThreadPageResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForumCacheRefreshViewModelTest {
    private lateinit var testDispatcher: TestDispatcher

    @Before
    fun setup() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeHomeRepository(
        private val flows: MutableList<Flow<CachedLoadEvent<ForumHomeData>>>
    ) : ForumRepository {
        // 账号能力桩：本测试不覆盖登录/用户空间
        override val loginState = kotlinx.coroutines.flow.MutableStateFlow(
            me.jbusdriver.modern.domain.model.ForumLoginState.Anonymous
        )

        override suspend fun refreshLoginState() = Unit
        override suspend fun tryRestoreCachedLoginState() = Unit
        override suspend fun requestLoginChallenge(): me.jbusdriver.modern.domain.model.ForumLoginChallenge =
            error("unused")

        override suspend fun login(
            challenge: me.jbusdriver.modern.domain.model.ForumLoginChallenge,
            username: String,
            password: String,
            seccode: String
        ): Result<me.jbusdriver.modern.domain.model.ForumLoginState> = error("unused")

        override suspend fun logout() = Unit
        override suspend fun addFavoriteThread(tid: Int, actionUrl: String?): Result<Unit> =
            error("unused")

        override suspend fun isFavoritedThread(tid: Int): Boolean = error("unused")
        override suspend fun loadUserProfile(uid: Int): me.jbusdriver.modern.domain.model.ForumUserProfile =
            error("unused")

        override fun observeUserProfile(uid: Int, forceRefresh: Boolean, revalidate: Boolean) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumUserProfile>>()

        override fun observeUserThreads(
            uid: Int,
            type: me.jbusdriver.modern.domain.model.ForumUserThreadType,
            page: Int,
            forceRefresh: Boolean
        ) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumUserThreadPageResult>>()

        override fun observeUserFavorites(page: Int, forceRefresh: Boolean) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumFavoritePageResult>>()

        override suspend fun loadUserThreads(
            uid: Int,
            type: me.jbusdriver.modern.domain.model.ForumUserThreadType,
            page: Int
        ): me.jbusdriver.modern.domain.model.ForumUserThreadPageResult = error("unused")

        override suspend fun loadUserFavorites(page: Int): me.jbusdriver.modern.domain.model.ForumFavoritePageResult =
            error("unused")

        private var callIndex = 0
        override fun observeForumBoards(
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumHomeData>> {
            return if (callIndex < flows.size) flows[callIndex++] else flows.last()
        }

        override fun observeThreads(
            fid: Int,
            page: Int,
            typeId: Int?,
            threadOrder: ForumThreadOrder,
            timeRange: ForumThreadTimeRange,
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumThreadPageResult>> = flow { error("not used") }

        override fun observeThreadDetail(
            tid: Int,
            page: Int,
            floorOrder: ForumFloorOrder,
            authorUid: Int?,
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumThreadDetail>> = flow { error("not used") }

        override suspend fun loadForumBoards(forceRefresh: Boolean): ForumHomeData =
            error("not used")

        override suspend fun loadThreads(
            fid: Int,
            page: Int,
            typeId: Int?,
            threadOrder: ForumThreadOrder,
            timeRange: ForumThreadTimeRange,
            forceRefresh: Boolean
        ): ForumThreadPageResult = error("not used")

        override suspend fun loadThreadDetail(
            tid: Int,
            page: Int,
            floorOrder: ForumFloorOrder,
            authorUid: Int?,
            forceRefresh: Boolean
        ): ForumThreadDetail = error("not used")

        override suspend fun loadFloorJumpPage(
            tid: Int,
            pid: Int,
            floorOrder: ForumFloorOrder
        ): ForumThreadDetail? = error("not used")

        override suspend fun loadFloorComments(
            tid: Int,
            pid: Int,
            page: Int,
            forceRefresh: Boolean
        ): ForumCommentPageResult = error("not used")

    }

    private fun homeData(groups: Int = 0) = ForumHomeData(
        banners = emptyList(),
        summary = me.jbusdriver.modern.domain.model.ForumHomeSummary(),
        boardGroups = List(groups) {
            me.jbusdriver.modern.domain.model.ForumBoardGroup(
                "G$it",
                emptyList()
            )
        }
    )

    @Test
    fun `home shows cached data then updates with fresh`() = runTest(testDispatcher) {
        val cached = homeData(0)
        val fresh = homeData(1)
        val repository = FakeHomeRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Cached(CacheEntry(cached, 1_000L, CacheSource.Disk, false)))
            emit(CachedLoadEvent.Fresh(CacheEntry(fresh, 2_000L, CacheSource.Network, false)))
        }))
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.groups.size)
        assertFalse(state.isLoading)
        assertFalse(state.isRevalidating)
    }

    @Test
    fun `home keeps cached data on background failure`() = runTest(testDispatcher) {
        val cached = homeData(1)
        val repository = FakeHomeRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Cached(CacheEntry(cached, 1_000L, CacheSource.Disk, true)))
            emit(CachedLoadEvent.Failure(IllegalStateException("offline"), hadCachedValue = true))
        }))
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.groups.size)
        assertNull(state.error)
        assertFalse(state.isRevalidating)
    }

    @Test
    fun `home shows error when no cache and fetch fails`() = runTest(testDispatcher) {
        val repository = FakeHomeRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Failure(IllegalStateException("offline"), hadCachedValue = false))
        }))
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.groups.isEmpty())
        assertEquals(R.string.load_failed, state.error)
    }

    @Test
    fun `home refresh replaces with fresh data`() = runTest(testDispatcher) {
        val initial = homeData(1)
        val refreshed = homeData(2)
        val repository = FakeHomeRepository(
            mutableListOf(
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(
                                initial,
                                1_000L,
                                CacheSource.Network,
                                false
                            )
                        )
                    )
                },
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(
                                refreshed,
                                2_000L,
                                CacheSource.Network,
                                false
                            )
                        )
                    )
                }
            ))
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.groups.size)

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.groups.size)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun `home stale refresh does not overwrite newer revalidation`() = runTest(testDispatcher) {
        val staleRefresh = CompletableDeferred<ForumHomeData>()
        val repository = FakeHomeRepository(
            mutableListOf(
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(homeData(1), 1_000L, CacheSource.Network, false)
                        )
                    )
                },
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(staleRefresh.await(), 2_000L, CacheSource.Network, false)
                        )
                    )
                },
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(homeData(2), 3_000L, CacheSource.Network, false)
                        )
                    )
                }
            )
        )
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.groups.size)

        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)

        viewModel.revalidate()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.groups.size)

        staleRefresh.complete(homeData(4))
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.groups.size)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    // --- Thread List Tests ---

    private class FakeThreadListRepository(
        private val flows: MutableList<Flow<CachedLoadEvent<ForumThreadPageResult>>>
    ) : ForumRepository {
        /** 记录每次 observeThreads 传入的时间范围，验证切换后按新参数取数。 */
        val observedTimeRanges = mutableListOf<ForumThreadTimeRange>()

        // 账号能力桩：本测试不覆盖登录/用户空间
        override val loginState = kotlinx.coroutines.flow.MutableStateFlow(
            me.jbusdriver.modern.domain.model.ForumLoginState.Anonymous
        )

        override suspend fun refreshLoginState() = Unit
        override suspend fun tryRestoreCachedLoginState() = Unit
        override suspend fun requestLoginChallenge(): me.jbusdriver.modern.domain.model.ForumLoginChallenge =
            error("unused")

        override suspend fun login(
            challenge: me.jbusdriver.modern.domain.model.ForumLoginChallenge,
            username: String,
            password: String,
            seccode: String
        ): Result<me.jbusdriver.modern.domain.model.ForumLoginState> = error("unused")

        override suspend fun logout() = Unit
        override suspend fun addFavoriteThread(tid: Int, actionUrl: String?): Result<Unit> =
            error("unused")

        override suspend fun isFavoritedThread(tid: Int): Boolean = error("unused")
        override suspend fun loadUserProfile(uid: Int): me.jbusdriver.modern.domain.model.ForumUserProfile =
            error("unused")

        override fun observeUserProfile(uid: Int, forceRefresh: Boolean, revalidate: Boolean) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumUserProfile>>()

        override fun observeUserThreads(
            uid: Int,
            type: me.jbusdriver.modern.domain.model.ForumUserThreadType,
            page: Int,
            forceRefresh: Boolean
        ) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumUserThreadPageResult>>()

        override fun observeUserFavorites(page: Int, forceRefresh: Boolean) =
            kotlinx.coroutines.flow.emptyFlow<me.jbusdriver.modern.core.cache.CachedLoadEvent<me.jbusdriver.modern.domain.model.ForumFavoritePageResult>>()

        override suspend fun loadUserThreads(
            uid: Int,
            type: me.jbusdriver.modern.domain.model.ForumUserThreadType,
            page: Int
        ): me.jbusdriver.modern.domain.model.ForumUserThreadPageResult = error("unused")

        override suspend fun loadUserFavorites(page: Int): me.jbusdriver.modern.domain.model.ForumFavoritePageResult =
            error("unused")

        private var callIndex = 0
        override fun observeForumBoards(
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumHomeData>> = flow { error("not used") }

        override fun observeThreads(
            fid: Int,
            page: Int,
            typeId: Int?,
            threadOrder: ForumThreadOrder,
            timeRange: ForumThreadTimeRange,
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumThreadPageResult>> {
            observedTimeRanges += timeRange
            return if (callIndex < flows.size) flows[callIndex++] else flows.last()
        }

        override fun observeThreadDetail(
            tid: Int,
            page: Int,
            floorOrder: ForumFloorOrder,
            authorUid: Int?,
            forceRefresh: Boolean,
            revalidate: Boolean,
            nowMillis: () -> Long
        ): Flow<CachedLoadEvent<ForumThreadDetail>> = flow { error("not used") }

        override suspend fun loadForumBoards(forceRefresh: Boolean): ForumHomeData =
            error("not used")

        override suspend fun loadThreads(
            fid: Int,
            page: Int,
            typeId: Int?,
            threadOrder: ForumThreadOrder,
            timeRange: ForumThreadTimeRange,
            forceRefresh: Boolean
        ): ForumThreadPageResult = error("not used")

        override suspend fun loadThreadDetail(
            tid: Int,
            page: Int,
            floorOrder: ForumFloorOrder,
            authorUid: Int?,
            forceRefresh: Boolean
        ): ForumThreadDetail = error("not used")

        override suspend fun loadFloorJumpPage(
            tid: Int,
            pid: Int,
            floorOrder: ForumFloorOrder
        ): ForumThreadDetail? = error("not used")

        override suspend fun loadFloorComments(
            tid: Int,
            pid: Int,
            page: Int,
            forceRefresh: Boolean
        ): ForumCommentPageResult = error("not used")

    }

    private class FakeForumSettingsReader(
        val sensitiveContent: MutableStateFlow<Boolean> = MutableStateFlow(false),
        private val defaultTimeRange: ForumThreadTimeRange = ForumThreadTimeRange.ALL
    ) : ForumSettingsReader {
        override val autoLoadGifs: StateFlow<Boolean> = MutableStateFlow(false)
        override val showSensitiveForumContent: StateFlow<Boolean> = sensitiveContent
        override val forumAccountEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override suspend fun currentForumFloorOrder(): ForumFloorOrder = ForumFloorOrder.REGULAR
        override suspend fun currentThreadSortOrder(): ForumThreadOrder = ForumThreadOrder.LASTPOST
        override suspend fun currentThreadTimeRange(): ForumThreadTimeRange = defaultTimeRange
    }

    private fun threadResult(
        count: Int,
        viewCount: Int = 0,
        replyCount: Int = 0
    ) = ForumThreadPageResult(
        threads = List(count) { idx ->
            me.jbusdriver.modern.domain.model.ForumThread(
                tid = idx + 1, typeId = 0, typeName = "T$idx", typeColor = "",
                title = "Thread $idx", author = "A", authorUid = 0, authorAvatar = "",
                dateLine = "", viewCount = viewCount, replyCount = replyCount,
                lastReplyAuthor = "", lastReplyTime = "",
                images = emptyList(), isPinned = false, isDigest = false,
                pages = 1, isLocked = false, isHot = false
            )
        },
        typeFilters = emptyList(),
        pageInfo = me.jbusdriver.modern.domain.model.PageInfo(1, 1, listOf(1))
    )

    @Test
    fun `thread list stores pending fresh when user is away from top`() = runTest(testDispatcher) {
        val cached = threadResult(3)
        val fresh = threadResult(5)
        val freshGate = CompletableDeferred<Unit>()
        var emitFresh: (() -> Unit)? = null
        val repository = FakeThreadListRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Cached(CacheEntry(cached, 1_000L, CacheSource.Disk, true)))
            emitFresh = { freshGate.complete(Unit) }
            freshGate.await()
            emit(CachedLoadEvent.Fresh(CacheEntry(fresh, 2_000L, CacheSource.Network, false)))
        }))
        val viewModel = ForumThreadListViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
            SavedStateHandle()
        )
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.threads.size)

        viewModel.setAtTopForFreshUpdates(false)
        emitFresh!!()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.threads.size)
        assertEquals(5, viewModel.uiState.value.pendingFreshThreads!!.threads.size)
    }

    @Test
    fun `thread list silently merges count-only fresh when away from top`() =
        runTest(testDispatcher) {
            val cached = threadResult(3)
            val fresh = threadResult(3, viewCount = 100, replyCount = 5)
            val repository = FakeThreadListRepository(mutableListOf(flow {
                emit(CachedLoadEvent.Cached(CacheEntry(cached, 1_000L, CacheSource.Disk, true)))
                emit(CachedLoadEvent.Fresh(CacheEntry(fresh, 2_000L, CacheSource.Network, false)))
            }))
            val viewModel = ForumThreadListViewModel(
                repository,
                FakeForumSettingsReader(),
                me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
                SavedStateHandle()
            )
            advanceUntilIdle()
            assertEquals(3, viewModel.uiState.value.threads.size)

            viewModel.setAtTopForFreshUpdates(false)
            viewModel.revalidate()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(1, 2, 3), state.threads.map { it.tid })
            assertTrue(state.threads.all { it.viewCount == 100 && it.replyCount == 5 })
            assertNull(state.pendingFreshThreads)
            assertFalse(state.isRevalidating)
        }

    @Test
    fun `thread list applies pending fresh immediately at top`() = runTest(testDispatcher) {
        val cached = threadResult(3)
        val fresh = threadResult(5)
        val repository = FakeThreadListRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Cached(CacheEntry(cached, 1_000L, CacheSource.Disk, true)))
            emit(CachedLoadEvent.Fresh(CacheEntry(fresh, 2_000L, CacheSource.Network, false)))
        }))
        val viewModel = ForumThreadListViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
            SavedStateHandle()
        )

        viewModel.setAtTopForFreshUpdates(true)
        advanceUntilIdle()

        assertEquals(5, viewModel.uiState.value.threads.size)
        assertNull(viewModel.uiState.value.pendingFreshThreads)
    }

    @Test
    fun `thread list reloads with selected time range and restores it from saved state`() =
        runTest(testDispatcher) {
            val repository = FakeThreadListRepository(
                mutableListOf(
                    flow {
                        emit(
                            CachedLoadEvent.Fresh(
                                CacheEntry(threadResult(1), 1_000L, CacheSource.Network, false)
                            )
                        )
                    },
                    flow {
                        emit(
                            CachedLoadEvent.Fresh(
                                CacheEntry(threadResult(2), 2_000L, CacheSource.Network, false)
                            )
                        )
                    }
                )
            )
            val savedState = SavedStateHandle()
            val viewModel = ForumThreadListViewModel(
                repository,
                FakeForumSettingsReader(),
                me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
                savedState
            )
            advanceUntilIdle()
            assertEquals(ForumThreadTimeRange.ALL, viewModel.uiState.value.currentTimeRange)
            assertEquals(1, viewModel.uiState.value.threads.size)

            viewModel.setTimeRange(ForumThreadTimeRange.ONE_WEEK)
            advanceUntilIdle()

            assertEquals(ForumThreadTimeRange.ONE_WEEK, viewModel.uiState.value.currentTimeRange)
            assertEquals(2, viewModel.uiState.value.threads.size)
            assertEquals(
                listOf(ForumThreadTimeRange.ALL, ForumThreadTimeRange.ONE_WEEK),
                repository.observedTimeRanges
            )

            // 旋转/返回重建：同一 SavedStateHandle 恢复所选时间范围
            val restored = ForumThreadListViewModel(
                repository,
                FakeForumSettingsReader(),
                me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
                savedState
            )
            advanceUntilIdle()
            assertEquals(ForumThreadTimeRange.ONE_WEEK, restored.uiState.value.currentTimeRange)
        }

    @Test
    fun `thread list uses settings default time range on first load`() = runTest(testDispatcher) {
        val repository = FakeThreadListRepository(
            mutableListOf(
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(threadResult(1), 1_000L, CacheSource.Network, false)
                        )
                    )
                }
            )
        )
        val viewModel = ForumThreadListViewModel(
            repository,
            FakeForumSettingsReader(defaultTimeRange = ForumThreadTimeRange.ONE_MONTH),
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
            SavedStateHandle()
        )
        advanceUntilIdle()

        assertEquals(ForumThreadTimeRange.ONE_MONTH, viewModel.uiState.value.currentTimeRange)
        assertEquals(listOf(ForumThreadTimeRange.ONE_MONTH), repository.observedTimeRanges)
    }

    @Test
    fun `thread list stale refresh does not overwrite type filter switch`() =
        runTest(testDispatcher) {
            val staleRefresh = CompletableDeferred<ForumThreadPageResult>()
            val repository = FakeThreadListRepository(
                mutableListOf(
                    flow {
                        emit(
                            CachedLoadEvent.Fresh(
                                CacheEntry(threadResult(1), 1_000L, CacheSource.Network, false)
                            )
                        )
                    },
                    flow {
                        emit(
                            CachedLoadEvent.Fresh(
                                CacheEntry(staleRefresh.await(), 2_000L, CacheSource.Network, false)
                            )
                        )
                    },
                    flow {
                        emit(
                            CachedLoadEvent.Fresh(
                                CacheEntry(threadResult(2), 3_000L, CacheSource.Network, false)
                            )
                        )
                    }
                )
            )
            val viewModel = ForumThreadListViewModel(
                repository,
                FakeForumSettingsReader(),
                me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"),
                SavedStateHandle()
            )
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.threads.size)

            viewModel.refresh()
            runCurrent()
            assertTrue(viewModel.uiState.value.isRefreshing)

            viewModel.filterByType(3)
            advanceUntilIdle()
            assertEquals(3, viewModel.uiState.value.currentTypeId)
            assertEquals(2, viewModel.uiState.value.threads.size)

            staleRefresh.complete(threadResult(4))
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.currentTypeId)
            assertEquals(2, viewModel.uiState.value.threads.size)
            assertFalse(viewModel.uiState.value.isRefreshing)
        }

    // --- Sensitive forum content filtering ---

    private fun board(id: Int, name: String) = me.jbusdriver.modern.domain.model.ForumBoard(
        id = id, name = name, description = "", todayPosts = 0,
        totalThreads = "", totalPosts = "",
        lastPost = me.jbusdriver.modern.domain.model.LastPost("", "", ""),
        typeId = null
    )

    private fun homeDataWithBoards(vararg boardNames: String) = ForumHomeData(
        banners = emptyList(),
        summary = me.jbusdriver.modern.domain.model.ForumHomeSummary(),
        boardGroups = listOf(
            me.jbusdriver.modern.domain.model.ForumBoardGroup(
                "福利討論",
                boardNames.mapIndexed { idx, name -> board(idx + 1, name) }
            )
        )
    )

    private fun threadOfType(tid: Int, typeName: String) =
        me.jbusdriver.modern.domain.model.ForumThread(
            tid = tid, typeId = 0, typeName = typeName, typeColor = "",
            title = "Thread $tid", author = "A", authorUid = 0, authorAvatar = "",
            dateLine = "", viewCount = 0, replyCount = 0,
            lastReplyAuthor = "", lastReplyTime = "",
            images = emptyList(), isPinned = false, isDigest = false,
            pages = 1, isLocked = false, isHot = false
        )

    private fun sensitiveThreadResult() = ForumThreadPageResult(
        threads = listOf(
            threadOfType(1, "討論"),
            threadOfType(2, "性息"),
            threadOfType(3, "討論")
        ),
        typeFilters = listOf(
            me.jbusdriver.modern.domain.model.ForumTypeFilter(6, "討論", "", 2),
            me.jbusdriver.modern.domain.model.ForumTypeFilter(5, "性息", "", 1)
        ),
        pageInfo = me.jbusdriver.modern.domain.model.PageInfo(1, 1, listOf(1))
    )

    @Test
    fun `home hides boards whose name hits sensitive keyword by default`() =
        runTest(testDispatcher) {
            val repository = FakeHomeRepository(mutableListOf(flow {
                emit(
                    CachedLoadEvent.Fresh(
                        CacheEntry(
                            homeDataWithBoards("性息專區", "福利討論區"),
                            1_000L,
                            CacheSource.Network,
                            false
                        )
                    )
                )
            }))
            val viewModel = ForumBoardsViewModel(
                repository,
                FakeForumSettingsReader(),
                me.jbusdriver.modern.data.repository.ForumAccountSignals()
            )
            advanceUntilIdle()

            val boards = viewModel.uiState.value.groups.single().boards
            assertEquals(listOf("福利討論區"), boards.map { it.name })
        }

    @Test
    fun `home drops group emptied by sensitive board filtering`() = runTest(testDispatcher) {
        val data = ForumHomeData(
            banners = emptyList(),
            summary = me.jbusdriver.modern.domain.model.ForumHomeSummary(),
            boardGroups = listOf(
                me.jbusdriver.modern.domain.model.ForumBoardGroup(
                    "敏感組",
                    listOf(board(1, "性息"))
                ),
                me.jbusdriver.modern.domain.model.ForumBoardGroup(
                    "正常組",
                    listOf(board(2, "討論區"))
                )
            )
        )
        val repository = FakeHomeRepository(mutableListOf(flow {
            emit(CachedLoadEvent.Fresh(CacheEntry(data, 1_000L, CacheSource.Network, false)))
        }))
        val viewModel = ForumBoardsViewModel(
            repository,
            FakeForumSettingsReader(),
            me.jbusdriver.modern.data.repository.ForumAccountSignals()
        )
        advanceUntilIdle()

        val groups = viewModel.uiState.value.groups
        assertEquals(listOf("正常組"), groups.map { it.name })
    }

    @Test
    fun `thread list hides sensitive threads and type chips by default`() =
        runTest(testDispatcher) {
            val repository = FakeThreadListRepository(mutableListOf(flow {
                emit(
                    CachedLoadEvent.Fresh(
                        CacheEntry(
                            sensitiveThreadResult(),
                            1_000L,
                            CacheSource.Network,
                            false
                        )
                    )
                )
            }))
            val viewModel = ForumThreadListViewModel(
                repository, FakeForumSettingsReader(),
                me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"), SavedStateHandle()
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(1, 3), state.threads.map { it.tid })
            assertEquals(listOf(6), state.typeFilters.map { it.typeId })
        }

    @Test
    fun `thread list keeps sensitive content when setting enabled`() = runTest(testDispatcher) {
        val repository = FakeThreadListRepository(mutableListOf(flow {
            emit(
                CachedLoadEvent.Fresh(
                    CacheEntry(
                        sensitiveThreadResult(),
                        1_000L,
                        CacheSource.Network,
                        false
                    )
                )
            )
        }))
        val viewModel = ForumThreadListViewModel(
            repository, FakeForumSettingsReader(MutableStateFlow(true)),
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"), SavedStateHandle()
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(1, 2, 3), state.threads.map { it.tid })
        assertEquals(listOf(6, 5), state.typeFilters.map { it.typeId })
    }

    @Test
    fun `toggling sensitive visibility reloads thread list`() = runTest(testDispatcher) {
        val repository = FakeThreadListRepository(
            mutableListOf(
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(sensitiveThreadResult(), 1_000L, CacheSource.Network, false)
                        )
                    )
                },
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(sensitiveThreadResult(), 2_000L, CacheSource.Network, false)
                        )
                    )
                }
            )
        )
        val reader = FakeForumSettingsReader()
        val viewModel = ForumThreadListViewModel(
            repository, reader,
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"), SavedStateHandle()
        )
        advanceUntilIdle()
        assertEquals(listOf(1, 3), viewModel.uiState.value.threads.map { it.tid })

        reader.sensitiveContent.value = true
        advanceUntilIdle()

        assertEquals(listOf(1, 2, 3), viewModel.uiState.value.threads.map { it.tid })
    }

    @Test
    fun `selected sensitive type filter falls back to all when hidden`() = runTest(testDispatcher) {
        val repository = FakeThreadListRepository(
            mutableListOf(
                flow {
                    emit(
                        CachedLoadEvent.Fresh(
                            CacheEntry(sensitiveThreadResult(), 1_000L, CacheSource.Network, false)
                        )
                    )
                }
            )
        )
        val reader = FakeForumSettingsReader(MutableStateFlow(true))
        val viewModel = ForumThreadListViewModel(
            repository, reader,
            me.jbusdriver.modern.ui.RouteForumThreadList(7, "Board"), SavedStateHandle()
        )
        advanceUntilIdle()
        viewModel.filterByType(5)
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.currentTypeId)

        reader.sensitiveContent.value = false
        advanceUntilIdle()

        // 隐藏后选中的敏感分类回退到「全部」并按新可见性重载
        assertNull(viewModel.uiState.value.currentTypeId)
        assertEquals(listOf(1, 3), viewModel.uiState.value.threads.map { it.tid })
    }
}
