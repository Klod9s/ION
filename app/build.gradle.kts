plugins { id("com.android.application") }
android {
    namespace = "com.ion.batterymonitor"
    compileSdk { version = release(37) }
    defaultConfig {
        applicationId = "com.ion.batterymonitor"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "1.1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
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
}
