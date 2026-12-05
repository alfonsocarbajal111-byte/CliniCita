import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

/*
 * Credenciales fuera del código: secrets.properties (en la raíz del proyecto) NO se sube a Git.
 * Contiene las claves de Firebase y los datos del keystore para firmar el APK.
 * Copia secrets.properties.example -> secrets.properties y llénalo.
 */
val secretos = Properties().apply {
    val archivo = rootProject.file("secrets.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
fun secreto(clave: String): String = secretos.getProperty(clave, "").trim()

android {
    namespace = "com.ipn.upiicsa.clinicita"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ipn.upiicsa.clinicita"
        minSdk = 27
        targetSdk = 37
        versionCode = 2
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${secreto("FIREBASE_PROJECT_ID")}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${secreto("FIREBASE_APP_ID")}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${secreto("FIREBASE_API_KEY")}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // Firma digital del APK de producción (keystore .jks). Si no hay datos, usa el asistente
    // "Build > Generate Signed App Bundle or APK" de Android Studio.
    val hayKeystore = secreto("KEYSTORE_FILE").isNotEmpty()
    if (hayKeystore) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(secreto("KEYSTORE_FILE"))
                storePassword = secreto("KEYSTORE_PASSWORD")
                keyAlias = secreto("KEY_ALIAS")
                keyPassword = secreto("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
            if (hayKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    // MVVM: ViewModel + corrutinas atadas al ciclo de vida
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Room: base de datos local (fuente única de verdad)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore: guardar preferencias
    implementation(libs.androidx.datastore.preferences)

    // WorkManager: cola de sincronización que espera a tener internet
    implementation(libs.androidx.work.runtime.ktx)

    // Cámara: leer orientación EXIF de la foto
    implementation(libs.androidx.exifinterface)

    // Nube: Firebase (Firestore + Auth anónima)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)

    // Pruebas
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
