import groovy.json.JsonSlurper
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
}

fun readProperties(propertiesFile: File): Properties {
    val properties = Properties()
    if (propertiesFile.exists()) {
        propertiesFile.inputStream().use { input -> properties.load(input) }
    }
    return properties
}

val localSettings = readProperties(rootProject.file("local.properties"))
val defaultSigningPath = "${System.getProperty("user.home")}/.android/matro-tv-signing.properties"
val signingPath = providers.environmentVariable("MATRO_TV_SIGNING_PROPERTIES")
    .orElse(localSettings.getProperty("signing.properties", defaultSigningPath))
    .get()
val signingProperties = readProperties(file(signingPath))
val requiredSigningKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val signingReady = requiredSigningKeys.all { key -> !signingProperties.getProperty(key).isNullOrBlank() } &&
    rootProject.file(signingProperties.getProperty("storeFile", "missing")).isFile
val unsignedBuild = providers.gradleProperty("unsignedBuild").orElse("false").get().toBoolean()

// Channel content is supplied by the person building the app. Public CI uses only
// fictional examples; it never receives the owner's private catalogue or images.
val useExampleContent = providers.gradleProperty("useExampleContent").orElse("false").get().toBoolean()
val configuredContent = providers.gradleProperty("contentDir")
    .orElse(providers.environmentVariable("MATRO_TV_CONTENT_DIR"))
    .orElse(localSettings.getProperty("content.dir", "private-content"))
    .get()
val contentRoot = if (useExampleContent) rootProject.file("examples/content")
    else rootProject.file(configuredContent.ifBlank { "private-content" })
val contentAssets = contentRoot.resolve("assets")

android {
    namespace = "local.streamshortcut.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "local.streamshortcut.tv"
        minSdk = 26
        targetSdk = 35
        // Seconds since 2020 keep new builds installable over the original v2.9 app.
        val secondsSince2020 = System.currentTimeMillis() / 1_000 - 1_577_836_800L
        versionCode = providers.gradleProperty("versionCode").orElse(secondsSince2020.toString()).get().toInt()
        versionName = providers.gradleProperty("versionName").orElse("2.10").get()
    }

    signingConfigs {
        if (signingReady && !unsignedBuild) {
            create("original") {
                storeFile = rootProject.file(signingProperties.getProperty("storeFile"))
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Keep the existing app ID and certificate in both variants.
            signingConfig = if (signingReady && !unsignedBuild) signingConfigs.getByName("original") else null
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (signingReady && !unsignedBuild) signingConfigs.getByName("original") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Built-in Kotlin also uses targetCompatibility for its JVM target.
    }

    sourceSets.getByName("main") {
        assets.directories.add(contentAssets.path)
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // Robolectric simulates Android locally. JDK 25 requires access to these APIs.
            test.jvmArgs(
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.net=ALL-UNNAMED",
                "--add-opens=java.base/java.security=ALL-UNNAMED",
                "--add-opens=java.base/java.text=ALL-UNNAMED",
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
                "--enable-native-access=ALL-UNNAMED",
            )
        }
    }

    // Both languages must be available offline when switching in Settings.
    bundle.language.enableSplit = false
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    // Execute the actual bundled autoplay JavaScript in local regression tests.
    testImplementation("org.mozilla:rhino:1.9.2")
}

tasks.configureEach {
    if (name == "preDebugBuild" || name == "preReleaseBuild") {
        doFirst {
            if (!signingReady && !unsignedBuild) {
                throw GradleException(
                    "Original signing key required. Configure an external signing properties file using " +
                        "MATRO_TV_SIGNING_PROPERTIES or signing.properties in local.properties. See README.md. " +
                        "CI uses -PunsignedBuild=true and signs in a separate trusted workflow."
                )
            }
            if (signingReady && !unsignedBuild) {
                val keyStore = KeyStore.getInstance("PKCS12")
                val keyStoreFile = rootProject.file(signingProperties.getProperty("storeFile"))
                keyStoreFile.inputStream().use { input ->
                    keyStore.load(input, signingProperties.getProperty("storePassword").toCharArray())
                }
                val certificate = keyStore.getCertificate(signingProperties.getProperty("keyAlias"))
                val fingerprint = if (certificate == null) {
                    ""
                } else {
                    val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                    digest.joinToString("") { byte -> "%02x".format(byte) }
                }
                val originalFingerprint = "56ce67927a986311f4095ac34a5b016a8566dce5b6cc073b0b8f6a85a793e5fc"
                if (fingerprint != originalFingerprint) {
                    throw GradleException("Signing certificate does not match the installed app. Use the original signing key.")
                }
            }
        }
    }
}

val verifyCatalogue = tasks.register("verifyCatalogue") {
    group = "verification"
    description = "Check bundled channel IDs, sources, and thumbnail files."
    inputs.dir("src/main/assets")
    if (contentAssets.isDirectory) inputs.dir(contentAssets)
    doLast {
        val assets = contentAssets
        if (!assets.resolve("channels.json").isFile) throw GradleException(
            "Supply your own content in private-content/assets/channels.json, or select a content folder with " +
                "MATRO_TV_CONTENT_DIR, -PcontentDir, or content.dir in local.properties. " +
                "Use -PuseExampleContent=true only for the fictional demo and tests."
        )
        // Gradle bundles JsonSlurper. Star projections mean we check JSON types before using them.
        val document = JsonSlurper().parse(File(assets, "channels.json")) as Map<*, *>
        val channels = document["channels"] as? List<*> ?: throw GradleException("Missing channels array.")
        if (channels.isEmpty()) throw GradleException("The channel catalogue is empty.")
        val usedIds = mutableSetOf<String>()
        for (entry in channels) {
            val channel = entry as Map<*, *>
            val id = channel["id"] as? String
            if (id.isNullOrEmpty() || !usedIds.add(id)) {
                throw GradleException("Missing or duplicate channel ID: $id")
            }
            val sources = channel["sources"] as? List<*>
            if (sources.isNullOrEmpty()) throw GradleException("No sources for $id")
            val thumbnail = channel["thumbnail"] as? String
            if (thumbnail.isNullOrEmpty() || !File(assets, thumbnail).isFile) {
                throw GradleException("Missing thumbnail for $id: $thumbnail")
            }
        }
        logger.lifecycle("Verified ${channels.size} bundled channels and their thumbnails.")
    }
}
tasks.named("preBuild") { dependsOn(verifyCatalogue) }
