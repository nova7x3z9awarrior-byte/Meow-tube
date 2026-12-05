package com.example

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import com.example.ui.NewTubeApp
import com.example.ui.NewTubeViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: NewTubeViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            NewTubeApp(
                viewModel = viewModel,
                widthSizeClass = windowSizeClass.widthSizeClass,
                onEnterPip = { enterPipIfSupported() },
                onGoogleSignIn = { viewModel.signInWithGoogle(this) },
                onGoogleSignOut = { viewModel.signOutFromGoogle(this) }
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val pState = viewModel.playerState.value
        val settings = viewModel.settings.value
        if (settings.autoPip && pState.currentVideo != null && pState.isPlaying) {
            enterPipIfSupported()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setPipMode(isInPictureInPictureMode)
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            viewModel.playerState.value.currentVideo != null
        ) {
            viewModel.expandPlayer()
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}
