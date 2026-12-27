package com.cozydesk.app.data.repository

import com.cozydesk.app.data.local.WorkspaceSeedDataSource
import com.cozydesk.app.domain.model.MusicPlayerPreviewState
import com.cozydesk.app.domain.model.WhiteNoiseChannelPreview

/**
 * 氛围卡片占位数据仓库（Phase 3/4 将由独立音频与网络仓库替换）。
 */
interface WorkspaceRepository {
    fun getInitialMusicPlayer(): MusicPlayerPreviewState
    fun getInitialWhiteNoiseChannels(): List<WhiteNoiseChannelPreview>
}

class InMemoryWorkspaceRepository(
    private val localDataSource: WorkspaceSeedDataSource = WorkspaceSeedDataSource()
) : WorkspaceRepository {

    override fun getInitialMusicPlayer(): MusicPlayerPreviewState = localDataSource.seedMusicPlayer()

    override fun getInitialWhiteNoiseChannels(): List<WhiteNoiseChannelPreview> =
        localDataSource.seedWhiteNoiseChannels()
}
