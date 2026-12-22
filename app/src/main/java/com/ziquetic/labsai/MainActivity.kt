package com.ziquetic.labsai

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val Black = Color(0xFF000000)
private val Panel = Color(0xFF111111)
private val SoftPanel = Color(0xFF191919)
private val White = Color(0xFFF7F7F7)
private val Muted = Color(0xFF858585)
private val Line = Color(0xFF292929)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent { LabsApp() }
    }
}

private enum class LabModel(val title: String, val subtitle: String) {
    MINI("Lab Mini", "Gemma 3 4B"),
    IMAGES("Lab Images", "Stable Diffusion 1.5")
}

@Composable
private fun LabsApp() {
    val context = LocalContext.current
    var drawerOpen by remember { mutableStateOf(false) }
    var modelPickerOpen by remember { mutableStateOf(false) }
    var modelsScreen by remember { mutableStateOf(false) }
    var imagesScreen by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(LabModel.MINI) }
    var message by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(Black)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                onMenu = { drawerOpen = true },
                onNewChat = {
                    message = ""
                    modelsScreen = false
                    imagesScreen = false
                }
            )
            when {
                modelsScreen -> ModelsScreen(
                    onBack = { modelsScreen = false },
                    onSelect = { selectedModel = it; modelsScreen = false }
                )
                imagesScreen -> ImagesScreen(onBack = { imagesScreen = false })
                else -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    // Intentionally keep the conversation canvas empty, matching the supplied reference.
                    Composer(
                        message = message,
                        onMessageChange = { message = it },
                        selectedModel = selectedModel,
                        onModelClick = { modelPickerOpen = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        AnimatedVisibility(visible = drawerOpen) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxHeight().fillMaxWidth(0.82f)
                        .background(Panel).padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Labs", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { drawerOpen = false }) {
                            Icon(Icons.Default.Close, null, tint = White)
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    DrawerItem(Icons.Default.Edit, "New Chat") {
                        modelsScreen = false; imagesScreen = false; message = ""; drawerOpen = false
                    }
                    DrawerItem(Icons.Default.Image, "Images") {
                        imagesScreen = true; modelsScreen = false; drawerOpen = false
                    }
                    DrawerItem(Icons.Default.Memory, "Models") {
                        modelsScreen = true; imagesScreen = false; drawerOpen = false
                    }
                    DrawerItem(Icons.Default.Mic, "Voice Chat") {
                        drawerOpen = false
                        context.startActivity(Intent(context, VoiceAssistantActivity::class.java))
                    }
                    Spacer(Modifier.height(24.dp))
                    HorizontalDivider(color = Line)
                    Spacer(Modifier.height(18.dp))
                    Text("Recent Chats", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(12.dp))
                    Text("No conversations yet", color = Color(0xFF626262), fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    DrawerItem(Icons.Default.Settings, "Settings") { drawerOpen = false }
                }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f))
                        .clickable { drawerOpen = false }
                )
            }
        }

        if (modelPickerOpen) {
            ModelPicker(
                selected = selectedModel,
                onDismiss = { modelPickerOpen = false },
                onSelect = { selectedModel = it; modelPickerOpen = false }
            )
        }
    }
}

@Composable
private fun TopBar(onMenu: () -> Unit, onNewChat: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) {
                Icon(Icons.Default.Menu, "Open menu", tint = White, modifier = Modifier.size(27.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text("Labs", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onNewChat) {
            Icon(Icons.Default.Edit, "New chat", tint = White, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun Composer(
    message: String,
    onMessageChange: (String) -> Unit,
    selectedModel: LabModel,
    onModelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().background(SoftPanel, RoundedCornerShape(30.dp))
                .padding(start = 17.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Add, "Add attachment", tint = White, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                BasicTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(color = White, fontSize = 15.sp),
                    cursorBrush = SolidColor(White),
                    singleLine = true,
                    decorationBox = { inner ->
                        Box {
                            if (message.isEmpty()) Text("Message labs", color = Muted, fontSize = 15.sp)
                            inner()
                        }
                    }
                )
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier.clickable(onClick = onModelClick)
                        .background(Color(0xFF262626), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (selectedModel == LabModel.MINI) Icons.Default.Memory else Icons.Default.Image,
                        null, tint = White, modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(selectedModel.title, color = White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text("  ▾", color = Muted, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { },
                modifier = Modifier.size(42.dp).background(White, CircleShape)
            ) {
                Icon(Icons.Default.ArrowUpward, "Send", tint = Black, modifier = Modifier.size(23.dp))
            }
        }
    }
}

@Composable
private fun DrawerItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = White, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = White, fontSize = 16.sp)
    }
}

@Composable
private fun ModelsScreen(onBack: () -> Unit, onSelect: (LabModel) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, "Back", tint = White) }
            Text("Models", color = White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(22.dp))
        Text("Available models", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        ModelCard(LabModel.MINI, "Text & chat model", onSelect)
        Spacer(Modifier.height(12.dp))
        ModelCard(LabModel.IMAGES, "Image generation model", onSelect)
        Spacer(Modifier.height(18.dp))
        Text("Model downloads will be available in a future update.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ModelCard(model: LabModel, description: String, onSelect: (LabModel) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp))
            .clickable { onSelect(model) }.padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(SoftPanel, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (model == LabModel.MINI) Icons.Default.Memory else Icons.Default.Image,
                    null, tint = White, modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(model.title, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(model.subtitle, color = Muted, fontSize = 13.sp)
            }
            Text("Select", color = White, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(description, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ImagesScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, "Back", tint = White) }
            Text("Images", color = White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Choose Lab Images from the model selector to get started.", color = Muted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ModelPicker(
    selected: LabModel,
    onDismiss: () -> Unit,
    onSelect: (LabModel) -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp)
                .background(Panel, RoundedCornerShape(24.dp)).padding(20.dp)
        ) {
            Text("Choose a model", color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(15.dp))
            LabModel.values().forEach { model ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(model) }.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (model == LabModel.MINI) Icons.Default.Memory else Icons.Default.Image,
                        null, tint = White
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(model.title, color = White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(model.subtitle, color = Muted, fontSize = 12.sp)
                    }
                    if (selected == model) Text("Selected", color = White, fontSize = 12.sp)
                }
            }
        }
    }
}
