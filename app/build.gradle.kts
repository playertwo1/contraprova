plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("org.jlleitschuh.gradle.ktlint")
}

ktlint {
    android.set(true)
    ignoreFailures.set(false)
}

android {
    namespace = "contraprova.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "contraprova.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "0.3.14"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // -PappTeste: instala ao lado do app publicado, para rodar os instrumentados no aparelho sem tocar nos dados dele.
            if (project.hasProperty("appTeste")) applicationIdSuffix = ".teste"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkDependencies = false
    }
}

gradle.taskGraph.whenReady {
    val empacotandoRelease =
        allTasks.any { task ->
            task.project == project &&
                task.name in setOf("assembleRelease", "bundleRelease", "packageRelease")
        }
    if (empacotandoRelease) {
        val ausentes =
            listOf("KEYSTORE_PATH", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
                .filter { System.getenv(it).isNullOrBlank() }
        if (ausentes.isNotEmpty()) {
            throw org.gradle.api.GradleException(
                "Assinatura de release obrigatória. Defina as variáveis de ambiente: ${ausentes.joinToString()}",
            )
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("io.ktor:ktor-client-core:3.0.3")
    implementation("io.ktor:ktor-client-cio:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    // O Compose puxa a 3.5.0, que não funciona no Android 17.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

tasks.register<JavaExec>("executarLabIaReal") {
    group = "verification"
    description = "Executa a suíte opt-in de IA real do laboratório (C21.6 / CP28 / holdout); exige -PlabAutorizacao."
    dependsOn("compileDebugUnitTestKotlin")
    workingDir = projectDir
    mainClass.set("contraprova.laboratorio.RunnerIaRealLabKt")
    classpath = files(tasks.named<Test>("testDebugUnitTest").map { it.classpath })

    doFirst {
        val autorizacao =
            (project.findProperty("labAutorizacao") as String?)?.takeIf { it.isNotBlank() }
                ?: System.getenv("CONTRAPROVA_LAB_AUTORIZACAO")?.takeIf { it.isNotBlank() }
        if (autorizacao.isNullOrBlank()) {
            throw org.gradle.api.GradleException(
                "Execução de IA real bloqueada: informe -PlabAutorizacao=<identificacao> ou CONTRAPROVA_LAB_AUTORIZACAO.",
            )
        }
        val argumentos = mutableListOf("--autorizacao=$autorizacao")
        (project.findProperty("labProvedor") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--provedor=$it"
        }
        (project.findProperty("labModelo") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--modelo=$it"
        }
        (project.findProperty("labSaida") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--saida=$it"
        }
        (project.findProperty("labPrefixo") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--prefixo=$it"
        }
        (project.findProperty("labVersaoReferencia") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--versaoReferencia=$it"
        }
        (project.findProperty("labModeloReferencia") as String?)?.takeIf { it.isNotBlank() }?.let {
            argumentos += "--modeloReferencia=$it"
        }
        args = argumentos
    }
}

tasks.register<JavaExec>("pontuarAtribuicaoCega") {
    group = "verification"
    description = "Pontua uma planilha de atribuição cega (CP28) preenchida contra o gabarito selado."
    dependsOn("compileDebugUnitTestKotlin")
    workingDir = projectDir
    mainClass.set("contraprova.laboratorio.PontuadorAtribuicaoCegaCliKt")
    classpath = files(tasks.named<Test>("testDebugUnitTest").map { it.classpath })

    doFirst {
        val planilha =
            (project.findProperty("labPlanilha") as String?)?.takeIf { it.isNotBlank() }
                ?: throw org.gradle.api.GradleException("Informe -PlabPlanilha=<caminho da planilha preenchida>.")
        val gabarito =
            (project.findProperty("labGabarito") as String?)?.takeIf { it.isNotBlank() }
                ?: throw org.gradle.api.GradleException("Informe -PlabGabarito=<caminho do gabarito-selado.json>.")
        args = listOf("--planilha=$planilha", "--gabarito=$gabarito")
    }
}
