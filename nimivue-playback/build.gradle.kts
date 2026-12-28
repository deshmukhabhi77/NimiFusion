import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins { id("com.android.library") }
android {
    namespace = "com.dhiyugata.nimifusion.playback"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions.unitTests.isReturnDefaultValues = true
}
tasks.withType<KotlinJvmCompile>().configureEach { compilerOptions.jvmTarget.set(JvmTarget.JVM_11) }
dependencies {
    api(project(":nimivue-runtime"))
    api(libs.media3.datasource.okhttp)
    androidTestImplementation(libs.media3.exoplayer)
    androidTestImplementation(libs.media3.exoplayer.hls)
    androidTestImplementation(libs.media3.exoplayer.dash)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation("androidx.test:runner:1.7.0")
    testImplementation(libs.junit)
}
