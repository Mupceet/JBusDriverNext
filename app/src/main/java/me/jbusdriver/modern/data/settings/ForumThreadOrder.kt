package me.jbusdriver.modern.data.settings

/**
 * Sort order for a forum thread list. Maps to the Discuz `orderby` query param.
 *
 * The default ([LASTPOST]) is equivalent to the site's bare URL behaviour
 * (no `orderby` param).
 */
enum class ForumThreadOrder(
    val preferenceValue: String,
    val cacheValue: String
) {
    LASTPOST("lastpost", "lastpost"),
    DATELINE("dateline", "dateline"),
    HEATS("heats", "heats"),
    REPLIES("replies", "replies"),
    VIEWS("views", "views");

    companion object {
        fun fromPreferenceValue(value: String?): ForumThreadOrder =
            entries.firstOrNull { it.preferenceValue == value } ?: LASTPOST
    }
}

/**
 * Builds a `mod=forumdisplay` thread list URL.
 *
 * [timeRange] adds Discuz's `dateline` window. The server only parses `dateline` when the
 * request also carries a non-empty `filter` param, so a bare time range gets
 * `filter=dateline`; with a type filter the existing `filter=typeid` already enables the
 * same branch and `dateline` is applied alongside `typeid`.
 */
fun buildForumThreadListUrl(
    baseUrl: String,
    fid: Int,
    page: Int,
    typeId: Int?,
    threadOrder: ForumThreadOrder,
    timeRange: ForumThreadTimeRange = ForumThreadTimeRange.ALL
): String {
    val displayUrl = "$baseUrl/forum/forum.php?mod=forumdisplay&fid=$fid&page=$page"
    val typeFilter = if (typeId != null) "&filter=typeid&typeid=$typeId" else ""
    val timeFilter = timeRange.seconds?.let { seconds ->
        val filterParam = if (typeId == null) "&filter=dateline" else ""
        "$filterParam&dateline=$seconds"
    }.orEmpty()
    return "$displayUrl$typeFilter$timeFilter&orderby=${threadOrder.preferenceValue}"
}
