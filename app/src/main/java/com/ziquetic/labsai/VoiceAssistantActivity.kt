package com.ziquetic.labsai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceAssistantActivity : ComponentActivity() {
    private val modelStore by lazy { OfflineModelStore(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var modelName by remember { mutableStateOf(modelStore.installedModel()?.name) }
            var modelBytes by remember { mutableStateOf(modelStore.installedModel()?.length() ?: 0L) }
            var status by remember {
                mutableStateOf(
                    if (modelName == null) "Import the Gemma GGUF file to prepare Labs AI."
                    else "Model file imported. Local inference runtime is the next integration step."
                )
            }
            var importing by remember { mutableStateOf(false) }

            val picker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    importing = true
                    status = "Importing model into private app storage…"
                    lifecycleScope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                modelStore.importModel(uri, contentResolver)
                            }
                            modelName = file.name
                            modelBytes = file.length()
                            status = "Model imported. Inference runtime is not connected yet."
                        } catch (error: Exception) {
                            status = error.message ?: "Could not import this GGUF file."
                        } finally {
                            importing = false
                        }
                    }
                }
            }

            VoiceAssistantScreen(
                modelName = modelName,
                modelBytes = modelBytes,
                status = status,
                importing = importing,
                onBack = { finish() },
                onImportModel = { picker.launch(arrayOf("*/*")) }
            )
        }
    }
}
