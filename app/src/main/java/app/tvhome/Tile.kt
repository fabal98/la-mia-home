package app.tvhome

import android.graphics.Color

enum class Scene { CONSOLE, HANDHELD, PAD, DECK, CINEMA, PLAY, ANIME, STARRY, SCREENS, FOOTBALL, EQUALIZER, VINYL, SHIELD, OWN, LIGHT, PHOTO }

/**
 * One tile of the home screen: the original logo on a plain face. Without a logo here, an installed app
 * shows its own banner, and one that is not installed its name in ink.
 */
class Tile(
    val name: String,
    val subtitle: String,
    val scene: Scene,
    val accent: Int,
    val face: Int,
    val ink: Int = Color.WHITE,
    val packages: List<String> = emptyList(),
    /** Name of a picture in app/src/personal/res/drawable-nodpi. Used if it is there. */
    val logo: String = "",
    /** Consoles only: words in the name the device reports over HDMI, small and without spaces. The longest that fits decides. */
    val hdmiNames: List<String> = emptyList(),
    /** What was chosen on the TV for this app. */
    val dress: Dress = Dress.NONE,
) {
    fun dressed(d: Dress) = if (d == Dress.NONE) this else Tile(name, subtitle, d.scene ?: scene, d.shade?.colour ?: accent, face, ink, packages, logo, hdmiNames, d)
    /** The same app, however it is dressed. */
    fun same(t: Tile) = name == t.name && packages == t.packages
    val isConsole get() = packages.isEmpty()
    /** Whether there is a page with new games for this console. */
    val news get() = isConsole && scene != Scene.DECK
}

/** A console gets a tile, in front of the apps, while it is on. */
val CONSOLES = listOf(
    Tile("PlayStation 5", "", Scene.CONSOLE, Color.rgb(46, 116, 255), Color.rgb(0, 70, 184), hdmiNames = listOf("ps5", "playstation"), logo = "logo_ps5"),
    Tile("PlayStation 4", "", Scene.CONSOLE, Color.rgb(58, 104, 226), Color.rgb(0, 48, 135), hdmiNames = listOf("ps4", "playstation4"), logo = "logo_ps4"),
    Tile("Switch 2", "", Scene.HANDHELD, Color.rgb(255, 78, 70), Color.rgb(230, 0, 18), hdmiNames = listOf("switch2", "nintendoswitch2"), logo = "logo_switch2"),
    Tile("Switch", "", Scene.HANDHELD, Color.rgb(255, 78, 70), Color.rgb(230, 0, 18), hdmiNames = listOf("switch", "nintendo"), logo = "logo_switch"),
    Tile("Xbox", "", Scene.PAD, Color.rgb(62, 190, 74), Color.rgb(16, 124, 16), hdmiNames = listOf("xbox"), logo = "logo_xbox"),
    Tile("Steam Deck", "", Scene.DECK, Color.rgb(84, 150, 226), Color.rgb(27, 40, 56), hdmiNames = listOf("steamdeck"), logo = "logo_steamdeck"),
)

/** The apps the home screen starts with. On the TV, others can be added, and these removed or moved. */
val APPS = listOf(
    Tile("Netflix", "Films and series", Scene.CINEMA, Color.rgb(214, 26, 36), Color.WHITE, Color.rgb(214, 16, 28), listOf("com.netflix.ninja"), logo = "logo_netflix"),
    Tile("YouTube", "Videos and subscriptions", Scene.PLAY, Color.rgb(255, 48, 64), Color.WHITE, Color.rgb(24, 24, 28), listOf("com.google.android.youtube.tv")),
    Tile("Crunchyroll", "Anime", Scene.ANIME, Color.rgb(255, 106, 18), Color.rgb(255, 94, 0), packages = listOf("com.crunchyroll.crunchyroid"), logo = "logo_crunchyroll"),
    Tile("Disney+", "Films and series", Scene.STARRY, Color.rgb(32, 178, 190), Color.rgb(8, 62, 92), packages = listOf("com.disney.disneyplus"), logo = "logo_disney"),
    Tile("Prime Video", "Films and series", Scene.SCREENS, Color.rgb(30, 140, 255), Color.rgb(7, 121, 255), packages = listOf("com.amazon.amazonvideo.livingroom"), logo = "logo_prime"),
    Tile("DAZN", "Live sport", Scene.FOOTBALL, Color.rgb(226, 240, 60), Color.rgb(247, 255, 26), packages = listOf("com.dazn"), logo = "logo_dazn"),
    Tile("Spotify", "Music and podcasts", Scene.EQUALIZER, Color.rgb(30, 215, 96), Color.rgb(18, 18, 18), Color.rgb(30, 215, 96), listOf("com.spotify.tv.android"), logo = "logo_spotify"),
    Tile("YouTube Music", "Music", Scene.VINYL, Color.rgb(236, 40, 98), Color.WHITE, Color.rgb(24, 24, 28), listOf("com.google.android.youtube.tvmusic"), logo = "logo_ytmusic"),
    Tile("NordVPN", "VPN", Scene.SHIELD, Color.rgb(62, 95, 255), Color.WHITE, packages = listOf("com.nordvpn.android"), logo = "logo_nordvpn"),
)
