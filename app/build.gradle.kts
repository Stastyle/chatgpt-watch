// :app — ChatGPT Watch for Wear OS (Galaxy Watch Ultra, Wear OS 5/6).
//
// A launch-to-action app: it opens, posts {"action":"start"} to the Touchless webhook on the
// paired phone, confirms with haptics and closes itself. No service, no receiver, no work.
//
// Secrets never enter git: the webhook URL is read at build time (see `webhookUrl` below) into
// BuildConfig.WEBHOOK_URL. Release signing reads a keystore.properties file that also lives
// outside the repository.

import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun loadProperties(file: File): Properties =
    Properties().apply { if (file.isFile) file.inputStream().use { load(it) } }

val localProperties = loadProperties(rootProject.file("local.properties"))
val versionProperties = loadProperties(rootProject.file("version.properties"))

// ---- Version: v1.xx.yy (xx = PR number, yy = commit number within the PR) ----
val appVersionName: String = versionProperties.getProperty("versionName")?.trim()
    ?: throw GradleException("version.properties must define versionName (e.g. 1.01.01)")
val appVersionCode: Int = run {
    val match = Regex("""^(\d+)\.(\d{2})\.(\d{2})$""").matchEntire(appVersionName)
        ?: throw GradleException("versionName '$appVersionName' must look like 1.xx.yy (two digits each)")
    val (major, pr, commit) = match.destructured
    major.toInt() * 10_000 + pr.toInt() * 100 + commit.toInt()
}

// ---- Webhook URL (secret): local.properties > environment > -Pwebhook.url > empty ----
// An empty value still builds (CI, a fresh clone); the app then says the webhook is not set.
val webhookUrl: String = (
    localProperties.getProperty("touchless.webhook.url")
        ?: System.getenv("TOUCHLESS_GPT_WEBHOOK")
        ?: providers.gradleProperty("webhook.url").orNull
        ?: ""
    ).trim()

fun String.asJavaLiteral(): String = "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// ---- Release signing: a properties file outside the repo ----
//   storeFile=<path, absolute or relative to that properties file>
//   storePassword=...  keyAlias=...  keyPassword=...
// Path from local.properties (signing.propertiesFile) or the environment
// (CHATGPT_WATCH_SIGNING_PROPERTIES). Without it the release APK stays unsigned.
val signingPropertiesFile: File? = (
    localProperties.getProperty("signing.propertiesFile")
        ?: System.getenv("CHATGPT_WATCH_SIGNING_PROPERTIES")
    )?.trim()?.takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
val signingProperties: Properties? = signingPropertiesFile?.takeIf { it.isFile }?.let(::loadProperties)
val signingConfigured: Boolean = signingProperties?.getProperty("storeFile") != null

android {
    namespace = "com.stastyle.chatgptwatch"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        applicationId = "com.stastyle.chatgptwatch"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionName = appVersionName
        versionCode = appVersionCode

        buildConfigField("String", "WEBHOOK_URL", webhookUrl.asJavaLiteral())
    }

    signingConfigs {
        if (signingConfigured) {
            val props = signingProperties!!
            val base = signingPropertiesFile!!.parentFile
            create("release") {
                storeFile = File(props.getProperty("storeFile")).let { if (it.isAbsolute) it else File(base, it.path) }
                storePassword = props.getProperty("storePassword") ?: ""
                keyAlias = props.getProperty("keyAlias") ?: ""
                keyPassword = props.getProperty("keyPassword") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)

    implementation(libs.wear.compose.material)
    implementation(libs.wear.compose.foundation)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
}

logger.lifecycle(
    "chatgpt-watch: versionName=$appVersionName versionCode=$appVersionCode " +
        "webhook=${if (webhookUrl.isEmpty()) "NOT SET" else "set"} " +
        "signing=${if (signingConfigured) "keystore" else "unsigned release"}",
)
