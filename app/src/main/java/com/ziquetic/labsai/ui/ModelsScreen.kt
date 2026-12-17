package com.ziquetic.labsai.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ziquetic.labsai.ChatViewModel
import com.ziquetic.labsai.data.AppSettings
import com.ziquetic.labsai.data.DlState
import com.ziquetic.labsai.data.DownloadService
import com.ziquetic.labsai.data.LabModel
import com.ziquetic.labsai.data.ModelSpec
import com.ziquetic.labsai.data.ModelStore

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = White) }
        Text(title, color = White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ModelsScreen(vm: ChatViewModel, onBack: () -> Unit, onSelected: () -> Unit) {
    val context = LocalContext.current
    val states by ModelStore.states.collectAsState()
    val settings by AppSettings.state.collectAsState()
    val spec = ModelStore.GEMMA
    val state = states[spec.id] ?: DlState.NotDownloaded
    var confirmDelete by remember { mutableStateOf(false) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        DownloadService.start(context, spec)
    }
    fun startDownload() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            DownloadService.start(context, spec)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        ScreenHeader("Models", onBack)
        Spacer(Modifier.height(8.dp))
        Text("Available models", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))

        // ---- Lab Mini ----
        ModelCardShell(
            icon = { Icon(Icons.Default.Memory, null, tint = White, modifier = Modifier.size(23.dp)) },
            title = LabModel.MINI.title,
            subtitle = LabModel.MINI.subtitle,
            selected = settings.selectedModel == LabModel.MINI
        ) {
            Text(
                "Chat, coding, sawal-jawab aur photos samajhna — sab phone par, bina internet ke. Hindi, English aur Hinglish.",
                color = Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
            when (state) {
                DlState.NotDownloaded -> PrimaryButton("Download (~${ModelStore.fmtBytes(spec.approxBytes)})") { startDownload() }
                is DlState.Downloading -> {
                    ProgressBlock(state.downloaded, state.total, if (state.bytesPerSec > 0) "${ModelStore.fmtBytes(state.bytesPerSec)}/s" else null)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Pause") { DownloadService.pause(context, spec) }
                        SecondaryButton("Cancel") { DownloadService.cancel(context, spec) }
                    }
                }
                is DlState.Paused -> {
                    ProgressBlock(state.downloaded, state.total, "Paused")
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Resume") { startDownload() }
                        SecondaryButton("Cancel") { DownloadService.cancel(context, spec) }
                    }
                }
                is DlState.Failed -> {
                    Text(state.message, color = ErrorRed, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Retry") { startDownload() }
                        SecondaryButton("Cancel") { DownloadService.cancel(context, spec) }
                    }
                }
                is DlState.Ready -> {
                    Text("Ready · ${ModelStore.fmtBytes(state.size)}", color = White, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (settings.selectedModel != LabModel.MINI) {
                            PrimaryButton("Use this") { vm.selectModel(LabModel.MINI); onSelected() }
                        } else {
                            PrimaryButton("Open chat") { onSelected() }
                        }
                        SecondaryButton("Delete") { confirmDelete = true }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- Lab Images ----
        ModelCardShell(
            icon = { Icon(Icons.Default.Image, null, tint = White, modifier = Modifier.size(23.dp)) },
            title = LabModel.IMAGES.title,
            subtitle = LabModel.IMAGES.subtitle,
            selected = settings.selectedModel == LabModel.IMAGES
        ) {
            Text(
                "Text se image banao. Ye online chalta hai (internet chahiye), koi download nahi. Free tier me kuch second ka wait lag sakta hai.",
                color = Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
            if (settings.selectedModel != LabModel.IMAGES) {
                PrimaryButton("Use this") { vm.selectModel(LabModel.IMAGES); onSelected() }
            } else {
                PrimaryButton("Open chat") { onSelected() }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Panel,
            title = { Text("Model delete karein?", color = White) },
            text = { Text("${spec.title} phone se hat jayega. Dobara use karne ke liye phir download karna padega.", color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    vm.unloadModel()
                    ModelStore.delete(spec)
                    confirmDelete = false
                }) { Text("Delete", color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = White) } }
        )
    }
}

@Composable
private fun ModelCardShell(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    selected: Boolean,
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(17.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(SoftPanel, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                icon()
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = Muted, fontSize = 13.sp)
            }
            if (selected) {
                Text("Selected", color = Black, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(White, RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 4.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun ProgressBlock(downloaded: Long, total: Long, extra: String?) {
    val frac = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { frac },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = White,
        trackColor = Color(0xFF2A2A2A)
    )
    Spacer(Modifier.height(8.dp))
    Text(
        "${(frac * 100).toInt()}% · ${ModelStore.fmtBytes(downloaded)} / ${ModelStore.fmtBytes(total)}" +
            (extra?.let { " · $it" } ?: ""),
        color = White, fontSize = 12.sp
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.background(White, RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) { Text(text, color = Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.background(Color(0xFF262626), RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) { Text(text, color = White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}
