import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    id("com.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.dhiyugata.nimifusion.sourceapi"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        jvmDefault.set(JvmDefaultMode.ENABLE)
        freeCompilerArgs.add("-Xcontext-parameters")
    }
}

dependencies {
    // The host already resolves OkHttp 5.3.2. Keep that version during this port.
    api("com.squareup.okhttp3:okhttp:5.3.2")
    api("io.reactivex:rxjava:1.3.8")
    api("com.github.mihonapp:injekt:91edab2317")
    api("org.nanohttpd:nanohttpd:2.3.1")
    api(libs.jsoup)
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    api(libs.preference.ktx)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:1.11.0")
    testImplementation(libs.junit)
}
