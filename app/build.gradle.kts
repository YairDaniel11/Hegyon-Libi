plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "il.hegyonlibi"
    compileSdk = 35

    defaultConfig {
        applicationId = "il.hegyonlibi"
        // Android 4.4 (keypad phones such as the Qin 1S+) and up
        minSdk = 19
        targetSdk = 35
        versionCode = 30
        versionName = "1.5"
        // app/src/androidTest: reads whole prayers on the emulator (tools/device/smoke.sh, walk)
        testInstrumentationRunner = "il.hegyonlibi.Walk"
        // vector icons become PNGs for Android 4.4
        vectorDrawables.generatedDensities("mdpi", "hdpi", "xhdpi", "xxhdpi")
    }

    signingConfigs {
        // One fixed key, in the repository, the same as of אמרי פי: every build installs over the one before.
        // It is public, so the signature does not tell who built an APK.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }

    lint {
        // calls to APIs newer than Android 4.4 must fail the build
        fatal += "NewApi"
        abortOnError = true
        checkReleaseBuilds = true
        disable += setOf("MissingTranslation", "ExpiredTargetSdkVersion", "OldTargetApi")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Prayer texts, day flags and the Ezra SIL font, made by tools/prepare.sh (not stored in git)
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("siddur"))
}

val prepareData by tasks.registering(Exec::class) {
    description = "Builds the prayer data from the Siduron plugin into build/siddur and build/golden"
    commandLine("bash", rootProject.file("tools/prepare.sh").absolutePath)
    outputs.dir(layout.buildDirectory.dir("siddur"))
    outputs.upToDateWhen { file("build/siddur/data/flags.bin").exists() && file("build/golden/index.txt").exists() }
}
tasks.named("preBuild") { dependsOn(prepareData) }

dependencies {
    implementation("com.kosherjava:zmanim:2.5.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
