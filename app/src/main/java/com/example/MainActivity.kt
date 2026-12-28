package com.example

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.example.core.i18n.AppText
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import androidx.activity.viewModels
import com.example.core.ResumeNotification
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.example.remote.OrientRemote
import com.example.ui.screens.OrientMainScreen
import com.example.ui.theme.OrientPlayerTheme
import com.example.ui.viewmodel.OrientViewModel

class MainActivity : ComponentActivity() {
    private val model: OrientViewModel by viewModels()
    private val remote by lazy { OrientRemote(applicationContext, model) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            if (intent.getBooleanExtra(ResumeNotification.EXTRA_RESUME, false)) model.resumeLast() else model.openLastChannel()
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.watchNotices() } }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.watchUpdates() } }
        setContent {
            val orientViewModel = model
            val themeStyle by orientViewModel.themeStyle.collectAsStateWithLifecycle()

            OrientPlayerTheme(themeStyle = themeStyle) {
                val direction = if (AppText.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    OrientMainScreen(viewModel = orientViewModel, remote = remote)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resumeIfAsked(intent)
    }

    override fun onStart() {
        super.onStart()
        ResumeNotification.clear(this)
        remote.onStart()
    }

    override fun onStop() {
        super.onStop()
        remote.onStop()
        if (!isChangingConfigurations) model.remindToResume()
    }

    private fun resumeIfAsked(intent: Intent) {
        if (intent.getBooleanExtra(ResumeNotification.EXTRA_RESUME, false)) model.resumeLast()
    }
}
