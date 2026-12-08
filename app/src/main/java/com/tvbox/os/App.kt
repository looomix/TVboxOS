package com.tvbox.os

import android.app.Application
import android.content.Context
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Store.init(this)
        Repo.init(this)
    }

    companion object {
        lateinit var instance: App
            private set

        val context: Context get() = instance.applicationContext
    }
}
