package app.tvhome

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** What was chosen on the TV, as text: for tools/tv-backup.sh and tools/tv-restore.sh. */
object Backup {
    private const val VERSION = 1

    /** Whether a value belongs in a backup. Loaded pictures, scores and searches do not: they come back by themselves or are nobody's business. */
    fun keeps(store: String, key: String) = when (store) {
        "home" -> !key.startsWith("demo_") && key != "asked" && key != "recent" && key != "watch_hidden"
        "football" -> key == "team" || key == "team_name"
        "weather" -> key == "place" || key == "latitude" || key == "longitude"
        else -> false
    }
    val STORES = listOf("home", "football", "weather")

    fun write(all: Map<String, Map<String, Any?>>): String {
        val stores = JSONObject()
        all.forEach { (store, values) ->
            val o = JSONObject()
            values.filterKeys { keeps(store, it) }.toSortedMap().forEach { (key, v) ->
                val (kind, value) = when (v) {
                    is Boolean -> "yes" to v; is Int -> "int" to v; is Long -> "long" to v; is Float -> "float" to v.toDouble(); is String -> "text" to v
                    is Set<*> -> "set" to JSONArray(v.map { it.toString() }.sorted())
                    else -> return@forEach
                }
                o.put(key, JSONArray().put(kind).put(value))
            }
            stores.put(store, o)
        }
        return JSONObject().put("la-mia-home", VERSION).put("settings", stores).toString()
    }

    /** Null when this is not a backup of this app. A single value that makes no sense is left out. */
    fun read(json: String): Map<String, Map<String, Any>>? = try {
        val all = JSONObject(json)
        if (all.getInt("la-mia-home") > VERSION) null else all.getJSONObject("settings").let { stores ->
            STORES.filter(stores::has).associateWith { store ->
                val o = stores.getJSONObject(store); val values = HashMap<String, Any>()
                for (key in o.keys()) if (keeps(store, key)) try {
                    val v = o.getJSONArray(key)
                    values[key] = when (v.getString(0)) {
                        "yes" -> v.getBoolean(1); "int" -> v.getInt(1); "long" -> v.getLong(1); "float" -> v.getDouble(1).toFloat(); "text" -> v.getString(1)
                        "set" -> v.getJSONArray(1).let { l -> (0 until l.length()).map(l::getString).toSet() }
                        else -> continue
                    }
                } catch (e: Exception) { }
                values
            }
        }
    } catch (e: Exception) { null }

    fun save(c: Context) = write(STORES.associateWith { c.getSharedPreferences(it, Context.MODE_PRIVATE).all })

    /** Everything as it was in the backup: what is not in it goes back to its usual value. */
    fun restore(c: Context, json: String): Boolean {
        val all = read(json) ?: return false
        return all.map { (store, values) ->
            val p = c.getSharedPreferences(store, Context.MODE_PRIVATE); val e = p.edit()
            p.all.keys.filter { keeps(store, it) }.forEach { e.remove(it) }
            if (store == "weather") e.remove("at") // the weather of the other place
            values.forEach { (key, v) -> e.put(key, v) }
            e.commit()
        }.all { it }
    }

    @Suppress("UNCHECKED_CAST")
    private fun SharedPreferences.Editor.put(key: String, v: Any) { when (v) {
        is Boolean -> putBoolean(key, v); is Int -> putInt(key, v); is Long -> putLong(key, v); is Float -> putFloat(key, v); is String -> putString(key, v); is Set<*> -> putStringSet(key, v as Set<String>)
    } }
}

/**
 * Answers a computer the TV has approved, and nobody else: the manifest asks for the DUMP permission, which apps cannot get.
 *   adb shell am broadcast -n app.tvhome/.BackupReceiver -a app.tvhome.SAVE
 *   adb shell am broadcast -n app.tvhome/.BackupReceiver -a app.tvhome.RESTORE --es settings TEXT
 * The pictures of one's own go beside them: PICTURES, PICTURE and PUT.
 */
class BackupReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            "app.tvhome.SAVE" -> { resultCode = 1; resultData = Base64.encodeToString(Backup.save(c).toByteArray(), Base64.NO_WRAP) }
            // The pictures that somebody chose for apps: their names, then each in parts.
            "app.tvhome.PICTURES" -> { resultCode = 1; resultData = OwnPicture.names(c).joinToString(" ") }
            "app.tvhome.PICTURE" -> { resultCode = 1; resultData = Base64.encodeToString(OwnPicture.part(c, i.getStringExtra("name").orEmpty(), i.getIntExtra("part", 0)), Base64.NO_WRAP) }
            "app.tvhome.PUT" -> {
                val done = try { OwnPicture.put(c, i.getStringExtra("name").orEmpty(), i.getBooleanExtra("first", false), i.getBooleanExtra("last", false), Base64.decode(i.getStringExtra("data").orEmpty(), Base64.DEFAULT)) } catch (e: Exception) { false }
                resultCode = if (done) 1 else 2; resultData = if (done) "taken" else "not taken"
            }
            "app.tvhome.REPORT" -> { resultCode = 1; resultData = Base64.encodeToString(Report.text(c).toByteArray(), Base64.NO_WRAP) }
            "app.tvhome.RESTORE" -> {
                val json = try { String(Base64.decode(i.getStringExtra("settings").orEmpty(), Base64.DEFAULT)) } catch (e: IllegalArgumentException) { "" }
                val done = Backup.restore(c, json); resultCode = if (done) 1 else 2; resultData = if (done) "restored" else "not a backup of La mia Home"
                if (done) MainActivity.again()
            }
        }
    }
}
