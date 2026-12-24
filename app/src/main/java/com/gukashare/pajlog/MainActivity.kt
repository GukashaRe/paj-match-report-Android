package com.gukashare.pajlog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gukashare.pajlog.data.AppController
import com.gukashare.pajlog.data.AppSettingsStore
import com.gukashare.pajlog.data.UpdateCenter
import com.gukashare.pajlog.ui.App
import com.gukashare.pajlog.ui.PajLogTheme

class MainActivity : ComponentActivity() {
    private lateinit var controller: AppController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppSettingsStore.init(application)
        UpdateCenter.init(application)
        controller = AppController(application)
        setContent {
            PajLogTheme {
                App(controller)
            }
        }
        controller.attach()
    }

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized) controller.refreshStatus()
    }

    override fun onDestroy() {
        if (::controller.isInitialized) controller.detach()
        super.onDestroy()
    }
}
