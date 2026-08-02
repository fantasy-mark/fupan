package com.example.fupan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.fupan.ui.FupanNavHost
import com.example.fupan.ui.theme.FupanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingBackupJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FupanTheme {
                FupanNavHost()
            }
        }
    }

    /**
     * 退到后台时若脏则触发备份（design D2 / 任务 4.1）。
     * 用 lifecycleScope 而不是 GlobalScope —— 进程可能随 Activity 销毁而终止，
     * 备份若是 lifecycleScope 协程也只在该 Activity 存活期间有效。
     * 1 秒延迟避免「切走立即切回」时做无用功（任务 4.2）。
     */
    override fun onStop() {
        super.onStop()
        val app = applicationContext as FupanApp
        val monitor = app.container.backupMonitor
        if (monitor.isDirty()) {
            pendingBackupJob?.cancel()
            pendingBackupJob = lifecycleScope.launch(Dispatchers.IO) {
                delay(1000)
                if (monitor.isDirty()) {
                    runCatching { app.container.backupManager.backup() }
                        .onSuccess { monitor.markClean() }
                        .onFailure { android.util.Log.w("MainActivity", "备份失败", it) }
                }
            }
        }
    }
}
