package app.textstatus

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/** Plain SharedPreferences persistence (no database library needed). */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("text_status", Context.MODE_PRIVATE)

    fun favFont(): String = sp.getString("favFont", "cairo") ?: "cairo"
    fun setFavFont(id: String) = sp.edit().putString("favFont", id).apply()

    fun favColors(): List<Int> = (sp.getString("favColors", "") ?: "").split(',').mapNotNull { it.toIntOrNull() }
    fun setFavColors(l: List<Int>) = sp.edit().putString("favColors", l.joinToString(",")).apply()

    fun hasDesign() = sp.contains("design")
    fun loadDesign(): Design =
        sp.getString("design", null)?.let { Design.fromJson(it) }
            ?: Design(fontId = favFont(), text = "")
    fun saveDesign(d: Design) = sp.edit().putString("design", d.toJson()).apply()

    fun history(): List<Design> {
        val a = try { JSONArray(sp.getString("history", "[]")) } catch (e: Exception) { JSONArray() }
        return (0 until a.length()).mapNotNull { Design.fromJson(a.getString(it)) }
    }
    private fun writeHistory(l: List<Design>) =
        sp.edit().putString("history", JSONArray(l.map { it.toJson() }).toString()).apply()
    fun addHistory(d: Design) { writeHistory((listOf(d) + history().filter { it != d }).take(30)) }
    fun removeHistory(d: Design) { writeHistory(history().filter { it != d }) }
}

/** Current design plus undo/redo stacks. Rapid edits with the same key (typing, dragging a slider) merge into one step. */
class Editor(private val store: Store) {
    var d by mutableStateOf(store.loadDesign()); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private val undoS = ArrayList<Design>()
    private val redoS = ArrayList<Design>()
    private var lastKey: String? = null
    private var lastT = 0L

    private fun sync() { canUndo = undoS.isNotEmpty(); canRedo = redoS.isNotEmpty() }

    fun change(key: String? = null, f: (Design) -> Design) {
        val n = f(d)
        if (n == d) return
        val now = SystemClock.uptimeMillis()
        if (key == null || key != lastKey || now - lastT > 1000) {
            undoS.add(d); if (undoS.size > 100) undoS.removeAt(0)
        }
        lastKey = key; lastT = now
        redoS.clear(); d = n; sync()
    }
    fun undo() { if (undoS.isEmpty()) return; redoS.add(d); d = undoS.removeAt(undoS.size - 1); lastKey = null; sync() }
    fun redo() { if (redoS.isEmpty()) return; undoS.add(d); d = redoS.removeAt(redoS.size - 1); lastKey = null; sync() }
    fun reset() = change { Design(text = it.text, fontId = store.favFont()) }
}
