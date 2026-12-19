package com.dannylombardo.gpstracker.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.tracking.CrashAlert
import com.dannylombardo.gpstracker.tracking.CrashMessage
import com.dannylombardo.gpstracker.ui.theme.AppTheme
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * The full-screen crash countdown, shown over the lock screen. "I'm OK" stops it. When it
 * runs out, the phone's own message (or dial) screen opens for the chosen contact; the user
 * sends it. Calling 911 is only ever a button the user presses, and it opens the dial screen.
 */
class CrashAlertActivity : ComponentActivity() {
    private var contactScreenOpened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            AppTheme {
                val state by CrashAlert.state.collectAsStateWithLifecycle()
                LaunchedEffect(state) {
                    when (val s = state) {
                        CrashAlert.State.Idle -> finish()
                        is CrashAlert.State.Expired -> if (!contactScreenOpened && !s.isTest) {
                            contactScreenOpened = true
                            open(CrashAlert.contactIntent(this@CrashAlertActivity, s.latitude, s.longitude))
                        }
                        is CrashAlert.State.Counting -> Unit
                    }
                }
                CrashAlertScreen(
                    state = state,
                    contactName = CrashAlert.settings(this).contactName.ifBlank { "your contact" },
                    onOk = { CrashAlert.dismiss(this) },
                    onMessage = { lat, lon -> open(CrashAlert.messageIntent(this, lat, lon)) },
                    onCallContact = { CrashAlert.settings(this).number?.let { open(CrashAlert.dialIntent(it)) } },
                    onCall911 = { open(CrashAlert.dialIntent("911")) },
                    onMap = { lat, lon -> open(Intent(Intent.ACTION_VIEW, Uri.parse(CrashMessage.mapsLink(lat, lon)))) },
                )
            }
        }
    }

    private fun open(intent: Intent?) {
        if (intent == null) return
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No app on this phone can do that", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun CrashAlertScreen(
    state: CrashAlert.State,
    contactName: String,
    onOk: () -> Unit,
    onMessage: (Double?, Double?) -> Unit,
    onCallContact: () -> Unit,
    onCall911: () -> Unit,
    onMap: (Double, Double) -> Unit,
) {
    val counting = state as? CrashAlert.State.Counting
    val expired = state as? CrashAlert.State.Expired
    val latitude = counting?.latitude ?: expired?.latitude
    val longitude = counting?.longitude ?: expired?.longitude
    val isTest = counting?.isTest ?: expired?.isTest ?: false
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (isTest) "This is a test" else "Were you in a crash?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.apple.red,
            textAlign = TextAlign.Center,
        )
        if (counting != null) {
            Text("${counting.secondsLeft}", style = MaterialTheme.typography.displayLarge)
            Text(
                "When this reaches zero, a message to $contactName opens for you to send. Driven doesn't send anything or call anyone by itself.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                if (isTest) "In a real alert, the message to $contactName would open now." else "Nothing has been sent. Use the buttons below to reach $contactName.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        PrimaryButton("I'm OK", onClick = onOk, modifier = Modifier.fillMaxWidth())
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Last known location", style = MaterialTheme.typography.titleMedium)
                if (latitude != null && longitude != null) {
                    Text(CrashMessage.coordinates(latitude, longitude), style = MaterialTheme.typography.headlineSmall)
                    TintedButton("Show on a map", onClick = { onMap(latitude, longitude) }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text("Not known", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!isTest) {
            TintedButton("Message $contactName", onClick = { onMessage(latitude, longitude) }, modifier = Modifier.fillMaxWidth())
            TintedButton("Call $contactName", onClick = onCallContact, modifier = Modifier.fillMaxWidth())
            TintedButton("Call 911 (opens the dial screen)", onClick = onCall911, modifier = Modifier.fillMaxWidth())
        }
        Text(
            "Crash alert is a helper, not an emergency service. It can miss crashes and can go off by mistake. If you need help, call 911 yourself.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
