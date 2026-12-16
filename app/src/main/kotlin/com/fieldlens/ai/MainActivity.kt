/**
 * ── FieldLens AI · App entry point ──
 *
 * WHAT: Hosts the Compose UI. In Week 01 it shows the Hardware Lab directly; a simple
 *       lab picker / navigation is added once there is more than one lab (Week 02).
 *
 * 📘 LEARN: `enableEdgeToEdge()` is the default on targetSdk 35+; Scaffold insets
 * handle the status/navigation bars for us.
 *
 * REFERENCES: [R32] Compose basics — https://developer.android.com/develop/ui/compose/documentation
 */
package com.fieldlens.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.fieldlens.ai.hardwarelab.HardwareLabScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                HardwareLabScreen()
            }
        }
    }
}
