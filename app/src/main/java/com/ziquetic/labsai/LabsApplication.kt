package com.ziquetic.labsai

import android.app.Application
import com.ziquetic.labsai.data.AppSettings
import com.ziquetic.labsai.data.ChatStore
import com.ziquetic.labsai.data.ModelStore

class LabsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        ChatStore.init(this)
        ModelStore.init(this)
    }
}
