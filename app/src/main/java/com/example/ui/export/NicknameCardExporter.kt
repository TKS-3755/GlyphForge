package com.example.ui.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withSave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

enum class CardArtTheme(
    val id: String,
    val label: String,
    val bgTop: Int,
    val bgBottom: Int,
    val accentPrimary: Int,
    val accentSecondary: Int,
    val panelBg: Int
) {
    CYBER_NEON(
        id = "cyber_neon",
        label = "Cyber Neon",
        bgTop = 0xFF070B14.toInt(),
        bgBottom = 0xFF0F172A.toInt(),
        accentPrimary = 0xFF38BDF8.toInt(),
        accentSecondary = 0xFFA855F7.toInt(),
        panelBg = 0xD80D1426.toInt()
    ),
    ROYAL_GOLD(
        id = "royal_gold",
        label = "Royal Gold",
        bgTop = 0xFF0B0906.toInt(),
        bgBottom = 0xFF1C140A.toInt(),
        accentPrimary = 0xFFF59E0B.toInt(),
        accentSecondary = 0xFFEF4444.toInt(),
        panelBg = 0xD8141009.toInt()
    ),
    CRIMSON_EDGE(
        id = "crimson_edge",
        label = "Crimson Edge",
        bgTop = 0xFF0D0609.toInt(),
        bgBottom = 0xFF210B14.toInt(),
        accentPrimary = 0xFFFB7185.toInt(),
        accentSecondary = 0xFFF43F5E.toInt(),
        panelBg = 0xD8160910.toInt()
    ),
    EMERALD_PULSE(
        id = "emerald_pulse",
        label = "Emerald Pulse",
        bgTop = 0xFF05110E.toInt(),
        bgBottom = 0xFF0C201B.toInt(),
        accentPrimary = 0xFF34D399.toInt(),
        accentSecondary = 0xFF22D3EE.toInt(),
        panelBg = 0xD8081814.toInt()
    )
}

data class NicknameCardRequest(
    val styledText: String,
    val rawInput: String,
    val styleTag: String,
    val clanTag: String = "",
    val gameBadge: String? = null,
    val utf16Length: Int = styledText.length,
    val graphemeLength: Int = styledText.length
)

data class SavedCardResult(
    val displayName: String,
    val uriString: String
)

object NicknameCardExporter {

    private val FILE_SANITIZE_REGEX = Regex("[^A-Za-z0-9_-]+")
    private val MULTI_UNDERSCORE_REGEX = Regex("_+")

    fun buildExportFileName(
        rawName: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val cleaned = rawName
            .trim()
            .replace(FILE_SANITIZE_REGEX, "_")
            .replace(MULTI_UNDERSCORE_REGEX, "_")
            .trim('_')
            .take(28)
            .ifEmpty { "Nickname" }
        return "GlyphForge_${cleaned}_${timestampMillis}.png"
    }

