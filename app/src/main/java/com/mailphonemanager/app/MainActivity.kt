package com.mailphonemanager.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.MpmApp
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = (application as MpmApplication).container
        enableEdgeToEdge()
        setContent { MpmApp(container) }
        lifecycleScope.launch {
            // Renova silenciosamente os tokens OAuth enquanto o app está em primeiro plano.
            runCatching { container.authManager.refreshAll(this@MainActivity) }
            if (container.database.mailAccountDao().getAll().isNotEmpty()) {
                container.syncScheduler.syncNow()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.appLock.onAppForegrounded()
    }

    override fun onStop() {
        container.appLock.onAppBackgrounded()
        super.onStop()
    }
}
