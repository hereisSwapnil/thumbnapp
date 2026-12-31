apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")

configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "local.fixture"
    compileSdk = 36
    defaultConfig {
        applicationId = "local.thumbnapp.fixture"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.2-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

configure<com.android.build.api.variant.ApplicationAndroidComponentsExtension> {
    beforeVariants(selector().withBuildType("release")) { it.enable = false }
}
