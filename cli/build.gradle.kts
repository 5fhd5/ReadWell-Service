plugins {
    application
    kotlin("jvm")
    kotlin("plugin.serialization")
}

val ktorVersion = "3.1.3"

dependencies {
    implementation(project(":shared"))
    implementation("info.picocli:picocli:4.7.7")
    implementation("io.ktor:ktor-client-core-jvm:$ktorVersion")
    implementation("io.ktor:ktor-client-cio-jvm:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation-jvm:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:$ktorVersion")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.16")

    testImplementation("io.ktor:ktor-client-mock-jvm:$ktorVersion")
}

application {
    mainClass.set("io.github.readwell.cli.MainKt")
    applicationName = "readwell"
}

tasks.withType<Jar>().configureEach {
    archiveBaseName.set("readwell-cli")
}

tasks.register<Jar>("fatJar") {
    group = "distribution"
    description = "Builds a runnable CLI jar with runtime dependencies."
    archiveClassifier.set("all")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = application.mainClass.get()
    }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from(configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map(::zipTree))
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

