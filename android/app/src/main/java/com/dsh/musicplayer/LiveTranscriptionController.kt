package com.dsh.musicplayer

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlinePunctuation
import com.k2fsa.sherpa.onnx.OnlinePunctuationConfig
import com.k2fsa.sherpa.onnx.OnlinePunctuationModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class TranscriptionUiState(
    val active: Boolean = false,
    val modelReady: Boolean = false,
    val punctuationReady: Boolean = false,
    val audioChunks: Long = 0,
    val partial: String = "",
    val lines: List<String> = emptyList(),
    val error: String? = null,
)

/** Owns sherpa native objects on one worker and never runs inference on Media3's audio thread. */
internal class LiveTranscriptionController(
    private val modelManager: AsrModelManager,
) {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MingJian-Sherpa").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val mutableState = MutableStateFlow(TranscriptionUiState())
    val state: StateFlow<TranscriptionUiState> = mutableState.asStateFlow()

    @Volatile
    private var generation = 0L

    @Synchronized
    fun start(stationKey: String) {
        if (mutableState.value.active && currentStation == stationKey) return
        val sameStation = lastStationKey == stationKey
        val previousLines = if (sameStation) mutableState.value.lines else emptyList()
        stopInternal(clearText = !sameStation)
        val location = modelManager.readyLocation()
        if (location == null) {
            mutableState.value = TranscriptionUiState(error = "本机模型尚未就绪")
            return
        }
        val myGeneration = ++generation
        currentStation = stationKey
        lastStationKey = stationKey
        val queue = ArrayBlockingQueue<AudioChunk>(8)
        mutableState.value = TranscriptionUiState(active = true, lines = previousLines)
        RadioAudioTap.start { chunk ->
            if (generation == myGeneration && !queue.offer(chunk)) {
                queue.poll()
                queue.offer(chunk)
            }
        }
        executor.execute { runSession(myGeneration, location, queue) }
    }

    @Synchronized
    fun stop(clearText: Boolean = false) {
        stopInternal(clearText)
    }

    @Synchronized
    fun close() {
        stopInternal(clearText = true)
        executor.shutdownNow()
    }

    private var currentStation: String? = null
    private var lastStationKey: String? = null

    private fun stopInternal(clearText: Boolean) {
        generation++
        currentStation = null
        if (clearText) lastStationKey = null
        RadioAudioTap.stop()
        mutableState.value = mutableState.value.copy(active = false, partial = "").let {
            if (clearText) TranscriptionUiState() else it
        }
    }

    private fun runSession(
        myGeneration: Long,
        location: AsrModelLocation,
        queue: ArrayBlockingQueue<AudioChunk>,
    ) {
        var recognizer: OnlineRecognizer? = null
        var stream: OnlineStream? = null
        var punctuation: OnlinePunctuation? = null
        try {
            val createdRecognizer = OnlineRecognizer(
                assetManager = (location as? AsrModelLocation.Bundled)?.assetManager,
                config = createConfig(location),
            )
            recognizer = createdRecognizer
            val createdStream = createdRecognizer.createStream()
            stream = createdStream
            val bundled = location as? AsrModelLocation.Bundled
            punctuation = if (bundled != null) {
                runCatching {
                    OnlinePunctuation(
                        assetManager = bundled.assetManager,
                        config = createPunctuationConfig(),
                    )
                }.getOrNull()
            } else null
            updateSession(myGeneration) {
                it.copy(modelReady = true, punctuationReady = punctuation != null)
            }
            var receivedChunks = 0L
            while (generation == myGeneration && !Thread.currentThread().isInterrupted) {
                val chunk = queue.poll(250, TimeUnit.MILLISECONDS) ?: continue
                if (generation != myGeneration) break
                receivedChunks += 1
                if (receivedChunks == 1L || receivedChunks % 20L == 0L) {
                    updateSession(myGeneration) { it.copy(audioChunks = receivedChunks) }
                }
                createdStream.acceptWaveform(chunk.samples, chunk.sampleRateHz)
                while (createdRecognizer.isReady(createdStream)) createdRecognizer.decode(createdStream)
                val text = createdRecognizer.getResult(createdStream).text
                val endpoint = createdRecognizer.isEndpoint(createdStream)
                publishText(myGeneration, text, endpoint, punctuation)
                if (endpoint) createdRecognizer.reset(createdStream)
            }
        } catch (error: Throwable) {
            synchronized(this) {
                if (generation == myGeneration && error !is InterruptedException) {
                    RadioAudioTap.stop()
                    generation++
                    currentStation = null
                    mutableState.value = TranscriptionUiState(
                        active = false,
                        lines = mutableState.value.lines,
                        error = "本机识别启动或运行失败：${error.message ?: error.javaClass.simpleName}",
                    )
                }
            }
        } finally {
            runCatching { stream?.release() }
            runCatching { punctuation?.release() }
            runCatching { recognizer?.release() }
        }
    }

    private fun publishText(
        myGeneration: Long,
        rawText: String,
        endpoint: Boolean,
        punctuation: OnlinePunctuation?,
    ) {
        val continuing = TranscriptionTextFormatter.continuesBlock(mutableState.value.lines)
        val text = TranscriptionTextFormatter.format(rawText, atSentenceStart = !continuing)
        val completed = if (endpoint && text.isNotEmpty() && punctuation != null &&
            TranscriptionTextFormatter.isEnglish(text)
        ) {
            runCatching { punctuation.addPunctuation(text) }
                .onFailure {
                    updateSession(myGeneration) { state -> state.copy(punctuationReady = false) }
                }
                .getOrDefault(text)
        } else text
        updateSession(myGeneration) { current ->
            if (endpoint) {
                current.copy(
                    partial = "",
                    lines = TranscriptionTextFormatter.appendBlocks(current.lines, completed),
                )
            } else if (current.partial != text) {
                current.copy(partial = text)
            } else {
                current
            }
        }
    }

    private fun updateSession(
        myGeneration: Long,
        update: (TranscriptionUiState) -> TranscriptionUiState,
    ) {
        synchronized(this) {
            if (generation == myGeneration) {
                mutableState.value = update(mutableState.value)
            }
        }
    }

    private fun createPunctuationConfig(): OnlinePunctuationConfig {
        val model = OnlinePunctuationModelConfig(
            cnnBilstm = "punct-en/model.int8.onnx",
            bpeVocab = "punct-en/bpe.vocab",
            numThreads = 1,
            debug = false,
            provider = "cpu",
        )
        return OnlinePunctuationConfig(model = model)
    }

    private fun createConfig(location: AsrModelLocation): OnlineRecognizerConfig {
        fun path(name: String): String = when (location) {
            is AsrModelLocation.Bundled -> "${location.directory}/$name"
            is AsrModelLocation.Files -> File(location.directory, name).absolutePath
        }
        val model = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(
                encoder = path("encoder-epoch-99-avg-1.int8.onnx"),
                decoder = path("decoder-epoch-99-avg-1.onnx"),
                joiner = path("joiner-epoch-99-avg-1.int8.onnx"),
            ),
            tokens = path("tokens.txt"),
            numThreads = 1,
            debug = false,
            provider = "cpu",
            modelType = "zipformer",
        )
        return OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80, dither = 0f),
            modelConfig = model,
            enableEndpoint = true,
            decodingMethod = "greedy_search",
        )
    }
}
