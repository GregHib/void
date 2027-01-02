plugins {
    id("shared")
    alias(libs.plugins.kotlinSerialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":buffer"))
    implementation(project(":cache"))
    implementation(project(":network"))
    implementation(project(":types"))
    implementation(project(":config"))

    implementation(libs.fastutil)
    implementation(libs.kasechange)

    implementation(libs.koin)
    implementation(libs.rsmod.pathfinder)

    implementation(libs.bundles.logging)
    implementation(libs.bundles.kotlinx)
    testImplementation(libs.bundles.testing)
}

tasks.withType<Test> {
    jvmArgs("-XX:-OmitStackTraceInFastThrow")
}
