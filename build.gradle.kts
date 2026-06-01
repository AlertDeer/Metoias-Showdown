plugins {
    java
    id("com.gradleup.shadow") version "8.3.6"
}

repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7")
    implementation("org.xerial:sqlite-jdbc:3.46.1.3")
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveBaseName.set("MetoiasShowdown")
    archiveClassifier.set("")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
