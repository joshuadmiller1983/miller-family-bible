plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val helpAssetsDir = layout.buildDirectory.dir("generated/helpAssets")

val copyHelpDocs = tasks.register<Copy>("copyHelpDocs") {
    from(rootProject.file("docs")) {
        include(
            "PROMPT.md",
            "IMPORT_FORMAT.md",
            "note-template.md",
            "sample-luke-1.md",
            "sample-luke-1-37-38-chat-paste.txt",
            "TEXT_IMPORT.md",
        )
    }
    from(rootProject.file("third_party/GPL-3.0.txt"))
    into(helpAssetsDir)
}

android {
    namespace = "com.millerfamily.bible"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.millerfamily.bible"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "1.4.4"
        buildConfigField("boolean", "USER_EDITION", "false")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("master") {
            dimension = "edition"
            applicationId = "com.millerfamily.bible"
            versionCode = 12
            versionName = "1.4.4"
            buildConfigField("boolean", "USER_EDITION", "false")
        }
        create("user") {
            dimension = "edition"
            applicationId = "com.millerfamily.bible.user"
            versionCode = 6
            versionName = "1.2"
            buildConfigField("boolean", "USER_EDITION", "true")
        }
    }

    val releaseStore = rootProject.file("keystore/miller-family-bible.keystore")
    signingConfigs {
        create("family") {
            if (releaseStore.exists()) {
                storeFile = releaseStore
                storePassword = System.getenv("MILLER_KEYSTORE_PASSWORD") ?: ""
                keyAlias = "miller"
                keyPassword = System.getenv("MILLER_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (releaseStore.exists()) signingConfigs.getByName("family") else null
        }
        debug {
            signingConfig = if (releaseStore.exists()) signingConfigs.getByName("family") else null
            ndk {
                abiFilters += "x86_64"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.getByName("main").assets.srcDir(helpAssetsDir)

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.named("preBuild").configure { dependsOn(copyHelpDocs) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.xerial:sqlite-jdbc:3.47.2.0")
    implementation("com.google.zxing:core:3.5.3")
}
