package com.ios27.island.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes native runtime ownership and keeps inference off the UI thread. */
class OgLocalEngine {
    private val lifecycleMutex = Mutex()
    private val generationMutex = Mutex()
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null

    val isLoaded: Boolean get() = engine != null

    suspend fun load(modelFile: File) = lifecycleMutex.withLock {
        require(modelFile.isFile) { "OG model file is missing" }
        if (engine != null) return@withLock
        val (instance, session) = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val runtime = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU()))
            runtime.initialize()
            val chat = runtime.createConversation(
                ConversationConfig(systemInstruction = Contents.of(
                    "You are OG, a concise, offline assistant on the user's phone. Be clear about uncertainty. " +
                        "Never claim to have performed a device action unless the app confirms it."
                ))
            )
            runtime to chat
        }
        engine = instance
        conversation = session
    }

    fun sendMessage(text: String): Flow<String> = flow {
        require(text.isNotBlank()) { "Message cannot be blank" }
        generationMutex.withLock {
            val active = checkNotNull(conversation) { "OG model is not loaded" }
            active.sendMessageAsync(text).collect { chunk -> emit(chunk.toString()) }
        }
    }.flowOn(Dispatchers.IO)

    /** Interrupts the current generation immediately; safe to invoke from the UI thread. */
    fun cancelGeneration() {
        runCatching { conversation?.cancelProcess() }
    }

    suspend fun close() = lifecycleMutex.withLock {
        cancelGeneration()
        generationMutex.withLock {
            conversation?.close()
            conversation = null
            engine?.close()
            engine = null
        }
    }
}
