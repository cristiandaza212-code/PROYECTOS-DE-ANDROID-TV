plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.cristian.x3wifibridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.cristian.x3wifibridge"
        minSdk = 23
        targetSdk = 28
        versionCode = 1
        versionName = "1.0"
    }
}
