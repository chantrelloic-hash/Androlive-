// Persistance Room : lit l'état, fait simuler par :sim, sauvegarde en une transaction.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "app.androlive.data"
    // Compose 1.13 exige l'API 37.1 au moins pour compiler (targetSdk reste 37).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Schémas exportés et commités : ils servent aux migrations automatiques de Room.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":sim"))
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
}
