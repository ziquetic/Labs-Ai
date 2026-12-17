package com.ziquetic.labsai.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class Role { USER, ASSISTANT }

/** kind: "image" for pictures, "file" for text files. [path] is a file name inside the media dir. */
data class Attachment(
    val kind: String,
    val name: String,
    val path: String? = null,
    val text: String? = null
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    /** "chat" (LLM) or "image" (image generation turn). */
    val kind: String = "chat",
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class Chat(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New chat",
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class ChatSummary(val id: String, val title: String, val updatedAt: Long)

object ChatStore {
    private lateinit var chatDir: File
    private lateinit var mediaDir: File
    private val _summaries = MutableStateFlow<List<ChatSummary>>(emptyList())
    val summaries: StateFlow<List<ChatSummary>> = _summaries

    fun init(context: Context) {
        val base = context.applicationContext.filesDir
        chatDir = File(base, "chats").also { it.mkdirs() }
        mediaDir = File(base, "media").also { it.mkdirs() }
        refresh()
    }

    fun mediaFile(name: String): File = File(mediaDir, name)

    fun newMediaFile(prefix: String, ext: String = "jpg"): File =
        File(mediaDir, "${prefix}_${UUID.randomUUID()}.$ext")

    fun refresh() {
        val list = chatDir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                ChatSummary(o.getString("id"), o.optString("title", "Chat"), o.optLong("updatedAt"))
            }.getOrNull()
        }.sortedByDescending { it.updatedAt }
        _summaries.value = list
    }

    fun load(id: String): Chat? = runCatching {
        val f = File(chatDir, "$id.json")
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        val msgs = o.optJSONArray("messages") ?: JSONArray()
        Chat(
            id = o.getString("id"),
            title = o.optString("title", "Chat"),
            updatedAt = o.optLong("updatedAt"),
            messages = (0 until msgs.length()).map { msgFromJson(msgs.getJSONObject(it)) }
        )
    }.getOrNull()

    fun save(chat: Chat) {
        runCatching {
            val o = JSONObject()
                .put("id", chat.id)
                .put("title", chat.title)
                .put("updatedAt", chat.updatedAt)
                .put("messages", JSONArray().also { arr -> chat.messages.forEach { arr.put(msgToJson(it)) } })
            val tmp = File(chatDir, "${chat.id}.json.tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(File(chatDir, "${chat.id}.json"))
        }
        refresh()
    }

    fun delete(id: String) {
        load(id)?.messages?.forEach { m ->
            // Keep generated pictures (they live on in the Images gallery); drop uploaded attachments.
            m.attachments.filter { it.kind == "image" && it.path?.startsWith("att_") == true }
                .forEach { a -> a.path?.let { File(mediaDir, it).delete() } }
        }
        File(chatDir, "$id.json").delete()
        refresh()
    }

    fun deleteAll() {
        chatDir.listFiles()?.forEach { it.delete() }
        mediaDir.listFiles { f -> f.name.startsWith("att_") }?.forEach { it.delete() }
        refresh()
    }

    fun rename(id: String, title: String) {
        val chat = load(id) ?: return
        save(chat.copy(title = title.ifBlank { chat.title }))
    }

    fun generatedImages(): List<File> =
        mediaDir.listFiles { f -> f.name.startsWith("gen_") }.orEmpty().sortedByDescending { it.lastModified() }

    private fun msgToJson(m: ChatMessage): JSONObject = JSONObject()
        .put("id", m.id)
        .put("role", m.role.name)
        .put("text", m.text)
        .put("kind", m.kind)
        .put("isError", m.isError)
        .put("createdAt", m.createdAt)
        .put("attachments", JSONArray().also { arr ->
            m.attachments.forEach { a ->
                arr.put(
                    JSONObject().put("kind", a.kind).put("name", a.name)
                        .put("path", a.path ?: JSONObject.NULL).put("text", a.text ?: JSONObject.NULL)
                )
            }
        })

    private fun msgFromJson(o: JSONObject): ChatMessage {
        val atts = o.optJSONArray("attachments") ?: JSONArray()
        return ChatMessage(
            id = o.optString("id", UUID.randomUUID().toString()),
            role = runCatching { Role.valueOf(o.getString("role")) }.getOrDefault(Role.USER),
            text = o.optString("text"),
            kind = o.optString("kind", "chat"),
            isError = o.optBoolean("isError"),
            createdAt = o.optLong("createdAt"),
            attachments = (0 until atts.length()).map {
                val a = atts.getJSONObject(it)
                Attachment(
                    kind = a.optString("kind"),
                    name = a.optString("name"),
                    path = if (a.isNull("path")) null else a.getString("path"),
                    text = if (a.isNull("text")) null else a.getString("text")
                )
            }
        )
    }
}
