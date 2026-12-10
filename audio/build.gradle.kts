plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.concentus)
    implementation(libs.jaad)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
