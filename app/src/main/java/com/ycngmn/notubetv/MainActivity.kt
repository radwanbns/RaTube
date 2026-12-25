package com.ycngmn.notubetv

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.ycngmn.notubetv.ui.screens.YoutubeWV
import com.ycngmn.notubetv.ui.theme.NoTubeTVTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferences = getSharedPreferences("ratube_settings", MODE_PRIVATE)
        val deviceIsTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val savedTvMode = preferences.getBoolean("smart_tv_mode", false)

        setContent {
            NoTubeTVTheme {
                val forceTvMode = remember { mutableStateOf(savedTvMode) }
                Box(modifier = Modifier.fillMaxSize()) {
                    YoutubeWV(forceTvMode = forceTvMode.value)
                    if (!deviceIsTv) {
                        TextButton(
                            modifier = Modifier.align(Alignment.TopEnd),
                            onClick = {
                                val enabled = !forceTvMode.value
                                forceTvMode.value = enabled
                                preferences.edit().putBoolean("smart_tv_mode", enabled).apply()
                            }
                        ) {
                            Text(if (forceTvMode.value) "Smart TV: ON" else "Smart TV: OFF")
                        }
                    }
                }
            }
        }
    }
}
