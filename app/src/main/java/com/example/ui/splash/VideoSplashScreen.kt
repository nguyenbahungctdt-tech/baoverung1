package com.baoverung.app.ui.splash

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.baoverung.app.R
import kotlinx.coroutines.delay

@Composable
fun VideoSplashScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val videoUri = remember {
        Uri.parse("android.resource://${context.packageName}/${R.raw.bvr_intro}")
    }

    var finishedCalled by remember { mutableStateOf(false) }
    val finishOnce: () -> Unit = remember(onFinished) {
        {
            if (!finishedCalled) {
                finishedCalled = true
                onFinished()
            }
        }
    }

    // Tự động chuyển tiếp dự phòng tối đa sau 3.8 giây nếu gặp sự cố giải mã
    LaunchedEffect(Unit) {
        delay(3800L)
        finishOnce()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    setZOrderOnTop(true)
                    setVideoURI(videoUri)
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        start()
                    }
                    setOnCompletionListener {
                        finishOnce()
                    }
                    setOnErrorListener { _, _, _ ->
                        finishOnce()
                        true
                    }
                }
            }
        )
    }
}
