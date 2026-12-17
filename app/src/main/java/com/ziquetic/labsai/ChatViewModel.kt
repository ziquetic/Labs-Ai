package com.ziquetic.labsai

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.Content
import com.ziquetic.labsai.ai.HistoryTurn
import com.ziquetic.labsai.ai.ImageGen
import com.ziquetic.labsai.ai.LlmRunner
import com.ziquetic.labsai.data.AppSettings
import com.ziquetic.labsai.data.Attachment
import com.ziquetic.labsai.data.Chat
import com.ziquetic.labsai.data.ChatMessage
import com.ziquetic.labsai.data.ChatStore
import com.ziquetic.labsai.data.LabModel
import com.ziquetic.labsai.data.ModelStore
import com.ziquetic.labsai.data.Role
import com.ziquetic.labsai.util.Media
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val runner = LlmRunner(app)

    // ---- UI state -------------------------------------------------------------------------
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var input by mutableStateOf("")
    var pending by mutableStateOf<List<Attachment>>(emptyList())
        private set
    var isGenerating by mutableStateOf(false)
        private set
    var statusText by mutableStateOf<String?>(null)
        private set
    var galleryVersion by mutableIntStateOf(0)
        private set
    var currentChatId by mutableStateOf<String?>(null)
        private set

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events

    private var chatTitle: String = "New chat"
    private var genJob: Job? = null

    val selectedModel: LabModel get() = AppSettings.state.value.selectedModel

    // ---- Chat management --------------------------------------------------------------------
    fun newChat() {
        stop()
        messages = emptyList()
        currentChatId = null
        chatTitle = "New chat"
        input = ""
        pending = emptyList()
    }

    fun openChat(id: String) {
        stop()
        val chat = ChatStore.load(id) ?: return
        currentChatId = chat.id
        chatTitle = chat.title
        messages = chat.messages
        pending = emptyList()
        input = ""
    }

    fun deleteChat(id: String) {
        if (id == currentChatId) newChat()
        ChatStore.delete(id)
    }

    fun renameChat(id: String, title: String) {
        ChatStore.rename(id, title.trim())
        if (id == currentChatId) chatTitle = title.trim().ifBlank { chatTitle }
    }

    fun clearAllChats() {
        newChat()
        runner.invalidateConversation()
        ChatStore.deleteAll()
    }

    fun selectModel(model: LabModel) {
        AppSettings.update { it.copy(selectedModel = model) }
        if (model == LabModel.IMAGES) pending = pending.filter { it.kind != "image" }
    }

    // ---- Attachments ------------------------------------------------------------------------
    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            if (pending.count { it.kind == "image" } >= 4) {
                _events.tryEmit("Ek baar me max 4 photos")
                return@launch
            }
            val att = withContext(Dispatchers.IO) { Media.importImage(getApplication(), uri) }
            if (att == null) _events.tryEmit("Photo load nahi ho payi") else pending = pending + att
        }
    }

    fun attachFile(uri: Uri) {
        viewModelScope.launch {
            val att = withContext(Dispatchers.IO) { Media.importTextFile(getApplication(), uri) }
            if (att == null) _events.tryEmit("Ye file padh nahi sakta (sirf text/code files)") else pending = pending + att
        }
    }

    fun removePending(att: Attachment) {
        pending = pending - att
        att.path?.let { ChatStore.mediaFile(it).delete() }
    }

    // ---- Sending ----------------------------------------------------------------------------
    fun send() {
        if (isGenerating) return
        val text = input.trim()
        val atts = pending
        if (text.isEmpty() && atts.isEmpty()) return
        val model = selectedModel

        val chatId = currentChatId ?: UUID.randomUUID().toString().also {
            currentChatId = it
            chatTitle = makeTitle(text, atts, model)
        }
        val userMsg = ChatMessage(
            role = Role.USER,
            text = text,
            attachments = if (model == LabModel.IMAGES) emptyList() else atts,
            kind = if (model == LabModel.IMAGES) "image" else "chat"
        )
        val baseCount = messages.size
        input = ""
        pending = emptyList()
        messages = messages + userMsg
        persist(chatId)

        when (model) {
            LabModel.MINI -> runChat(chatId, userMsg, baseCount)
            LabModel.IMAGES -> runImage(chatId, text)
        }
    }

    fun regenerate() {
        if (isGenerating) return
        val lastAssistant = messages.indexOfLast { it.role == Role.ASSISTANT }
        if (lastAssistant < 0 || lastAssistant != messages.lastIndex) return
        val userIdx = messages.subList(0, lastAssistant).indexOfLast { it.role == Role.USER }
        if (userIdx < 0) return
        val userMsg = messages[userIdx]
        val chatId = currentChatId ?: return
        messages = messages.subList(0, userIdx + 1).toList()
        persist(chatId)
        if (userMsg.kind == "image") runImage(chatId, userMsg.text) else runChat(chatId, userMsg, userIdx)
    }

    fun stop() {
        genJob?.cancel()
    }

    private fun makeTitle(text: String, atts: List<Attachment>, model: LabModel): String {
        val base = text.ifBlank { atts.firstOrNull()?.name ?: "New chat" }.replace('\n', ' ').trim()
        val t = if (base.length > 40) base.take(40).trimEnd() + "…" else base
        return if (model == LabModel.IMAGES) "🎨 $t" else t
    }

    private fun persist(chatId: String) {
        ChatStore.save(Chat(id = chatId, title = chatTitle, updatedAt = System.currentTimeMillis(), messages = messages))
    }

    private fun settingsSig(): String {
        val s = AppSettings.state.value
        return "${s.systemPrompt.hashCode()}|${s.temperature}|${s.processor.name}"
    }

    // ---- LLM chat ---------------------------------------------------------------------------
    private fun runChat(chatId: String, userMsg: ChatMessage, baseCount: Int) {
        genJob = viewModelScope.launch {
            isGenerating = true
            val assistantId = UUID.randomUUID().toString()
            try {
                val spec = ModelStore.GEMMA
                if (!ModelStore.isReady(spec)) {
                    throw IllegalStateException("Pehle Models screen se Lab Mini download karo.")
                }
                val settings = AppSettings.state.value
                if (!runner.isLoaded) statusText = "Model load ho raha hai… (pehli baar 10-30 sec lag sakte hain)"
                runner.ensureLoaded(ModelStore.file(spec).path, settings.processor)

                // History = everything before this user message, text only, trimmed to a safe size.
                val history = buildHistory(messages.subList(0, baseCount))
                val key = "$chatId|$baseCount|${settingsSig()}"
                withContext(Dispatchers.Default) {
                    runner.prepare(key, settings.systemPrompt, settings.temperature, history)
                }
                statusText = null

                messages = messages + ChatMessage(id = assistantId, role = Role.ASSISTANT, text = "")

                val parts = buildParts(userMsg)
                val sb = StringBuilder()
                var lastUi = 0L
                runner.send(parts).collect { delta ->
                    sb.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 60) {
                        lastUi = now
                        updateAssistant(assistantId, sb.toString())
                    }
                }
                updateAssistant(assistantId, sb.toString().trim().ifEmpty { "(khaali jawab aaya, dobara try karo)" })
                runner.commit("$chatId|${messages.size}|${settingsSig()}")
                persist(chatId)
            } catch (e: CancellationException) {
                // Stopped by the user: keep what was generated so far.
                runner.invalidateConversation()
                if (messages.any { it.id == assistantId }) {
                    val cur = messages.first { it.id == assistantId }.text
                    updateAssistant(assistantId, cur.ifBlank { "(roka gaya)" })
                }
                persist(chatId)
            } catch (e: Throwable) {
                runner.invalidateConversation()
                val msg = friendlyError(e)
                messages = messages.filterNot { it.id == assistantId } +
                    ChatMessage(id = assistantId, role = Role.ASSISTANT, text = msg, isError = true)
                persist(chatId)
            } finally {
                isGenerating = false
                statusText = null
                genJob = null
            }
        }
    }

    private fun friendlyError(e: Throwable): String {
        val m = e.message ?: e.javaClass.simpleName
        return when {
            e is OutOfMemoryError || m.contains("memory", true) ->
                "Memory kam pad gayi. Settings me Processor ko CPU/GPU badal ke dekho, ya baaki apps band karo.\n\n($m)"
            else -> m.let { if (e is IllegalStateException) it else "Kuch gadbad ho gayi: $it" }
        }
    }

    private fun updateAssistant(id: String, text: String) {
        messages = messages.map { if (it.id == id) it.copy(text = text) else it }
    }

    private fun buildHistory(prior: List<ChatMessage>): List<HistoryTurn> {
        val turns = prior
            .filter { it.kind == "chat" && !it.isError && (it.text.isNotBlank() || it.attachments.isNotEmpty()) }
            .map { m ->
                val extra = m.attachments.joinToString("") {
                    if (it.kind == "image") " [photo attached]" else " [file attached: ${it.name}]"
                }
                HistoryTurn(isUser = m.role == Role.USER, text = (m.text + extra).trim())
            }
        // Keep the most recent turns that fit in ~6000 characters, and make sure we start on a user turn.
        val kept = ArrayDeque<HistoryTurn>()
        var budget = 6000
        for (t in turns.asReversed()) {
            if (t.text.length > budget && kept.isNotEmpty()) break
            budget -= t.text.length
            kept.addFirst(t)
        }
        while (kept.isNotEmpty() && !kept.first().isUser) kept.removeFirst()
        return kept.toList()
    }

    private fun buildParts(msg: ChatMessage): List<Content> {
        val parts = mutableListOf<Content>()
        msg.attachments.filter { it.kind == "image" }.forEach { a ->
            val f = a.path?.let { ChatStore.mediaFile(it) }
            if (f != null && f.exists()) parts += Content.ImageBytes(f.readBytes())
        }
        val sb = StringBuilder()
        msg.attachments.filter { it.kind == "file" }.forEach { a ->
            sb.append("Attached file \"").append(a.name).append("\":\n```\n").append(a.text.orEmpty()).append("\n```\n\n")
        }
        val hasImage = parts.isNotEmpty()
        val userText = msg.text.ifBlank { if (hasImage) "Is photo me kya hai? Samjhao." else "Is file ko samjhao." }
        sb.append(userText)
        parts += Content.Text(sb.toString())
        return parts
    }

    // ---- Image generation -------------------------------------------------------------------
    private fun runImage(chatId: String, prompt: String) {
        genJob = viewModelScope.launch {
            isGenerating = true
            statusText = "Image ban rahi hai… (10-40 sec)"
            try {
                val s = AppSettings.state.value
                val bytes = ImageGen.generate(prompt, s.imageModel, s.imageToken) { statusText = it }
                val file: File = withContext(Dispatchers.IO) {
                    ChatStore.newMediaFile("gen").also { it.writeBytes(bytes) }
                }
                messages = messages + ChatMessage(
                    role = Role.ASSISTANT,
                    text = prompt,
                    kind = "image",
                    attachments = listOf(Attachment(kind = "image", name = "generated.jpg", path = file.name))
                )
                galleryVersion++
            } catch (e: CancellationException) {
                messages = messages + ChatMessage(role = Role.ASSISTANT, text = "(roka gaya)", kind = "image", isError = true)
            } catch (e: Throwable) {
                messages = messages + ChatMessage(
                    role = Role.ASSISTANT,
                    text = e.message ?: "Image nahi ban payi",
                    kind = "image",
                    isError = true
                )
            } finally {
                persist(chatId)
                isGenerating = false
                statusText = null
                genJob = null
            }
        }
    }

    fun deleteGenerated(file: File) {
        file.delete()
        galleryVersion++
    }

    fun unloadModel() {
        runner.closeAll()
    }

    override fun onCleared() {
        genJob?.cancel()
        runner.closeAll()
        super.onCleared()
    }
}
