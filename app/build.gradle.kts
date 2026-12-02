import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// [Fuki] klíč k Gemini se bere z local.properties (ten se na GitHub nenahrává):
//   gemini.key=AIza....
//   gemini.model=gemini-3.5-flash-lite   (nepovinné)
val mistni = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "cz.titulky.tv"
    compileSdk = 34

    defaultConfig {
        // Druhá, samostatná verze vedle hlavní: sestavení s -PidSuffix=.tablet -PappLabel="PlayCaptionAI Tablet"
        // (má vlastní ID, nastavení i oprávnění, takže se instaluje vedle původní aplikace)
        val idSuffix = (project.findProperty("idSuffix") as String?) ?: ""
        val captio = idSuffix == ".tablet"
        applicationId = "cz.titulky.tv.fuki" + idSuffix
        manifestPlaceholders["appLabel"] = (project.findProperty("appLabel") as String?) ?: "@string/app_name"
        // verze Captio: vlastní ikona a banner pro televizi a skleněný vzhled
        manifestPlaceholders["appIcon"] = if (captio) "@drawable/captio_ikona_adaptivni" else "@drawable/gamelingo_ikona"
        manifestPlaceholders["appBanner"] = if (captio) "@drawable/captio_tv_banner" else "@drawable/gamelingo_banner"
        buildConfigField("boolean", "CAPTIO", captio.toString())
        minSdk = 26
        targetSdk = 34
        // [Fuki] versionCode = 100 + číslo verze Fuki (každá nová verze musí mít vyšší číslo kvůli aktualizacím)
        versionCode = 110
        versionName = "0.22"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GEMINI_KEY", "\"" + mistni.getProperty("gemini.key", "") + "\"")
        buildConfigField("String", "GEMINI_MODEL", "\"" + mistni.getProperty("gemini.model", "gemini-3.5-flash-lite") + "\"")
        // jen procesory, které mají televize (ARM) – aplikace je tak o třetinu menší
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }
    buildFeatures { buildConfig = true }
    // [Fuki] podpis vydání: klíč z proměnných prostředí (GitHub Actions – Secrets) nebo z local.properties
    val klicSoubor = System.getenv("KEYSTORE_FILE") ?: mistni.getProperty("keystore.file")
    signingConfigs {
        if (klicSoubor != null && file(klicSoubor).exists()) create("vydani") {
            storeFile = file(klicSoubor)
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: mistni.getProperty("keystore.password")
            keyAlias = System.getenv("KEY_ALIAS") ?: mistni.getProperty("key.alias")
            keyPassword = System.getenv("KEY_PASSWORD") ?: mistni.getProperty("key.password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("vydani")?.let { signingConfig = it }
        }
    }
    // kontrola "lint" při podepsaném sestavení padá na novém Javě (25) → vypnout, aplikaci neovlivní
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    testImplementation("org.json:json:20240303")
    implementation("com.github.mwiede:jsch:2.28.8")
    implementation("androidx.core:core-ktx:1.13.1")
    // Překlad přímo v televizi – zdarma, bez limitu (Google ML Kit)
    implementation("com.google.mlkit:translate:17.0.3")
    // Čtení textu z obrazu – zdarma, v televizi, bez stahování (Google ML Kit)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Rozpoznání jazyka – překládáme jen anglický text (zdarma, v televizi)
    implementation("com.google.mlkit:language-id:17.0.6")
    // QR kód pro přihlášení k PSN přes telefon
    implementation("com.google.zxing:core:3.5.3")
    // Xbox: příjem obrazu z konzole (WebRTC, Google libwebrtc v balíčku od Stream – Apache 2.0)
    implementation("io.getstream:stream-webrtc-android:1.3.7")
}

// Dva malé assets vzniknou ze stejných zdrojů jako samostatný LG Release.
val lgAssets = layout.buildDirectory.dir("generated/lgReceiverAssets")
val prepareLgReceiver = tasks.register<Exec>("prepareLgReceiver") {
    inputs.files(fileTree(rootProject.file("webos")) { include("app/**", "service/**", "*.cjs", "*.py", "*.md") })
    inputs.files(rootProject.file("LICENSE"), rootProject.file("BACKLOG.md"))
    outputs.dir(lgAssets)
    outputs.dir(rootProject.file("webos/dist"))
    workingDir(rootProject.projectDir)
    commandLine("python3", "webos/build.py")
    doLast {
        val dist = rootProject.file("webos/dist")
        val manifestFile = dist.resolve("receiver-manifest.json")
        val manifest = groovy.json.JsonSlurper().parse(manifestFile) as Map<*, *>
        val name = manifest["file"] as String
        require(name.matches(Regex("cz\\.playcaption\\.overlaytest_[0-9]+\\.[0-9]+\\.[0-9]+_all\\.ipk")))
        val data = dist.resolve(name).readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        require(manifest["id"] == "cz.playcaption.overlaytest" && manifest["platform"] == "webos")
        require((manifest["size"] as Number).toLong() == data.size.toLong() && manifest["sha256"] == hash)
        val target = lgAssets.get().dir("lg").asFile.apply { mkdirs() }
        target.resolve("receiver.ipk").writeBytes(data)
        manifestFile.copyTo(target.resolve("receiver-manifest.json"), overwrite = true)
    }
}
android.sourceSets.getByName("main").assets.srcDir(lgAssets)
tasks.named("preBuild") { dependsOn(prepareLgReceiver) }

// Samsung přijímač: nepodepsaný WGT ze stejných zdrojů jako samostatné vydání.
// Podpis vzniká až při instalaci, protože certifikát Samsung je vázaný na DUID konkrétní TV.
val samsungAssets = layout.buildDirectory.dir("generated/samsungReceiverAssets")
val prepareSamsungReceiver = tasks.register<Exec>("prepareSamsungReceiver") {
    inputs.files(fileTree(rootProject.file("tizen")) { include("app/**", "test/*.cjs", "*.py") })
    inputs.files(rootProject.file("webos/service/protocol.js"), rootProject.file("webos/app/receiver-ui.js"))
    outputs.dir(samsungAssets)
    outputs.dir(rootProject.file("tizen/dist"))
    workingDir(rootProject.projectDir)
    commandLine("python3", "tizen/build.py")
    doLast {
        val dist = rootProject.file("tizen/dist")
        val manifestFile = dist.resolve("receiver-manifest.json")
        val manifest = groovy.json.JsonSlurper().parse(manifestFile) as Map<*, *>
        val name = manifest["file"] as String
        require(name.matches(Regex("PlayCaption-Samsung-[0-9]+\\.[0-9]+\\.[0-9]+-nepodpisany\\.wgt")))
        val data = dist.resolve(name).readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        require(manifest["id"] == "PCaption01.PlayCaptionTest" && manifest["platform"] == "tizen")
        require((manifest["size"] as Number).toLong() == data.size.toLong() && manifest["sha256"] == hash)
        val target = samsungAssets.get().dir("samsung").asFile.apply { mkdirs() }
        target.resolve("receiver.wgt").writeBytes(data)
        manifestFile.copyTo(target.resolve("receiver-manifest.json"), overwrite = true)
    }
}
android.sourceSets.getByName("main").assets.srcDir(samsungAssets)
tasks.named("preBuild") { dependsOn(prepareSamsungReceiver) }
