package me.mudkip.moememos.ui.media

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.mudkip.moememos.MoeMemosFileProvider
import me.mudkip.moememos.R
import me.mudkip.moememos.ext.string
import me.mudkip.moememos.ui.theme.MoeMemosTheme
import me.mudkip.moememos.util.AppLanguage
import me.mudkip.moememos.util.mediaAuthHeaders
import me.mudkip.moememos.viewmodel.UserStateViewModel
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class VideoViewerActivity : ComponentActivity() {

    private val userStateViewModel: UserStateViewModel by viewModels()

    @Inject
    lateinit var okHttpClient: OkHttpClient

    companion object {
        const val EXTRA_VIDEO_URL = "video_url"
        const val EXTRA_MIME_TYPE = "mime_type"
        const val EXTRA_FILENAME = "filename"
    }

    private var videoUrl: String? = null
    private var mimeType: String = "video/*"
    private var filename: String = "video"
    private var authHeaders: Map<String, String> = emptyMap()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        videoUrl = intent.getStringExtra(EXTRA_VIDEO_URL)
        if (videoUrl.isNullOrEmpty()) {
            finish()
            return
        }
        mimeType = intent.getStringExtra(EXTRA_MIME_TYPE)?.takeIf { it.isNotBlank() } ?: "video/*"
        filename = intent.getStringExtra(EXTRA_FILENAME)?.takeIf { it.isNotBlank() } ?: "video"
        val url = videoUrl!!
        lifecycleScope.launch {
            val account = userStateViewModel.currentAccount.first()
            authHeaders = mediaAuthHeaders(account, url)
            setContent {
                MoeMemosTheme(darkTheme = true, dynamicColor = false) {
                    VideoViewerScreen(
                        videoUrl = url,
                        authHeaders = authHeaders,
                        onClose = { finish() },
                        onDownloadAndPlay = ::downloadAndPlayExternally
                    )
                }
            }
        }
    }

    /**
     * Fallback for streams MediaPlayer cannot handle (codec, server quirks):
     * downloads the file through OkHttp — which honors the auth headers — and
     * hands it to an external player.
     */
    private suspend fun downloadAndPlayExternally(onProgress: (Float) -> Unit): Boolean {
        val url = videoUrl ?: return false
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).apply {
                    authHeaders.forEach { (name, value) -> header(name, value) }
                }.get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext false
                    }
                    val body = response.body
                    val total = body.contentLength()
                    val dir = File(cacheDir, "image_cache").apply { mkdirs() }
                    val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val target = File(dir, "video_${System.currentTimeMillis()}_$safeName")
                    body.byteStream().use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(256 * 1024)
                            var read: Int
                            var done = 0L
                            while (input.read(buffer).also { read = it } != -1) {
                                output.write(buffer, 0, read)
                                done += read
                                if (total > 0) {
                                    onProgress((done.toFloat() / total).coerceAtMost(1f))
                                }
                            }
                        }
                    }
                    withContext(Dispatchers.Main) { openExternally(target) }
                }
            } catch (e: Exception) {
                Timber.d(e)
                false
            }
        }
    }

    private fun openExternally(file: File): Boolean {
        val uri = MoeMemosFileProvider.getFileUri(this, file, filename)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(viewIntent)
            return true
        } catch (_: ActivityNotFoundException) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(contentResolver, filename, uri)
            }
            return try {
                startActivity(Intent.createChooser(shareIntent, null))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }
}

@Composable
private fun VideoViewerScreen(
    videoUrl: String,
    authHeaders: Map<String, String>,
    onClose: () -> Unit,
    onDownloadAndPlay: suspend (onProgress: (Float) -> Unit) -> Boolean,
) {
    var prepared by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var fallbackAttempted by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onClose)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    keepScreenOn = true
                    setVideoURI(Uri.parse(videoUrl), authHeaders)
                    val controller = MediaController(ctx)
                    setOnPreparedListener {
                        start()
                        prepared = true
                    }
                    setOnErrorListener { _, what, extra ->
                        Timber.w("video playback failed: what=$what extra=$extra url=$videoUrl")
                        if (!fallbackAttempted && videoUrl.startsWith("http")) {
                            fallbackAttempted = true
                            scope.launch {
                                val opened = onDownloadAndPlay { progress ->
                                    downloadProgress = progress
                                }
                                if (!opened) {
                                    downloadProgress = null
                                    failed = true
                                }
                            }
                        } else {
                            failed = true
                        }
                        true
                    }
                    setOnClickListener {
                        if (controller.isShowing) controller.hide() else controller.show()
                    }
                    setMediaController(controller)
                }
            }
        )

        when {
            downloadProgress != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = "${((downloadProgress ?: 0f) * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    LinearProgressIndicator(
                        progress = { downloadProgress ?: 0f },
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .padding(horizontal = 48.dp)
                    )
                }
            }
            !prepared && !failed -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White
                )
            }
            failed -> {
                Text(
                    text = R.string.failed_to_open_attachment.string,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = null,
                tint = Color.White
            )
        }
    }
}
