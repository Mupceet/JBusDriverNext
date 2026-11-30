package me.jbusdriver.modern.data.db

import me.jbusdriver.modern.data.db.entity.History
import me.jbusdriver.modern.data.db.entity.LinkItem
import me.jbusdriver.modern.domain.model.ActressInfo
import me.jbusdriver.modern.domain.model.Genre
import me.jbusdriver.modern.domain.model.Header
import me.jbusdriver.modern.domain.model.Movie
import me.jbusdriver.modern.domain.model.PageLink
import me.jbusdriver.modern.domain.model.SearchLink
import me.jbusdriver.modern.domain.model.SearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkMappersTest {
    @Test
    fun `movie conversion strips urls then restores them with base url`() {
        val movie = Movie(
            title = "Movie",
            imageUrl = "https://example.test/images/cover.jpg",
            code = "ABC-001",
            date = "2026-06-19",
            link = "https://example.test/movies/ABC-001"
        )

        val item = movie.convertDBItem(categoryId = 99)
        val restored = item.toILink("https://mirror.test") as Movie

        assertEquals(MovieDBType, item.dbType)
        assertEquals("/movies/ABC-001", item.key)
        assertTrue(item.jsonStr.contains(""""imageUrl":"/images/cover.jpg""""))
        assertEquals(99, item.categoryId)
        assertEquals("https://mirror.test/movies/ABC-001", restored.link)
        assertEquals("https://mirror.test/images/cover.jpg", restored.imageUrl)
    }

    @Test
    fun `actress conversion strips and restores avatar and link`() {
        val actress = ActressInfo(
            name = "Alice",
            avatar = "https://example.test/avatar/alice.jpg",
            link = "https://example.test/star/alice"
        )

        val item = actress.convertDBItem()
        val restored = item.toILink("https://mirror.test") as ActressInfo

        assertEquals(ActressDBType, item.dbType)
        assertEquals("/star/alice", item.key)
        assertEquals(2, item.categoryId)
        assertEquals("https://mirror.test/star/alice", restored.link)
        assertEquals("https://mirror.test/avatar/alice.jpg", restored.avatar)
    }

    @Test
    fun `header and genre conversion use link category and restore links`() {
        val headerItem =
            Header("製作商", "Studio", "https://example.test/studio/one").convertDBItem()
        val genreItem = Genre("高清", "https://example.test/genre/hd").convertDBItem()

        assertEquals(HeaderDBType, headerItem.dbType)
        assertEquals(GenreDBType, genreItem.dbType)
        assertEquals(10, headerItem.categoryId)
        assertEquals(10, genreItem.categoryId)
        assertEquals(
            "https://mirror.test/studio/one",
            (headerItem.toILink("https://mirror.test") as Header).link
        )
        assertEquals(
            "https://mirror.test/genre/hd",
            (genreItem.toILink("https://mirror.test") as Genre).link
        )
    }

    @Test
    fun `search link unique key is query while page link uses path`() {
        val searchItem =
            SearchLink(SearchType.CENSORED, "abc", "https://example.test").convertDBItem()
        val pageItem = PageLink(3, "高清", "https://example.test/genre/hd/3").convertDBItem()

        assertEquals(SearchLinkDBType, searchItem.dbType)
        assertEquals("abc", searchItem.key)
        assertEquals(PageLinkDBType, pageItem.dbType)
        assertEquals("/genre/hd/3", pageItem.key)
    }

    @Test
    fun `invalid link item returns null instead of throwing`() {
        val item = LinkItem(dbType = MovieDBType, key = "/bad", jsonStr = "{")

        assertNull(item.toILink("https://example.test"))
    }

    @Test
    fun `invalid history item returns null instead of throwing`() {
        val history = History(dbType = MovieDBType, jsonStr = "{", isAll = 0)

        assertNull(history.toILinkOrNull())
    }

    @Test
    fun `movie restore keeps big cover url for display fallback chain`() {
        // 收藏存详情大图（有码/无码缩略图段名不同无法存库时确定），
        // 读库只做 host 重解析，路径改写由展示层 MovieCoverImage 按候选回退处理
        val movie = Movie(
            title = "Movie",
            imageUrl = "https://example.test/pics/cover/abp-123_b.jpg",
            code = "ABC-001",
            date = "2026-06-19",
            link = "https://example.test/movies/ABC-001"
        )
        val item = movie.convertDBItem(categoryId = 99)
        assertTrue(item.jsonStr.contains(""""imageUrl":"/pics/cover/abp-123_b.jpg""""))

        val restored = item.toILink("https://mirror.test") as Movie

        assertEquals("https://mirror.test/pics/cover/abp-123_b.jpg", restored.imageUrl)
    }

    @Test
    fun `locked cover strips on save and restores with base url`() {
        // 锁定封面与 imageUrl 同规：入库去 host 只存 path，读库按当前站点还原（跨镜像可用）
        val movie = Movie(
            title = "Movie",
            imageUrl = "https://example.test/pics/cover/abp-123_b.jpg",
            code = "ABC-001",
            date = "2026-06-19",
            link = "https://example.test/movies/ABC-001",
            lockedCover = "https://example.test/pics/thumbs/abp-123.jpg"
        )
        val item = movie.convertDBItem(categoryId = 3)
        assertTrue(item.jsonStr.contains(""""lockedCover":"/pics/thumbs/abp-123.jpg""""))

        val restored = item.toILink("https://mirror.test") as Movie

        assertEquals("https://mirror.test/pics/thumbs/abp-123.jpg", restored.lockedCover)
    }

    @Test
    fun `withLockedCover writes path into json and keeps row intact`() {
        val item = Movie(
            title = "Movie",
            imageUrl = "https://example.test/pics/cover/abp-123_b.jpg",
            code = "ABC-001",
            date = "2026-06-19",
            link = "https://example.test/movies/ABC-001"
        ).convertDBItem(categoryId = 3)

        val updated = item.withLockedCover("/pics/thumbs/abp-123.jpg")!!

        assertEquals(item.id, updated.id)
        assertEquals(item.key, updated.key)
        assertEquals(item.categoryId, updated.categoryId)
        assertTrue(updated.jsonStr.contains(""""lockedCover":"/pics/thumbs/abp-123.jpg""""))
        // 旧字段不被破坏
        assertTrue(updated.jsonStr.contains(""""imageUrl":"/pics/cover/abp-123_b.jpg""""))
    }

    @Test
    fun `withLockedCover returns null for corrupt json`() {
        val corrupt = LinkItem(dbType = MovieDBType, key = "/bad", jsonStr = "{")

        assertNull(corrupt.withLockedCover("/pics/thumbs/x.jpg"))
    }
}
