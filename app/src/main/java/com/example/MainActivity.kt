package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import android.net.Uri
import com.example.data.InviteLinkConfig
import com.example.ui.TripMateApp
import com.example.ui.TripMateViewModel

class MainActivity : ComponentActivity() {
    private val tripMateViewModel: TripMateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)
        setContent {
            TripMateApp(viewModel = tripMateViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase()
        val host = data.host?.lowercase()
        val path = data.path.orEmpty()
        val verifiedHost = InviteLinkConfig.VERIFIED_WEB_BASE_URL?.let { Uri.parse(it).host?.lowercase() }
        val isTripMateScheme = scheme == InviteLinkConfig.DEEP_LINK_SCHEME && host == InviteLinkConfig.DEEP_LINK_HOST
        val isVerifiedHttps = scheme == "https" && verifiedHost != null && host == verifiedHost && path.startsWith("/join")
        val isLegacyHttps = scheme == "https" && host == InviteLinkConfig.LEGACY_UNVERIFIED_WEB_HOST && path.startsWith("/join")
        if (isTripMateScheme || isVerifiedHttps || isLegacyHttps) {
            tripMateViewModel.openInviteLinkOrCode(data.toString())
        }
    }
}
