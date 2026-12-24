package app.tvhome

import android.graphics.Color

enum class Scene { CONSOLE, HANDHELD, CINEMA, PLAY, ANIME, STARRY, SCREENS, FOOTBALL, EQUALIZER, VINYL, SHIELD, OWN }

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
    /** Consoles only: words in the name the device reports over HDMI. */
    val hdmiNames: List<String> = emptyList(),
    /** Consoles only: the port to assume when the device does not say its name. */
    val usualPort: String? = null,
) {
    val isConsole get() = packages.isEmpty()
}

/** A console gets a tile, in front of the apps, while it is on. */
val CONSOLES = listOf(
    Tile("PlayStation 5", "", Scene.CONSOLE, Color.rgb(46, 116, 255), Color.rgb(0, 70, 184), hdmiNames = listOf("ps5", "playstation"), logo = "logo_ps5"),
    Tile("Switch 2", "", Scene.HANDHELD, Color.rgb(255, 78, 70), Color.rgb(230, 0, 18), hdmiNames = listOf("switch", "nintendo"), usualPort = "HDMI 2", logo = "logo_switch2"),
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
