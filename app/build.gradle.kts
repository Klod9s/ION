plugins { id("com.android.application") }
// Keep the default APK and its permissions independent of privileged transports.
val advanced = providers.gradleProperty("ionAdvanced").orNull == "true"
android {
    buildFeatures { aidl = advanced; buildConfig = true }
    if (advanced) {
        sourceSets["main"].java.directories.add("src/advanced/java")
        sourceSets["main"].aidl.directories.add("src/advanced/aidl")
        sourceSets["test"].java.directories.add("src/testAdvanced/java")
        for (variant in listOf("debug", "release")) {
            sourceSets[variant].manifest.srcFile("src/advanced/AndroidManifest.xml")
        }
    }
    namespace = "com.ion.batterymonitor"
    compileSdk { version = release(37) }
    defaultConfig {
        buildConfigField("boolean", "ADVANCED", advanced.toString())
        applicationId = "com.ion.batterymonitor"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.4.0-dev"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    constraints {
        androidTestImplementation("androidx.lifecycle:lifecycle-common:2.6.1")
        androidTestImplementation("androidx.annotation:annotation-experimental:1.3.0")
        androidTestImplementation("androidx.annotation:annotation:1.9.1")
        androidTestImplementation("org.jetbrains.kotlin:kotlin-stdlib:2.2.10")
    }
    if (advanced) {
        implementation("dev.rikka.shizuku:api:13.1.5")
        implementation("dev.rikka.shizuku:provider:13.1.5")
        implementation("androidx.annotation:annotation:1.9.1")
        // Retain the existing transitive version for AndroidX in the optional build.
        constraints { implementation("org.jetbrains.kotlin:kotlin-stdlib:2.2.10") }
        implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
        implementation("org.conscrypt:conscrypt-android:2.5.3")
        implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    }
}

// bcpkix uses version ranges. Resolve the entire provider family together.
if (advanced) {
    configurations.configureEach {
        resolutionStrategy.force("org.bouncycastle:bcutil-jdk15to18:1.81",
            "org.bouncycastle:bcprov-jdk15to18:1.81")
    }
}
