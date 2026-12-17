package com.ziquetic.labsai.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.ziquetic.labsai.data.Processor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** One turn of earlier chat history, used to rebuild the conversation state. */
data class HistoryTurn(val isUser: Boolean, val text: String)

/** Thin wrapper around the LiteRT-LM engine: loads the model once and keeps one Conversation alive. */
class LlmRunner(private val context: Context) {

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var conversationKey: String? = null
    private var loadedPath: String? = null
    private var loadedProcessor: Processor? = null

    /** Which backend actually ended up being used ("GPU" / "CPU"). */
    var activeBackend: String = ""
        private set

    val isLoaded: Boolean get() = engine != null

    suspend fun ensureLoaded(modelPath: String, processor: Processor) = withContext(Dispatchers.IO) {
        if (engine != null && loadedPath == modelPath && loadedProcessor == processor) return@withContext
        closeAll()

        val order = when (processor) {
            Processor.AUTO -> listOf(Processor.GPU, Processor.CPU)
            Processor.GPU -> listOf(Processor.GPU)
            Processor.CPU -> listOf(Processor.CPU)
        }
        var lastError: Throwable? = null
        for (p in order) {
            var candidate: Engine? = null
            try {
                val backend = if (p == Processor.GPU) Backend.GPU() else Backend.CPU()
                val vision = if (p == Processor.GPU) Backend.GPU() else Backend.CPU()
                val config = EngineConfig(
                    modelPath = modelPath,
                    backend = backend,
                    visionBackend = vision,
                    cacheDir = context.cacheDir.path
                )
                candidate = Engine(config)
                candidate.initialize()
                engine = candidate
                loadedPath = modelPath
                loadedProcessor = processor
                activeBackend = p.name
                return@withContext
            } catch (t: Throwable) {
                lastError = t
                runCatching { candidate?.close() }
            }
        }
        throw lastError ?: IllegalStateException("Model load nahi ho paya")
    }

    /**
     * Makes sure a Conversation exists whose internal state matches [key]. When the key differs
     * (new chat, edited/regenerated chat, changed settings) a fresh conversation is created and
     * [history] is replayed into it.
     */
    fun prepare(key: String, systemPrompt: String, temperature: Float, history: List<HistoryTurn>) {
        val e = engine ?: throw IllegalStateException("Model load nahi hua")
        if (conversation != null && conversationKey == key) return
        conversation?.let { runCatching { it.close() } }
        conversation = null
        conversationKey = null

        val initial = history.map { if (it.isUser) Message.user(it.text) else Message.model(it.text) }
        val config = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt),
            initialMessages = initial,
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature.toDouble())
        )
        conversation = e.createConversation(config)
        conversationKey = key
    }

    /** Streams the reply as text chunks. */
    fun send(parts: List<Content>): Flow<String> {
        val c = conversation ?: throw IllegalStateException("Conversation ready nahi hai")
        return c.sendMessageAsync(Contents.of(parts)).map { it.toString() }.flowOn(Dispatchers.Default)
    }

    /**
     * A short, stateless request (used to turn Hinglish into an English image prompt). The engine
     * handles one conversation at a time, so the chat conversation is dropped first; the next chat
     * turn rebuilds it from the saved history.
     */
    suspend fun oneShot(systemPrompt: String, userText: String, temperature: Float = 0.3f): String =
        withContext(Dispatchers.Default) {
            val e = engine ?: throw IllegalStateException("Model load nahi hua")
            invalidateConversation()
            val config = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = temperature.toDouble())
            )
            val c = e.createConversation(config)
            try {
                val sb = StringBuilder()
                c.sendMessageAsync(Contents.of(listOf<Content>(Content.Text(userText)))).collect { sb.append(it.toString()) }
                sb.toString().trim()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                runCatching { c.cancelProcess() }
                throw ce
            } finally {
                runCatching { c.close() }
            }
        }

    /** Asks the engine to stop the reply that is currently being generated (if any). */
    fun cancelGeneration() {
        runCatching { conversation?.cancelProcess() }
    }

    /** Call after a reply finished so the next turn can reuse the live conversation. */
    fun commit(newKey: String) {
        if (conversation != null) conversationKey = newKey
    }

    /** Drops the conversation (after stop / error) so it is rebuilt from history next time. */
    fun invalidateConversation() {
        conversation?.let { runCatching { it.close() } }
        conversation = null
        conversationKey = null
    }

    fun closeAll() {
        invalidateConversation()
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedPath = null
        loadedProcessor = null
    }
}
