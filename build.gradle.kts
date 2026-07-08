plugins {
    `java-library`
    application
    id("io.freefair.lombok") version "8.14"
    id("com.gradleup.shadow") version "9.1.0"
}

repositories {
    mavenCentral()
    mavenLocal()
    flatDir { dirs("../libs") }
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

dependencies {
    implementation("org.jetbrains:annotations:26.0.2")
    implementation("org.reflections:reflections:0.10.2")
    implementation("com.rabbitmq:amqp-client:5.24.0")
    implementation("com.google.code.gson:gson:2.13.1")
    implementation("org.slf4j:slf4j-api:2.0.17")
    implementation("com.planetrealms:PRBots:0.1-SNAPSHOT:all") {
        isTransitive = false
    }
    implementation("com.planetrealms:PRTestEvents-proxy:0.1-SNAPSHOT")
    implementation("com.planetrealms:PRTestEvents-backend:0.1-SNAPSHOT")
    implementation("com.planetrealms:PREvents:0.1-SNAPSHOT")
}

group = "com.planetrealms"
version = "0.1-SNAPSHOT"
description = "test orchestrator"
java.sourceCompatibility = JavaVersion.VERSION_21


tasks {
    shadowJar {
    }

    build {
        dependsOn(shadowJar)
    }
}

application {
    mainClass.set("com.planetrealms.testorchestrator.Main")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
