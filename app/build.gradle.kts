import java.io.File
import java.util.Properties
import org.gradle.api.GradleException

plugins {
    id("com.android.application")
}

val requireReleaseSigning = project.findProperty("requireReleaseSigning")?.toString()?.toBoolean() == true

// Release signing resolution order:
// 1) MONOUI_KEYSTORE_PATH / MONOUI_KEYSTORE_PASSWORD / MONOUI_KEY_ALIAS / MONOUI_KEY_PASSWORD env vars
// 2) properties file from MONOUI_KEYSTORE_PROPS or rootProject/keystore.properties
// Never commit a keystore or properties file; no secrets are logged or embedded in source.
val releaseSigningMaterial: Map<String, Any>? = run {
    fun resolvePath(rawPath: String, baseDir: File?): File {
        val candidate = File(rawPath)
        return when {
            candidate.isAbsolute -> candidate
            baseDir != null -> File(baseDir, rawPath)
            else -> rootProject.file(rawPath)
        }
    }

    val envPath = System.getenv("MONOUI_KEYSTORE_PATH")?.trim().orEmpty()
    val envStorePassword = System.getenv("MONOUI_KEYSTORE_PASSWORD").orEmpty()
    val envKeyAlias = System.getenv("MONOUI_KEY_ALIAS")?.trim().orEmpty()
    val envKeyPassword = System.getenv("MONOUI_KEY_PASSWORD").orEmpty()
    if (envPath.isNotEmpty() && envStorePassword.isNotEmpty()
        && envKeyAlias.isNotEmpty() && envKeyPassword.isNotEmpty()) {
        val storeFile = resolvePath(envPath, null)
        if (storeFile.isFile) {
            mapOf(
                "storeFile" to storeFile,
                "storePassword" to envStorePassword,
                "keyAlias" to envKeyAlias,
                "keyPassword" to envKeyPassword
            )
        } else {
            null
        }
    } else {
        val envPropsPath = System.getenv("MONOUI_KEYSTORE_PROPS")?.trim().orEmpty()
        val propsFile = if (envPropsPath.isNotEmpty()) {
            resolvePath(envPropsPath, null)
        } else {
            rootProject.file("keystore.properties")
        }
        if (!propsFile.isFile) {
            null
        } else {
            try {
                val props = Properties()
                propsFile.inputStream().use { props.load(it) }
                val storeValue = props.getProperty("storeFile")?.trim().orEmpty()
                val storePassword = props.getProperty("storePassword").orEmpty()
                val keyAlias = props.getProperty("keyAlias")?.trim().orEmpty()
                val keyPassword = props.getProperty("keyPassword").orEmpty()
                if (storeValue.isEmpty() || storePassword.isEmpty()
                    || keyAlias.isEmpty() || keyPassword.isEmpty()) {
                    null
                } else {
                    val storeFile = resolvePath(storeValue, propsFile.parentFile)
                    if (storeFile.isFile) {
                        mapOf(
                            "storeFile" to storeFile,
                            "storePassword" to storePassword,
                            "keyAlias" to keyAlias,
                            "keyPassword" to keyPassword
                        )
                    } else {
                        null
                    }
                }
            } catch (ignored: Exception) {
                null
            }
        }
    }
}

if (requireReleaseSigning && releaseSigningMaterial == null) {
    throw GradleException(
        "Release signing required (-PrequireReleaseSigning=true) but no valid release " +
            "keystore configuration was found via MONOUI_KEYSTORE_* environment variables " +
            "or MONOUI_KEYSTORE_PROPS/keystore.properties."
    )
}

android {
    namespace = "com.monoui.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.monoui.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 5
        versionName = "2.0.0"
    }

    signingConfigs {
        if (releaseSigningMaterial != null) {
            create("release") {
                storeFile = releaseSigningMaterial["storeFile"] as File
                storePassword = releaseSigningMaterial["storePassword"] as String
                keyAlias = releaseSigningMaterial["keyAlias"] as String
                keyPassword = releaseSigningMaterial["keyPassword"] as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (releaseSigningMaterial != null) {
                signingConfigs.getByName("release")
            } else {
                // Contributor/local builds without private keys remain reproducible with debug signing.
                signingConfigs.getByName("debug")
            }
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
        aidl = false
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        // v2.0.0 releases deliberately pin targetSdk = 36 (Android 16 Play requirement)
        // even when an API 37 preview platform is installed in the local SDK.
        disable += "OldTargetApi"
    }
}

dependencies {
    // Zero runtime dependencies: MonoUI ships pure Java 17 + Android Framework SDK only.
    testImplementation("junit:junit:4.13.2")
    // Pinned by project contract; the JSON test artifact never ships in the APK.
    //noinspection NewerVersionAvailable
    testImplementation("org.json:json:20240303")
}
