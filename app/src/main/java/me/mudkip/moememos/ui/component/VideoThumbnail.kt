package me.mudkip.moememos.ui.component

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skydoves.sandwich.ApiResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.mudkip.moememos.MoeMemosFileProvider
import me.mudkip.moememos.R
import me.mudkip.moememos.data.local.entity.ResourceEntity
import me.mudkip.moememos.data.model.ResourceRepresentable
import me.mudkip.moememos.util.mediaAuthHeaders
import me.mudkip.moememos.viewmodel.LocalMemos
import me.mudkip.moememos.viewmodel.LocalUserState
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import kotlin.math.max
import kotlin.math.min

private const val VideoThumbnailSize = 512
private val videoFrameCache = LruCache<String, Bitmap>(64)

@Composable
fun VideoThumbnail(
    resource: ResourceRepresentable,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    downloadProgress: Float? = null,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val memosViewModel = LocalMemos.current
    val userState = LocalUserState.current
    val okHttpClient = userState.okHttpClient
    val account by userState.currentAccount.collectAsStateWithLifecycle()
    val cacheKey = resource.localUri ?: resource.uri
    val authHeaders = remember(account, cacheKey) { mediaAuthHeaders(account, resource.uri) }
    var frame by remember(cacheKey) { mutableStateOf(videoFrameCache.get(cacheKey)) }

    LaunchedEffect(cacheKey, authHeaders) {
        if (frame != null) {
            return@LaunchedEffect
        }
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                loadVideoFrame(context, resource, okHttpClient, authHeaders) { identifier, uri ->
                    if (memosViewModel.cacheResourceFile(identifier, uri) is ApiResponse.Success) {
                        memosViewModel.getResourceById(identifier)
                    } else {
                        null
                    }
                }
            }
        }.getOrNull()
        if (loaded != null) {
            videoFrameCache.put(cacheKey, loaded)
            frame = loaded
        }
    }

    Box(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = frame
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
            )
            if (downloadProgress != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                    Text(
                        text = "${(downloadProgress * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 2.dp)
                    )
                }
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Resolves the video to a local file (downloading it through OkHttp when the
 * server requires auth) and hands it to an external player via ACTION_VIEW.
 */
suspend fun openVideoResource(
    context: Context,
    resource: ResourceRepresentable,
    okHttpClient: OkHttpClient,
    onProgress: ((Float) -> Unit)? = null,
    cacheCanonical: suspend (resourceIdentifier: String, downloadedUri: Uri) -> ResourceEntity?
) {
    try {
        val mimeType = resolveMimeType(resource)
        // OkHttp already attaches the auth token via the account client's
        // interceptor; no manual headers needed here.
        val file = resolveAttachmentFile(
            context,
            resource,
            okHttpClient,
            onProgress = onProgress,
            cacheCanonical = cacheCanonical
        )
        val viewUri = file?.let {
            MoeMemosFileProvider.getFileUri(context, it, resource.filename)
        } ?: run {
            val local = (resource.localUri ?: resource.uri).toUri()
            when (local.scheme) {
                "content" -> local
                "file" -> local.path?.let { path ->
                    File(path).takeIf { it.exists() }
                        ?.let { MoeMemosFileProvider.getFileUri(context, it, resource.filename) }
                }
                else -> null
            }
        }

        if (viewUri == null) {
            Toast.makeText(context, R.string.failed_to_open_attachment, Toast.LENGTH_SHORT).show()
            return
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(viewUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, viewUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(context.contentResolver, resource.filename, viewUri)
            }
            try {
                context.startActivity(Intent.createChooser(shareIntent, null))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.failed_to_open_attachment, Toast.LENGTH_SHORT).show()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.d(e)
        val message = e.message?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.failed_to_open_attachment)
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

private suspend fun loadVideoFrame(
    context: Context,
    resource: ResourceRepresentable,
    okHttpClient: OkHttpClient,
    authHeaders: Map<String, String>,
    cacheCanonical: suspend (resourceIdentifier: String, downloadedUri: Uri) -> ResourceEntity?
): Bitmap? {
    val local = (resource.localUri ?: resource.uri).toUri()
    return when (local.scheme) {
        "file" -> {
            val path = local.path ?: return null
            extractVideoFrame { it.setDataSource(path) }
        }
        "content" -> extractVideoFrame { it.setDataSource(context, local) }
        "http", "https" -> {
            // Stream only the needed range through MediaMetadataRetriever instead
            // of downloading the whole file; fall back to the cached download.
            extractVideoFrame { it.setDataSource(local.toString(), authHeaders) }?.let { return it }
            val file = resolveAttachmentFile(context, resource, okHttpClient, cacheCanonical = cacheCanonical)
                ?: return null
            extractVideoFrame { it.setDataSource(file.absolutePath) }
        }
        else -> null
    }
}

private fun extractVideoFrame(setup: (MediaMetadataRetriever) -> Unit): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        setup(retriever)
        retriever.extractThumbnailFrame()
    } catch (e: Exception) {
        Timber.d(e)
        null
    } finally {
        retriever.release()
    }
}

private fun MediaMetadataRetriever.extractThumbnailFrame(): Bitmap? {
    val durationUs = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        ?.toLongOrNull()
        ?.times(1000)
        ?: 0L
    val timeUs = if (durationUs > 0) minOf(1_000_000L, durationUs / 10) else 0L
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        return getScaledFrameAtTime(
            timeUs,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            VideoThumbnailSize,
            VideoThumbnailSize
        )
    }
    val raw = getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
    val scale = min(1f, VideoThumbnailSize.toFloat() / max(raw.width, raw.height))
    if (scale >= 1f) {
        return raw
    }
    return Bitmap.createScaledBitmap(
        raw,
        (raw.width * scale).toInt().coerceAtLeast(1),
        (raw.height * scale).toInt().coerceAtLeast(1),
        true
    )
}
