package me.jbusdriver.modern.data

import me.jbusdriver.modern.data.settings.ForumFloorOrder
import me.jbusdriver.modern.data.settings.ForumThreadOrder
import me.jbusdriver.modern.data.settings.ForumThreadTimeRange
import me.jbusdriver.modern.data.settings.buildForumFindPostUrl
import me.jbusdriver.modern.data.settings.buildForumThreadDetailUrl
import me.jbusdriver.modern.data.settings.buildForumThreadListUrl
import me.jbusdriver.modern.data.settings.forumThreadDetailCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumThreadOrderTest {

    @Test
    fun `regular order appends asc ordertype parameter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=viewthread&tid=168357&page=1&ordertype=2",
            buildForumThreadDetailUrl(
                baseUrl = "https://www.javbus.com",
                tid = 168357,
                page = 1,
                floorOrder = ForumFloorOrder.REGULAR
            )
        )
    }

    @Test
    fun `reverse order appends ordertype parameter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=viewthread&tid=168357&page=1&ordertype=1",
            buildForumThreadDetailUrl(
                baseUrl = "https://www.javbus.com",
                tid = 168357,
                page = 1,
                floorOrder = ForumFloorOrder.REVERSE
            )
        )
    }

    @Test
    fun `detail cache key includes floor order`() {
        assertEquals(
            "forum_detail_v2_168357_1_regular",
            forumThreadDetailCacheKey(168357, 1, ForumFloorOrder.REGULAR)
        )
        assertEquals(
            "forum_detail_v2_168357_1_reverse",
            forumThreadDetailCacheKey(168357, 1, ForumFloorOrder.REVERSE)
        )
    }

    @Test
    fun `findpost url appends asc ordertype for regular order`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=redirect&goto=findpost&pid=4773820&ptid=168357&ordertype=2",
            buildForumFindPostUrl(
                baseUrl = "https://www.javbus.com",
                tid = 168357,
                pid = 4773820,
                floorOrder = ForumFloorOrder.REGULAR
            )
        )
    }

    @Test
    fun `findpost url appends ordertype for reverse order`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=redirect&goto=findpost&pid=4773820&ptid=168357&ordertype=1",
            buildForumFindPostUrl(
                baseUrl = "https://www.javbus.com",
                tid = 168357,
                pid = 4773820,
                floorOrder = ForumFloorOrder.REVERSE
            )
        )
    }

    @Test
    fun `lastpost thread order appends orderby parameter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&orderby=lastpost",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = null,
                threadOrder = ForumThreadOrder.LASTPOST
            )
        )
    }

    @Test
    fun `dateline thread order appends only orderby parameter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&orderby=dateline",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = null,
                threadOrder = ForumThreadOrder.DATELINE
            )
        )
    }

    @Test
    fun `heats thread order appends only orderby parameter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&orderby=heats",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = null,
                threadOrder = ForumThreadOrder.HEATS
            )
        )
    }

    @Test
    fun `thread order appends orderby after typeid filter`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&filter=typeid&typeid=7&orderby=dateline",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = 7,
                threadOrder = ForumThreadOrder.DATELINE
            )
        )
    }

    @Test
    fun `unknown preference value falls back to lastpost`() {
        assertEquals(ForumThreadOrder.LASTPOST, ForumThreadOrder.fromPreferenceValue("garbage"))
        assertEquals(ForumThreadOrder.LASTPOST, ForumThreadOrder.fromPreferenceValue(null))
    }

    @Test
    fun `all time range keeps the plain orderby url`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&orderby=lastpost",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = null,
                threadOrder = ForumThreadOrder.LASTPOST,
                timeRange = ForumThreadTimeRange.ALL
            )
        )
    }

    @Test
    fun `time range without type filter adds dateline filter`() {
        // 站点自己的时间链接形状：filter=dateline 才让服务端解析 dateline
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&filter=dateline&dateline=86400&orderby=lastpost",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = null,
                threadOrder = ForumThreadOrder.LASTPOST,
                timeRange = ForumThreadTimeRange.ONE_DAY
            )
        )
    }

    @Test
    fun `time range with type filter keeps typeid filter and appends dateline`() {
        assertEquals(
            "https://www.javbus.com/forum/forum.php?mod=forumdisplay&fid=2&page=1&filter=typeid&typeid=7&dateline=604800&orderby=heats",
            buildForumThreadListUrl(
                baseUrl = "https://www.javbus.com",
                fid = 2,
                page = 1,
                typeId = 7,
                threadOrder = ForumThreadOrder.HEATS,
                timeRange = ForumThreadTimeRange.ONE_WEEK
            )
        )
    }

    @Test
    fun `three months time range uses the site dateline seconds`() {
        val url = buildForumThreadListUrl(
            baseUrl = "https://www.javbus.com",
            fid = 2,
            page = 1,
            typeId = null,
            threadOrder = ForumThreadOrder.VIEWS,
            timeRange = ForumThreadTimeRange.THREE_MONTHS
        )
        assertTrue(url.contains("&dateline=7948800&orderby=views"))
    }

    @Test
    fun `time range preference values round trip and fall back to all`() {
        assertEquals(
            ForumThreadTimeRange.ONE_WEEK,
            ForumThreadTimeRange.fromPreferenceValue("1w")
        )
        assertEquals(
            ForumThreadTimeRange.THREE_MONTHS,
            ForumThreadTimeRange.fromPreferenceValue("3m")
        )
        assertEquals(ForumThreadTimeRange.ALL, ForumThreadTimeRange.fromPreferenceValue("garbage"))
        assertEquals(ForumThreadTimeRange.ALL, ForumThreadTimeRange.fromPreferenceValue(null))
    }
}
