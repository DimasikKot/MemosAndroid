package me.mudkip.moememos.ui.media

import android.content.Context
import android.widget.MediaController
import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.mudkip.moememos.R
import me.mudkip.moememos.ext.string
import me.mudkip.moememos.ui.theme.MoeMemosTheme
import me.mudkip.moememos.util.AppLanguage
import me.mudkip.moememos.util.mediaAuthHeaders
import me.mudkip.moememos.viewmodel.UserStateViewModel

@AndroidEntryPoint
class VideoViewerActivity : ComponentActivity() {

    private val userStateViewModel: UserStateViewModel by viewModels()

    companion object {
        const val EXTRA_VIDEO_URL = "video_url"
        const val EXTRA_MIME_TYPE = "mime_type"
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val videoUrl = intent.getStringExtra(EXTRA_VIDEO_URL)
        if (videoUrl.isNullOrEmpty()) {
            finish()
            return
        }
        lifecycleScope.launch {
            val account = userStateViewModel.currentAccount.first()
            val headers = mediaAuthHeaders(account, videoUrl)
            setContent {
                MoeMemosTheme(darkTheme = true, dynamicColor = false) {
                    VideoViewerScreen(
                        videoUrl = videoUrl,
                        authHeaders = headers,
                        onClose = { finish() }
                    )
                }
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
) {
    var prepared by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    keepScreenOn = true
                    setVideoURI(Uri.parse(videoUrl), authHeaders)
                    setOnPreparedListener {
                        start()
                        prepared = true
                    }
                    setOnErrorListener { _, _, _ ->
                        failed = true
                        true
                    }
                    setOnClickListener {
                        val controller = mediaController
                        if (controller?.isShowing == true) controller.hide() else controller?.show()
                    }
                    mediaController = MediaController(ctx)
                }
            }
        )

        if (!prepared && !failed) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
        }

        if (failed) {
            Text(
                text = R.string.failed_to_open_attachment.string,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center)
            )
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
