plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.arabam.multimedya"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.arabam.multimedya"
        minSdk = 23
        targetSdk = 28
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions { jvmTarget = "1.8" }
    lint { abortOnError = false; checkReleaseBuilds = false }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST") }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.2.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.2.1")
    implementation("androidx.media3:media3-ui:1.2.1")
    implementation("org.mapsforge:mapsforge-core:0.16.0")
    implementation("org.mapsforge:mapsforge-map:0.16.0")
    implementation("org.mapsforge:mapsforge-map-reader:0.16.0")
    implementation("org.mapsforge:mapsforge-themes:0.16.0")
    implementation("org.mapsforge:mapsforge-map-android:0.16.0")
    implementation("net.sf.kxml:kxml2:2.3.0")
    implementation("com.nanohttpd:nanohttpd:2.3.1")
}
