package com.cozydesk.app.data.remote.netease

import com.cozydesk.app.domain.contract.NeteaseDataSource
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseQualityLevel
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseStreamInfo
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 网易云音乐直连网络客户端（无第三方中转，直接调用 `https://music.163.com/weapi/...`）。
 */
class DirectNeteaseClient(
    private val cookieProvider: suspend () -> Map<String, String>,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val baseUrl: String = BASE_URL
) : NeteaseDataSource {

    private data class RawWeapiResponse(
        val httpCode: Int,
        val isSuccessful: Boolean,
        val body: String,
        val setCookieHeaders: List<String>
    )

    override suspend fun createQrKey(): NeteaseResult<String> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("type", 1)
        }
        when (val raw = postWeapi("/weapi/login/qrcode/unikey", payload)) {
            is NeteaseResult.Error -> raw
            is NeteaseResult.Success -> NeteaseResponseParser.parseQrKey(raw.data.body)
        }
    }

    override suspend fun pollQrStatus(unikey: String): NeteaseResult<QrPollResult> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("key", unikey)
                put("type", 1)
            }
            when (val raw = postWeapi("/weapi/login/qrcode/client/login", payload)) {
                is NeteaseResult.Error -> raw
                is NeteaseResult.Success -> NeteaseResponseParser.parseQrPoll(
                    body = raw.data.body,
                    setCookieHeaders = raw.data.setCookieHeaders
                )
            }
        }

    override suspend fun getAccountInfo(): NeteaseResult<NeteaseAccountState> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject { }
            when (val raw = postWeapi("/weapi/w/nuser/account/get", payload)) {
                is NeteaseResult.Error -> raw
                is NeteaseResult.Success -> NeteaseResponseParser.parseAccountInfo(raw.data.body)
            }
        }

    override suspend fun getUserPlaylists(uid: Long): NeteaseResult<List<NeteasePlaylist>> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("uid", uid)
                put("limit", 100)
                put("offset", 0)
                put("includeVideo", true)
            }
            when (val raw = postWeapi("/weapi/user/playlist", payload)) {
                is NeteaseResult.Error -> raw
                is NeteaseResult.Success -> NeteaseResponseParser.parseUserPlaylists(raw.data.body)
            }
        }

    override suspend fun getPlaylistTracks(playlistId: Long): NeteaseResult<List<AudioTrack>> =
        getPlaylistTracksInBatches(
            playlistId = playlistId,
            initialBatchSize = NeteaseDataSource.INITIAL_PLAYLIST_BATCH_SIZE,
            remainingBatchSize = NeteaseDataSource.REMAINING_PLAYLIST_BATCH_SIZE,
            onBatchLoaded = { _, _, _ -> }
        )

    override suspend fun getPlaylistTracksInBatches(
        playlistId: Long,
        initialBatchSize: Int,
        remainingBatchSize: Int,
        onBatchLoaded: suspend (tracks: List<AudioTrack>, totalCount: Int, isComplete: Boolean) -> Unit
    ): NeteaseResult<List<AudioTrack>> {
        val callerContext = coroutineContext
        return withContext(Dispatchers.IO) {
            val detailPayload = buildJsonObject {
                put("id", playlistId)
                put("n", 1000)
                put("s", 8)
            }
            val detailRaw = when (val raw = postWeapi("/weapi/v6/playlist/detail", detailPayload)) {
                is NeteaseResult.Error -> return@withContext raw
                is NeteaseResult.Success -> raw.data
            }

            val trackIds = when (val parsed = NeteaseResponseParser.parsePlaylistTrackIds(detailRaw.body)) {
                is NeteaseResult.Error -> return@withContext parsed
                is NeteaseResult.Success -> parsed.data
            }
            if (trackIds.isEmpty()) {
                withContext(callerContext) {
                    onBatchLoaded(emptyList(), 0, true)
                }
                return@withContext NeteaseResult.Success(emptyList())
            }

            val playlistName = NeteaseResponseParser.parsePlaylistName(detailRaw.body) ?: "网易云歌单"
            val batches = buildPlaylistIdBatches(
                trackIds = trackIds,
                initialBatchSize = initialBatchSize,
                remainingBatchSize = remainingBatchSize
            )
            val loadedTracks = ArrayList<AudioTrack>(trackIds.size)

            for ((batchIndex, chunk) in batches.withIndex()) {
                val cJson = chunk.joinToString(prefix = "[", postfix = "]") { id ->
                    "{\"id\":$id}"
                }
                val chunkPayload = buildJsonObject {
                    put("c", cJson)
                }
                val chunkRaw = when (val raw = postWeapi("/weapi/v3/song/detail", chunkPayload)) {
                    is NeteaseResult.Error -> return@withContext raw
                    is NeteaseResult.Success -> raw.data
                }
                val chunkTracks = when (
                    val parsed = NeteaseResponseParser.parseSongDetails(
                        body = chunkRaw.body,
                        playlistId = playlistId,
                        playlistName = playlistName
                    )
                ) {
                    is NeteaseResult.Error -> return@withContext parsed
                    is NeteaseResult.Success -> parsed.data
                }
                val chunkMap = HashMap<Long, AudioTrack>(chunkTracks.size * 2)
                for (track in chunkTracks) {
                    val key = track.neteaseId ?: track.id
                    chunkMap[key] = track
                }
                for (id in chunk) {
                    chunkMap[id]?.let { loadedTracks.add(it) }
                }
                val isComplete = batchIndex == batches.lastIndex
                val snapshot = loadedTracks.toList()
                withContext(callerContext) {
                    onBatchLoaded(snapshot, trackIds.size, isComplete)
                }
            }

            NeteaseResult.Success(loadedTracks.toList())
        }
    }

    override suspend fun resolveSongUrl(
        songId: Long,
        level: NeteaseQualityLevel
    ): NeteaseResult<NeteaseStreamInfo> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("ids", "[$songId]")
            put("level", level.apiValue)
            put("encodeType", "aac")
        }
        when (val raw = postWeapi("/weapi/song/enhance/player/url/v1", payload)) {
            is NeteaseResult.Error -> raw
            is NeteaseResult.Success -> NeteaseResponseParser.parseSongUrl(
                body = raw.data.body,
                songId = songId
            )
        }
    }

    override suspend fun getSongLyrics(songId: Long): NeteaseResult<SongLyrics> =
        withContext(Dispatchers.IO) {
            if (songId <= 0L) {
                return@withContext NeteaseResult.Error("无效的网易云曲目 ID")
            }
            val payload = buildJsonObject {
                put("id", songId)
                put("lv", -1)
                put("tv", -1)
                put("yv", -1)
                put("rv", -1)
            }
            when (val raw = postWeapi("/weapi/song/lyric", payload)) {
                is NeteaseResult.Error -> raw
                is NeteaseResult.Success -> NeteaseResponseParser.parseSongLyrics(
                    songId = songId,
                    rawJson = raw.data.body
                )
            }
        }

    private suspend fun postWeapi(
        path: String,
        payloadObject: JsonObject
    ): NeteaseResult<RawWeapiResponse> {
        return try {
            val storedCookies = cookieProvider()
            val effectiveCookies = LinkedHashMap<String, String>(storedCookies.size + 1).apply {
                putAll(storedCookies)
                put("os", "pc")
            }
            val csrf = effectiveCookies["__csrf"].orEmpty()

            val payloadWithCsrf = JsonObject(
                payloadObject.toMutableMap().apply {
                    put("csrf_token", JsonPrimitive(csrf))
                }
            )
            val encrypted = NeteaseCrypto.encryptWeapi(payloadWithCsrf.toString())

            val url = (baseUrl.trimEnd('/') + path)
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("csrf_token", csrf)
                .build()

            val formBody = FormBody.Builder()
                .add("params", encrypted.params)
                .add("encSecKey", encrypted.encSecKey)
                .build()

            val cookieHeader = effectiveCookies.entries
                .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
                .joinToString("; ") { (k, v) -> "$k=$v" }

            val request = Request.Builder()
                .url(url)
                .post(formBody)
                .header("User-Agent", DESKTOP_CHROME_USER_AGENT)
                .header("Referer", REFERER)
                .header("Origin", ORIGIN)
                .header("Accept", "*/*")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .apply {
                    if (cookieHeader.isNotBlank()) {
                        header("Cookie", cookieHeader)
                    }
                }
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                val setCookies = response.headers("Set-Cookie")

                if (!response.isSuccessful && bodyString.isBlank()) {
                    return NeteaseResult.Error(
                        message = if (response.code == 460) {
                            "触发网易云风控拦截，请稍后重试或改用手动 Cookie / 本地歌源"
                        } else {
                            "网易云接口请求失败 (HTTP ${response.code})"
                        },
                        code = response.code,
                        isRiskControl = response.code == 460,
                        isNetworkError = response.code >= 500
                    )
                }

                NeteaseResult.Success(
                    RawWeapiResponse(
                        httpCode = response.code,
                        isSuccessful = response.isSuccessful,
                        body = bodyString,
                        setCookieHeaders = setCookies
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            NeteaseResult.Error(
                message = "网络连接失败，请检查网络或稍后重试",
                isNetworkError = true
            )
        } catch (e: Exception) {
            NeteaseResult.Error(
                message = "网易云直连请求异常：${e.message ?: "未知错误"}",
                isNetworkError = true
            )
        }
    }

    companion object {
        const val BASE_URL: String = "https://music.163.com"
        private const val REFERER: String = "https://music.163.com/"
        private const val ORIGIN: String = "https://music.163.com"
        private const val DESKTOP_CHROME_USER_AGENT: String =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val TIMEOUT_SECONDS: Long = 15L

        internal fun buildPlaylistIdBatches(
            trackIds: List<Long>,
            initialBatchSize: Int = NeteaseDataSource.INITIAL_PLAYLIST_BATCH_SIZE,
            remainingBatchSize: Int = NeteaseDataSource.REMAINING_PLAYLIST_BATCH_SIZE
        ): List<List<Long>> {
            if (trackIds.isEmpty()) return emptyList()
            val safeInitial = initialBatchSize.coerceAtLeast(1)
            val safeRemaining = remainingBatchSize.coerceAtLeast(1)
            if (trackIds.size <= safeInitial) return listOf(trackIds)
            val result = ArrayList<List<Long>>()
            result.add(trackIds.subList(0, safeInitial))
            var offset = safeInitial
            while (offset < trackIds.size) {
                val end = (offset + safeRemaining).coerceAtMost(trackIds.size)
                result.add(trackIds.subList(offset, end))
                offset = end
            }
            return result
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
