package com.cozydesk.app.data.remote.netease

import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.LyricLine
import com.cozydesk.app.domain.model.NeteaseAccountState
import com.cozydesk.app.domain.model.NeteasePlaylist
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.NeteaseStreamInfo
import com.cozydesk.app.domain.model.QrPollResult
import com.cozydesk.app.domain.model.SongLyrics
import com.cozydesk.app.domain.model.TrackSource
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * 网易云音乐 `weapi` JSON 响应与 Cookie 解析器（纯 Kotlin，可直接在 JVM JUnit 测试）。
 */
object NeteaseResponseParser {
    private const val RISK_CONTROL_MESSAGE =
        "触发网易云风控拦截，请稍后重试或改用手动 Cookie / 本地歌源"

    private val COOKIE_ATTRIBUTE_NAMES = setOf(
        "path",
        "domain",
        "expires",
        "max-age",
        "samesite",
        "secure",
        "httponly",
        "priority",
        "version"
    )

    internal val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * 解析二维码 unikey 响应（兼容 `data.unikey` 与顶层 `unikey` 两种结构）。
     */
    fun parseQrKey(body: String): NeteaseResult<String> {
        val root = parseRootObject(body) ?: return parseErrorResult("二维码密钥响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val dataObj = root["data"]?.asJsonObjectOrNull()
        val unikey = root.stringOrNull("unikey")
            ?: dataObj?.stringOrNull("unikey")

        return if (!unikey.isNullOrBlank()) {
            NeteaseResult.Success(unikey)
        } else {
            NeteaseResult.Error("未能获取网易云二维码密钥")
        }
    }

    /**
     * 解析二维码扫码状态轮询响应：
     * - `800`: 二维码过期
     * - `801`: 等待扫码
     * - `802`: 已扫码待确认（含 `nickname` / `avatarUrl`）
     * - `803`: 授权登录成功（合并所有 `Set-Cookie` 与响应体内 `cookie`）
     */
    fun parseQrPoll(
        body: String,
        setCookieHeaders: List<String>
    ): NeteaseResult<QrPollResult> {
        val root = parseRootObject(body) ?: return parseErrorResult("扫码状态响应格式异常")
        val code = root.intOrNull("code")
            ?: return parseErrorResult("扫码状态缺少响应码")

        if (isRiskControlCode(code)) {
            return riskControlError(code)
        }

        val message = root.stringOrNull("message")
            ?: root.stringOrNull("msg")
            ?: ""

        return when (code) {
            800, 801 -> NeteaseResult.Success(
                QrPollResult(
                    code = code,
                    message = message
                )
            )
            802 -> NeteaseResult.Success(
                QrPollResult(
                    code = code,
                    message = message,
                    nickname = root.stringOrNull("nickname"),
                    avatarUrl = root.stringOrNull("avatarUrl")?.toHttps()
                )
            )
            803 -> {
                val mergedCookies = linkedMapOf<String, String>()
                val bodyCookie = root.stringOrNull("cookie")
                if (!bodyCookie.isNullOrBlank()) {
                    mergedCookies.putAll(parseCookieString(bodyCookie))
                }
                mergedCookies.putAll(parseSetCookieHeaders(setCookieHeaders))
                NeteaseResult.Success(
                    QrPollResult(
                        code = code,
                        message = message,
                        nickname = root.stringOrNull("nickname"),
                        avatarUrl = root.stringOrNull("avatarUrl")?.toHttps(),
                        cookies = mergedCookies
                    )
                )
            }
            else -> NeteaseResult.Error(
                message = message.ifBlank { "扫码登录失败 (code=$code)" },
                code = code
            )
        }
    }

    /**
     * 解析当前登录账号信息（`/weapi/w/nuser/account/get`）。
     */
    fun parseAccountInfo(body: String): NeteaseResult<NeteaseAccountState> {
        val root = parseRootObject(body) ?: return parseErrorResult("账号信息响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val accountObj = root["account"]?.asJsonObjectOrNull()
        val profileObj = root["profile"]?.asJsonObjectOrNull()
        val isAnonymous = accountObj?.booleanOrNull("anonimousUser") == true

        val uid = accountObj?.longOrNull("id")?.takeIf { it > 0L }
            ?: profileObj?.longOrNull("userId")?.takeIf { it > 0L }

        if (uid == null || (isAnonymous && profileObj == null)) {
            return NeteaseResult.Success(
                NeteaseAccountState(
                    isLoggedIn = false,
                    uid = null,
                    nickname = null,
                    avatarUrl = null,
                    isPublicUidOnly = false
                )
            )
        }

        val nickname = profileObj?.stringOrNull("nickname")
            ?: accountObj?.stringOrNull("userName")
        val avatarUrl = profileObj?.stringOrNull("avatarUrl")?.toHttps()

        return NeteaseResult.Success(
            NeteaseAccountState(
                isLoggedIn = true,
                uid = uid,
                nickname = nickname,
                avatarUrl = avatarUrl,
                isPublicUidOnly = false
            )
        )
    }

    /**
     * 解析用户歌单列表（`/weapi/user/playlist`）。
     */
    fun parseUserPlaylists(body: String): NeteaseResult<List<NeteasePlaylist>> {
        val root = parseRootObject(body) ?: return parseErrorResult("歌单列表响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val playlistArray = root["playlist"]?.asJsonArrayOrNull()
            ?: return NeteaseResult.Success(emptyList())

        val playlists = playlistArray.mapNotNull { element ->
            val obj = element.asJsonObjectOrNull() ?: return@mapNotNull null
            val id = obj.longOrNull("id")?.takeIf { it > 0L } ?: return@mapNotNull null
            val name = obj.stringOrNull("name")?.ifBlank { "未命名歌单" } ?: "未命名歌单"
            val coverUrl = obj.stringOrNull("coverImgUrl")?.toHttps()
            val trackCount = obj.intOrNull("trackCount") ?: 0
            val creatorName = obj["creator"]?.asJsonObjectOrNull()?.stringOrNull("nickname")
            NeteasePlaylist(
                id = id,
                name = name,
                coverUrl = coverUrl,
                trackCount = trackCount.coerceAtLeast(0),
                creatorName = creatorName
            )
        }
        return NeteaseResult.Success(playlists)
    }

    /**
     * 解析歌单详情中的完整曲目 ID 列表（`playlist.trackIds[*].id`）。
     */
    fun parsePlaylistTrackIds(body: String): NeteaseResult<List<Long>> {
        val root = parseRootObject(body) ?: return parseErrorResult("歌单详情响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val playlistObj = root["playlist"]?.asJsonObjectOrNull()
            ?: return NeteaseResult.Error("歌单不存在或无访问权限")

        val trackIdsArray = playlistObj["trackIds"]?.asJsonArrayOrNull()
        val idsFromTrackIds = trackIdsArray
            ?.mapNotNull { it.asJsonObjectOrNull()?.longOrNull("id")?.takeIf { id -> id > 0L } }
            .orEmpty()

        if (idsFromTrackIds.isNotEmpty()) {
            return NeteaseResult.Success(idsFromTrackIds)
        }

        // 兜底：若部分接口仅返回 tracks 数组则提取其中的 id
        val fallbackIds = playlistObj["tracks"]?.asJsonArrayOrNull()
            ?.mapNotNull { it.asJsonObjectOrNull()?.longOrNull("id")?.takeIf { id -> id > 0L } }
            .orEmpty()

        return NeteaseResult.Success(fallbackIds)
    }

    /**
     * 从歌单详情响应中提取歌单名称（供分批拼装 `AudioTrack.folderName`）。
     */
    fun parsePlaylistName(body: String): String? {
        val root = parseRootObject(body) ?: return null
        return root["playlist"]?.asJsonObjectOrNull()
            ?.stringOrNull("name")
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * 解析曲目详情列表（`/weapi/v3/song/detail`）并映射为 `AudioTrack`。
     */
    fun parseSongDetails(
        body: String,
        playlistId: Long,
        playlistName: String
    ): NeteaseResult<List<AudioTrack>> {
        val root = parseRootObject(body) ?: return parseErrorResult("歌曲详情响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val songsArray = root["songs"]?.asJsonArrayOrNull()
            ?: return NeteaseResult.Success(emptyList())

        val safeFolderName = playlistName.ifBlank { "网易云歌单" }
        val tracks = songsArray.mapNotNull { element ->
            val song = element.asJsonObjectOrNull() ?: return@mapNotNull null
            val songId = song.longOrNull("id")?.takeIf { it > 0L } ?: return@mapNotNull null
            val title = song.stringOrNull("name")?.ifBlank { "未知曲目" } ?: "未知曲目"

            val artists = song["ar"]?.asJsonArrayOrNull()
                ?.mapNotNull { it.asJsonObjectOrNull()?.stringOrNull("name")?.takeIf { n -> n.isNotBlank() } }
                ?.joinToString(" / ")
                .orEmpty()
                .ifBlank { "未知歌手" }

            val durationMs = (song.longOrNull("dt") ?: 0L).coerceAtLeast(0L)
            val coverUrl = song["al"]?.asJsonObjectOrNull()
                ?.stringOrNull("picUrl")
                ?.toHttps()
            val fee = song.intOrNull("fee") ?: 0

            AudioTrack(
                id = songId,
                uri = "netease://$songId",
                title = title,
                artist = artists,
                durationMs = durationMs,
                folderUri = "netease_playlist://$playlistId",
                folderName = safeFolderName,
                coverUrl = coverUrl,
                source = TrackSource.NETEASE,
                neteaseId = songId,
                isVipOnly = (fee == 1)
            )
        }
        return NeteaseResult.Success(tracks)
    }

    /**
     * 解析单曲播放直链响应（`/weapi/song/enhance/player/url/v1`）。
     */
    fun parseSongUrl(
        body: String,
        songId: Long
    ): NeteaseResult<NeteaseStreamInfo> {
        val root = parseRootObject(body) ?: return parseErrorResult("音频直链响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val dataArray = root["data"]?.asJsonArrayOrNull()
            ?: return NeteaseResult.Error("音频直链数据为空")

        val item = dataArray
            .mapNotNull { it.asJsonObjectOrNull() }
            .firstOrNull { it.longOrNull("id") == songId }
            ?: dataArray.firstOrNull()?.asJsonObjectOrNull()
            ?: return NeteaseResult.Error("未找到目标曲目的音频直链")

        val resolvedId = item.longOrNull("id") ?: songId
        val rawUrl = item.stringOrNull("url")?.takeIf { it.isNotBlank() }
        val httpsUrl = rawUrl?.toHttps()
        val bitrate = (item.intOrNull("br") ?: 0).coerceAtLeast(0)

        val freeTrialElement = item["freeTrialInfo"]
        val isFreeTrial = freeTrialElement != null && freeTrialElement !is JsonNull
        val freeTrialObj = freeTrialElement?.asJsonObjectOrNull()
        val startMs = freeTrialObj?.longOrNull("start")?.toTrialMillis()
        val endMs = freeTrialObj?.longOrNull("end")?.toTrialMillis()

        return NeteaseResult.Success(
            NeteaseStreamInfo(
                songId = resolvedId,
                url = httpsUrl,
                isFreeTrial = isFreeTrial,
                freeTrialStartMs = startMs,
                freeTrialEndMs = endMs,
                bitrate = bitrate
            )
        )
    }

    private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val LRC_META_LINE_REGEX = Regex("""^\[(ti|ar|al|by|offset|re|ve|kana|length|author|total)\s*:.*]""", RegexOption.IGNORE_CASE)
    private const val BILINGUAL_MATCH_TOLERANCE_MS: Long = 150L

    /**
     * 解析网易云歌词响应（`/weapi/song/lyric`），合并原词 `lrc.lyric` 与翻译 `tlyric.lyric`。
     */
    fun parseSongLyrics(songId: Long, rawJson: String): NeteaseResult<SongLyrics> {
        val root = parseRootObject(rawJson) ?: return parseErrorResult("歌词响应格式异常")
        checkCommonFailure(root)?.let { return it }

        val isNoLyric = root.booleanOrNull("nolyric") == true
        if (isNoLyric) {
            return NeteaseResult.Success(
                SongLyrics(
                    songId = songId,
                    lines = emptyList(),
                    hasTranslation = false,
                    isInstrumental = true
                )
            )
        }

        val rawOriginal = root["lrc"]?.asJsonObjectOrNull()?.stringOrNull("lyric").orEmpty()
        val rawTranslation = root["tlyric"]?.asJsonObjectOrNull()?.stringOrNull("lyric").orEmpty()

        val originalLines = parseLrcLines(rawOriginal)
        if (originalLines.isEmpty()) {
            return NeteaseResult.Success(
                SongLyrics(
                    songId = songId,
                    lines = emptyList(),
                    hasTranslation = false,
                    isInstrumental = true
                )
            )
        }

        val translationLines = parseLrcLines(rawTranslation)
        val mergedLines = mergeBilingualLyrics(
            originalLines = originalLines,
            translationLines = translationLines,
            toleranceMs = BILINGUAL_MATCH_TOLERANCE_MS
        )
        val hasTranslation = mergedLines.any { !it.translation.isNullOrBlank() }

        return NeteaseResult.Success(
            SongLyrics(
                songId = songId,
                lines = mergedLines,
                hasTranslation = hasTranslation,
                isInstrumental = false
            )
        )
    }

    /**
     * 解析标准 LRC 文本为按时间戳升序排列的 `(timestampMs, text)` 列表：
     * - 支持 `[mm:ss.xx]`、`[mm:ss.xxx]`、`[mm:ss:xx]` 与单行多时间戳；
     * - 过滤元数据标签（`[ti:]`、`[ar:]`、`[al:]`、`[by:]`、`[offset:]` 等）与空白行。
     */
    fun parseLrcLines(rawLrc: String): List<Pair<Long, String>> {
        if (rawLrc.isBlank()) return emptyList()
        val parsed = ArrayList<Pair<Long, String>>()
        val lines = rawLrc.split('\n', '\r')
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (LRC_META_LINE_REGEX.matches(line)) continue

            val timestamps = ArrayList<Long>()
            var index = 0
            while (index < line.length) {
                val match = LRC_TIMESTAMP_REGEX.matchAt(line, index) ?: break
                val minutes = match.groupValues[1].toLongOrNull() ?: break
                val seconds = match.groupValues[2].toLongOrNull() ?: break
                val fractionRaw = match.groupValues[3]
                val millis = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fractionRaw.substring(0, 3).toLongOrNull() ?: 0L
                }
                timestamps.add(minutes * 60_000L + seconds * 1_000L + millis)
                index = match.range.last + 1
            }

            if (timestamps.isEmpty()) continue
            val text = line.substring(index).trim()
            if (text.isEmpty()) continue

            for (ts in timestamps) {
                parsed.add(ts to text)
            }
        }
        return parsed.sortedBy { it.first }
    }

    /**
     * 按时间戳容差（默认 `<= 150ms`）合并原词与译文，译文与原词完全相同时不重复显示。
     */
    fun mergeBilingualLyrics(
        originalLines: List<Pair<Long, String>>,
        translationLines: List<Pair<Long, String>>,
        toleranceMs: Long = BILINGUAL_MATCH_TOLERANCE_MS
    ): List<LyricLine> {
        if (originalLines.isEmpty()) return emptyList()
        if (translationLines.isEmpty()) {
            return originalLines.map { (ts, text) -> LyricLine(timestampMs = ts, text = text) }
        }

        val usedTranslationIndices = BooleanArray(translationLines.size)
        return originalLines.map { (origTs, origText) ->
            var bestIdx = -1
            var bestDelta = Long.MAX_VALUE
            for (i in translationLines.indices) {
                if (usedTranslationIndices[i]) continue
                val transTs = translationLines[i].first
                val delta = abs(transTs - origTs)
                if (delta <= toleranceMs && delta < bestDelta) {
                    bestDelta = delta
                    bestIdx = i
                }
                if (transTs - origTs > toleranceMs) break
            }

            val translationText = if (bestIdx >= 0) {
                usedTranslationIndices[bestIdx] = true
                val candidate = translationLines[bestIdx].second.trim()
                candidate.takeIf { it.isNotEmpty() && !it.equals(origText.trim(), ignoreCase = true) }
            } else {
                null
            }

            LyricLine(
                timestampMs = origTs,
                text = origText,
                translation = translationText
            )
        }
    }

    /**
     * 使用二分查找定位当前播放时间对应的活跃歌词行下标；若尚未到达首行或列表为空则返回 `-1`。
     */
    fun findActiveLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines.first().timestampMs) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * 解析手动粘贴或响应体中的 Cookie 字符串（如 `MUSIC_U=xxx; __csrf=yyy`）。
     */
    fun parseCookieString(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        val normalized = raw.replace("\r", ";").replace("\n", ";")
        for (segment in normalized.split(';')) {
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) continue
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex <= 0) continue
            val name = trimmed.substring(0, eqIndex).trim()
            val value = trimmed.substring(eqIndex + 1).trim()
            if (name.isEmpty() || name.lowercase() in COOKIE_ATTRIBUTE_NAMES) continue
            if (value.isNotEmpty()) {
                result[name] = value
            }
        }
        return result
    }

    /**
     * 解析 HTTP 响应中的所有 `Set-Cookie` Header，提取并合并各 `name=value` 对。
     */
    fun parseSetCookieHeaders(headers: List<String>): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (header in headers) {
            val firstPair = header.substringBefore(';').trim()
            if (firstPair.isEmpty()) continue
            val eqIndex = firstPair.indexOf('=')
            if (eqIndex <= 0) continue
            val name = firstPair.substring(0, eqIndex).trim()
            val value = firstPair.substring(eqIndex + 1).trim()
            if (name.isEmpty() || name.lowercase() in COOKIE_ATTRIBUTE_NAMES) continue
            if (value.isNotEmpty()) {
                result[name] = value
            }
        }
        return result
    }

    internal fun String.toHttps(): String =
        if (startsWith("http://", ignoreCase = true)) {
            "https://" + substring("http://".length)
        } else {
            this
        }

    private fun parseRootObject(body: String): JsonObject? {
        if (body.isBlank()) return null
        return runCatching {
            json.parseToJsonElement(body).jsonObject
        }.getOrNull()
    }

    private fun checkCommonFailure(root: JsonObject): NeteaseResult.Error? {
        val code = root.intOrNull("code") ?: return null
        if (isRiskControlCode(code)) {
            return riskControlError(code)
        }
        if (code != 200) {
            val msg = root.stringOrNull("message")
                ?: root.stringOrNull("msg")
                ?: if (code == 301) "登录状态已失效，请重新登录" else "网易云接口错误 (code=$code)"
            return NeteaseResult.Error(message = msg, code = code)
        }
        return null
    }

    private fun isRiskControlCode(code: Int): Boolean = code == -460 || code == -462

    private fun riskControlError(code: Int): NeteaseResult.Error = NeteaseResult.Error(
        message = RISK_CONTROL_MESSAGE,
        code = code,
        isRiskControl = true
    )

    private fun parseErrorResult(message: String): NeteaseResult.Error =
        NeteaseResult.Error(message = message)

    private fun Long.toTrialMillis(): Long {
        if (this <= 0L) return 0L
        return if (this < 10_000L) this * 1000L else this
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        this as? JsonObject

    private fun JsonElement.asJsonArrayOrNull(): JsonArray? =
        this as? JsonArray

    private fun JsonObject.stringOrNull(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.content
    }

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.longOrNull(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
