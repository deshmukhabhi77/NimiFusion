import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins { alias(libs.plugins.android.application) }
android {
    namespace = "org.nimifusion.fixture"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "org.nimifusion.fixture"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    flavorDimensions.add("api")
    productFlavors {
        listOf(14, 16, 17).forEach { level ->
            create("api$level") {
                dimension = "api"
                applicationIdSuffix = ".api$level"
                manifestPlaceholders["extensionApi"] = level
                buildConfigField("int", "EXTENSION_API", level.toString())
            }
        }
    }
    buildFeatures.buildConfig = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
tasks.withType<KotlinJvmCompile>().configureEach { compilerOptions.jvmTarget.set(JvmTarget.JVM_11) }
dependencies { compileOnly(project(":nimivue-source-api")) }
configurations.configureEach {
    if (name.endsWith("RuntimeClasspath")) exclude(group = "org.jetbrains.kotlin")
}
