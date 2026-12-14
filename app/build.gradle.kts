plugins { id("com.android.application") }
android {
    namespace = "com.ion.batterymonitor"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "com.ion.batterymonitor"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }
