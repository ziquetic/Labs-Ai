package com.ziquetic.labsai.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class LabModel(val title: String, val subtitle: String) {
    MINI("Lab Mini", "Gemma 4 E2B · on-device"),
    IMAGES("Lab Images", "Image banao + apni photo edit karo · free online")
}

enum class Processor(val label: String) {
    AUTO("Auto"),
    GPU("GPU"),
    CPU("CPU")
}

data class SettingsValues(
    val systemPrompt: String = AppSettings.DEFAULT_SYSTEM_PROMPT,
    val temperature: Float = 0.8f,
    val processor: Processor = Processor.AUTO,
    val imageModel: String = "flux",
    val imageToken: String = "",
    /** Let Lab Mini (Gemma) rewrite Hindi/Hinglish image requests as a clear English prompt. */
    val enhancePrompt: Boolean = true,
    val selectedModel: LabModel = LabModel.MINI
)

object AppSettings {
    const val DEFAULT_SYSTEM_PROMPT =
        "You are Labs, a friendly and smart AI assistant made by ZIQUETIC. " +
            "Always reply in the same language and script the user writes in: " +
            "Hindi (Devanagari), English, or Hinglish (Hindi written in Roman letters). " +
            "Be clear and helpful, keep answers concise unless the user asks for detail, " +
            "and use markdown for code and lists."

    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(SettingsValues())
    val state: StateFlow<SettingsValues> = _state

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("labs_settings", Context.MODE_PRIVATE)
        _state.value = SettingsValues(
            systemPrompt = prefs.getString("system_prompt", null) ?: DEFAULT_SYSTEM_PROMPT,
            temperature = prefs.getFloat("temperature", 0.8f),
            processor = runCatching { Processor.valueOf(prefs.getString("processor", "AUTO")!!) }
                .getOrDefault(Processor.AUTO),
            imageModel = prefs.getString("image_model", "flux") ?: "flux",
            imageToken = prefs.getString("image_token", "") ?: "",
            enhancePrompt = prefs.getBoolean("enhance_prompt", true),
            selectedModel = runCatching { LabModel.valueOf(prefs.getString("selected_model", "MINI")!!) }
                .getOrDefault(LabModel.MINI)
        )
    }

    fun update(block: (SettingsValues) -> SettingsValues) {
        val v = block(_state.value)
        _state.value = v
        prefs.edit()
            .putString("system_prompt", v.systemPrompt)
            .putFloat("temperature", v.temperature)
            .putString("processor", v.processor.name)
            .putString("image_model", v.imageModel)
            .putString("image_token", v.imageToken)
            .putBoolean("enhance_prompt", v.enhancePrompt)
            .putString("selected_model", v.selectedModel.name)
            .apply()
    }
}
