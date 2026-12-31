plugins {
    id("com.android.application") version "9.1.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

android {
    namespace = "io.github.whitemoon319.yinli"
    compileSdk = 37
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "io.github.whitemoon319.yinli"
        minSdk = 33
        targetSdk = 35
        versionCode = 39
        versionName = "2.7"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    sourceSets["main"].apply {
        manifest.srcFile("AndroidManifest.xml")
        java.srcDirs("java")
        res.srcDirs("res")
        // LX Music / MusicFree runtime harness and bundled libraries.
        assets.srcDirs("assets")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

// Compose's group-mapping helper (compose-group-mapping) is not present in the
// offline Gradle cache. Those tasks only generate optional debugging metadata,
// so disable them instead of failing assembleRelease offline.
tasks.configureEach {
    if (name.contains("ComposeMapping")) enabled = false
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

configurations.all {
    resolutionStrategy {
        force("androidx.activity:activity-ktx:1.12.4")
        force("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
        force("org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1")
    }
}

dependencies {
    implementation("org.commonmark:commonmark:0.24.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0") { isTransitive = false }
    implementation("com.squareup.okio:okio-jvm:3.6.0") { isTransitive = false }
    // LX Music / MusicFree plugins are modern JavaScript (async/await, promises).
    implementation("wang.harlon.quickjs:wrapper-android:3.2.3")
    compileOnly("androidx.activity:activity:1.12.4") { isTransitive = false }
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-core-android:0.9.5-rc08") { isTransitive = false }
    compileOnly("androidx.core:core:1.16.0") { isTransitive = false }
    compileOnly("androidx.lifecycle:lifecycle-viewmodel-android:2.9.4") { isTransitive = false }
    compileOnly("androidx.navigationevent:navigationevent-android:1.1.2") { isTransitive = false }
    compileOnly(files("provided/libxposed-api-102.jar"))
    implementation(files("libs/SuperLyricApi-4.0.jar"))
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc08")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains:annotations:23.0.0")
    testImplementation("junit:junit:4.13.2")
}

// Keep the attribution and licenses accessible offline without embedding the stage or its source archive.
val stageNotices by tasks.registering(Sync::class) {
    from("docs/licenses/commonmark-BSD-2-Clause.txt")
    from("folia") { include("LICENSE", "NOTICE.txt", "public/licenses/tune/**", "data/licenses/nebbia-strokes/**") }
    into(layout.buildDirectory.dir("generated/stageNotices/legal"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/stageNotices").get().asFile)
val extRuntimeNotices by tasks.registering(Sync::class) {
    from("tools/ext-runtime") {
        include("THIRD_PARTY_NOTICES.md", "licenses/**", "lx-sdk/LICENSE", "lx-sdk/SOURCE.md")
    }
    into(layout.buildDirectory.dir("generated/extNotices/legal/ext-runtime"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/extNotices").get().asFile)
tasks.named("preBuild") { dependsOn(stageNotices, extRuntimeNotices) }
