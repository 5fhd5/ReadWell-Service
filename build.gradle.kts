import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.0" apply false
    kotlin("plugin.serialization") version "2.2.0" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
}

group = "io.github.readwell"
version = "1.0.0"

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
    apply(plugin = "jacoco")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    group = rootProject.group
    version = rootProject.version

    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions {
            allWarningsAsErrors.set(true)
            jvmTarget.set(JvmTarget.JVM_21)
            freeCompilerArgs.add("-Xjsr305=strict")
        }
    }

    dependencyLocking {
        lockAllConfigurations()
    }

    dependencies {
        "testImplementation"(kotlin("test"))
        "testImplementation"("org.junit.jupiter:junit-jupiter:5.12.2")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher:1.12.2")
    }

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        parallel = true
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        systemProperty("java.io.tmpdir", layout.buildDirectory.get().asFile.absolutePath)
    }

    tasks.withType<JacocoReport>().configureEach {
        dependsOn(tasks.withType<Test>())
        excludeGeneratedSerializationClasses()
        reports {
            xml.required.set(true)
            html.required.set(true)
            csv.required.set(false)
        }
    }

    tasks.withType<JacocoCoverageVerification>().configureEach {
        dependsOn(tasks.withType<Test>())
        excludeGeneratedSerializationClasses()
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    value = "COVEREDRATIO"
                    minimum = "0.65".toBigDecimal()
                }
            }
        }
    }

    tasks.named("check") {
        dependsOn("detekt")
        dependsOn("jacocoTestReport")
        dependsOn("jacocoTestCoverageVerification")
    }
}

fun org.gradle.testing.jacoco.tasks.JacocoReportBase.excludeGeneratedSerializationClasses() {
    val excludedPatterns = listOf(
        "**/*\$serializer*.class",
        "**/*\$Companion.class",
        "**/ContractsKt.class",
    )
    classDirectories.setFrom(
        files(classDirectories.files.map { directory ->
            fileTree(directory) {
                exclude(excludedPatterns)
            }
        }),
    )
}

tasks.register<Copy>("releaseArtifacts") {
    group = "distribution"
    description = "Builds the versioned server and CLI executable jars."
    dependsOn(":server:fatJar", ":cli:fatJar")
    from(project(":server").tasks.named<Jar>("fatJar").flatMap { it.archiveFile })
    from(project(":cli").tasks.named<Jar>("fatJar").flatMap { it.archiveFile })
    into(layout.buildDirectory.dir("release"))
}

