package me.jbusdriver.modern.data.settings

/**
 * Sort-order companion: restricts a forum thread list to threads active within a time window.
 *
 * Maps to the Discuz `dateline` query param (seconds), which the server applies as
 * `lastpost >= now - dateline`. The site offers exactly these buckets
 * (全部時間/一天/兩天/一周/一個月/三個月), with 7948800s (92 days) for the 3-month option.
 *
 * Important: the server only parses `dateline` when the request also carries a non-empty
 * `filter` param (`forum_forumdisplay.php`: `if($filter && $filter != 'hot')`).
 * Since the app otherwise sends no `filter` param at all, [buildForumThreadListUrl]
 * adds `filter=dateline` when there is no type filter; with a type filter the existing
 * `filter=typeid` already opens that branch and `dateline` is picked up alongside it.
 */
enum class ForumThreadTimeRange(
    val preferenceValue: String,
    val cacheValue: String,
    val seconds: Long?
) {
    ALL("all", "all", null),
    ONE_DAY("1d", "1d", 86_400L),
    TWO_DAYS("2d", "2d", 172_800L),
    ONE_WEEK("1w", "1w", 604_800L),
    ONE_MONTH("1m", "1m", 2_592_000L),
    THREE_MONTHS("3m", "3m", 7_948_800L);

    companion object {
        fun fromPreferenceValue(value: String?): ForumThreadTimeRange =
            entries.firstOrNull { it.preferenceValue == value } ?: ALL
    }
}
