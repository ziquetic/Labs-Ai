package com.ziquetic.labsai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ziquetic.labsai.ChatViewModel
import com.ziquetic.labsai.data.ChatStore
import com.ziquetic.labsai.util.Media
import java.io.File

@Composable
fun ImagesScreen(vm: ChatViewModel, onBack: () -> Unit, onCreate: () -> Unit, onOpen: (File) -> Unit) {
    val version = vm.galleryVersion
    val images = remember(version) { ChatStore.generatedImages() }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        ScreenHeader("Images", onBack)
        if (images.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Abhi tak koi image nahi bani.", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Image banao", onCreate)
            }
        } else {
            Row(Modifier.padding(bottom = 12.dp)) { PrimaryButton("+ Nayi image", onCreate) }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(images, key = { it.name }) { f ->
                    FileImage(
                        f,
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(f) },
                        maxPx = 500
                    )
                }
            }
        }
    }
}

/** Full-screen picture viewer with save / share (and optional delete). */
@Composable
fun ImageViewer(file: File, onClose: () -> Unit, onDelete: (() -> Unit)? = null) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Black)) {
            FileImage(file, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, maxPx = 2048)
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp).align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = White) }
                Row {
                    IconButton(onClick = {
                        val ok = Media.saveToGallery(context, file)
                        android.widget.Toast.makeText(
                            context, if (ok) "Gallery me save ho gayi" else "Save nahi ho payi",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }) { Icon(Icons.Default.Download, "Save", tint = White) }
                    IconButton(onClick = { Media.shareImage(context, file) }) {
                        Icon(Icons.Default.Share, "Share", tint = White)
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { onDelete(); onClose() }) {
                            Icon(Icons.Default.Delete, "Delete", tint = White)
                        }
                    }
                }
            }
        }
    }
}
