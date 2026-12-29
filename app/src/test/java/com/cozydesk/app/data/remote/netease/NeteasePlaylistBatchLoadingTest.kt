package com.cozydesk.app.data.remote.netease

import com.cozydesk.app.core.audio.MusicPlayerController
import com.cozydesk.app.domain.model.AudioTrack
import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.TrackSource
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class NeteasePlaylistBatchLoadingTest {

    private fun fakeOkHttpClient(handler: (requestIndex: Int, path: String) -> Response): OkHttpClient {
        var callCount = 0
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                callCount += 1
                handler(callCount, path)
            })
            .build()
    }

    private fun jsonResponse(chainRequestUrl: String, code: Int, body: String): Response {
        val dummyRequest = okhttp3.Request.Builder().url(chainRequestUrl).build()
        return Response.Builder()
            .request(dummyRequest)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun buildPlaylistDetailJson(playlistName: String, trackIds: List<Long>): String {
        val idsJson = trackIds.joinToString(",") { """{"id":$it}""" }
        return """{"code":200,"playlist":{"name":"$playlistName","trackIds":[$idsJson]}}"""
    }

    private fun buildSongDetailsJson(trackIds: List<Long>): String {
        val songsJson = trackIds.joinToString(",") { id ->
            """{"id":$id,"name":"Song $id","dt":180000,"ar":[{"name":"Artist $id"}],"al":{"picUrl":"https://example.com/$id.jpg"}}"""
        }
        return """{"code":200,"songs":[$songsJson]}"""
    }

    @Test
    fun buildPlaylistIdBatches_splitsFirst100ThenChunksOf200() {
        assertTrue(DirectNeteaseClient.buildPlaylistIdBatches(emptyList()).isEmpty())

        val under100 = (1L..50L).toList()
        assertEquals(listOf(under100), DirectNeteaseClient.buildPlaylistIdBatches(under100))

        val exact100 = (1L..100L).toList()
        assertEquals(listOf(exact100), DirectNeteaseClient.buildPlaylistIdBatches(exact100))

        val ids350 = (1L..350L).toList()
        val batches350 = DirectNeteaseClient.buildPlaylistIdBatches(ids350)
        assertEquals(listOf(100, 200, 50), batches350.map { it.size })
        assertEquals(ids350, batches350.flatten())

        val ids600 = (1L..600L).toList()
        val batches600 = DirectNeteaseClient.buildPlaylistIdBatches(ids600)
        assertEquals(listOf(100, 200, 200, 100), batches600.map { it.size })
        assertEquals(ids600, batches600.flatten())
    }

    @Test
    fun getPlaylistTracksInBatches_emitsFirst100BeforeAppendingRemainderInOrder() = runBlocking {
        val allIds = (1L..350L).toList()
        val expectedChunks = listOf(
            allIds.subList(0, 100),
            allIds.subList(100, 300),
            allIds.subList(300, 350)
        )
        var detailChunkIndex = 0
        val client = DirectNeteaseClient(
            cookieProvider = { emptyMap() },
            okHttpClient = fakeOkHttpClient { _, path ->
                val url = "https://music.163.com$path"
                when (path) {
                    "/weapi/v6/playlist/detail" -> jsonResponse(
                        url,
                        200,
                        buildPlaylistDetailJson("Focus Mix", allIds)
                    )
                    "/weapi/v3/song/detail" -> {
                        val chunk = expectedChunks[detailChunkIndex++]
                        // 返回乱序以验证客户端仍严格按歌单原序追加
                        jsonResponse(url, 200, buildSongDetailsJson(chunk.reversed()))
                    }
                    else -> error("Unexpected path: $path")
                }
            }
        )

        val emissions = mutableListOf<Triple<Int, Int, Boolean>>()
        val result = client.getPlaylistTracksInBatches(
            playlistId = 42L,
            onBatchLoaded = { tracks, totalCount, isComplete ->
                emissions.add(Triple(tracks.size, totalCount, isComplete))
            }
        )

        assertTrue(result is NeteaseResult.Success)
        val fullTracks = (result as NeteaseResult.Success).data
        assertEquals(
            listOf(
                Triple(100, 350, false),
                Triple(300, 350, false),
                Triple(350, 350, true)
            ),
            emissions
        )
        assertEquals(allIds, fullTracks.map { it.neteaseId })
        assertEquals(3, detailChunkIndex)
    }

    @Test
    fun getPlaylistTracksInBatches_keepsFirst100DeliveredIfBackgroundBatchFails() = runBlocking {
        val allIds = (1L..250L).toList()
        var detailChunkIndex = 0
        val client = DirectNeteaseClient(
            cookieProvider = { emptyMap() },
            okHttpClient = fakeOkHttpClient { _, path ->
                val url = "https://music.163.com$path"
                when (path) {
                    "/weapi/v6/playlist/detail" -> jsonResponse(
                        url,
                        200,
                        buildPlaylistDetailJson("Late Night", allIds)
                    )
                    "/weapi/v3/song/detail" -> {
                        detailChunkIndex += 1
                        if (detailChunkIndex == 1) {
                            jsonResponse(url, 200, buildSongDetailsJson(allIds.subList(0, 100)))
                        } else {
                            throw IOException("Network dropped")
                        }
                    }
                    else -> error("Unexpected path: $path")
                }
            }
        )

        val emissions = mutableListOf<Triple<Int, Int, Boolean>>()
        val result = client.getPlaylistTracksInBatches(
            playlistId = 99L,
            onBatchLoaded = { tracks, totalCount, isComplete ->
                emissions.add(Triple(tracks.size, totalCount, isComplete))
            }
        )

        assertTrue(result is NeteaseResult.Error)
        assertEquals(listOf(Triple(100, 250, false)), emissions)
    }

    @Test
    fun resolveExpandedNeteaseQueueIndex_expandsOnlyMatchingActiveNeteasePlaylist() {
        val playingFromA = AudioTrack(
            id = 5L,
            uri = "netease://song/5",
            title = "Song 5",
            artist = "A",
            durationMs = 180_000L,
            folderUri = "netease_playlist:100",
            folderName = "Playlist A",
            source = TrackSource.NETEASE,
            neteaseId = 5L
        )
        val fullPlaylistA = (1L..350L).map { id ->
            playingFromA.copy(id = id, uri = "netease://song/$id", title = "Song $id", neteaseId = id)
        }
        val playlistB = (1L..100L).map { id ->
            playingFromA.copy(
                id = id,
                uri = "netease://song/$id",
                folderUri = "netease_playlist:200",
                folderName = "Playlist B",
                neteaseId = id
            )
        }

        // 正在播放歌单 A 第 5 首，歌单 A 补齐至 350 首 -> 无缝扩展队列并保持索引 4
        assertEquals(
            4,
            MusicPlayerController.resolveExpandedNeteaseQueueIndex(
                activePlaybackSource = TrackSource.NETEASE,
                activeTrack = playingFromA,
                updatedTracks = fullPlaylistA
            )
        )

        // 用户只是浏览歌单 B -> 不劫持正在播放的歌单 A 队列
        assertEquals(
            -1,
            MusicPlayerController.resolveExpandedNeteaseQueueIndex(
                activePlaybackSource = TrackSource.NETEASE,
                activeTrack = playingFromA,
                updatedTracks = playlistB
            )
        )

        // 当前在播放本地音乐 -> 不改动队列
        assertEquals(
            -1,
            MusicPlayerController.resolveExpandedNeteaseQueueIndex(
                activePlaybackSource = TrackSource.LOCAL,
                activeTrack = playingFromA,
                updatedTracks = fullPlaylistA
            )
        )
    }
}
