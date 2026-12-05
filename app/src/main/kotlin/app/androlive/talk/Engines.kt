package app.androlive.talk

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Où en est Gemini Nano sur ce téléphone. */
sealed interface NanoState {
    data object Checking : NanoState
    data object Available : NanoState
    data object Downloadable : NanoState
    data class Downloading(val megabytes: Long?) : NanoState
    data object Unavailable : NanoState
    data class Failed(val reason: String) : NanoState
}

/**
 * Gemini Nano via ML Kit (AICore). Chaque appel est protégé : sur un téléphone sans AICore,
 * ou si le modèle n'est pas prêt, on obtient un état ou null, jamais un plantage.
 */
class NanoEngine {
    private var model: GenerativeModel? = null

    private fun client(): GenerativeModel = model ?: Generation.getClient().also { model = it }

    suspend fun state(): NanoState = try {
        when (client().checkStatus()) {
            FeatureStatus.AVAILABLE -> NanoState.Available
            FeatureStatus.DOWNLOADABLE -> NanoState.Downloadable
            FeatureStatus.DOWNLOADING -> NanoState.Downloading(null)
            else -> NanoState.Unavailable
        }
    } catch (e: Throwable) {
        NanoState.Failed(e.message ?: e.javaClass.simpleName)
    }

    fun download(): Flow<NanoState> = flow {
        emit(NanoState.Downloading(0))
        emitAll(
            client().download().map { s ->
                when (s) {
                    is DownloadStatus.DownloadStarted -> NanoState.Downloading(0)
                    is DownloadStatus.DownloadProgress -> NanoState.Downloading(s.totalBytesDownloaded / 1_000_000)
                    is DownloadStatus.DownloadCompleted -> NanoState.Available
                    is DownloadStatus.DownloadFailed -> NanoState.Failed(s.e.message ?: "échec du téléchargement")
                    else -> NanoState.Downloading(null)
                }
            },
        )
    }.catch { e -> emit(NanoState.Failed(e.message ?: e.javaClass.simpleName)) }

    /** La réponse brute du modèle ; lève une exception si Nano refuse (le Talker s'en charge). */
    suspend fun generate(prompt: String): String? {
        val response = client().generateContent(
            generateContentRequest(TextPart(prompt)) {
                temperature = 0.8f
                topK = 20
                maxOutputTokens = 96
            },
        )
        return response.candidates.firstOrNull()?.text
    }
}

/**
 * Gemini en ligne (Google AI Studio), avec la clé du joueur. Désactivé par défaut.
 * Alias « latest » : suit le dernier Flash-Lite sans changer le code.
 */
class CloudEngine(private val model: String = "gemini-flash-lite-latest") {
    suspend fun generate(apiKey: String, prompt: String): String? = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "pas de clé API" }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("temperature", 0.9).put("maxOutputTokens", 400))
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("HTTP $code ${err.take(160)}")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val parts = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                ?: return@withContext null
            buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    append(part.optString("text"))
                }
            }.ifBlank { null }
        } finally {
            conn.disconnect()
        }
    }
}
