import java.io.File
import java.util.Properties

apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")

val dotEnv = rootProject.file("../.env").takeIf { it.isFile }?.readLines()
    ?.mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@mapNotNull null
        val idx = trimmed.indexOf('=')
        if (idx <= 0) return@mapNotNull null
        val k = trimmed.substring(0, idx).trim()
        val v = trimmed.substring(idx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
        k to v
    }?.toMap().orEmpty()

val releaseCredentials = listOf(
    "THUMBNAPP_KEYSTORE", "THUMBNAPP_STORE_PASSWORD",
    "THUMBNAPP_KEY_ALIAS", "THUMBNAPP_KEY_PASSWORD"
).associateWith { providers.environmentVariable(it).orNull ?: dotEnv[it] }

configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "app.hereisswapnil.thumbnapp"
    compileSdk = 36
    sourceSets.getByName("main") {
        assets.srcDir("../native/out/assets")
        jniLibs.srcDir("../native/out/jni")
    }
    androidResources.noCompress += listOf("tzf", "onnx", "tpar", "bin")
    defaultConfig {
        applicationId = "app.hereisswapnil.thumbnapp"
        minSdk = 33
        targetSdk = 36
        versionCode = 14
        testInstrumentationRunner = "app.hereisswapnil.thumbnapp.RecognitionCheck"
        versionName = "1.0.2"
        manifestPlaceholders["appLabel"] = "Thumbnapp"
    }
    val keyPropsFile = rootProject.file("key.properties")
    val releaseKey = if (keyPropsFile.isFile) {
        val props = Properties().apply { keyPropsFile.inputStream().use(::load) }
        val storePath = props.getProperty("storeFile")?.trim().orEmpty()
        val keyFile = rootProject.file(storePath)
        check(storePath.isNotEmpty() && keyFile.isFile && keyFile.canRead()) {
            "storeFile in key.properties must point to a readable keystore: $storePath"
        }
        signingConfigs.create("release") {
            storeFile = keyFile
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    } else if (releaseCredentials.values.any { it != null }) {
        val missing = releaseCredentials.filterValues { it.isNullOrBlank() }.keys
        check(missing.isEmpty()) { "Missing release signing variables: ${missing.joinToString()}" }
        val keyFile = File(releaseCredentials.getValue("THUMBNAPP_KEYSTORE")!!)
        check(keyFile.isAbsolute && keyFile.isFile && keyFile.canRead()) {
            "THUMBNAPP_KEYSTORE must be an absolute path to a readable keystore"
        }
        signingConfigs.create("release") {
            storeFile = keyFile
            storePassword = releaseCredentials.getValue("THUMBNAPP_STORE_PASSWORD")
            keyAlias = releaseCredentials.getValue("THUMBNAPP_KEY_ALIAS")
            keyPassword = releaseCredentials.getValue("THUMBNAPP_KEY_PASSWORD")
        }
    } else null
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".harness"
            manifestPlaceholders["appLabel"] = "Thumbnapp Test"
            versionNameSuffix = "-dev"
        }
        getByName("release") {
            signingConfig = releaseKey
            isDebuggable = false
            // bridge.c resolves Java_app_hereisswapnil_thumbnapp_TinyAsr_* by name.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { "testImplementation"("junit:junit:4.13.2") }

val prepareEnglish by tasks.registering(Exec::class) {
    workingDir("../native")
    commandLine("bash", "build.sh")
    inputs.files("../native/build.sh", "../native/bridge.c", "../native/fetch.py",
        "../native/sources.txt", "../native/runtime.patch")
    outputs.dir("../native/out")
}
tasks.named("preBuild") { dependsOn(prepareEnglish) }
