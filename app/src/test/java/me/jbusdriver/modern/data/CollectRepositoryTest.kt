package me.jbusdriver.modern.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import me.jbusdriver.modern.core.site.SiteConfig
import me.jbusdriver.modern.data.db.ActressDBType
import me.jbusdriver.modern.data.db.MovieDBType
import me.jbusdriver.modern.data.db.convertDBItem
import me.jbusdriver.modern.data.db.dao.LinkItemDao
import me.jbusdriver.modern.data.db.entity.LinkItem
import me.jbusdriver.modern.data.repository.CollectRepository
import me.jbusdriver.modern.data.repository.CollectTransactionRunner
import me.jbusdriver.modern.data.repository.CollectionBackupCodec
import me.jbusdriver.modern.data.repository.DefaultCollectRepository
import me.jbusdriver.modern.domain.model.ActressInfo
import me.jbusdriver.modern.domain.model.Movie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CollectRepositoryTest {

    private lateinit var repository: FakeCollectRepository

    @Before
    fun setUp() {
        repository = FakeCollectRepository()
    }

    @Test
    fun toggleMovieCollect_addsWhenNotCollected() = runTest {
        val movie = Movie("Test", "http://img.jpg", "ABC-001", "2024-01-01", "http://link1")

        assertFalse(repository.isMovieCollected(movie))
        val result = repository.toggleMovieCollect(movie)
        assertTrue(result)
        assertTrue(repository.isMovieCollected(movie))
    }

    @Test
    fun toggleMovieCollect_removesWhenCollected() = runTest {
        val movie = Movie("Test", "http://img.jpg", "ABC-001", "2024-01-01", "http://link1")

        repository.toggleMovieCollect(movie) // add
        assertTrue(repository.isMovieCollected(movie))

        val result = repository.toggleMovieCollect(movie) // remove
        assertFalse(result)
        assertFalse(repository.isMovieCollected(movie))
    }

    @Test
    fun toggleActressCollect_addsWhenNotCollected() = runTest {
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link1")

        assertFalse(repository.isActressCollected(actress))
        val result = repository.toggleActressCollect(actress)
        assertTrue(result)
        assertTrue(repository.isActressCollected(actress))
    }

    @Test
    fun toggleActressCollect_removesWhenCollected() = runTest {
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link1")

        repository.toggleActressCollect(actress) // add
        assertTrue(repository.isActressCollected(actress))

        val result = repository.toggleActressCollect(actress) // remove
        assertFalse(result)
        assertFalse(repository.isActressCollected(actress))
    }

    @Test
    fun toggleActressCollect_storesProvidedCategoryId() = runTest {
        val dao = SimpleLinkItemDao()
        val repository = defaultRepository(dao, PassthroughTransactionRunner())
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link1")

        repository.toggleActressCollect(actress, categoryId = 4)

        assertEquals(4, dao.items.single().categoryId)
    }

    @Test
    fun toggleActressCollect_defaultsToActressCategoryWhenCategoryIdNull() = runTest {
        val dao = SimpleLinkItemDao()
        val repository = defaultRepository(dao, PassthroughTransactionRunner())
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link1")

        repository.toggleActressCollect(actress, categoryId = null)

        assertEquals(2, dao.items.single().categoryId)
    }

    @Test
    fun getCollectedMovies_returnsOnlyMovies() = runTest {
        val movie = Movie("Test", "http://img.jpg", "ABC-001", "2024-01-01", "http://link1")
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link2")

        repository.toggleMovieCollect(movie)
        repository.toggleActressCollect(actress)

        val movies = repository.getCollectedMovies()
        assertEquals(1, movies.size)
        assertEquals("ABC-001", movies.first().code)
    }

    @Test
    fun getCollectedActresses_returnsOnlyActresses() = runTest {
        val movie = Movie("Test", "http://img.jpg", "ABC-001", "2024-01-01", "http://link1")
        val actress = ActressInfo("Alice", "http://avatar.jpg", "http://link2")

        repository.toggleMovieCollect(movie)
        repository.toggleActressCollect(actress)

        val actresses = repository.getCollectedActresses()
        assertEquals(1, actresses.size)
        assertEquals("Alice", actresses.first().name)
    }

    @Test
    fun defaultRepository_importRunsInsideSingleTransaction() = runTest {
        val transactionRunner = RecordingTransactionRunner()
        val dao = TransactionCheckingLinkItemDao(transactionRunner)
        val repository = defaultRepository(dao, transactionRunner)
        val json = """
            {
              "version": 1,
              "movies": [
                {
                  "title": "Test",
                  "imageUrl": "http://img.jpg",
                  "code": "ABC-001",
                  "date": "2024-01-01",
                  "detailUrl": "http://link1",
                  "categoryId": 1
                }
              ],
              "actresses": []
            }
        """.trimIndent()

        val result = repository.importCollectionsFromJson(json)

        assertEquals(1 to 0, result)
        assertEquals(1, transactionRunner.calls)
        assertEquals(1, dao.items.size)
    }

    @Test
    fun defaultRepository_toggleRunsInsideTransaction() = runTest {
        val transactionRunner = RecordingTransactionRunner()
        val dao = TransactionCheckingLinkItemDao(transactionRunner)
        val repository = defaultRepository(dao, transactionRunner)

        val result = repository.toggleMovieCollect(
            Movie("Test", "http://img.jpg", "ABC-001", "2024-01-01", "http://link1")
        )

        assertTrue(result)
        assertEquals(1, transactionRunner.calls)
        assertEquals(1, dao.items.size)
    }

    @Test
    fun defaultRepository_observeCollectedLinkItems_filtersByDbType() = runTest {
        val dao = SimpleLinkItemDao()
        val repository = defaultRepository(dao, PassthroughTransactionRunner())
        dao.items += Movie("M1", "http://x", "ABC-001", "2024-01-01", "http://l1").convertDBItem()
        dao.items += ActressInfo("Alice", "http://a", "http://l2").convertDBItem()

        val movies = repository.observeCollectedLinkItems(MovieDBType).first()

        assertEquals(1, movies.size)
        assertEquals(MovieDBType, movies.single().dbType)
    }

    @Test
    fun defaultRepository_addRemoveAndIsCollectedUseDaoResult() = runTest {
        val dao = SimpleLinkItemDao()
        val repository = defaultRepository(dao, PassthroughTransactionRunner())
        val item = Movie(
            "Test",
            "http://img.jpg",
            "ABC-001",
            "2024-01-01",
            "https://example.test/link1"
        ).convertDBItem()

        assertFalse(repository.isCollected(item))
        assertTrue(repository.addCollect(item))
        assertFalse(repository.addCollect(item))
        assertTrue(repository.isCollected(item))
        assertTrue(repository.removeCollect(item))
        assertFalse(repository.removeCollect(item))
        assertFalse(repository.isCollected(item))
    }

    @Test
    fun defaultRepository_getCollectedItemsRestoresUrlsWithCurrentBaseUrl() = runTest {
        val dao = SimpleLinkItemDao()
        val repository = defaultRepository(dao, PassthroughTransactionRunner())
        dao.items += Movie(
            "Test",
            "https://old.test/img.jpg",
            "ABC-001",
            "2024-01-01",
            "https://old.test/link1"
        ).convertDBItem()
        dao.items += ActressInfo(
            "Alice",
            "https://old.test/avatar.jpg",
            "https://old.test/star/alice"
        ).convertDBItem()

        val movies = repository.getCollectedMovies()
        val actresses = repository.getCollectedActresses()

        assertEquals("https://example.test/link1", movies.single().link)
        assertEquals("https://example.test/img.jpg", movies.single().imageUrl)
        assertEquals("https://example.test/star/alice", actresses.single().link)
        assertEquals("https://example.test/avatar.jpg", actresses.single().avatar)
    }

    @Test
    fun defaultRepository_importRollsBackWhenOneItemFails() = runTest {
        val transactionRunner = RollbackTransactionRunner()
        val dao = RollbackCheckingLinkItemDao(transactionRunner, failOnKey = "/link2")
        transactionRunner.dao = dao
        val repository = defaultRepository(dao, transactionRunner)
        val json = """
            {
              "version": 1,
              "movies": [
                {
                  "title": "First",
                  "imageUrl": "http://img.jpg",
                  "code": "ABC-001",
                  "date": "2024-01-01",
                  "detailUrl": "https://example.test/link1",
                  "categoryId": 1
                },
                {
                  "title": "Second",
                  "imageUrl": "http://img.jpg",
                  "code": "ABC-002",
                  "date": "2024-01-02",
                  "detailUrl": "https://example.test/link2",
                  "categoryId": 1
                }
              ],
              "actresses": []
            }
        """.trimIndent()

        try {
            repository.importCollectionsFromJson(json)
            org.junit.Assert.fail("Expected import failure")
        } catch (_: IllegalStateException) {
            // Expected.
        }

        assertEquals(1, transactionRunner.calls)
        assertTrue(dao.items.isEmpty())
    }

    private class FakeCollectRepository : CollectRepository {
        private val collectedMovies = mutableMapOf<String, Movie>()
        private val collectedActresses = mutableMapOf<String, ActressInfo>()

        override suspend fun isCollected(linkItem: LinkItem) = false
        override suspend fun addCollect(linkItem: LinkItem) = true
        override suspend fun removeCollect(linkItem: LinkItem) = true

        override suspend fun isMovieCollected(movie: Movie) = movie.link in collectedMovies

        override suspend fun toggleMovieCollect(movie: Movie, categoryId: Int?): Boolean {
            return if (movie.link in collectedMovies) {
                collectedMovies.remove(movie.link)
                false
            } else {
                collectedMovies[movie.link] = movie
                true
            }
        }

        override suspend fun isActressCollected(actress: ActressInfo) =
            actress.link in collectedActresses

        override suspend fun toggleActressCollect(actress: ActressInfo, categoryId: Int?): Boolean {
            return if (actress.link in collectedActresses) {
                collectedActresses.remove(actress.link)
                false
            } else {
                collectedActresses[actress.link] = actress
                true
            }
        }

        override suspend fun getCollectedMovies() = collectedMovies.values.toList()

        override suspend fun getCollectedActresses() = collectedActresses.values.toList()

        override suspend fun getCollectedLinkItems(dbType: Int): List<LinkItem> =
            when (dbType) {
                MovieDBType -> collectedMovies.values.map { it.convertDBItem() }
                ActressDBType -> collectedActresses.values.map { it.convertDBItem() }
                else -> emptyList()
            }

        override suspend fun exportCollectionsJson() = "{}"

        override suspend fun importCollectionsFromJson(json: String) = 0 to 0
    }

    private class RecordingTransactionRunner : CollectTransactionRunner {
        var calls = 0
        var inTransaction = false

        override suspend fun <T> withTransaction(block: suspend () -> T): T {
            calls += 1
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    private class TransactionCheckingLinkItemDao(
        private val transactionRunner: RecordingTransactionRunner
    ) : LinkItemDao {
        val items = mutableListOf<LinkItem>()

        override suspend fun getByKey(dbType: Int, key: String): LinkItem? =
            items.firstOrNull { it.dbType == dbType && it.key == key }

        override suspend fun insert(link: LinkItem): Long {
            check(transactionRunner.inTransaction) { "insert must run in transaction" }
            if (items.any { it.dbType == link.dbType && it.key == link.key }) return -1
            items += link.copy(id = items.size + 1)
            return items.size.toLong()
        }

        override suspend fun update(link: LinkItem): Int = 0

        override suspend fun delete(dbType: Int, key: String): Int {
            check(transactionRunner.inTransaction) { "delete must run in transaction" }
            val before = items.size
            items.removeAll { it.dbType == dbType && it.key == key }
            return before - items.size
        }

        override fun listAll(): Flow<List<LinkItem>> = flow {
            emit(items.toList())
        }

        override suspend fun listByType(dbType: Int): List<LinkItem> =
            items.filter { it.dbType == dbType }

        override fun listByTypeFlow(dbType: Int): Flow<List<LinkItem>> = flow {
            emit(items.filter { it.dbType == dbType })
        }

        override suspend fun queryLink(): List<LinkItem> =
            items.filter { it.dbType !in setOf(MovieDBType, ActressDBType) }

        override suspend fun queryByCategoryId(categoryId: Int): List<LinkItem> =
            items.filter { it.categoryId == categoryId }

        override suspend fun updateByCategoryId(categoryId: Int, dbType: Int, setId: Int): Int = 0

        override suspend fun updateCategoryByKey(dbType: Int, key: String, categoryId: Int): Int = 0

        override suspend fun hasByKey(dbType: Int, key: String): Int =
            items.count { it.dbType == dbType && it.key == key }
    }

    private class RollbackTransactionRunner : CollectTransactionRunner {
        lateinit var dao: RollbackCheckingLinkItemDao
        var calls = 0
        var inTransaction = false

        override suspend fun <T> withTransaction(block: suspend () -> T): T {
            calls += 1
            val snapshot = dao.items.toList()
            inTransaction = true
            return try {
                block()
            } catch (e: Throwable) {
                dao.items.clear()
                dao.items.addAll(snapshot)
                throw e
            } finally {
                inTransaction = false
            }
        }
    }

    private class PassthroughTransactionRunner : CollectTransactionRunner {
        override suspend fun <T> withTransaction(block: suspend () -> T): T = block()
    }

    private class SimpleLinkItemDao : LinkItemDao {
        val items = mutableListOf<LinkItem>()

        override suspend fun getByKey(dbType: Int, key: String): LinkItem? =
            items.firstOrNull { it.dbType == dbType && it.key == key }

        override suspend fun insert(link: LinkItem): Long {
            if (items.any { it.dbType == link.dbType && it.key == link.key }) return -1
            items += link.copy(id = items.size + 1)
            return items.size.toLong()
        }

        override suspend fun update(link: LinkItem): Int {
            val index = items.indexOfFirst { it.id == link.id }
            if (index < 0) return 0
            items[index] = link
            return 1
        }

        override suspend fun delete(dbType: Int, key: String): Int {
            val before = items.size
            items.removeAll { it.dbType == dbType && it.key == key }
            return before - items.size
        }

        override fun listAll(): Flow<List<LinkItem>> = flow {
            emit(items.toList())
        }

        override suspend fun listByType(dbType: Int): List<LinkItem> =
            items.filter { it.dbType == dbType }

        override fun listByTypeFlow(dbType: Int): Flow<List<LinkItem>> = flow {
            emit(items.filter { it.dbType == dbType })
        }

        override suspend fun queryLink(): List<LinkItem> =
            items.filter { it.dbType !in setOf(MovieDBType, ActressDBType) }

        override suspend fun queryByCategoryId(categoryId: Int): List<LinkItem> =
            items.filter { it.categoryId == categoryId }

        override suspend fun updateByCategoryId(categoryId: Int, dbType: Int, setId: Int): Int {
            var count = 0
            items.replaceAll {
                if (it.categoryId == categoryId && it.dbType == dbType) {
                    count++
                    it.copy(categoryId = setId)
                } else {
                    it
                }
            }
            return count
        }

        override suspend fun updateCategoryByKey(dbType: Int, key: String, categoryId: Int): Int {
            var count = 0
            items.replaceAll {
                if (it.dbType == dbType && it.key == key) {
                    count++
                    it.copy(categoryId = categoryId)
                } else {
                    it
                }
            }
            return count
        }

        override suspend fun hasByKey(dbType: Int, key: String): Int =
            items.count { it.dbType == dbType && it.key == key }
    }

    private class RollbackCheckingLinkItemDao(
        private val transactionRunner: RollbackTransactionRunner,
        private val failOnKey: String
    ) : LinkItemDao {
        val items = mutableListOf<LinkItem>()

        override suspend fun getByKey(dbType: Int, key: String): LinkItem? =
            items.firstOrNull { it.dbType == dbType && it.key == key }

        override suspend fun insert(link: LinkItem): Long {
            check(transactionRunner.inTransaction) { "insert must run in transaction" }
            if (link.key == failOnKey) error("simulated insert failure")
            if (items.any { it.dbType == link.dbType && it.key == link.key }) return -1
            items += link.copy(id = items.size + 1)
            return items.size.toLong()
        }

        override suspend fun update(link: LinkItem): Int = 0

        override suspend fun delete(dbType: Int, key: String): Int {
            check(transactionRunner.inTransaction) { "delete must run in transaction" }
            val before = items.size
            items.removeAll { it.dbType == dbType && it.key == key }
            return before - items.size
        }

        override fun listAll(): Flow<List<LinkItem>> = flow {
            emit(items.toList())
        }

        override suspend fun listByType(dbType: Int): List<LinkItem> =
            items.filter { it.dbType == dbType }

        override fun listByTypeFlow(dbType: Int): Flow<List<LinkItem>> = flow {
            emit(items.filter { it.dbType == dbType })
        }

        override suspend fun queryLink(): List<LinkItem> =
            items.filter { it.dbType !in setOf(MovieDBType, ActressDBType) }

        override suspend fun queryByCategoryId(categoryId: Int): List<LinkItem> =
            items.filter { it.categoryId == categoryId }

        override suspend fun updateByCategoryId(categoryId: Int, dbType: Int, setId: Int): Int = 0

        override suspend fun updateCategoryByKey(dbType: Int, key: String, categoryId: Int): Int = 0

        override suspend fun hasByKey(dbType: Int, key: String): Int =
            items.count { it.dbType == dbType && it.key == key }
    }

    private fun defaultRepository(
        dao: LinkItemDao,
        transactionRunner: CollectTransactionRunner,
        siteConfig: SiteConfig = fakeSiteConfig()
    ) = DefaultCollectRepository(
        linkDao = dao,
        siteConfig = siteConfig,
        transactionRunner = transactionRunner,
        backupCodec = CollectionBackupCodec(dao, siteConfig)
    )

    private fun fakeSiteConfig() = object : SiteConfig {
        override var baseUrl: String = "https://example.test"
        override fun resolve(pathOrUrl: String): String = pathOrUrl
    }
}
