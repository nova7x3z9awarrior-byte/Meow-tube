package com.example.data.auth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class DeviceCodeSignInActivity : ComponentActivity() {
    private val auth by lazy { DeviceCodeAuthManager.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by auth.state.collectAsState()
            val clipboard = LocalClipboardManager.current
            LaunchedEffect(Unit) {
                runCatching {
                    val code = auth.requestCode()
                    launch { auth.waitForApproval(code); finish() }
                }
            }
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Sign in to YouTube", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Open the activation page, enter the code below, and approve access. This screen will complete sign-in automatically.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(24.dp))
                        if (state.userCode != null) {
                            Text(state.userCode.orEmpty(), style = MaterialTheme.typography.headlineLarge)
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(state.userCode.orEmpty())) }) {
                                Text("Copy code")
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.verificationUrl))) }
                            }) { Text("Open YouTube activation page") }
                            Spacer(Modifier.height(16.dp))
                            CircularProgressIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text("Waiting for approval…", style = MaterialTheme.typography.bodySmall)
                        } else if (state.isLoading) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("Connecting to YouTube…")
                        }
                        state.error?.let { message ->
                            Spacer(Modifier.height(16.dp))
                            Text(message, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                lifecycleScope.launch {
                                    runCatching {
                                        val code = auth.requestCode()
                                        launch { auth.waitForApproval(code); finish() }
                                    }
                                }
                            }) { Text("Try again") }
                        }
                        Spacer(Modifier.height(24.dp))
                        OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}
