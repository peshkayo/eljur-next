package dev.eljurx.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private var destination by mutableStateOf<AppDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        destination = if (savedInstanceState == null) AppDestination.from(this, intent)
            else AppDestination.entries.firstOrNull { it.route == savedInstanceState.getString("destination") }
        enableEdgeToEdge()
        setContent { MainActivityContent(destination) { destination = null } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        destination = AppDestination.from(this, intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("destination", destination?.route)
        super.onSaveInstanceState(outState)
    }
}
