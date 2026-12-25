package app.tvhome

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** What the TV reports about one input. */
data class Port(
    val id: String,
    val label: String,
    val custom: String? = null,
    val parentId: String? = null,
    val hdmi: Boolean = true,
    val state: Int = TvInputManager.INPUT_STATE_CONNECTED_STANDBY,
)

/** One input as listed in the left menu. connected == null: the TV gives no reliable answer. */
data class InputRow(val id: String, val title: String, val detail: String, val connected: Boolean?) {
    /** "HDMI 2", also when the row carries a device name. */
    val port get() = detail.ifEmpty { title }
}

/**
 * HDMI and AV inputs. The rules in rows() and the way open() picks the TV app follow
 * github.com/Gathin23/cleanyourtv (MIT, see NOTICE).
 */
object Inputs {
    /** TCL's TV app, which shows the HDMI picture. */
    const val TV_APP = "com.tcl.tv"

    fun rows(ports: List<Port>): List<InputRow> {
        val ids = ports.map { it.id }.toSet()
        // A device that says its name over HDMI (a PS5) is an input of its own, "inside" its port.
        val devices = ports.filter { it.parentId in ids }.groupBy { it.parentId }
        val sockets = ports.filter { it.parentId !in ids }
            .sortedWith(compareBy({ !it.hdmi }, { it.label.lowercase() }))
        val hdmi = sockets.filter { it.hdmi }
        // Some TVs call every port connected, even empty ones: then the state means nothing.
        val unreliable = hdmi.size > 1 && hdmi.all { it.state == TvInputManager.INPUT_STATE_CONNECTED }
        // A device that says its name is really there, whatever is said about the ports.
        fun connected(p: Port, named: Boolean = false) = when {
            !p.hdmi || unreliable && !named -> null
            p.state == TvInputManager.INPUT_STATE_CONNECTED -> true
            p.state == TvInputManager.INPUT_STATE_DISCONNECTED -> false
            else -> null // TCL reports "standby" for empty ports too
        }
        return sockets.flatMap { s ->
            val port = if (s.hdmi && !s.label.contains("HDMI", true)) "HDMI ${s.label}" else s.label
            val given = s.custom?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != port }
            val inside = devices[s.id].orEmpty()
            if (inside.isEmpty()) listOf(InputRow(s.id, given ?: port, if (given != null) port else "", connected(s)))
            else inside.map { d ->
                val name = d.custom?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: given ?: d.label
                InputRow(d.id, name, port, connected(d.copy(hdmi = true), named = true))
            }
        }
    }

    /** What can be chosen for an input besides the consoles, as it is stored. */
    const val ELSE = "-"
    val OTHERS = listOf("PC", "box", "sound", "disc")
    fun other(name: String) = when (name) { "box" -> tr("TV box"); "sound" -> tr("Receiver or soundbar"); "disc" -> tr("Blu-ray player"); else -> name }

    /** Which console is on this input: chosen by hand, else the name it reports. Never guessed: on another TV the same port has something else. */
    fun console(r: InputRow, chosen: String?): Tile? {
        if (chosen != null) return CONSOLES.firstOrNull { it.name == chosen }
        val name = r.title.lowercase().replace(" ", "")
        return CONSOLES.flatMap { c -> c.hdmiNames.filter { it in name }.map { c to it.length } }.maxByOrNull { it.second }?.first
    }

    private fun manager(c: Context) = c.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager

    fun read(c: Context): List<InputRow> = try {
        val m = manager(c)
        rows(m?.tvInputList.orEmpty().filter { it.isPassthroughInput && !it.isHidden(c) }.map {
            Port(it.id, it.loadLabel(c)?.toString() ?: it.id, it.loadCustomLabel(c)?.toString(), it.parentId,
                it.type == TvInputInfo.TYPE_HDMI, m!!.getInputState(it.id))
        })
    } catch (e: RuntimeException) { emptyList() }

    fun watch(c: Context, callback: TvInputManager.TvInputCallback, handler: android.os.Handler) {
        manager(c)?.registerCallback(callback, handler)
    }

    fun unwatch(c: Context, callback: TvInputManager.TvInputCallback) { manager(c)?.unregisterCallback(callback) }

    /** Returns false when nothing on the TV can show this input. */
    fun open(c: Context, id: String): Boolean {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(TvContract.buildChannelUriForPassthroughInput(id), "vnd.android.cursor.item/channel")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // TCL's app first: another app could claim the same address and Android would ask which one to use.
        for (i in listOf(Intent(view).setPackage(TV_APP), view)) try {
            c.startActivity(i); return true
        } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        return false
    }

    /** Invented inputs for the emulator, which has none. on: names of the consoles that are switched on. */
    fun demo(on: String) = listOf(
        Port("d/HW1", "HDMI 1", custom = "PS5", state = if ("ps5" in on) TvInputManager.INPUT_STATE_CONNECTED else TvInputManager.INPUT_STATE_DISCONNECTED),
        Port("d/HW2", "HDMI 2", custom = if ("switch" in on) "Nintendo Switch 2" else null, state = if ("switch" in on) TvInputManager.INPUT_STATE_CONNECTED else TvInputManager.INPUT_STATE_CONNECTED_STANDBY),
        Port("d/HW3", "HDMI 3", custom = if ("xbox" in on) "Xbox" else null, state = if ("xbox" in on) TvInputManager.INPUT_STATE_CONNECTED else TvInputManager.INPUT_STATE_DISCONNECTED),
        Port("d/HW4", "HDMI 4", custom = if ("deck" in on) "Steam Deck" else null, state = if ("deck" in on) TvInputManager.INPUT_STATE_CONNECTED else TvInputManager.INPUT_STATE_CONNECTED_STANDBY),
        Port("d/HW5", "AV", hdmi = false, state = TvInputManager.INPUT_STATE_CONNECTED),
    )
}
