plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
}

application { mainClass.set("MainKt") }

tasks.named<JavaExec>("run") {
    workingDir = projectDir
}
