package com.cozydesk.app.domain.model

/**
 * 歌单内搜索过滤与大歌单自动补全状态判定纯函数集（纯 Kotlin，可独立 JVM 单测）。
 */
object PlaylistSearchFilter {

    /**
     * 按曲名或歌手进行大小写不敏感的实时过滤；空或全空白查询返回原列表。
     */
    fun filterTracks(tracks: List<AudioTrack>, query: String): List<AudioTrack> {
        val normalized = query.trim()
        if (normalized.isEmpty()) return tracks
        return tracks.filter { track ->
            track.title.contains(normalized, ignoreCase = true) ||
                track.artist.contains(normalized, ignoreCase = true)
        }
    }

    /**
     * 搜索框下方是否应展示「正在补全歌单 X/Y…」进度提示：
     * 仅当用户输入了非空搜索词、且后台正在补全剩余批次（已加载 < 总数）时显示，完成后自动消失。
     */
    fun shouldShowAutoCompleteProgress(
        query: String,
        loadedCount: Int,
        totalCount: Int,
        isLoadingMore: Boolean
    ): Boolean = query.isNotBlank() && isLoadingMore && totalCount > 0 && loadedCount < totalCount

    /**
     * 用户输入搜索词时，若当前歌单尚未补齐且未在加载中，应自动触发后台继续拉取剩余批次。
     */
    fun needsAutoCompleteTrigger(
        query: String,
        loadedCount: Int,
        totalCount: Int,
        isLoadingInitial: Boolean,
        isLoadingMore: Boolean
    ): Boolean = query.isNotBlank() &&
        !isLoadingInitial &&
        !isLoadingMore &&
        totalCount > 0 &&
        loadedCount < totalCount
}
