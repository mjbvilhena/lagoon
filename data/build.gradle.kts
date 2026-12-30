plugins {
    id("com.android.library")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.mjbvilhena.lagoon.data"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":domain"))
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("com.lambdapioneer.argon2kt:argon2kt:1.6.0")
    implementation("net.zetetic:sqlcipher-android:4.6.1")
    implementation("com.google.crypto.tink:tink-android:1.24.0")
    implementation("androidx.work:work-runtime:2.11.2")
    implementation("com.google.mlkit:text-recognition:16.0.1") {
        exclude(group = "com.google.android.gms", module = "play-services-mlkit-text-recognition")
    }
    // The bundled artifact reaches the public API only through the thin Play services
    // module. That module stays excluded. The common API artifact does not pull it back.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-common:19.1.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        exclude(group = "org.bouncycastle", module = "bcutil-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcpkix-jdk15to18")
    }
    implementation("org.bouncycastle:bcprov-jdk15to18:1.85")
    ksp("androidx.room:room-compiler:2.7.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.work:work-testing:2.11.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