    fun renderStylizedCardBitmap(
        request: NicknameCardRequest,
        theme: CardArtTheme,
        showMetadataBadges: Boolean = true,
        width: Int = 1600,
        height: Int = 960
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = width / 1600f

        // 1. Multi-stop dark gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Ambient radial glows
        val leftOrbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.18f, height * 0.22f, width * 0.48f,
                withAlpha(theme.accentPrimary, 78),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), leftOrbPaint)

        val rightOrbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.84f, height * 0.82f, width * 0.52f,
                withAlpha(theme.accentSecondary, 74),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), rightOrbPaint)

        // 3. Subtle geometric cyber grid
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 16)
            strokeWidth = 1.2f * s
        }
        val step = 64f * s
        var x = step
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
            x += step
        }
        var y = step
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            y += step
        }

        // Subtle diagonal accent beam
        val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, height * 0.8f, width.toFloat(), height * 0.15f,
                intArrayOf(
                    Color.TRANSPARENT,
                    withAlpha(theme.accentPrimary, 26),
                    withAlpha(theme.accentSecondary, 24),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.38f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), beamPaint)

        // 4. Inner glassmorphic showcase card
        val cardMarginX = 92f * s
        val cardMarginY = 86f * s
        val cardRect = RectF(
            cardMarginX,
            cardMarginY,
            width - cardMarginX,
            height - cardMarginY
        )
        val cornerRadius = 42f * s

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.BLACK, 130)
            setShadowLayer(44f * s, 0f, 18f * s, withAlpha(Color.BLACK, 190))
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, shadowPaint)

        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.panelBg
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, panelPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * s
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                theme.accentPrimary, theme.accentSecondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

        // 5. Cyber HUD corner reticles inside the panel
        drawCornerReticles(canvas, cardRect, theme.accentPrimary, theme.accentSecondary, s)

        // 6. Top header badges
        val headerY = cardRect.top + 54f * s
        if (showMetadataBadges) {
            val leftLabel = (request.gameBadge?.uppercase() ?: "GLYPHFORGE STUDIO")
            drawPillBadge(
                canvas = canvas,
                text = leftLabel,
                x = cardRect.left + 52f * s,
                y = headerY,
                alignRight = false,
                fillColor = withAlpha(theme.accentPrimary, 36),
                strokeColor = withAlpha(theme.accentPrimary, 165),
                textColor = theme.accentPrimary,
                scale = s
            )
            val rightLabel = request.styleTag.ifBlank { "Custom Tag" }.take(26)
            drawPillBadge(
                canvas = canvas,
                text = rightLabel,
                x = cardRect.right - 52f * s,
                y = headerY,
                alignRight = true,
                fillColor = withAlpha(Color.WHITE, 18),
                strokeColor = withAlpha(Color.WHITE, 55),
                textColor = 0xFFE2E8F0.toInt(),
                scale = s
            )
        }

        // 7. Main centered stylized Unicode nickname (with automatic fit sizing)
        val displayNickname = request.styledText.ifBlank { "Stargazer" }
        val textMaxWidth = (cardRect.width() - 140f * s).toInt().coerceAtLeast(100)
        val textMaxHeight = if (showMetadataBadges) {
            (cardRect.height() - 290f * s)
        } else {
            (cardRect.height() - 160f * s)
        }

        val nicknamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT
            setShadowLayer(22f * s, 0f, 4f * s, withAlpha(theme.accentPrimary, 170))
        }

        var fontSize = 114f * s
        val minFontSize = 36f * s
        var layout = createCenteredStaticLayout(displayNickname, nicknamePaint, textMaxWidth)
        while (fontSize > minFontSize && (layout.lineCount > 2 || layout.height > textMaxHeight)) {
            fontSize -= 4f * s
            nicknamePaint.textSize = fontSize
            layout = createCenteredStaticLayout(displayNickname, nicknamePaint, textMaxWidth)
        }
        // Final check with single-line preference if it fits cleanly
        nicknamePaint.textSize = fontSize
        layout = createCenteredStaticLayout(displayNickname, nicknamePaint, textMaxWidth)

        val centerAreaTop = if (showMetadataBadges) cardRect.top + 130f * s else cardRect.top + 60f * s
        val centerAreaBottom = if (showMetadataBadges) cardRect.bottom - 140f * s else cardRect.bottom - 60f * s
        val textStartY = centerAreaTop + ((centerAreaBottom - centerAreaTop - layout.height) / 2f)
        val textStartX = cardRect.left + (cardRect.width() - textMaxWidth) / 2f

        canvas.withSave {
            translate(textStartX, textStartY)
            layout.draw(this)
        }

        // 8. Bottom divider + footer metadata
        if (showMetadataBadges) {
            val dividerY = cardRect.bottom - 108f * s
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 1.6f * s
                shader = LinearGradient(
                    cardRect.left + 52f * s, dividerY,
                    cardRect.right - 52f * s, dividerY,
                    intArrayOf(
                        Color.TRANSPARENT,
                        withAlpha(theme.accentPrimary, 110),
                        withAlpha(theme.accentSecondary, 110),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.25f, 0.75f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawLine(
                cardRect.left + 52f * s,
                dividerY,
                cardRect.right - 52f * s,
                dividerY,
                dividerPaint
            )

            val footerTextY = cardRect.bottom - 48f * s
            val leftFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF94A3B8.toInt()
                textSize = 24f * s
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val clanPrefix = if (request.clanTag.isNotBlank()) "CLAN ${request.clanTag}  •  " else ""
            val rawLabel = request.rawInput.ifBlank { "Custom" }.take(20)
            canvas.drawText(
                "${clanPrefix}BASE: $rawLabel",
                cardRect.left + 54f * s,
                footerTextY,
                leftFooterPaint
            )

            val rightFooterText = "${request.utf16Length} UTF-16  •  ${request.graphemeLength} GLYPHS"
            val rightFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accentSecondary
                textSize = 23f * s
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText(
                rightFooterText,
                cardRect.right - 54f * s,
                footerTextY,
                rightFooterPaint
            )
        } else {
            val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, 95)
                textSize = 21f * s
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(
                "GLYPHFORGE",
                cardRect.centerX(),
                cardRect.bottom - 38f * s,
                watermarkPaint
            )
        }

        return bitmap
    }

    suspend fun saveCardToGallery(
        context: Context,
        request: NicknameCardRequest,
        theme: CardArtTheme,
        showMetadataBadges: Boolean = true
    ): Result<SavedCardResult> = withContext(Dispatchers.IO) {
        var bitmap: Bitmap? = null
        try {
            bitmap = renderStylizedCardBitmap(
                request = request,
                theme = theme,
                showMetadataBadges = showMetadataBadges,
                width = 1600,
                height = 960
            )
            val fileName = buildExportFileName(request.rawInput.ifBlank { request.styledText })
            val resolver = context.contentResolver

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/GlyphForge"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: throw IOException("Unable to create MediaStore gallery entry")

                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            throw IOException("Failed to compress PNG image")
                        }
                    } ?: throw IOException("Unable to open gallery output stream")

                    val publishValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(itemUri, publishValues, null, null)
                    Result.success(SavedCardResult(displayName = fileName, uriString = itemUri.toString()))
                } catch (writeError: Throwable) {
                    resolver.delete(itemUri, null, null)
                    throw writeError
                }
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val glyphDir = File(picturesDir, "GlyphForge")
                if (!glyphDir.exists() && !glyphDir.mkdirs()) {
                    throw IOException("Could not create Pictures/GlyphForge folder")
                }
                val outFile = File(glyphDir, fileName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IOException("Failed to compress PNG image")
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf("image/png"),
                    null
                )
                Result.success(
                    SavedCardResult(
                        displayName = fileName,
                        uriString = outFile.toURI().toString()
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            bitmap?.recycle()
        }
    }

    private fun createCenteredStaticLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Int
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    private fun drawCornerReticles(
        canvas: Canvas,
        rect: RectF,
        primary: Int,
        secondary: Int,
        s: Float
    ) {
        val inset = 24f * s
        val arm = 30f * s
        val paintPrimary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primary, 210)
            strokeWidth = 3.5f * s
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val paintSecondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(secondary, 210)
            strokeWidth = 3.5f * s
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

        val l = rect.left + inset
        val t = rect.top + inset
        val r = rect.right - inset
        val b = rect.bottom - inset

        // Top-left
        canvas.drawLine(l, t, l + arm, t, paintPrimary)
        canvas.drawLine(l, t, l, t + arm, paintPrimary)
        // Top-right
        canvas.drawLine(r, t, r - arm, t, paintSecondary)
        canvas.drawLine(r, t, r, t + arm, paintSecondary)
        // Bottom-left
        canvas.drawLine(l, b, l + arm, b, paintSecondary)
        canvas.drawLine(l, b, l, b - arm, paintSecondary)
        // Bottom-right
        canvas.drawLine(r, b, r - arm, b, paintPrimary)
        canvas.drawLine(r, b, r, b - arm, paintPrimary)
    }

    private fun drawPillBadge(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        alignRight: Boolean,
        fillColor: Int,
        strokeColor: Int,
        textColor: Int,
        scale: Float
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 23f * scale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val textWidth = textPaint.measureText(text)
        val padX = 22f * scale
        val pillHeight = 46f * scale
        val pillWidth = textWidth + padX * 2f

        val left = if (alignRight) x - pillWidth else x
        val top = y
        val pillRect = RectF(left, top, left + pillWidth, top + pillHeight)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * scale
        }
        val radius = pillHeight / 2f
        canvas.drawRoundRect(pillRect, radius, radius, fillPaint)
        canvas.drawRoundRect(pillRect, radius, radius, strokePaint)

        val fm = textPaint.fontMetrics
        val textBaseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, left + padX, textBaseline, textPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }
}
