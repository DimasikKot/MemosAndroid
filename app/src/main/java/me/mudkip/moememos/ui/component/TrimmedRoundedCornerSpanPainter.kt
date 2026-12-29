package me.mudkip.moememos.ui.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpanPainter
import com.mikepenz.markdown.compose.extendedspans.RoundedCornerSpanPainter
import com.mikepenz.markdown.compose.extendedspans.SpanDrawInstructions

/**
 * Same as [RoundedCornerSpanPainter], but trims whitespace at the edges of the
 * annotated range. The markdown renderer wraps inline code content in literal
 * spaces inside the styled span (` CODE `), which would otherwise be painted
 * with the background color too.
 */
class TrimmedRoundedCornerSpanPainter(
    private val cornerRadius: TextUnit = 8.sp,
    private val padding: RoundedCornerSpanPainter.TextPaddingValues =
        RoundedCornerSpanPainter.TextPaddingValues(horizontal = 2.sp, vertical = 1.sp),
    private val topMargin: TextUnit = 1.sp,
    private val bottomMargin: TextUnit = 1.sp,
) : ExtendedSpanPainter() {
    private val path = Path()

    override fun decorate(
        span: SpanStyle,
        start: Int,
        end: Int,
        text: AnnotatedString,
        builder: AnnotatedString.Builder,
    ): SpanStyle {
        if (span.background.isUnspecified) {
            return span
        }
        trimRange(text.text, start, end)?.let { (trimmedStart, trimmedEnd) ->
            builder.addStringAnnotation(
                TAG,
                annotation = span.background.toArgb().toString(),
                start = trimmedStart,
                end = trimmedEnd
            )
        }
        return span.copy(background = Color.Unspecified)
    }

    override fun decorate(
        linkAnnotation: LinkAnnotation,
        start: Int,
        end: Int,
        text: AnnotatedString,
        builder: AnnotatedString.Builder,
    ): LinkAnnotation {
        val styles = linkAnnotation.styles ?: return linkAnnotation
        val background = styles.style?.background
        if (background == null || background.isUnspecified) return linkAnnotation

        trimRange(text.text, start, end)?.let { (trimmedStart, trimmedEnd) ->
            builder.addStringAnnotation(
                TAG,
                annotation = background.toArgb().toString(),
                start = trimmedStart,
                end = trimmedEnd
            )
        }
        val updatedStyles = TextLinkStyles(
            style = styles.style?.copy(background = Color.Unspecified),
            focusedStyle = styles.focusedStyle?.copy(background = Color.Unspecified),
            hoveredStyle = styles.hoveredStyle?.copy(background = Color.Unspecified),
            pressedStyle = styles.pressedStyle?.copy(background = Color.Unspecified),
        )
        return when (linkAnnotation) {
            is LinkAnnotation.Url ->
                LinkAnnotation.Url(linkAnnotation.url, updatedStyles, linkAnnotation.linkInteractionListener)
            is LinkAnnotation.Clickable ->
                LinkAnnotation.Clickable(linkAnnotation.tag, updatedStyles, linkAnnotation.linkInteractionListener)
            else -> linkAnnotation
        }
    }

    override fun drawInstructionsFor(layoutResult: TextLayoutResult, color: Color?): SpanDrawInstructions {
        val text = layoutResult.layoutInput.text
        val annotations = text.getStringAnnotations(TAG, start = 0, end = text.length)

        return SpanDrawInstructions {
            val cornerRadiusPx = CornerRadius(this@TrimmedRoundedCornerSpanPainter.cornerRadius.toPx())
            val horizontalPadding = padding.horizontal.toPx()
            val verticalPadding = padding.vertical.toPx()
            val topMarginPx = topMargin.toPx()
            val bottomMarginPx = bottomMargin.toPx()

            annotations.fastForEach { annotation ->
                val backgroundColor = Color(annotation.item.toInt())
                val boxes = layoutResult.getBoundingBoxes(
                    startOffset = annotation.start,
                    endOffset = annotation.end,
                    flattenForFullParagraphs = true
                )
                boxes.fastForEachIndexed { index, box ->
                    path.rewind()
                    path.addRoundRect(
                        RoundRect(
                            rect = box.copy(
                                left = box.left - horizontalPadding,
                                right = box.right + horizontalPadding,
                                top = box.top - verticalPadding + topMarginPx,
                                bottom = box.bottom + verticalPadding - bottomMarginPx,
                            ),
                            topLeft = if (index == 0) cornerRadiusPx else CornerRadius.Zero,
                            bottomLeft = if (index == 0) cornerRadiusPx else CornerRadius.Zero,
                            topRight = if (index == boxes.lastIndex) cornerRadiusPx else CornerRadius.Zero,
                            bottomRight = if (index == boxes.lastIndex) cornerRadiusPx else CornerRadius.Zero
                        )
                    )
                    drawPath(
                        path = path,
                        color = backgroundColor,
                        style = Fill
                    )
                }
            }
        }
    }

    private fun trimRange(text: String, start: Int, end: Int): Pair<Int, Int>? {
        var trimmedStart = start
        var trimmedEnd = end
        while (trimmedStart < trimmedEnd && text[trimmedStart].isWhitespace()) {
            trimmedStart++
        }
        while (trimmedEnd > trimmedStart && text[trimmedEnd - 1].isWhitespace()) {
            trimmedEnd--
        }
        return if (trimmedStart < trimmedEnd) trimmedStart to trimmedEnd else null
    }

    companion object {
        private const val TAG = "trimmed_rounded_corner_span"
    }
}
