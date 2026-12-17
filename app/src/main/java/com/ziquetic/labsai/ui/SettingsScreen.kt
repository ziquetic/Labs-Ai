package com.ziquetic.labsai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziquetic.labsai.BuildConfig
import com.ziquetic.labsai.ChatViewModel
import com.ziquetic.labsai.ai.ImageGen
import com.ziquetic.labsai.data.AppSettings
import com.ziquetic.labsai.data.Processor

@Composable
fun SettingsScreen(vm: ChatViewModel, onBack: () -> Unit) {
    val s by AppSettings.state.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var promptDraft by remember(s.systemPrompt) { mutableStateOf(s.systemPrompt) }
    var tokenDraft by remember(s.imageToken) { mutableStateOf(s.imageToken) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        ScreenHeader("Settings", onBack)

        SectionTitle("Chat (Lab Mini)")
        Label("Processor")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Processor.entries.forEach { p ->
                FilterChip(
                    selected = s.processor == p,
                    onClick = {
                        if (s.processor != p) {
                            vm.unloadModel()
                            AppSettings.update { it.copy(processor = p) }
                        }
                    },
                    label = { Text(p.label) },
                    colors = chipColors()
                )
            }
        }
        Hint("Auto pehle GPU try karta hai (tez aur kam RAM), na chale to CPU. Badalne par model dobara load hoga.")

        Spacer(Modifier.height(18.dp))
        Label("Creativity: ${"%.1f".format(s.temperature)}")
        Slider(
            value = s.temperature,
            onValueChange = { v -> AppSettings.update { it.copy(temperature = (Math.round(v * 10) / 10f)) } },
            valueRange = 0.1f..1.5f,
            colors = SliderDefaults.colors(thumbColor = White, activeTrackColor = White, inactiveTrackColor = Line)
        )
        Hint("Kam = seedha aur pakka jawab, zyada = creative.")

        Spacer(Modifier.height(18.dp))
        Label("System prompt")
        OutlinedTextField(
            value = promptDraft,
            onValueChange = { promptDraft = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { AppSettings.update { it.copy(systemPrompt = promptDraft.trim().ifBlank { AppSettings.DEFAULT_SYSTEM_PROMPT }) } }) {
                Text("Save", color = White)
            }
            TextButton(onClick = {
                promptDraft = AppSettings.DEFAULT_SYSTEM_PROMPT
                AppSettings.update { it.copy(systemPrompt = AppSettings.DEFAULT_SYSTEM_PROMPT) }
            }) { Text("Reset", color = Muted) }
        }

        Spacer(Modifier.height(22.dp))
        SectionTitle("Images (Lab Images)")
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Instruction samajhne me Lab Mini ki madad")
                Hint("Hindi/Hinglish likhne par Lab Mini use English prompt me badalta hai, tab image tumhare kehne jaisi banti hai. Lab Mini downloaded hona chahiye.")
            }
            Switch(
                checked = s.enhancePrompt,
                onCheckedChange = { on -> AppSettings.update { it.copy(enhancePrompt = on) } },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Black, checkedTrackColor = White,
                    uncheckedThumbColor = Muted, uncheckedTrackColor = Line
                )
            )
        }
        Spacer(Modifier.height(14.dp))
        Label("Image model (sirf naya image banane ke liye)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ImageGen.models.forEach { (id, name) ->
                FilterChip(
                    selected = s.imageModel == id,
                    onClick = { AppSettings.update { it.copy(imageModel = id) } },
                    label = { Text(name) },
                    colors = chipColors()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Label("Pollinations API token (optional)")
        OutlinedTextField(
            value = tokenDraft,
            onValueChange = { tokenDraft = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        TextButton(onClick = { AppSettings.update { it.copy(imageToken = tokenDraft.trim()) } }) { Text("Save token", color = White) }
        Hint("Optional. Free account (enter.pollinations.ai) ka token daalne par limit/wait kam ho sakta hai aur photo edit ke aur models khulte hain.")

        Spacer(Modifier.height(22.dp))
        SectionTitle("Data")
        TextButton(onClick = { confirmClear = true }) { Text("Saari chats delete karo", color = ErrorRed) }

        Spacer(Modifier.height(22.dp))
        SectionTitle("About")
        Text("Labs AI v${BuildConfig.VERSION_NAME}", color = White, fontSize = 14.sp)
        Text("by ZIQUETIC · Gemma 4 on-device", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(30.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Panel,
            title = { Text("Saari chats delete karein?", color = White) },
            text = { Text("Ye wapas nahi aayengi. Generated images gallery me bachi rahengi.", color = Muted) },
            confirmButton = {
                TextButton(onClick = { vm.clearAllChats(); confirmClear = false }) { Text("Delete", color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = White) } }
        )
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = White,
    selectedLabelColor = Black,
    containerColor = SoftPanel,
    labelColor = White
)

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun Label(text: String) {
    Text(text, color = White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
}
