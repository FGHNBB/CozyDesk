package com.cozydesk.app.domain.model

/**
 * 网易云音乐播放音质档位。
 */
enum class NeteaseQualityLevel(
    val apiValue: String,
    val label: String
) {
    STANDARD("standard", "标准音质"),
    HIGHER("higher", "较高音质"),
    EXHIGH("exhigh", "极高音质");

    companion object {
        fun fromApiValue(v: String?): NeteaseQualityLevel =
            entries.firstOrNull { it.apiValue.equals(v, ignoreCase = true) } ?: HIGHER
    }
}

/**
 * 网易云账号登录状态（支持扫码登录与公开 UID 只读回退）。
 */
data class NeteaseAccountState(
    val isLoggedIn: Boolean = false,
    val uid: Long? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val isPublicUidOnly: Boolean = false
)

/**
 * 网易云歌单领域模型。
 */
data class NeteasePlaylist(
    val id: Long,
    val name: String,
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val creatorName: String? = null
)

/**
 * 网易云二维码扫码状态轮询结果。
 */
data class QrPollResult(
    val code: Int,
    val message: String = "",
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val cookies: Map<String, String> = emptyMap()
)

/**
 * 二维码扫码登录 UI 状态机。
 */
sealed interface QrLoginState {
    data object Idle : QrLoginState
    data object Loading : QrLoginState
    data class Ready(val unikey: String, val qrContent: String) : QrLoginState
    data class WaitingConfirm(
        val unikey: String,
        val qrContent: String,
        val nickname: String? = null,
        val avatarUrl: String? = null
    ) : QrLoginState
    data class Success(val account: NeteaseAccountState) : QrLoginState
    data class Expired(val message: String = "二维码已过期，请点击刷新") : QrLoginState
    data class Error(val message: String) : QrLoginState
}

/**
 * 网易云单曲音频直链解析结果。
 */
data class NeteaseStreamInfo(
    val songId: Long,
    val url: String?,
    val isFreeTrial: Boolean = false,
    val freeTrialStartMs: Long? = null,
    val freeTrialEndMs: Long? = null,
    val bitrate: Int = 0
)

/**
 * 网易云直连调用统一结果包装。
 */
sealed interface NeteaseResult<out T> {
    data class Success<T>(val data: T) : NeteaseResult<T>
    data class Error(
        val message: String,
        val code: Int? = null,
        val isRiskControl: Boolean = false,
        val isNetworkError: Boolean = false
    ) : NeteaseResult<Nothing>
}

/**
 * 网易云单行同步歌词（支持可选中文译文）。
 */
data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val translation: String? = null
)

/**
 * 网易云歌曲完整歌词解析结果。
 */
data class SongLyrics(
    val songId: Long,
    val lines: List<LyricLine> = emptyList(),
    val hasTranslation: Boolean = false,
    val isInstrumental: Boolean = false
)

/**
 * 网易云模块在工作台状态树中的统一 UI 状态。
 */
data class NeteaseUiState(
    val account: NeteaseAccountState = NeteaseAccountState(),
    val playlists: List<NeteasePlaylist> = emptyList(),
    val selectedPlaylistId: Long? = null,
    val tracks: List<AudioTrack> = emptyList(),
    val isLoadingPlaylists: Boolean = false,
    val isLoadingTracks: Boolean = false,
    val isLoadingMoreTracks: Boolean = false,
    val totalPlaylistTrackCount: Int = 0,
    val errorMessage: String? = null,
    val isRiskControlError: Boolean = false,
    val isQrDialogOpen: Boolean = false,
    val qrLoginState: QrLoginState = QrLoginState.Idle
)
