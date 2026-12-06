plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val appId = providers.environmentVariable("PSAI_ADMOB_APP_ID").orElse("").get()
val banner = providers.environmentVariable("PSAI_ADMOB_BANNER").orElse("").get()
val interstitial = providers.environmentVariable("PSAI_ADMOB_INTERSTITIAL").orElse("").get()
val rewarded = providers.environmentVariable("PSAI_ADMOB_REWARDED").orElse("").get()
val adsConfigured = appId.matches(Regex("ca-app-pub-[0-9]+~[0-9]+")) && listOf(banner,interstitial,rewarded).all { it.matches(Regex("ca-app-pub-[0-9]+/[0-9]+")) && !it.startsWith("ca-app-pub-3940256099942544") } && !appId.startsWith("ca-app-pub-3940256099942544")
val signingPath = System.getenv("PSAI_SIGNING_FILE").orEmpty()
val signingStorePass = System.getenv("PSAI_STORE_PASSWORD").orEmpty()
val signingAlias = System.getenv("PSAI_KEY_ALIAS").orEmpty()
val signingKeyPass = System.getenv("PSAI_KEY_PASSWORD").orEmpty()
val signingReady = listOf(signingPath, signingStorePass, signingAlias, signingKeyPass).all { it.isNotBlank() }
android {
    signingConfigs {
        if (signingReady) create("stableRelease") {
            storeFile = file(signingPath)
            storeType = "PKCS12"
            storePassword = signingStorePass
            keyAlias = signingAlias
            keyPassword = signingKeyPass
        }
    }
    namespace = "com.photostudioai.editor"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.photostudioai.editor"
        minSdk = 29
        targetSdk = 36
        versionCode = 9
        versionName = "1.8"
    }
    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("boolean","ADS_ENABLED","true")
            buildConfigField("String","BANNER_ID","\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String","INTERSTITIAL_ID","\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String","REWARDED_ID","\"ca-app-pub-3940256099942544/5224354917\"")
        }
        release {
            if (signingReady) signingConfig = signingConfigs.getByName("stableRelease")
            manifestPlaceholders["admobAppId"] = if(adsConfigured) appId else testAppId
            buildConfigField("boolean","ADS_ENABLED",adsConfigured.toString())
            buildConfigField("String","BANNER_ID","\""+(if(adsConfigured)banner else "")+"\"")
            buildConfigField("String","INTERSTITIAL_ID","\""+(if(adsConfigured)interstitial else "")+"\"")
            buildConfigField("String","REWARDED_ID","\""+(if(adsConfigured)rewarded else "")+"\"")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("com.android.billingclient:billing:8.1.0")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    testImplementation("junit:junit:4.13.2")
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
}
