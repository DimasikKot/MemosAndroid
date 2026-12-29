package me.mudkip.moememos.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.annotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalImageWidth
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownExtendedSpans
import com.mikepenz.markdown.compose.LocalMarkdownInlineContent
import com.mikepenz.markdown.compose.elements.LocalTableRowIndex
import com.mikepenz.markdown.compose.elements.MarkdownInlineImage
import com.mikepenz.markdown.compose.elements.material.MarkdownBasicText
import com.mikepenz.markdown.compose.extendedspans.drawBehind
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpans
import com.mikepenz.markdown.utils.MARKDOWN_TAG_IMAGE_URL
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMTokenTypes.CELL

private val TABLE_ROW_VERTICAL_PADDING = 4.dp

/**
 * Copy of the library's [com.mikepenz.markdown.compose.elements.MarkdownTableHeader]
 * that renders cells with [MemoTableCellText] instead of MarkdownTableBasicText,
 * so extended spans (rounded code backgrounds) also apply inside table cells.
 */
@Composable
fun MemoTableHeader(
    content: String,
    header: ASTNode,
    tableWidth: Dp,
    style: TextStyle,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    annotatorSettings: AnnotatorSettings = annotatorSettings(),
) {
    val tableCellPadding = LocalMarkdownDimens.current.tableCellPadding
    Row(
        verticalAlignment = verticalAlignment, modifier = Modifier.widthIn(tableWidth).height(IntrinsicSize.Max)
    ) {
        header.children.filter { it.type == CELL }.forEachIndexed { colIndex, cell ->
            Column(
                modifier = Modifier
                    .padding(horizontal = tableCellPadding, vertical = TABLE_ROW_VERTICAL_PADDING)
                    .weight(1f)
                    .semantics {
                        heading()
                        collectionItemInfo = CollectionItemInfo(
                            rowIndex = 0, rowSpan = 1,
                            columnIndex = colIndex, columnSpan = 1,
                        )
                    },
            ) {
                MemoTableCellText(
                    content = content,
                    cell = cell,
                    style = style.copy(fontWeight = FontWeight.Bold),
                    maxLines = maxLines,
                    overflow = overflow,
                    annotatorSettings = annotatorSettings,
                )
            }
        }
    }
}

/**
 * Copy of the library's [com.mikepenz.markdown.compose.elements.MarkdownTableRow]
 * that renders cells with [MemoTableCellText].
 */
@Composable
fun MemoTableRow(
    content: String,
    header: ASTNode,
    tableWidth: Dp,
    style: TextStyle,
    rowIndex: Int = LocalTableRowIndex.current,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    annotatorSettings: AnnotatorSettings = annotatorSettings(),
) {
    val tableCellPadding = LocalMarkdownDimens.current.tableCellPadding
    Row(
        verticalAlignment = verticalAlignment, modifier = Modifier.widthIn(tableWidth)
    ) {
        header.children.filter { it.type == CELL }.forEachIndexed { colIndex, cell ->
            Column(
                modifier = Modifier
                    .padding(horizontal = tableCellPadding, vertical = TABLE_ROW_VERTICAL_PADDING)
                    .weight(1f)
                    .semantics {
                        collectionItemInfo = CollectionItemInfo(
                            rowIndex = rowIndex, rowSpan = 1,
                            columnIndex = colIndex, columnSpan = 1,
                        )
                    },
            ) {
                MemoTableCellText(
                    content = content,
                    cell = cell,
                    style = style,
                    maxLines = maxLines,
                    overflow = overflow,
                    annotatorSettings = annotatorSettings,
                )
            }
        }
    }
}

/**
 * Table cell text renderer based on the library's MarkdownTableBasicText, but
 * routed through [ExtendedSpans] so background spans (inline code, highlights)
 * are drawn by the span painters — with whitespace trimmed — instead of the
 * native rectangular SpanStyle background.
 */
@Composable
fun MemoTableCellText(
    content: String,
    cell: ASTNode,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    annotatorSettings: AnnotatorSettings = annotatorSettings(),
) {
    val text = buildAnnotatedString {
        pushStyle(style.toSpanStyle())
        buildMarkdownAnnotatedString(content = content, node = cell, annotatorSettings = annotatorSettings)
        pop()
    }

    val transformer = LocalImageTransformer.current
    val userInlineContent = LocalMarkdownInlineContent.current.inlineContent
    val inlineImageWidth = LocalImageWidth.current
    val density = LocalDensity.current
    val containerSize = remember { mutableStateOf(Size.Unspecified) }

    val imageTags = remember(text) {
        text.getStringAnnotations(0, text.length)
            .map { it.item }
            .filter { it.startsWith("${MARKDOWN_TAG_IMAGE_URL}_") }
            .distinct()
    }
    val inlineContent = userInlineContent + imageTags.associateWith { tag ->
        val url = tag.removePrefix("${MARKDOWN_TAG_IMAGE_URL}_")
        val config = transformer.placeholderConfig(
            link = url,
            density = density,
            containerSize = containerSize.value,
            imageWidth = inlineImageWidth,
            imageSize = Size.Unspecified,
        )
        InlineTextContent(
            placeholder = Placeholder(
                width = with(density) { config.size.width.dp.toSp() },
                height = with(density) { config.size.height.dp.toSp() },
                placeholderVerticalAlign = config.verticalAlign,
            )
        ) {
            MarkdownInlineImage(link = url, node = cell)
        }
    }

    val extendedSpans: ExtendedSpans? = LocalMarkdownExtendedSpans.current.extendedSpans?.invoke()
    val baseColor = LocalMarkdownColors.current.text
    val extendedText = if (extendedSpans != null) {
        remember(text) { extendedSpans.extend(text) }
    } else {
        text
    }

    MarkdownBasicText(
        text = extendedText,
        modifier = Modifier
            .onPlaced { coords ->
                if (!coords.isAttached) return@onPlaced
                coords.parentLayoutCoordinates?.also { containerSize.value = it.size.toSize() }
            }
            .let { if (extendedSpans != null) it.drawBehind(extendedSpans) else it },
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = inlineContent,
        onTextLayout = { result -> extendedSpans?.onTextLayout(result, baseColor) },
    )
}
