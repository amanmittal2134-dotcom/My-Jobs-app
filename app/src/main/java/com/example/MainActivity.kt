package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.security.configureAppCheck
import com.example.ui.RelayDeskApp

class MainActivity : ComponentActivity() {

    private val pendingZohoAuthCode = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        extractZohoCodeFromIntent(intent)
        enableEdgeToEdge()

        setContent {
            RelayDeskApp(
                pendingZohoAuthCode = pendingZohoAuthCode.value,
                onZohoCodeConsumed = { pendingZohoAuthCode.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractZohoCodeFromIntent(intent)
    }

    private fun extractZohoCodeFromIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "relaydesk" && data.host == "zoho-callback") {
            val code = data.getQueryParameter("code")
            val error = data.getQueryParameter("error")
            if (!code.isNullOrBlank() || !error.isNullOrBlank()) {
                pendingZohoAuthCode.value = data.toString()
            }
        }
    }
}
