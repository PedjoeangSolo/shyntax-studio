package studio.shyntax.soundcraft.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class AudioLibraryItem(
    val id: String,
    val name: String,
    val category: String,
    val path: String,
    val bpm: Int?,
    val key: String?,
    val durationSec: Float,
    val tags: List<String>
)

class AudioLibraryRepository(private val context: Context) {
    private val cacheDir: File get() = File(context.filesDir, "library_cache").apply { mkdirs() }

    fun loadCatalog(): List<AudioLibraryItem> {
        return try {
            val jsonText = context.assets.open("audio/catalog.json").bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val tags = mutableListOf<String>()
                    o.optJSONArray("tags")?.let { ta ->
                        for (t in 0 until ta.length()) tags.add(ta.optString(t))
                    }
                    add(
                        AudioLibraryItem(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            category = o.optString("category"),
                            path = o.optString("path"),
                            bpm = if (o.isNull("bpm")) null else o.optInt("bpm"),
                            key = if (o.isNull("key")) null else o.optString("key"),
                            durationSec = o.optDouble("durationSec", 0.5).toFloat(),
                            tags = tags
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Extracts the requested asset WAV file into internal storage so AudioEngine and Waveforms can read it.
     */
    fun materializeToFile(item: AudioLibraryItem): File? {
        return try {
            val target = File(cacheDir, item.path.replace('/', '_'))
            if (!target.exists() || target.length() == 0L) {
                context.assets.open("audio/${item.path}").use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }
            target
        } catch (_: Exception) {
            null
        }
    }
}
