import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    id("org.jetbrains.intellij.platform") version "2.19.0"
    id("org.jetbrains.changelog") version "2.5.0"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        val localIde = providers.gradleProperty("localIdePath").orNull
        if (localIde != null) local(localIde) else pycharm(providers.gradleProperty("platformVersion"))
        bundledPlugin("PythonCore")
        bundledPlugin("JavaScript")
        testFramework(TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")
}

kotlin {
    jvmToolchain(25)
}

intellijPlatform {
    pluginConfiguration {
        version = providers.gradleProperty("pluginVersion")
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = provider { null }
        }
        // "What's new" on the Marketplace: the section of CHANGELOG.md for the current version.
        changeNotes = providers.fileContents(layout.projectDirectory.file("CHANGELOG.md")).asText
            .zip(providers.gradleProperty("pluginVersion")) { text, version ->
                markdownToHTML(text.substringAfter("## [$version]", "").substringBefore("\n## [").trim())
            }
    }

    // Credentials come from the environment, never from the repository:
    // CERTIFICATE_CHAIN, PRIVATE_KEY, PRIVATE_KEY_PASSWORD, PUBLISH_TOKEN.
    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
        // Versions like 1.0.0-beta.1 go to the "beta" channel, plain versions to the default one.
        channels = providers.gradleProperty("pluginVersion").map { listOf(it.substringAfter('-', "").substringBefore('.').ifEmpty { "default" }) }
    }

    pluginVerification {
        ides {
            val localIdes = providers.gradleProperty("verifyLocalIdes").orNull
            if (localIdes != null) localIdes.split(',').forEach { local(it.trim()) } else recommended()
        }
    }

    buildSearchableOptions = false
}

changelog {
    groups.empty()
}

// ./gradlew runIde -PopenProject=demo  — opens the given project in the sandbox IDE
tasks.runIde {
    val project = providers.gradleProperty("openProject").map { layout.projectDirectory.dir(it).asFile.absolutePath }
    argumentProviders += CommandLineArgumentProvider { listOfNotNull(project.orNull) }
}

// ./gradlew screenshots — renders docs/screenshots/*.png from the demo project and closes the IDE.
// The screenshot scenario is a separate development-only plugin (src/screenshots), never part of the published one.
val screenshots by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath
}
val screenshotsJar by tasks.registering(Jar::class) {
    archiveBaseName = "poedit-screenshots"
    // Resources straight from the sources: the IntelliJ Platform plugin patches every processed plugin.xml into the main one.
    from(screenshots.output.classesDirs, screenshots.resources.srcDirs)
}
intellijPlatformTesting.runIde.register("screenshots") {
    prepareSandboxTask {
        from(screenshotsJar) { into("poedit-screenshots/lib") }
    }
    task {
        val demo = layout.projectDirectory.dir("demo").asFile.absolutePath
        argumentProviders += CommandLineArgumentProvider { listOf(demo) }
        systemProperty("poedit.screenshots.dir", layout.projectDirectory.dir("docs/screenshots").asFile.absolutePath)
    }
}
