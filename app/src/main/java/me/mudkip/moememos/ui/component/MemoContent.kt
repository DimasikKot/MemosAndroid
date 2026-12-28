package me.mudkip.moememos.ui.component

import android.content.Intent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.skydoves.sandwich.ApiResponse
import kotlinx.coroutines.launch
import me.mudkip.moememos.R
import me.mudkip.moememos.data.local.entity.ResourceEntity
import me.mudkip.moememos.data.model.MemoRepresentable
import me.mudkip.moememos.ext.navigateSingleTop
import me.mudkip.moememos.ext.string
import me.mudkip.moememos.ui.page.common.AppRoute
import me.mudkip.moememos.ui.page.common.LocalRootNavBackStack
import me.mudkip.moememos.ui.media.MediaViewerActivity
import me.mudkip.moememos.util.extractPreviewContent
import me.mudkip.moememos.viewmodel.LocalMemos
import me.mudkip.moememos.viewmodel.LocalUserState
import kotlin.math.ceil

@Composable
fun MemoContent(
    memo: MemoRepresentable,
    previewMode: Boolean = false,
    checkboxChange: (checked: Boolean, startOffset: Int, endOffset: Int) -> Unit = { _, _, _ -> },
    onViewMore: (() -> Unit)? = null,
    selectable: Boolean = false,
    onTagClick: ((String) -> Unit)? = null
) {
    val rootBackStack = LocalRootNavBackStack.current
    val (text, previewed) = remember(memo.content, previewMode) {
        if (previewMode) {
            extractPreviewContent(markdownText = memo.content)
        } else {
            Pair(memo.content, false)
        }
    }
    val handleTagClick = remember(rootBackStack, onTagClick) {
        onTagClick ?: { tag ->
            rootBackStack.navigateSingleTop(AppRoute.Tag(tag))
        }
    }

    Column(
        modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 10.dp)
    ) {
        Markdown(
            text,
            imageBaseUrl = LocalUserState.current.host,
            checkboxChange = checkboxChange,
            selectable = selectable,
            onTagClick = handleTagClick
        )

        MemoResourceContent(memo)
        memo.location?.let { MemoLocationRow(it) }

        if (previewed && onViewMore != null) {
            Row {
                Text(
                    text = R.string.view_more.string,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier.clickable(onClick = onViewMore)
                )
            }
        }
    }
}

@Composable
fun MemoResourceContent(memo: MemoRepresentable) {
    val cols = 3
    val context = LocalContext.current
    val memosViewModel = LocalMemos.current
    val userState = LocalUserState.current
    val okHttpClient = userState.okHttpClient
    val scope = rememberCoroutineScope()
    val videoDownloads = remember { mutableStateMapOf<String, Float?>() }
    val mediaList = remember(memo.resources) {
        memo.resources.filter {
            val mimeType = resolveMimeType(it)
            mimeType.startsWith("image/") || mimeType.startsWith("video/")
        }
    }
    val imageList = remember(mediaList) {
        mediaList.filter { resolveMimeType(it).startsWith("image/") }
    }
    val imageIndexByKey = remember(imageList) {
        imageList.mapIndexed { index, resource ->
            ((resource as? ResourceEntity)?.identifier ?: resource.uri) to index
        }.toMap()
    }
    val imageUrls = remember(imageList) {
        imageList.map { resource -> resource.localUri ?: resource.uri }
    }
    if (mediaList.isNotEmpty()) {
        val rows = ceil(mediaList.size.toFloat() / cols).toInt()
        for (rowIndex in 0 until rows) {
            Row {
                for (colIndex in 0 until cols) {
                    val index = rowIndex * cols + colIndex
                    if (index < mediaList.size) {
                        val resource = mediaList[index]
                        val itemModifier = Modifier
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(4.dp))
                        Box(modifier = Modifier.fillMaxWidth(1f / (cols - colIndex))) {
                            if (resolveMimeType(resource).startsWith("video/")) {
                                val videoKey = (resource as? ResourceEntity)?.identifier ?: resource.uri
                                VideoThumbnail(
                                    resource = resource,
                                    modifier = itemModifier,
                                    isLoading = videoDownloads.containsKey(videoKey),
                                    downloadProgress = videoDownloads[videoKey],
                                    onClick = {
                                        if (!videoDownloads.containsKey(videoKey)) {
                                            videoDownloads[videoKey] = null
                                            scope.launch {
                                                try {
                                                    openVideoResource(
                                                        context,
                                                        resource,
                                                        okHttpClient,
                                                        onProgress = { videoDownloads[videoKey] = it }
                                                    ) { identifier, uri ->
                                                        if (memosViewModel.cacheResourceFile(identifier, uri) is ApiResponse.Success) {
                                                            memosViewModel.getResourceById(identifier)
                                                        } else {
                                                            null
                                                        }
                                                    }
                                                } finally {
                                                    videoDownloads.remove(videoKey)
                                                }
                                            }
                                        }
                                    }
                                )
                            } else {
                                MemoImage(
                                    url = resource.localUri ?: resource.uri,
                                    modifier = itemModifier,
                                    resourceIdentifier = (resource as? ResourceEntity)?.identifier,
                                    onClick = {
                                        val imageIndex = imageIndexByKey[
                                            (resource as? ResourceEntity)?.identifier ?: resource.uri
                                        ] ?: 0
                                        context.startActivity(
                                            Intent(context, MediaViewerActivity::class.java).apply {
                                                putExtra(MediaViewerActivity.EXTRA_IMAGE_URLS, imageUrls.toTypedArray())
                                                putExtra(MediaViewerActivity.EXTRA_INITIAL_INDEX, imageIndex)
                                                putExtra(MediaViewerActivity.EXTRA_CAPTION, memo.content)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.fillMaxWidth(1f / cols))
                    }
                }
            }
        }
    }
    memo.resources.filterNot { resource ->
        val mimeType = resolveMimeType(resource)
        mimeType.startsWith("image/") || mimeType.startsWith("video/")
    }.forEach { resource ->
        Attachment(resource)
    }
}
