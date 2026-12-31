package com.cozydesk.app.ui.workspace.coordinator

import androidx.compose.runtime.Immutable
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.LyricStyleConfig
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseUiState
import com.cozydesk.app.domain.model.PlaylistSearchFilter
import com.cozydesk.app.domain.model.QrLoginState
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TrackSource
import com.cozydesk.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 全屏歌词 UI 状态切片。
 */
data class LyricsUiSlice(
    val lyrics: SongLyrics? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * 网易云直连窄域 UI 动作接口。
 */
@Immutable
interface NeteaseActions {
    fun openQrLogin()
    fun dismissQrLogin()
    fun stopQrPolling()
    fun refreshQrLogin()
    fun selectPlaylist(playlistId: Long)
    fun refreshPlaylists()
    fun ensureFullPlaylistLoadedForSearch() {}
    fun playTrack(track: AudioTrack)
    fun applyPublicUid(rawUid: String)
    fun applyManualCookie(rawCookie: String)
    fun logout()
    fun updateQuality(level: NeteaseQualityLevel)
    fun setSkipVipPreview(skip: Boolean)
    fun updateLyricStyle(config: LyricStyleConfig)
}

/**
 * 网易云会话与数据端口（严禁在任何错误文案或日志中暴露 Cookie / MUSIC_U）。
 */
interface NeteaseSessionPort {
    suspend fun createQrKey(): NeteaseResult<String>
    fun buildQrContentUrl(unikey: String): String
    suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult>
    suspend fun refreshAccountInfo(): NeteaseResult<NeteaseAccountState>
    suspend fun applyManualCookie(rawCookie: String): NeteaseResult<NeteaseAccountState>
    suspend fun applyPublicUid(uid: Long)
    suspend fun logout()
    suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>>
    suspend fun getPlaylistTracksInBatches(
        playlistId: Long,
        onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
    ): NeteaseResult<List<AudioTrack>>
    suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics>
    fun clearStreamCache()
}

/**
 * 网易云播放联动端口。
 */
interface NeteasePlaybackPort {
    val currentTrackFlow: Flow<AudioTrack?>
    fun setNeteaseTracks(tracks: List<AudioTrack>)
    fun playTrack(track: AudioTrack)
}

/**
 * 网易云偏好读写端口。
 */
interface NeteasePreferencesPort {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun setNeteaseQualityLevel(level: NeteaseQualityLevel)
    suspend fun setSkipVipPreview(skip: Boolean)
    suspend fun setLyricStyle(config: LyricStyleConfig)
}

/**
 * 网易云直连会话协调器（纯 Kotlin 深模块）：
 * - 启动恢复 Cookie 会话或公开 UID 只读态；
 * - 二维码扫码 800-803 状态机轮询（授权成功自动刷新歌单并延迟关闭弹窗）；
 * - 歌单分批加载（隔离过期 `selectedPlaylistId`，后续批次失败时保留首批已渲染曲目）；
 * - 播放曲目歌词自动拉取与快速切歌取消（仅拉取 `NETEASE` 曲目，切本地曲目清空）；
 * - 音质切换后清空音频直链缓存；严禁记录或回显任何 Cookie / `MUSIC_U`。
 */
class NeteaseSessionCoordinator(
    private val scope: CoroutineScope,
    private val sessionPort: NeteaseSessionPort,
    private val playbackPort: NeteasePlaybackPort,
    private val preferencesPort: NeteasePreferencesPort,
    private val onNotice: (String) -> Unit,
    private val qrPollIntervalMs: Long = QR_POLL_INTERVAL_MS,
    private val qrSuccessDismissDelayMs: Long = QR_SUCCESS_DISMISS_DELAY_MS,
    private val localLyricsLoader: (suspend (AudioTrack) -> SongLyrics?)? = null
) : NeteaseActions {

    private val _neteaseState = MutableStateFlow(NeteaseUiState())
    val neteaseState: StateFlow<NeteaseUiState> = _neteaseState.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiSlice())
    val lyricsState: StateFlow<LyricsUiSlice> = _lyricsState.asStateFlow()

    private var startupJob: Job? = null
    private var lyricsCollectorJob: Job? = null
    private var qrPollingJob: Job? = null
    private var playlistLoadJob: Job? = null
    private var playlistTracksLoadJob: Job? = null
    private var lyricsLoadJob: Job? = null
    private var activeLyricsKey: String? = null
    private var started: Boolean = false

    fun start() {
        if (started) return
        started = true

        startupJob = scope.launch {
            val initialPrefs = preferencesPort.preferencesFlow.first()
            restoreSession(initialPrefs)
        }

        lyricsCollectorJob = scope.launch {
            playbackPort.currentTrackFlow
                .map { track ->
                    val key = when (track?.source) {
                        TrackSource.NETEASE -> {
                            val songId = track.neteaseId ?: track.id.takeIf { it > 0L }
                            songId?.let { "netease:$it" }
                        }
                        TrackSource.LOCAL -> track.uri.takeIf { it.isNotBlank() }?.let { "local:$it" }
                        null -> null
                    }
                    key to track
                }
                .distinctUntilChanged { old, new -> old.first == new.first }
                .collect { (lyricsKey, track) ->
                    lyricsLoadJob?.cancel()
                    activeLyricsKey = lyricsKey
                    if (lyricsKey == null || track == null) {
                        _lyricsState.value = LyricsUiSlice()
                        return@collect
                    }

                    if (track.source == TrackSource.LOCAL) {
                        val loader = localLyricsLoader
                        if (loader == null) {
                            _lyricsState.value = LyricsUiSlice()
                            return@collect
                        }
                        _lyricsState.value = LyricsUiSlice()
                        lyricsLoadJob = scope.launch {
                            val localLyrics = runCatching { loader(track) }.getOrNull()
                            if (activeLyricsKey != lyricsKey) return@launch
                            _lyricsState.value = LyricsUiSlice(
                                lyrics = localLyrics?.takeIf { it.lines.isNotEmpty() },
                                isLoading = false,
                                errorMessage = null
                            )
                        }
                        return@collect
                    }

                    val songId = track.neteaseId ?: track.id.takeIf { it > 0L }
                    if (songId == null) {
                        _lyricsState.value = LyricsUiSlice()
                        return@collect
                    }
                    _lyricsState.value = LyricsUiSlice(
                        lyrics = null,
                        isLoading = true,
                        errorMessage = null
                    )
                    lyricsLoadJob = scope.launch {
                        val result = sessionPort.getSongLyrics(songId)
                        if (activeLyricsKey != lyricsKey) return@launch
                        when (result) {
                            is NeteaseResult.Success -> {
                                _lyricsState.value = LyricsUiSlice(
                                    lyrics = result.data,
                                    isLoading = false,
                                    errorMessage = null
                                )
                            }

                            is NeteaseResult.Error -> {
                                _lyricsState.value = LyricsUiSlice(
                                    lyrics = null,
                                    isLoading = false,
                                    errorMessage = result.message
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun restoreSession(prefs: UserPreferences) {
        val restoredAccount = NeteaseAccountState(
            isLoggedIn = prefs.hasNeteaseCookie,
            uid = prefs.neteaseUid,
            nickname = prefs.neteaseNickname,
            avatarUrl = prefs.neteaseAvatarUrl,
            isPublicUidOnly = !prefs.hasNeteaseCookie && prefs.neteaseUid != null
        )
        _neteaseState.update { it.copy(account = restoredAccount) }

        if (prefs.hasNeteaseCookie) {
            scope.launch {
                when (val result = sessionPort.refreshAccountInfo()) {
                    is NeteaseResult.Success -> {
                        val account = result.data
                        if (account.isLoggedIn && account.uid != null) {
                            _neteaseState.update {
                                it.copy(
                                    account = account,
                                    errorMessage = null,
                                    isRiskControlError = false
                                )
                            }
                            loadPlaylists(account.uid)
                        } else {
                            _neteaseState.update {
                                it.copy(
                                    account = NeteaseAccountState(),
                                    errorMessage = "网易云登录态已过期，请重新扫码登录",
                                    isRiskControlError = false
                                )
                            }
                        }
                    }

                    is NeteaseResult.Error -> {
                        _neteaseState.update {
                            it.copy(
                                errorMessage = result.message,
                                isRiskControlError = result.isRiskControl
                            )
                        }
                    }
                }
            }
        } else if (prefs.neteaseUid != null) {
            loadPlaylists(prefs.neteaseUid)
        }
    }

    override fun openQrLogin() {
        _neteaseState.update { it.copy(isQrDialogOpen = true) }
        refreshQrLogin()
    }

    override fun stopQrPolling() {
        qrPollingJob?.cancel()
        qrPollingJob = null
    }

    override fun dismissQrLogin() {
        stopQrPolling()
        _neteaseState.update {
            it.copy(
                isQrDialogOpen = false,
                qrLoginState = QrLoginState.Idle
            )
        }
    }

    override fun refreshQrLogin() {
        stopQrPolling()
        _neteaseState.update { it.copy(qrLoginState = QrLoginState.Loading) }
        qrPollingJob = scope.launch {
            val unikey = when (val keyResult = sessionPort.createQrKey()) {
                is NeteaseResult.Error -> {
                    _neteaseState.update {
                        it.copy(qrLoginState = QrLoginState.Error(keyResult.message))
                    }
                    return@launch
                }

                is NeteaseResult.Success -> keyResult.data
            }

            val qrContent = sessionPort.buildQrContentUrl(unikey)
            _neteaseState.update {
                it.copy(qrLoginState = QrLoginState.Ready(unikey = unikey, qrContent = qrContent))
            }

            while (isActive) {
                delay(qrPollIntervalMs)
                when (val pollResult = sessionPort.pollQrStatus(unikey)) {
                    is NeteaseResult.Error -> {
                        _neteaseState.update {
                            it.copy(qrLoginState = QrLoginState.Error(pollResult.message))
                        }
                        break
                    }

                    is NeteaseResult.Success -> {
                        val poll = pollResult.data
                        when (poll.code) {
                            QR_CODE_EXPIRED -> {
                                _neteaseState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Expired(
                                            poll.message.ifBlank { "二维码已过期，请点击刷新" }
                                        )
                                    )
                                }
                                break
                            }

                            QR_CODE_WAITING_SCAN -> {
                                _neteaseState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Ready(
                                            unikey = unikey,
                                            qrContent = qrContent
                                        )
                                    )
                                }
                            }

                            QR_CODE_WAITING_CONFIRM -> {
                                _neteaseState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.WaitingConfirm(
                                            unikey = unikey,
                                            qrContent = qrContent,
                                            nickname = poll.nickname,
                                            avatarUrl = poll.avatarUrl
                                        )
                                    )
                                }
                            }

                            QR_CODE_AUTHORIZED -> {
                                val account = when (val info = sessionPort.refreshAccountInfo()) {
                                    is NeteaseResult.Success -> info.data
                                    is NeteaseResult.Error -> {
                                        val latestPrefs = preferencesPort.preferencesFlow.first()
                                        NeteaseAccountState(
                                            isLoggedIn = true,
                                            uid = latestPrefs.neteaseUid,
                                            nickname = latestPrefs.neteaseNickname ?: poll.nickname,
                                            avatarUrl = latestPrefs.neteaseAvatarUrl ?: poll.avatarUrl,
                                            isPublicUidOnly = false
                                        )
                                    }
                                }
                                _neteaseState.update {
                                    it.copy(
                                        account = account,
                                        qrLoginState = QrLoginState.Success(account),
                                        errorMessage = null,
                                        isRiskControlError = false
                                    )
                                }
                                onNotice("网易云登录成功")
                                account.uid?.let { loadPlaylists(it) }
                                delay(qrSuccessDismissDelayMs)
                                _neteaseState.update {
                                    it.copy(
                                        isQrDialogOpen = false,
                                        qrLoginState = QrLoginState.Idle
                                    )
                                }
                                break
                            }

                            else -> {
                                _neteaseState.update {
                                    it.copy(
                                        qrLoginState = QrLoginState.Error(
                                            poll.message.ifBlank { "扫码登录异常（状态码 ${poll.code}）" }
                                        )
                                    )
                                }
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    override fun refreshPlaylists() {
        val accountUid = _neteaseState.value.account.uid
        if (accountUid != null) {
            loadPlaylists(accountUid)
            return
        }
        scope.launch {
            val prefs = preferencesPort.preferencesFlow.first()
            val prefUid = prefs.neteaseUid
            if (prefUid != null) {
                loadPlaylists(prefUid)
                return@launch
            }
            if (prefs.hasNeteaseCookie) {
                _neteaseState.update {
                    it.copy(isLoadingPlaylists = true, errorMessage = null, isRiskControlError = false)
                }
                when (val accountResult = sessionPort.refreshAccountInfo()) {
                    is NeteaseResult.Success -> {
                        val account = accountResult.data
                        _neteaseState.update {
                            it.copy(
                                account = account,
                                isLoadingPlaylists = false
                            )
                        }
                        val uid = account.uid
                        if (uid != null) {
                            loadPlaylists(uid)
                        } else {
                            onNotice("未能获取网易云账号信息，请重新登录")
                        }
                    }

                    is NeteaseResult.Error -> {
                        _neteaseState.update {
                            it.copy(
                                isLoadingPlaylists = false,
                                errorMessage = accountResult.message,
                                isRiskControlError = accountResult.isRiskControl
                            )
                        }
                        onNotice(accountResult.message)
                    }
                }
            } else {
                onNotice("请先扫码登录网易云或设置公开 UID")
            }
        }
    }

    private fun loadPlaylists(uid: Long) {
        playlistLoadJob?.cancel()
        playlistLoadJob = scope.launch {
            _neteaseState.update {
                it.copy(
                    isLoadingPlaylists = true,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            when (val result = sessionPort.getUserPlaylists(uid)) {
                is NeteaseResult.Error -> {
                    _neteaseState.update {
                        it.copy(
                            isLoadingPlaylists = false,
                            errorMessage = result.message,
                            isRiskControlError = result.isRiskControl
                        )
                    }
                    onNotice(result.message)
                }

                is NeteaseResult.Success -> {
                    val playlists = result.data
                    val existingSelected = _neteaseState.value.selectedPlaylistId
                    val targetPlaylistId = existingSelected?.takeIf { id ->
                        playlists.any { it.id == id }
                    } ?: playlists.firstOrNull()?.id

                    _neteaseState.update {
                        it.copy(
                            playlists = playlists,
                            selectedPlaylistId = targetPlaylistId,
                            tracks = if (targetPlaylistId == null) emptyList() else it.tracks,
                            isLoadingMoreTracks = false,
                            totalPlaylistTrackCount = if (targetPlaylistId == null) 0 else it.totalPlaylistTrackCount,
                            isLoadingPlaylists = false,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }

                    if (targetPlaylistId != null) {
                        selectPlaylist(targetPlaylistId)
                    } else {
                        playbackPort.setNeteaseTracks(emptyList())
                    }
                }
            }
        }
    }

    override fun selectPlaylist(playlistId: Long) {
        playlistTracksLoadJob?.cancel()
        _neteaseState.update {
            it.copy(
                selectedPlaylistId = playlistId,
                isLoadingTracks = true,
                isLoadingMoreTracks = false,
                totalPlaylistTrackCount = 0,
                errorMessage = null,
                isRiskControlError = false
            )
        }
        playlistTracksLoadJob = scope.launch {
            var hasRenderedFirstBatch = false
            var loadedCount = 0
            val result = sessionPort.getPlaylistTracksInBatches(
                playlistId = playlistId,
                onBatchLoaded = { tracks, totalCount, isComplete ->
                    if (_neteaseState.value.selectedPlaylistId != playlistId) {
                        return@getPlaylistTracksInBatches
                    }
                    hasRenderedFirstBatch = true
                    loadedCount = tracks.size
                    _neteaseState.update {
                        it.copy(
                            tracks = tracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = !isComplete,
                            totalPlaylistTrackCount = totalCount,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    playbackPort.setNeteaseTracks(tracks)
                }
            )
            if (_neteaseState.value.selectedPlaylistId != playlistId) return@launch
            when (result) {
                is NeteaseResult.Error -> {
                    if (hasRenderedFirstBatch) {
                        // 首批已渲染，后台补齐失败时保留现有曲目与可播队列，避免打断当前列表
                        _neteaseState.update {
                            it.copy(
                                isLoadingTracks = false,
                                isLoadingMoreTracks = false
                            )
                        }
                        onNotice("已加载前 $loadedCount 首，剩余曲目加载失败：${result.message}")
                    } else {
                        _neteaseState.update {
                            it.copy(
                                isLoadingTracks = false,
                                isLoadingMoreTracks = false,
                                totalPlaylistTrackCount = 0,
                                errorMessage = result.message,
                                isRiskControlError = result.isRiskControl
                            )
                        }
                        onNotice(result.message)
                    }
                }

                is NeteaseResult.Success -> {
                    val tracks = result.data
                    _neteaseState.update {
                        it.copy(
                            tracks = tracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = false,
                            totalPlaylistTrackCount = maxOf(it.totalPlaylistTrackCount, tracks.size),
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    playbackPort.setNeteaseTracks(tracks)
                }
            }
        }
    }

    override fun ensureFullPlaylistLoadedForSearch() {
        val current = _neteaseState.value
        val playlistId = current.selectedPlaylistId ?: return
        val playlistDeclaredCount = current.playlists
            .firstOrNull { it.id == playlistId }
            ?.trackCount ?: 0
        val expectedTotal = maxOf(current.totalPlaylistTrackCount, playlistDeclaredCount)

        if (!PlaylistSearchFilter.needsAutoCompleteTrigger(
                query = "search",
                loadedCount = current.tracks.size,
                totalCount = expectedTotal,
                isLoadingInitial = current.isLoadingTracks,
                isLoadingMore = current.isLoadingMoreTracks
            )
        ) {
            return
        }

        playlistTracksLoadJob?.cancel()
        _neteaseState.update {
            it.copy(
                isLoadingMoreTracks = true,
                totalPlaylistTrackCount = expectedTotal
            )
        }
        playlistTracksLoadJob = scope.launch {
            val result = sessionPort.getPlaylistTracksInBatches(
                playlistId = playlistId,
                onBatchLoaded = { tracks, totalCount, isComplete ->
                    if (_neteaseState.value.selectedPlaylistId != playlistId) {
                        return@getPlaylistTracksInBatches
                    }
                    val mergedTracks = if (tracks.size >= _neteaseState.value.tracks.size) {
                        tracks
                    } else {
                        _neteaseState.value.tracks
                    }
                    _neteaseState.update {
                        it.copy(
                            tracks = mergedTracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = !isComplete,
                            totalPlaylistTrackCount = maxOf(totalCount, mergedTracks.size)
                        )
                    }
                    playbackPort.setNeteaseTracks(mergedTracks)
                }
            )
            if (_neteaseState.value.selectedPlaylistId != playlistId) return@launch
            when (result) {
                is NeteaseResult.Error -> {
                    _neteaseState.update {
                        it.copy(
                            isLoadingTracks = false,
                            isLoadingMoreTracks = false
                        )
                    }
                }

                is NeteaseResult.Success -> {
                    val tracks = result.data
                    _neteaseState.update {
                        it.copy(
                            tracks = if (tracks.size >= it.tracks.size) tracks else it.tracks,
                            isLoadingTracks = false,
                            isLoadingMoreTracks = false,
                            totalPlaylistTrackCount = maxOf(it.totalPlaylistTrackCount, tracks.size)
                        )
                    }
                    playbackPort.setNeteaseTracks(_neteaseState.value.tracks)
                }
            }
        }
    }

    override fun playTrack(track: AudioTrack) {
        playbackPort.setNeteaseTracks(_neteaseState.value.tracks)
        playbackPort.playTrack(track)
    }

    override fun applyPublicUid(rawUid: String) {
        val uid = rawUid.trim().toLongOrNull()?.takeIf { it > 0L }
        if (uid == null) {
            onNotice("请输入有效的数字 UID")
            return
        }
        scope.launch {
            playlistLoadJob?.cancel()
            playlistTracksLoadJob?.cancel()
            sessionPort.applyPublicUid(uid)
            _neteaseState.update {
                it.copy(
                    account = NeteaseAccountState(
                        isLoggedIn = false,
                        uid = uid,
                        isPublicUidOnly = true
                    ),
                    playlists = emptyList(),
                    selectedPlaylistId = null,
                    tracks = emptyList(),
                    isLoadingMoreTracks = false,
                    totalPlaylistTrackCount = 0,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            playbackPort.setNeteaseTracks(emptyList())
            onNotice("已绑定公开 UID：$uid")
            loadPlaylists(uid)
        }
    }

    override fun applyManualCookie(rawCookie: String) {
        if (rawCookie.isBlank()) {
            onNotice("请输入有效的网易云 Cookie")
            return
        }
        scope.launch {
            _neteaseState.update {
                it.copy(
                    isLoadingPlaylists = true,
                    errorMessage = null,
                    isRiskControlError = false
                )
            }
            when (val result = sessionPort.applyManualCookie(rawCookie)) {
                is NeteaseResult.Error -> {
                    _neteaseState.update {
                        it.copy(
                            isLoadingPlaylists = false,
                            errorMessage = result.message,
                            isRiskControlError = result.isRiskControl
                        )
                    }
                    onNotice(result.message)
                }

                is NeteaseResult.Success -> {
                    val account = result.data
                    _neteaseState.update {
                        it.copy(
                            account = account,
                            isLoadingPlaylists = false,
                            errorMessage = null,
                            isRiskControlError = false
                        )
                    }
                    onNotice("网易云 Cookie 校验成功")
                    account.uid?.let { loadPlaylists(it) }
                }
            }
        }
    }

    override fun logout() {
        stopQrPolling()
        playlistLoadJob?.cancel()
        playlistTracksLoadJob?.cancel()
        scope.launch {
            sessionPort.logout()
            _neteaseState.value = NeteaseUiState()
            playbackPort.setNeteaseTracks(emptyList())
            onNotice("已退出网易云账号")
        }
    }

    override fun updateQuality(level: NeteaseQualityLevel) {
        scope.launch {
            preferencesPort.setNeteaseQualityLevel(level)
            sessionPort.clearStreamCache()
            onNotice("网易云播放音质已切换为「${level.label}」")
        }
    }

    override fun setSkipVipPreview(skip: Boolean) {
        scope.launch {
            preferencesPort.setSkipVipPreview(skip)
        }
    }

    override fun updateLyricStyle(config: LyricStyleConfig) {
        val safe = config.sanitized()
        scope.launch {
            preferencesPort.setLyricStyle(safe)
        }
    }

    fun clear() {
        startupJob?.cancel()
        startupJob = null
        lyricsCollectorJob?.cancel()
        lyricsCollectorJob = null
        stopQrPolling()
        playlistLoadJob?.cancel()
        playlistLoadJob = null
        playlistTracksLoadJob?.cancel()
        playlistTracksLoadJob = null
        lyricsLoadJob?.cancel()
        lyricsLoadJob = null
        activeLyricsKey = null
        started = false
    }

    companion object {
        const val QR_POLL_INTERVAL_MS: Long = 2_000L
        const val QR_SUCCESS_DISMISS_DELAY_MS: Long = 650L
        const val QR_CODE_EXPIRED: Int = 800
        const val QR_CODE_WAITING_SCAN: Int = 801
        const val QR_CODE_WAITING_CONFIRM: Int = 802
        const val QR_CODE_AUTHORIZED: Int = 803
    }
}
