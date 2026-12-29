import com.android.build.api.variant.HostTestBuilder
import java.net.URI

plugins {
    id("com.android.application")
    kotlin("plugin.serialization")
    kotlin("plugin.compose")
    id("com.google.devtools.ksp")
    id("io.github.kez-lab.afsm.graph")
}

val serviceOrigin = providers.gradleProperty("studyApiOrigin").orNull?.let { value ->
    val uri = URI(value)
    require(uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null &&
        uri.rawQuery == null && uri.rawFragment == null && uri.rawPath in listOf("", "/") &&
        (uri.port == -1 || uri.port in 1..65535) && !uri.rawAuthority.endsWith(":")) {
        "studyApiOrigin must be an HTTPS origin with no credentials, path, query or fragment"
    }
    "https://${uri.host.lowercase()}" + if (uri.port in listOf(-1, 443)) "" else ":${uri.port}"
}.orEmpty()

android {
    namespace = "io.github.kezlab.studytimer"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.kezlab.studytimer"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"
        buildConfigField("String", "STUDY_API_ORIGIN", "\"$serviceOrigin\"")
    }

    buildTypes {
        create("mcp") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            applicationIdSuffix = ".mcp"
            versionNameSuffix = "-mcp"
            // Test sessions must never use a configured account service.
            buildConfigField("String", "STUDY_API_ORIGIN", "\"\"")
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
}

androidComponents {
    beforeVariants(selector().withBuildType("mcp")) {
        it.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    val afsm = providers.gradleProperty("afsmVersion").get()
    implementation("io.github.kez-lab:afsm-core:$afsm")
    implementation("io.github.kez-lab:afsm-runtime:$afsm")
    implementation("io.github.kez-lab:afsm-viewmodel:$afsm")
    testImplementation("io.github.kez-lab:afsm-test:$afsm")

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.runtime:runtime-tracing")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    "mcpImplementation"("io.github.kez-lab:inapp-mcp-core:0.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.5.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
