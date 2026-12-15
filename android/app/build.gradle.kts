plugins {
    id("com.android.application")
    id("dev.flutter.flutter-gradle-plugin")
}

val uploadStore = System.getenv("CLOCKROVE_UPLOAD_KEYSTORE")
val uploadStorePassword = System.getenv("CLOCKROVE_UPLOAD_STORE_PASSWORD")
val uploadAlias = System.getenv("CLOCKROVE_UPLOAD_KEY_ALIAS")
val uploadKeyPassword = System.getenv("CLOCKROVE_UPLOAD_KEY_PASSWORD")
val signingReady = listOf(uploadStore, uploadStorePassword, uploadAlias, uploadKeyPassword)
    .all { !it.isNullOrBlank() }

gradle.taskGraph.whenReady {
    if (allTasks.any { it.name == "bundleRelease" || it.name == "assembleRelease" }) {
        check(signingReady) { "Release signing is not configured; supply CLOCKROVE_UPLOAD_* environment variables" }
    }
}

android {
    namespace = "io.github.centerionware.clockrove"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    ndkVersion = "28.2.13676358"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "io.github.centerionware.clockrove"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 24
        targetSdk = 36
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // The Temurin 17 C2 compiler crashed in Node::uncast during CI.
            // Limit only forked unit test JVMs to C1, leaving Gradle and the app alone.
            if (System.getenv("GITHUB_ACTIONS") == "true") {
                it.jvmArgs("-XX:TieredStopAtLevel=1")
            }
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
    }
    // Frozen released DDL is packaged only in the instrumentation APK.
    sourceSets.getByName("androidTest").assets.srcDir("src/test/resources")

    signingConfigs {
        if (signingReady) {
            create("upload") {
                storeFile = file(uploadStore!!)
                storePassword = uploadStorePassword
                keyAlias = uploadAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (signingReady) signingConfig = signingConfigs.getByName("upload")
        }
    }

    bundle {
        language {
            // Settings offers an in-app language picker. Play's default language
            // split would install only the phone's language, leaving native PDF,
            // email, widget and notification copy in English when the app is
            // switched to another catalog.
            enableSplit = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    // WindowCompat.enableEdgeToEdge keeps the Android 15 window model consistent
    // on supported older APIs. Pin it directly because Flutter's bundled core
    // dependency predates this API.
    implementation("androidx.core:core:1.17.0")
    // 2.11+ uses Room 2.7, whose keep rules retain the reflective
    // WorkDatabase constructor under AGP 9 release optimization.
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    debugImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
