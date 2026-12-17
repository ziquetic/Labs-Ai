package com.ziquetic.labsai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ziquetic.labsai.data.AppSettings
import com.ziquetic.labsai.data.ChatStore
import com.ziquetic.labsai.data.ChatSummary
import com.ziquetic.labsai.data.DlState
import com.ziquetic.labsai.data.LabModel
import com.ziquetic.labsai.data.ModelStore
import com.ziquetic.labsai.ui.Black
import com.ziquetic.labsai.ui.Composer
import com.ziquetic.labsai.ui.ErrorRed
import com.ziquetic.labsai.ui.ImageViewer
import com.ziquetic.labsai.ui.ImagesScreen
import com.ziquetic.labsai.ui.LabsTheme
import com.ziquetic.labsai.ui.Line
import com.ziquetic.labsai.ui.MessageList
import com.ziquetic.labsai.ui.ModelBanner
import com.ziquetic.labsai.ui.ModelsScreen
import com.ziquetic.labsai.ui.Muted
import com.ziquetic.labsai.ui.Panel
import com.ziquetic.labsai.ui.PrimaryButton
import com.ziquetic.labsai.ui.SettingsScreen
import com.ziquetic.labsai.ui.SoftPanel
import com.ziquetic.labsai.ui.White
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent { LabsTheme { LabsApp(vm) } }
    }
}

private enum class Screen { CHAT, MODELS, IMAGES, SETTINGS }

@Composable
private fun LabsApp(vm: ChatViewModel) {
    val context = LocalContext.current
    var drawerOpen by remember { mutableStateOf(false) }
    var modelPickerOpen by remember { mutableStateOf(false) }
    var screen by rememberSaveable { mutableStateOf(Screen.CHAT) }
    var viewerFile by remember { mutableStateOf<File?>(null) }
    var viewerDeletable by remember { mutableStateOf(false) }

    val settings by AppSettings.state.collectAsState()
    val dl by ModelStore.states.collectAsState()
    val chats by ChatStore.summaries.collectAsStateWithLifecycle()
    val modelReady = dl[ModelStore.GEMMA.id] is DlState.Ready

    LaunchedEffect(Unit) {
        vm.events.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    BackHandler(enabled = drawerOpen || screen != Screen.CHAT) {
        if (drawerOpen) drawerOpen = false else screen = Screen.CHAT
    }

    Box(Modifier.fillMaxSize().background(Black)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                onMenu = { drawerOpen = true },
                onNewChat = { vm.newChat(); screen = Screen.CHAT }
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (screen) {
                    Screen.CHAT -> Column(Modifier.fillMaxSize()) {
                        MessageList(
                            vm = vm,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            onOpenImage = { viewerFile = it; viewerDeletable = false }
                        )
                        if (settings.selectedModel == LabModel.MINI && !modelReady) {
                            ModelBanner(onGoModels = { screen = Screen.MODELS })
                        }
                        Composer(
                            vm = vm,
                            selectedModel = settings.selectedModel,
                            onModelClick = { modelPickerOpen = true }
                        )
                    }
                    Screen.MODELS -> ModelsScreen(vm, onBack = { screen = Screen.CHAT }, onSelected = { screen = Screen.CHAT })
                    Screen.IMAGES -> ImagesScreen(
                        vm = vm,
                        onBack = { screen = Screen.CHAT },
                        onCreate = { vm.selectModel(LabModel.IMAGES); vm.newChat(); screen = Screen.CHAT },
                        onOpen = { viewerFile = it; viewerDeletable = true }
                    )
                    Screen.SETTINGS -> SettingsScreen(vm, onBack = { screen = Screen.CHAT })
                }
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it }
        ) {
            Drawer(
                chats = chats,
                currentId = vm.currentChatId,
                onClose = { drawerOpen = false },
                onNewChat = { vm.newChat(); screen = Screen.CHAT; drawerOpen = false },
                onImages = { screen = Screen.IMAGES; drawerOpen = false },
                onModels = { screen = Screen.MODELS; drawerOpen = false },
                onSettings = { screen = Screen.SETTINGS; drawerOpen = false },
                onOpenChat = { vm.openChat(it); screen = Screen.CHAT; drawerOpen = false },
                onDeleteChat = { vm.deleteChat(it) },
                onRenameChat = { id, title -> vm.renameChat(id, title) }
            )
        }

        if (modelPickerOpen) {
            ModelPicker(
                selected = settings.selectedModel,
                onDismiss = { modelPickerOpen = false },
                onSelect = { vm.selectModel(it); modelPickerOpen = false }
            )
        }

        viewerFile?.let { f ->
            ImageViewer(
                file = f,
                onClose = { viewerFile = null },
                onDelete = if (viewerDeletable) ({ vm.deleteGenerated(f) }) else null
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
private fun Drawer(
    chats: List<ChatSummary>,
    currentId: String?,
    onClose: () -> Unit,
    onNewChat: () -> Unit,
    onImages: () -> Unit,
    onModels: () -> Unit,
    onSettings: () -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onRenameChat: (String, String) -> Unit
) {
    var renameTarget by remember { mutableStateOf<ChatSummary?>(null) }
    var renameText by remember { mutableStateOf("") }

    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.82f).background(Panel)
                .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Labs", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, null, tint = White) }
            }
            Spacer(Modifier.height(20.dp))
            DrawerItem(Icons.Default.Edit, "New Chat", onNewChat)
            DrawerItem(Icons.Default.Image, "Images", onImages)
            DrawerItem(Icons.Default.Memory, "Models", onModels)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(16.dp))
            Text("Recent Chats", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            if (chats.isEmpty()) {
                Text("No conversations yet", color = Color(0xFF626262), fontSize = 14.sp)
            }
            LazyColumn(Modifier.weight(1f)) {
                items(chats, key = { it.id }) { c ->
                    var menu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (c.id == currentId) SoftPanel else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { onOpenChat(c.id) }
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            c.title, color = White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(vertical = 12.dp)
                        )
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.MoreVert, "Chat options", tint = Muted, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, onClick = {
                                    menu = false; renameTarget = c; renameText = c.title
                                })
                                DropdownMenuItem(text = { Text("Delete", color = ErrorRed) }, onClick = {
                                    menu = false; onDeleteChat(c.id)
                                })
                            }
                        }
                    }
                }
            }
            DrawerItem(Icons.Default.Settings, "Settings", onSettings)
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)).clickable(onClick = onClose))
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = Panel,
            title = { Text("Chat ka naam", color = White) },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onRenameChat(target.id, renameText); renameTarget = null }) { Text("Save", color = White) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = Muted) } }
        )
    }
}

@Composable
private fun DrawerItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = White, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = White, fontSize = 16.sp)
    }
}

@Composable
private fun ModelPicker(selected: LabModel, onDismiss: () -> Unit, onSelect: (LabModel) -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp)
                .background(Panel, RoundedCornerShape(24.dp)).padding(20.dp)
        ) {
            Text("Choose a model", color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(15.dp))
            LabModel.entries.forEach { model ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(model) }.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (model == LabModel.MINI) Icons.Default.Memory else Icons.Default.Image, null, tint = White)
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
