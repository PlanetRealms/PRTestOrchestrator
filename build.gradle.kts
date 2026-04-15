plugins {
    java
    application
    id("io.freefair.lombok") version "8.14"
}

repositories {
    mavenCentral()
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
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")
}

group = "gg.mylittleplanet"
version = "0.1-SNAPSHOT"
description = "test orchestrator"
java.sourceCompatibility = JavaVersion.VERSION_21

application {
    mainClass.set("gg.mylittleplanet.testorchestrator.Main")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
