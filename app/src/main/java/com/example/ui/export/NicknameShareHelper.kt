package com.example.ui.export

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.example.domain.model.formatBulkNicknamesForClipboard

data class SharePayload(
    val text: String,
    val title: String,
    val subject: String
)

object NicknameShareHelper {

    fun buildSingleSharePayload(
        styledText: String,
        styleTag: String = ""
    ): SharePayload? {
        if (styledText.isBlank()) return null
        val cleanTag = styleTag.trim()
        val title = if (cleanTag.isNotEmpty()) {
            "$styledText ($cleanTag)"
        } else {
            styledText
        }
        val subject = if (cleanTag.isNotEmpty()) {
            "GlyphForge Nickname • $cleanTag"
        } else {
            "GlyphForge Nickname"
        }
        return SharePayload(
            text = styledText,
            title = title,
            subject = subject
        )
    }

    fun buildBulkSharePayload(nicknames: List<String>): SharePayload? {
        val valid = nicknames.filter { it.isNotBlank() }.distinct()
        if (valid.isEmpty()) return null
        if (valid.size == 1) {
            return buildSingleSharePayload(valid.first())
        }
        val formatted = formatBulkNicknamesForClipboard(valid)
        if (formatted.isEmpty()) return null
        return SharePayload(
            text = formatted,
            title = "${valid.size} GlyphForge Nicknames",
            subject = "${valid.size} Styled Nicknames from GlyphForge"
        )
    }

    fun shareToApps(
        context: Context,
        payload: SharePayload,
        chooserTitle: String
    ): Result<Unit> = runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload.text)
            putExtra(Intent.EXTRA_TITLE, payload.title)
            putExtra(Intent.EXTRA_SUBJECT, payload.subject)
            clipData = ClipData.newPlainText(payload.subject, payload.text)
        }
        val chooserIntent = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooserIntent)
    }
}
