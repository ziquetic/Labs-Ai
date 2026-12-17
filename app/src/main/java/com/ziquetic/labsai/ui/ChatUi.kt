package com.ziquetic.labsai.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziquetic.labsai.ChatViewModel
import com.ziquetic.labsai.data.Attachment
import com.ziquetic.labsai.data.ChatMessage
import com.ziquetic.labsai.data.ChatStore
import com.ziquetic.labsai.data.LabModel
import com.ziquetic.labsai.data.Role
import com.ziquetic.labsai.util.Media
import java.io.File

@Composable
fun MessageList(
    vm: ChatViewModel,
    modifier: Modifier,
    onOpenImage: (File) -> Unit
) {
    val messages = vm.messages
    val listState: LazyListState = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }.collect { (scrolling, canFwd) ->
            if (scrolling) follow = !canFwd
        }
    }
    LaunchedEffect(messages.size) {
        follow = true
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
        listState.scrollBy(1_000_000f)
    }
    val lastLen = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(lastLen, vm.statusText, vm.isGenerating) {
        if (follow && messages.isNotEmpty()) listState.scrollBy(1_000_000f)
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        itemsIndexed(messages, key = { _, m -> m.id }) { index, m ->
            val isLast = index == messages.lastIndex
            when {
                m.role == Role.USER -> UserBubble(m, onOpenImage)
                m.kind == "image" && !m.isError -> ImageResult(m, onOpenImage)
                else -> AssistantMessage(
                    m = m,
                    showActions = !(isLast && vm.isGenerating),
                    canRegenerate = isLast && !vm.isGenerating,
                    onRegenerate = vm::regenerate,
                    streamingEmpty = isLast && vm.isGenerating && m.text.isEmpty()
                )
            }
        }
        if (vm.isGenerating && (vm.statusText != null || messages.lastOrNull()?.role == Role.USER)) {
            item(key = "status") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = White
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(vm.statusText ?: "Soch raha hu…", color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun UserBubble(m: ChatMessage, onOpenImage: (File) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        m.attachments.filter { it.kind == "image" }.forEach { a ->
            val f = a.path?.let { ChatStore.mediaFile(it) }
            if (f != null) {
                FileImage(
                    f,
                    Modifier.padding(bottom = 6.dp).size(width = 200.dp, height = 200.dp)
                        .clip(RoundedCornerShape(16.dp)).clickable { onOpenImage(f) },
                    maxPx = 600
                )
            }
        }
        m.attachments.filter { it.kind == "file" }.forEach { a ->
            Row(
                Modifier.padding(bottom = 6.dp).background(SoftPanel, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.InsertDriveFile, null, tint = Muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(8.dp))
                Text(a.name, color = White, fontSize = 13.sp, maxLines = 1)
            }
        }
        if (m.text.isNotBlank()) {
            SelectionContainer {
                Text(
                    m.text, color = White, fontSize = 15.5.sp, lineHeight = 22.sp,
                    modifier = Modifier.widthIn(max = 310.dp)
                        .background(SoftPanel, RoundedCornerShape(20.dp))
                        .padding(horizontal = 15.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantMessage(
    m: ChatMessage,
    showActions: Boolean,
    canRegenerate: Boolean,
    onRegenerate: () -> Unit,
    streamingEmpty: Boolean
) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth()) {
        when {
            m.isError -> Text(m.text, color = ErrorRed, fontSize = 14.sp, lineHeight = 20.sp)
            streamingEmpty -> Text("…", color = Muted, fontSize = 18.sp)
            else -> SelectionContainer { MarkdownText(m.text) }
        }
        if (showActions && !m.isError && m.text.isNotBlank()) {
            Row(Modifier.padding(top = 2.dp)) {
                IconButton(onClick = { clipboard.setText(AnnotatedString(m.text)) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ContentCopy, "Copy", tint = Muted, modifier = Modifier.size(17.dp))
                }
                if (canRegenerate) {
                    IconButton(onClick = onRegenerate, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Refresh, "Regenerate", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else if (m.isError && canRegenerate) {
            IconButton(onClick = onRegenerate, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Refresh, "Retry", tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ImageResult(m: ChatMessage, onOpenImage: (File) -> Unit) {
    val context = LocalContext.current
    val file = m.attachments.firstOrNull()?.path?.let { ChatStore.mediaFile(it) }
    Column(Modifier.fillMaxWidth()) {
        if (file != null) {
            FileImage(
                file,
                Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenImage(file) },
                contentScale = ContentScale.Fit,
                maxPx = 1024
            )
            if (m.text.isNotBlank()) {
                SelectionContainer {
                    Text(
                        "Prompt: " + m.text, color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
                        maxLines = 5, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp)
                    )
                }
            }
            Row(Modifier.padding(top = 4.dp)) {
                IconButton(onClick = {
                    val ok = Media.saveToGallery(context, file)
                    android.widget.Toast.makeText(
                        context, if (ok) "Gallery me save ho gayi" else "Save nahi ho payi", android.widget.Toast.LENGTH_SHORT
                    ).show()
                }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Download, "Save", tint = Muted, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { Media.shareImage(context, file) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Share, "Share", tint = Muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** Shown above the composer when Lab Mini is selected but its model isn't downloaded yet. */
@Composable
fun ModelBanner(onGoModels: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)
            .background(Panel, RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Lab Mini offline chalane ke liye model download karna hoga (~2.6 GB).",
            color = White, fontSize = 13.sp, modifier = Modifier.weight(1f)
        )
        Box(
            Modifier.padding(start = 8.dp).clip(RoundedCornerShape(16.dp)).background(White)
                .clickable(onClick = onGoModels).padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text("Download", color = Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun Composer(
    vm: ChatViewModel,
    selectedModel: LabModel,
    onModelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        uris.forEach { vm.attachImage(it) }
    }
    val singlePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attachImage(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.attachFile(uri)
    }
    val canSend = vm.input.isNotBlank() || vm.pending.isNotEmpty()

    Column(
        modifier.fillMaxWidth().navigationBarsPadding().imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
    ) {
        Column(Modifier.fillMaxWidth().background(SoftPanel, RoundedCornerShape(28.dp))) {
            if (vm.pending.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(vm.pending) { _, a -> PendingChip(a) { vm.removePending(a) } }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box {
                    if (selectedModel == LabModel.MINI) {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.Add, "Add attachment", tint = White, modifier = Modifier.size(26.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Photo") },
                                leadingIcon = { Icon(Icons.Default.Image, null) },
                                onClick = {
                                    menuOpen = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("File (text / code)") },
                                leadingIcon = { Icon(Icons.Default.AttachFile, null) },
                                onClick = {
                                    menuOpen = false
                                    filePicker.launch(arrayOf("*/*"))
                                }
                            )
                        }
                    } else {
                        // Lab Images: pick the one photo you want to edit.
                        IconButton(
                            onClick = {
                                singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, "Edit ke liye photo daalo", tint = White, modifier = Modifier.size(24.dp))
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                    BasicTextField(
                        value = vm.input,
                        onValueChange = { vm.input = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp, max = 140.dp),
                        textStyle = LocalTextStyle.current.copy(color = White, fontSize = 15.sp),
                        cursorBrush = SolidColor(White),
                        maxLines = 6,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { inner ->
                            Box(Modifier.padding(top = 4.dp)) {
                                if (vm.input.isEmpty()) {
                                    Text(
                                        when {
                                            selectedModel == LabModel.MINI -> "Message labs"
                                            vm.pending.isNotEmpty() -> "Kya change karna hai? (jaise: shirt laal kar do)"
                                            else -> "Image ka description likho, ya photo daal ke edit karo"
                                        },
                                        color = Muted, fontSize = 15.sp
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onModelClick)
                            .background(Color(0xFF262626))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (selectedModel == LabModel.MINI) Icons.Default.Memory else Icons.Default.Image,
                            null, tint = White, modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(selectedModel.title, color = White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text("  ▾", color = Muted, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.size(8.dp))
                val active = vm.isGenerating || canSend
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (active) White else Color(0xFF3A3A3A))
                        .clickable(enabled = active) { if (vm.isGenerating) vm.stop() else vm.send() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (vm.isGenerating) Icons.Default.Stop else Icons.Default.ArrowUpward,
                        if (vm.isGenerating) "Stop" else "Send",
                        tint = if (active) Black else Muted, modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingChip(a: Attachment, onRemove: () -> Unit) {
    Box {
        if (a.kind == "image") {
            val f = a.path?.let { ChatStore.mediaFile(it) }
            if (f != null) {
                FileImage(f, Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)), maxPx = 200)
            }
        } else {
            Row(
                Modifier.height(60.dp).widthIn(max = 160.dp).background(Color(0xFF262626), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.InsertDriveFile, null, tint = White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(a.name, color = White, fontSize = 12.sp, maxLines = 2)
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(2.dp).size(20.dp).clip(CircleShape)
                .background(Color(0xCC000000)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Close, "Remove", tint = White, modifier = Modifier.size(13.dp))
        }
    }
}
