package app.tvhome

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private fun JSONArray?.items(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

/** A goal or a red card. home: for which side it counts, so an own goal is with the team that profits. */
data class Moment(val minute: String, val who: String, val home: Boolean, val red: Boolean = false, val note: String = "")
data class Player(val number: String, val name: String)
data class Squad(val formation: String, val first: List<Player>)
/** One line of the statistics, with the share of the home side from 0 to 1. */
data class Stat(val name: String, val home: String, val away: String, val share: Float)
data class Standing(val rank: Int, val team: String, val id: String, val played: Int, val points: String)

/** All there is to know about one match. Everything may be missing: line-ups come an hour before, statistics from the kick-off on. */
data class MatchInfo(val ground: String = "", val referee: String = "", val moments: List<Moment> = emptyList(), val home: Squad? = null, val away: Squad? = null,
    val stats: List<Stat> = emptyList(), val table: List<Standing> = emptyList(), val homeForm: String = "", val awayForm: String = "") {
    companion object {
        fun parse(json: String): MatchInfo {
            val d = JSONObject(json)
            val sides = d.optJSONObject("header")?.optJSONArray("competitions").items().firstOrNull()?.optJSONArray("competitors").items()
            val homeId = sides.firstOrNull { it.optString("homeAway") == "home" }?.optString("id").orEmpty()
            fun form(side: String) = sides.firstOrNull { it.optString("homeAway") == side }?.optJSONObject("team")?.optString("form").orEmpty().filter { it in "WDL" }
            val game = d.optJSONObject("gameInfo"); val venue = game?.optJSONObject("venue")
            val moments = d.optJSONArray("keyEvents").items().mapNotNull { e ->
                val type = e.optJSONObject("type")?.optString("type").orEmpty()
                val goal = e.optBoolean("scoringPlay") && !e.optBoolean("shootout"); val red = type == "red-card"
                if (!goal && !red) return@mapNotNull null
                val who = e.optJSONArray("participants").items().firstOrNull()?.optJSONObject("athlete")?.optString("displayName").orEmpty()
                val note = if (type.startsWith("own-goal")) tr("own goal") else if (type.startsWith("penalty")) tr("penalty") else ""
                Moment(e.optJSONObject("clock")?.optString("displayValue").orEmpty().replace("'", "").let { if (it.isEmpty()) "" else "$it'" }, who, e.optJSONObject("team")?.optString("id") == homeId, red, note)
            }
            fun squad(side: String) = d.optJSONArray("rosters").items().firstOrNull { it.optString("homeAway") == side }?.let { r ->
                val first = r.optJSONArray("roster").items().filter { it.optBoolean("starter") }.map { Player(it.optString("jersey"), it.optJSONObject("athlete")?.optString("displayName").orEmpty()) }
                if (first.isEmpty()) null else Squad(r.optString("formation"), first)
            }
            val teams = d.optJSONObject("boxscore")?.optJSONArray("teams").items()
            fun numbers(side: String) = teams.firstOrNull { it.optString("homeAway") == side }?.optJSONArray("statistics").items().associate { it.optString("name") to it.optString("displayValue") }
            val h = numbers("home"); val a = numbers("away")
            val stats = listOf("possessionPct" to tr("Possession"), "totalShots" to tr("Shots"), "shotsOnTarget" to tr("Shots on target"), "wonCorners" to tr("Corners"), "foulsCommitted" to tr("Fouls"), "yellowCards" to tr("Yellow cards")).mapNotNull { (key, name) ->
                val x = h[key]?.toFloatOrNull() ?: return@mapNotNull null; val y = a[key]?.toFloatOrNull() ?: return@mapNotNull null
                val sign = if (key == "possessionPct") "%" else ""
                Stat(name, "${x.roundToInt()}$sign", "${if (key == "possessionPct") 100 - x.roundToInt() else y.roundToInt()}$sign", if (x + y == 0f) .5f else x / (x + y))
            }
            val table = d.optJSONObject("standings")?.optJSONArray("groups").items().map { g -> g.optJSONObject("standings")?.optJSONArray("entries").items().map { e ->
                val s = e.optJSONArray("stats").items().associate { it.optString("name") to it.optString("displayValue") }
                fun n(key: String) = s[key]?.toDoubleOrNull()?.toInt() ?: 0
                Standing(n("rank"), Football.name(e.optString("team")), e.optString("id"), n("gamesPlayed"), "${n("points")}")
            }.sortedBy { it.rank } }.firstOrNull { g -> g.any { it.id == homeId } }.orEmpty()
            return MatchInfo(listOf(venue?.optString("fullName"), venue?.optJSONObject("address")?.optString("city")).filterNot { it.isNullOrEmpty() }.joinToString(", "),
                game?.optJSONArray("officials").items().firstOrNull { it.optJSONObject("position")?.optString("name") == "Referee" }?.optString("displayName").orEmpty(),
                moments, squad("home"), squad("away"), if (d.optJSONArray("keyEvents").items().isEmpty()) emptyList() else stats, table, form("home"), form("away"))
        }

        /** The one of several tables that belongs to a match: with both teams, else that of the team one follows, else that of the home side. */
        fun table(all: List<Table>, home: String, away: String, mine: Set<String>): Table? {
            fun with(id: String) = all.firstOrNull { t -> t.rows.any { it.id == id } }
            return all.firstOrNull { t -> t.rows.any { it.id == home } && t.rows.any { it.id == away } } ?: with(if (away in mine && home !in mine) away else home) ?: with(away)
        }

        /** Whether lines are left out in front of this one. */
        fun gap(table: List<Standing>, part: List<Standing>, i: Int) = i > 0 && table.indexOf(part[i]) > table.indexOf(part[i - 1]) + 1

        /** The part of the table that matters for a match: around both teams, at most `room` lines. */
        fun part(table: List<Standing>, home: String, away: String, room: Int = 8): List<Standing> {
            val at = table.indices.filter { table[it].id == home || table[it].id == away }
            if (at.isEmpty() || table.size <= room) return table.take(room)
            if (at.last() - at.first() < room) return (at.first() - (room - (at.last() - at.first() + 1)) / 2).coerceIn(0, table.size - room).let { table.subList(it, it + room) }
            // Too far apart: half the lines around each.
            val half = room / 2
            return at.flatMap { i -> (i - half / 2).coerceIn(0, table.size - half).let { table.subList(it, it + half) } }.distinct()
        }
    }
}
