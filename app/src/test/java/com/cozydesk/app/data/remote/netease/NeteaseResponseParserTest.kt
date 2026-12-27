package com.cozydesk.app.data.remote.netease

import com.cozydesk.app.domain.model.NeteaseResult
import com.cozydesk.app.domain.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseResponseParserTest {

    @Test
    fun parseQrKey_supportsNestedAndTopLevelUnikey() {
        val nested = """{"data":{"code":200,"unikey":"key-nested-001"},"code":200}"""
        val nestedResult = NeteaseResponseParser.parseQrKey(nested)
        assertTrue(nestedResult is NeteaseResult.Success)
        assertEquals("key-nested-001", (nestedResult as NeteaseResult.Success).data)

        val topLevel = """{"code":200,"unikey":"key-top-002"}"""
        val topResult = NeteaseResponseParser.parseQrKey(topLevel)
        assertTrue(topResult is NeteaseResult.Success)
        assertEquals("key-top-002", (topResult as NeteaseResult.Success).data)
    }

    @Test
    fun parseQrPoll_handles800_801_802_803AndSetCookieHeaders() {
        val r800 = NeteaseResponseParser.parseQrPoll(
            """{"code":800,"message":"二维码不存在或已过期"}""",
            emptyList()
        ) as NeteaseResult.Success
        assertEquals(800, r800.data.code)
        assertTrue(r800.data.cookies.isEmpty())

        val r801 = NeteaseResponseParser.parseQrPoll(
            """{"code":801,"message":"等待扫码"}""",
            emptyList()
        ) as NeteaseResult.Success
        assertEquals(801, r801.data.code)

        val r802 = NeteaseResponseParser.parseQrPoll(
            """{"code":802,"message":"授权中","nickname":"书桌同学","avatarUrl":"http://p1.music.126.net/avatar.jpg"}""",
            emptyList()
        ) as NeteaseResult.Success
        assertEquals(802, r802.data.code)
        assertEquals("书桌同学", r802.data.nickname)
        assertEquals("https://p1.music.126.net/avatar.jpg", r802.data.avatarUrl)

        val setCookies = listOf(
            "MUSIC_U=secret_music_u_value; Max-Age=1296000; Path=/; HttpOnly",
            "__csrf=csrf_token_999; Max-Age=1296010; Path=/",
            "NMTID=nmtid_val; Path=/; Domain=.163.com"
        )
        val r803 = NeteaseResponseParser.parseQrPoll(
            """{"code":803,"message":"授权登陆成功"}""",
            setCookies
        ) as NeteaseResult.Success
        assertEquals(803, r803.data.code)
        assertEquals("secret_music_u_value", r803.data.cookies["MUSIC_U"])
        assertEquals("csrf_token_999", r803.data.cookies["__csrf"])
        assertEquals("nmtid_val", r803.data.cookies["NMTID"])
        assertFalse(r803.data.cookies.containsKey("Path"))
    }

    @Test
    fun parseAccountInfo_parsesLoggedInAndUnauthenticatedStates() {
        val loggedInJson = """
            {
              "code": 200,
              "account": {"id": 88481234, "anonimousUser": false},
              "profile": {
                "userId": 88481234,
                "nickname": "CozyListener",
                "avatarUrl": "http://p2.music.126.net/u.jpg"
              }
            }
        """.trimIndent()
        val loggedIn = NeteaseResponseParser.parseAccountInfo(loggedInJson) as NeteaseResult.Success
        assertTrue(loggedIn.data.isLoggedIn)
        assertEquals(88481234L, loggedIn.data.uid)
        assertEquals("CozyListener", loggedIn.data.nickname)
        assertEquals("https://p2.music.126.net/u.jpg", loggedIn.data.avatarUrl)
        assertFalse(loggedIn.data.isPublicUidOnly)

        val guestJson = """{"code":200,"account":null,"profile":null}"""
        val guest = NeteaseResponseParser.parseAccountInfo(guestJson) as NeteaseResult.Success
        assertFalse(guest.data.isLoggedIn)
        assertNull(guest.data.uid)
    }

    @Test
    fun parseUserPlaylists_mapsFieldsAndUpgradesCoverToHttps() {
        val body = """
            {
              "code": 200,
              "playlist": [
                {
                  "id": 3136952023,
                  "name": "午后学习 Lo-Fi",
                  "coverImgUrl": "http://p1.music.126.net/cover1.jpg",
                  "trackCount": 42,
                  "creator": {"nickname": "CozyDesk"}
                },
                {
                  "id": 999001,
                  "name": "雨夜钢琴曲",
                  "coverImgUrl": "https://p2.music.126.net/cover2.jpg",
                  "trackCount": 18,
                  "creator": {"nickname": "NightOwl"}
                }
              ]
            }
        """.trimIndent()

        val result = NeteaseResponseParser.parseUserPlaylists(body) as NeteaseResult.Success
        assertEquals(2, result.data.size)
        assertEquals(3136952023L, result.data[0].id)
        assertEquals("午后学习 Lo-Fi", result.data[0].name)
        assertEquals("https://p1.music.126.net/cover1.jpg", result.data[0].coverUrl)
        assertEquals(42, result.data[0].trackCount)
        assertEquals("CozyDesk", result.data[0].creatorName)
    }

    @Test
    fun parsePlaylistTrackIdsAndSongDetails_mapsTracksWithVipAndHttpsCover() {
        val playlistDetail = """
            {
              "code": 200,
              "playlist": {
                "id": 556677,
                "name": "专注白噪歌单",
                "trackIds": [
                  {"id": 186016},
                  {"id": 1901371647}
                ]
              }
            }
        """.trimIndent()
        val idsResult = NeteaseResponseParser.parsePlaylistTrackIds(playlistDetail) as NeteaseResult.Success
        assertEquals(listOf(186016L, 1901371647L), idsResult.data)
        assertEquals("专注白噪歌单", NeteaseResponseParser.parsePlaylistName(playlistDetail))

        val songsJson = """
            {
              "code": 200,
              "songs": [
                {
                  "id": 186016,
                  "name": "晴天",
                  "ar": [{"id": 6452, "name": "周杰伦"}],
                  "al": {"id": 18905, "name": "叶惠美", "picUrl": "http://p1.music.126.net/sunny.jpg"},
                  "dt": 269000,
                  "fee": 1
                },
                {
                  "id": 1901371647,
                  "name": "孤勇者",
                  "ar": [{"id": 2116, "name": "陈奕迅"}, {"id": 9999, "name": "合唱团"}],
                  "al": {"id": 137142551, "name": "孤勇者", "picUrl": "https://p2.music.126.net/hero.jpg"},
                  "dt": 256000,
                  "fee": 8
                }
              ]
            }
        """.trimIndent()

        val songsResult = NeteaseResponseParser.parseSongDetails(
            body = songsJson,
            playlistId = 556677L,
            playlistName = "专注白噪歌单"
        ) as NeteaseResult.Success

        assertEquals(2, songsResult.data.size)

        val vipTrack = songsResult.data[0]
        assertEquals(186016L, vipTrack.id)
        assertEquals("netease://186016", vipTrack.uri)
        assertEquals("晴天", vipTrack.title)
        assertEquals("周杰伦", vipTrack.artist)
        assertEquals(269000L, vipTrack.durationMs)
        assertEquals("netease_playlist://556677", vipTrack.folderUri)
        assertEquals("专注白噪歌单", vipTrack.folderName)
        assertEquals("https://p1.music.126.net/sunny.jpg", vipTrack.coverUrl)
        assertEquals(TrackSource.NETEASE, vipTrack.source)
        assertEquals(186016L, vipTrack.neteaseId)
        assertTrue(vipTrack.isVipOnly)

        val normalTrack = songsResult.data[1]
        assertEquals("陈奕迅 / 合唱团", normalTrack.artist)
        assertFalse(normalTrack.isVipOnly)
    }

    @Test
    fun parseSongUrl_upgradesHttpAndDetectsFreeTrialInfo() {
        val fullSongJson = """
            {
              "code": 200,
              "data": [
                {
                  "id": 186016,
                  "url": "http://m701.music.126.net/20261227/test.m4a",
                  "br": 320000,
                  "freeTrialInfo": null
                }
              ]
            }
        """.trimIndent()

        val fullResult = NeteaseResponseParser.parseSongUrl(fullSongJson, 186016L) as NeteaseResult.Success
        assertEquals("https://m701.music.126.net/20261227/test.m4a", fullResult.data.url)
        assertFalse(fullResult.data.isFreeTrial)
        assertEquals(320000, fullResult.data.bitrate)

        val trialSongJson = """
            {
              "code": 200,
              "data": [
                {
                  "id": 186016,
                  "url": "http://m801.music.126.net/20261227/trial.mp3",
                  "br": 128000,
                  "freeTrialInfo": {"start": 30, "end": 60}
                }
              ]
            }
        """.trimIndent()

        val trialResult = NeteaseResponseParser.parseSongUrl(trialSongJson, 186016L) as NeteaseResult.Success
        assertEquals("https://m801.music.126.net/20261227/trial.mp3", trialResult.data.url)
        assertTrue(trialResult.data.isFreeTrial)
        assertEquals(30_000L, trialResult.data.freeTrialStartMs)
        assertEquals(60_000L, trialResult.data.freeTrialEndMs)
    }

    @Test
    fun parseResponses_classifyMinus460AndMinus462AsRiskControl() {
        val risk460 = """{"code":-460,"message":"Cheating"}"""
        val res460 = NeteaseResponseParser.parseUserPlaylists(risk460)
        assertTrue(res460 is NeteaseResult.Error)
        res460 as NeteaseResult.Error
        assertTrue(res460.isRiskControl)
        assertEquals(-460, res460.code)
        assertTrue(res460.message.contains("风控"))

        val risk462 = """{"code":-462,"msg":"Risk Control"}"""
        val res462 = NeteaseResponseParser.parseQrPoll(risk462, emptyList())
        assertTrue(res462 is NeteaseResult.Error)
        res462 as NeteaseResult.Error
        assertTrue(res462.isRiskControl)
        assertEquals(-462, res462.code)
    }

    @Test
    fun parseCookieString_ignoresAttributesAndPreservesPairs() {
        val raw = "MUSIC_U=abc123; Path=/; __csrf=xyz789; HttpOnly; NMTID=nm001"
        val cookies = NeteaseResponseParser.parseCookieString(raw)

        assertEquals(3, cookies.size)
        assertEquals("abc123", cookies["MUSIC_U"])
        assertEquals("xyz789", cookies["__csrf"])
        assertEquals("nm001", cookies["NMTID"])
    }
}
