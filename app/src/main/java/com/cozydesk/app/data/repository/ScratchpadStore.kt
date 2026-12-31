package com.cozydesk.app.data.repository

import com.cozydesk.app.domain.model.ScratchpadDocument
import com.cozydesk.app.domain.model.ScratchpadPage
import com.cozydesk.app.domain.model.ScratchpadStroke
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * 极简草稿纸本地磁盘持久化存储（`filesDir/scratchpad/pages.json`）。
 * 笔画点坐标均归一化为 `[0f..1f]` 以便跨屏等比缩放；绝不进入脱敏 JSON 备份。
 */
class ScratchpadStore(
    private val baseFilesDir: File
) {
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    val storageFile: File
        get() = File(File(baseFilesDir, DIRECTORY_NAME), FILE_NAME)

    fun load(): ScratchpadDocument {
        val file = storageFile
        if (!file.isFile) return ScratchpadDocument()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) {
                ScratchpadDocument()
            } else {
                json.decodeFromString<ScratchpadDocument>(raw).sanitized()
            }
        }.getOrDefault(ScratchpadDocument())
    }

    fun save(document: ScratchpadDocument) {
        val safeDoc = document.sanitized()
        val file = storageFile
        val parent = file.parentFile ?: return
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val encoded = json.encodeToString(safeDoc)
        val tmpFile = File(parent, "$FILE_NAME.tmp")
        tmpFile.writeText(encoded, Charsets.UTF_8)
        runCatching {
            Files.move(
                tmpFile.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.onFailure {
            runCatching {
                Files.move(
                    tmpFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }.onFailure {
                file.writeText(encoded, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    companion object {
        const val DIRECTORY_NAME: String = "scratchpad"
        const val FILE_NAME: String = "pages.json"

        fun addStroke(
            document: ScratchpadDocument,
            stroke: ScratchpadStroke
        ): ScratchpadDocument {
            val cleanStroke = stroke.sanitized() ?: return document.sanitized()
            val safe = document.sanitized()
            val idx = safe.currentPageIndex
            val updatedPages = safe.pages.mapIndexed { pageIdx, page ->
                if (pageIdx == idx) {
                    page.copy(strokes = page.strokes + cleanStroke)
                } else {
                    page
                }
            }
            return safe.copy(pages = updatedPages)
        }

        fun undoLastStroke(document: ScratchpadDocument): ScratchpadDocument {
            val safe = document.sanitized()
            val idx = safe.currentPageIndex
            val current = safe.pages[idx]
            if (current.strokes.isEmpty()) return safe
            val updatedPages = safe.pages.mapIndexed { pageIdx, page ->
                if (pageIdx == idx) {
                    page.copy(strokes = page.strokes.dropLast(1))
                } else {
                    page
                }
            }
            return safe.copy(pages = updatedPages)
        }

        fun addPage(
            document: ScratchpadDocument,
            newPageId: String = "page-${UUID.randomUUID().toString().take(8)}"
        ): ScratchpadDocument {
            val safe = document.sanitized()
            val updatedPages = safe.pages + ScratchpadPage(id = newPageId)
            return ScratchpadDocument(
                pages = updatedPages,
                currentPageIndex = updatedPages.lastIndex
            )
        }

        fun deleteCurrentPage(document: ScratchpadDocument): ScratchpadDocument {
            val safe = document.sanitized()
            if (safe.pages.size <= 1) {
                val single = safe.pages.first()
                return ScratchpadDocument(
                    pages = listOf(single.copy(strokes = emptyList())),
                    currentPageIndex = 0
                )
            }
            val updatedPages = safe.pages.filterIndexed { index, _ -> index != safe.currentPageIndex }
            val nextIndex = safe.currentPageIndex.coerceAtMost(updatedPages.lastIndex)
            return ScratchpadDocument(
                pages = updatedPages,
                currentPageIndex = nextIndex
            )
        }

        fun selectPage(document: ScratchpadDocument, index: Int): ScratchpadDocument {
            val safe = document.sanitized()
            return safe.copy(currentPageIndex = index.coerceIn(0, safe.pages.lastIndex))
        }
    }
}
