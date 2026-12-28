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
        versionCode = 2
        versionName = "1.1.0"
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

    buildFeatures {
        // AIDL defines the one-shot Shizuku UserService used to grant WRITE_SECURE_SETTINGS on-device.
        aidl = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    // Shizuku client API/provider enables the on-device one-tap permission grant (no PC/ADB).
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // Compile-time annotations referenced by Shizuku classes. Shizuku already pins 1.3.0
    // transitively; newer releases are Kotlin-based and would pull kotlin-stdlib metadata.
    //noinspection GradleDependency
    compileOnly("androidx.annotation:annotation:1.3.0")

    testImplementation("junit:junit:4.13.2")
    // Pinned by project contract; the JSON test artifact never ships in the APK.
    //noinspection NewerVersionAvailable
    testImplementation("org.json:json:20240303")
}
