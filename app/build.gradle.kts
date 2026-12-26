import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// This computer's own settings, see the README.
val mine = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) } }
// For a project inside a synced folder: iCloud makes second copies of build files, which then stop the build.
mine.getProperty("build.folder")?.let { layout.buildDirectory.set(File(it)) }

android {
    namespace = "app.tvhome"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "app.tvhome"
        minSdk = 26
        targetSdk = 36
        versionCode = 26
        versionName = "0.25.1"
        // The user's own free TMDB key, on a line of its own in tmdb-key.txt. Without it the search does not know which service has a film.
        val key = rootProject.file("tmdb-key.txt").takeIf { it.exists() }?.readLines()?.map { it.trim() }?.firstOrNull { Regex("[A-Za-z0-9._-]{20,400}").matches(it) }.orEmpty()
        buildConfigField("String", "TMDB_KEY", "\"$key\"")
        // Where the TV stands, for the weather, the sun of the screensaver and the streaming services. From local.properties.
        fun own(name: String, usual: String) = mine.getProperty("home.$name", usual).trim().replace("\"", "")
        buildConfigField("String", "PLACE", "\"${own("place", "Roma")}\"")
        buildConfigField("boolean", "PLACE_KNOWN", (own("place", "").isNotEmpty() && own("latitude", "").isNotEmpty() && own("longitude", "").isNotEmpty()).toString())
        buildConfigField("double", "LATITUDE", own("latitude", "41.90").toDouble().toString())
        buildConfigField("double", "LONGITUDE", own("longitude", "12.50").toDouble().toString())
        // The football team shown until another is chosen in the settings: ESPN's number for it, and its name. Empty means none.
        buildConfigField("String", "TEAM", "\"${own("team", "")}\"")
        buildConfigField("String", "TEAM_NAME", "\"${own("team.name", "")}\"")
        buildConfigField("String", "COUNTRY", "\"${own("country", "IT")}\"")
    }
    // The version for the TV: optimised, and signed with this Mac's debug key so that it can replace earlier installs.
    buildTypes { release {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.getByName("debug")
    } }
    buildFeatures { buildConfig = true }
    // Pictures that are not part of the project, such as app logos. The folder may be missing: then the apps' own banners are shown.
    sourceSets["main"].res.srcDir("src/personal/res")
    // android.graphics.Color is only a stub in plain unit tests.
    testOptions { unitTests.isReturnDefaultValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // Android's own org.json is an empty shell in unit tests
}
kotlin { jvmToolchain(17) }
