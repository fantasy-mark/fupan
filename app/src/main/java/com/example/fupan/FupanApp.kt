package com.example.fupan

import android.app.Application
import com.example.fupan.di.AppContainer

class FupanApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
