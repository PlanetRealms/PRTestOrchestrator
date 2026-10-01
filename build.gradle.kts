plugins {
    `java-library`
    application
    id("com.planetrealms.java-conventions") version "1.2.1"
    id("io.freefair.lombok") version "9.5.0"
    id("com.gradleup.shadow") version "9.1.0"
}

repositories {
    mavenCentral()
    mavenLocal()
    flatDir { dirs("../libs") }
}

val javaVersion = 25

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
}

dependencies {
    implementation("org.jetbrains:annotations:26.1.0")
    implementation("org.reflections:reflections:0.10.2")
    implementation("com.rabbitmq:amqp-client:5.34.0")
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("org.slf4j:slf4j-api:2.0.18")

    // from /libs folder
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))

    implementation("io.github.cdimascio:dotenv-java:3.2.0")
}

group = "com.planetrealms"
version = "0.1-SNAPSHOT"
description = "test orchestrator"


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

tasks.withType<JavaExec>().configureEach {
    systemProperty(
        "pr.reportDir",
        layout.buildDirectory.dir("reports/tests").get().asFile.absolutePath
    )
}
