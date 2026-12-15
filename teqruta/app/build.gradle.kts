import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.legacy.kapt)
    jacoco
}

val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.example.teqmed"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.teqmed"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Host de los microservicios Spring Boot. Por defecto 10.0.2.2 (el PC visto desde el emulador).
        // Para un telefono fisico en la misma red Wi-Fi se compila con la IP del PC, por ejemplo:
        //   .\gradlew :app:assembleRelease -Pteqruta.apiHost=192.168.1.50
        // (esa IP tambien debe agregarse en res/xml/network_security_config.xml)
        val apiHost = (project.findProperty("teqruta.apiHost") as String?) ?: "10.0.2.2"
        buildConfigField("String", "API_HOST", "\"$apiHost\"")
    }

    testCoverage {
        jacocoVersion = "0.8.14"
    }

    signingConfigs {
        create("release") {
            val sf = keystoreProps.getProperty("storeFile")
            if (!sf.isNullOrBlank()) {
                storeFile = rootProject.file(sf)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation("androidx.room:room-runtime:2.7.0-alpha12")
    implementation("androidx.room:room-ktx:2.7.0-alpha12")
    kapt("androidx.room:room-compiler:2.7.0-alpha12")

    // Navegación Jetpack Compose
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Iconos extendidos Material 3 (manejado por compose.bom)
    implementation("androidx.compose.material:material-icons-extended")

    // Recurso Nativo 1: GPS Play Services Location
    implementation("com.google.android.gms:play-services-location:21.3.0")

    //EA3: Retrofit + Gson + OkHttp para API Externa y Microservicios Spring Boot
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    //EA3: Pruebas unitarias con MockK y Coroutines Test
    testImplementation("io.mockk:mockk:1.13.12")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

jacoco {
    toolVersion = "0.8.14"
}

tasks.register<JacocoReport>("jacocoLogicaReport") {
    dependsOn("testDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(true)
    }

    val includesLogica = listOf(
        "com/example/teqmed/domain/calculo/**",
        "com/example/teqmed/domain/validator/**",
        "com/example/teqmed/domain/reporte/**",
        "com/example/teqmed/domain/model/**",
        "com/example/teqmed/domain/error/**",
        "com/example/teqmed/data/error/**",
        "com/example/teqmed/data/local/Mapeadores*",
        "com/example/teqmed/data/repository/**",
        "com/example/teqmed/data/sync/**",
        "com/example/teqmed/data/remote/**",
        "com/example/teqmed/ui/**/*ViewModel*.class",
        "com/example/teqmed/ui/**/*UiState*.class",
        "com/example/teqmed/ui/**/*State*.class"
    )
    val excludesGenerados = listOf(
        "**/ComposableSingletons*",
        "**/*\$WhenMappings*",
        "**/*_Impl*",
        "**/ClienteTarifaCneHttp*"
    )

    classDirectories.setFrom(
        fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) {
            include(includesLogica)
            exclude(excludesGenerados)
        }
    )
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(
        fileTree(layout.buildDirectory.dir("outputs/unit_test_code_coverage/debugUnitTest")) {
            include("*.exec", "*.ec")
        }
    )
}