package com.ziquetic.labsai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VoiceBlack = Color(0xFF050509)
private val VoicePanel = Color(0xFF14121B)
private val VoicePurple = Color(0xFF9B72FF)
private val VoiceMuted = Color(0xFF9993A6)

@Composable
fun VoiceAssistantScreen(
    modelName: String?,
    modelBytes: Long,
    status: String,
    importing: Boolean,
    onBack: () -> Unit,
    onImportModel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoiceBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "Voice Assistant",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(156.dp)
                .align(Alignment.CenterHorizontally)
                .background(VoicePurple.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .background(VoicePurple.copy(alpha = 0.20f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = "Voice assistant",
                    tint = VoicePurple,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            "Labs AI Voice",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Offline Hindi · Hinglish · English",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = VoiceMuted,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(32.dp))

        Column(
            modifier = Modifier.fillMaxWidth()
                .background(VoicePanel, RoundedCornerShape(20.dp))
                .padding(17.dp)
        ) {
            Text("LOCAL MODEL", color = VoiceMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                modelName ?: "Gemma 3 4B IT · Q4_K_M",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (modelName != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    String.format("%.2f GB imported", modelBytes / (1024.0 * 1024.0 * 1024.0)),
                    color = VoiceMuted,
                    fontSize = 12.sp
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text("Import the GGUF file from your device.", color = VoiceMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onImportModel,
                enabled = !importing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VoicePurple)
            ) {
                if (importing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(17.dp),
                        color = VoicePurple,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(9.dp))
                    Text("Importing model…")
                } else {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (modelName == null) "Import GGUF model" else "Replace model")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(status, color = VoiceMuted, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(18.dp))

        Button(
            onClick = { },
            enabled = false,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = Color(0xFF292333),
                disabledContentColor = VoiceMuted
            )
        ) {
            Icon(Icons.Default.Pause, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Live voice engine not connected yet")
        }

        Spacer(Modifier.weight(1f))
        Text(
            "Privacy: selected model files are copied to Labs AI's private app storage. No network permission is added by this feature.",
            color = VoiceMuted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}
