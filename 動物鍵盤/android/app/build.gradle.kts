import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 簽章金鑰不放進儲存庫。有 keystore.properties 才能做出可更新舊版的正式 APK。
val keyFile = rootProject.file("keystore.properties")
val keyProps = Properties().apply { if (keyFile.exists()) keyFile.reader(Charsets.UTF_8).use { load(it) } }

android {
    namespace = "tw.animalkeys.ime"
    compileSdk = 36
    defaultConfig {
        applicationId = "tw.animalkeys.ime"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.4.4"
    }
    signingConfigs {
        if (keyFile.exists()) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("storePassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "2g" }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}
