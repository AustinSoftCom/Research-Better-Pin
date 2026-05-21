// Copyright (c) 2026 AustinSoft.com

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.austinsoft.test_tls_pinning"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.austinsoft.test_tls_pinning"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "pinning"
    productFlavors {
        create("allValid") {
            dimension = "pinning"
            applicationIdSuffix = ".allvalid"
            resValue("string", "app_name", "All Valid")
        }
        create("leafZero") {
            dimension = "pinning"
            applicationIdSuffix = ".leafzero"
            resValue("string", "app_name", "Leaf Zero")
        }
        create("rootZero") {
            dimension = "pinning"
            applicationIdSuffix = ".rootzero"
            resValue("string", "app_name", "Root Zero")
        }
        create("allInvalid") {
            dimension = "pinning"
            applicationIdSuffix = ".allinvalid"
            resValue("string", "app_name", "All Invalid")
        }
        create("leafPinOnly") {
            dimension = "pinning"
            applicationIdSuffix = ".leafpinonly"
            resValue("string", "app_name", "Leaf Only")
        }
        create("rootPinOnly") {
            dimension = "pinning"
            applicationIdSuffix = ".rootpinonly"
            resValue("string", "app_name", "Root Only")
        }
        create("leafPinOnlyInvalid") {
            dimension = "pinning"
            applicationIdSuffix = ".leafpinonlyinvalid"
            resValue("string", "app_name", "Leaf Only Invalid")
        }
        create("rootPinOnlyInvalid") {
            dimension = "pinning"
            applicationIdSuffix = ".rootpinonlyinvalid"
            resValue("string", "app_name", "Root Only Invalid")
        }
        create("trustAnchorLeafValid") {
            dimension = "pinning"
            applicationIdSuffix = ".trustAnchorLeafValid"
            resValue("string", "app_name", "Anchor Leaf Valid")
        }
        create("trustAnchorLeafInvalid") {
            dimension = "pinning"
            applicationIdSuffix = ".trustAnchorLeafInvalid"
            resValue("string", "app_name", "Anchor Leaf Invalid")
        }
        create("trustAnchorLeafMultiple") {
            dimension = "pinning"
            applicationIdSuffix = ".trustAnchorLeafMultiple"
            resValue("string", "app_name", "Anchor Multi-Leaf")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        resValues = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
