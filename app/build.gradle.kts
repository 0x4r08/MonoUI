plugins {
    id("com.android.application")
}

android {
    namespace = "com.monoui.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.monoui.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    // Zero runtime dependencies by design. The release runtime classpath must be empty.
    testImplementation("junit:junit:4.13.2")
    // Pinned by project contract; the JSON test artifact never ships in the APK.
    //noinspection NewerVersionAvailable
    testImplementation("org.json:json:20240303")
}
