import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import javax.inject.Inject
import org.gradle.api.file.ArchiveOperations

plugins {
    java
}

group = "io.github.henriquemichelini"
version = "1.0.0"

val pluginTest by sourceSets.creating
val bundledSqlite by configurations.creating {
    isTransitive = false
}

repositories {
    mavenCentral()

    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    compileOnly(libs.paper.api)

    compileOnly("org.projectlombok:lombok:1.18.46")
    annotationProcessor("org.projectlombok:lombok:1.18.46")
    // Paper supplies SnakeYAML and selects the version through its API dependency.
    compileOnly("org.yaml:snakeyaml")
    implementation(libs.sqlite.jdbc)
    bundledSqlite(libs.sqlite.jdbc)

    testImplementation(libs.archunit.junit5)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.paper.api)

    testCompileOnly("org.projectlombok:lombok:1.18.46")
    testAnnotationProcessor("org.projectlombok:lombok:1.18.46")

    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    add(pluginTest.implementationConfigurationName, libs.junit.jupiter)
    add(pluginTest.implementationConfigurationName, libs.mockbukkit)
    add(pluginTest.implementationConfigurationName, libs.paper.api)
    add(pluginTest.runtimeOnlyConfigurationName, "org.junit.platform:junit-platform-launcher")
}

tasks.jar {
    val archives = objects.newInstance<ArchiveServices>().archives
    from(bundledSqlite.elements.map { files -> files.map { archives.zipTree(it.asFile) } }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/versions/**", "META-INF/native-image/**")
    }
}

abstract class ArchiveServices @Inject constructor(val archives: ArchiveOperations)

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

tasks.test {
    systemProperty("dynamicBiomes.pluginVersion", project.version.toString())
    useJUnitPlatform()
}

val pluginTestTask = tasks.register<Test>("pluginTest") {
    description = "Verifies the built plugin JAR through MockBukkit's public API."
    group = LifecycleBasePlugin.VERIFICATION_GROUP

    dependsOn(tasks.jar)
    inputs.file(tasks.jar.flatMap { it.archiveFile })
    testClassesDirs = pluginTest.output.classesDirs
    classpath = pluginTest.runtimeClasspath
    systemProperty("dynamicBiomes.pluginJar", tasks.jar.get().archiveFile.get().asFile.absolutePath)
    systemProperty("dynamicBiomes.pluginVersion", project.version.toString())
    useJUnitPlatform()
}

tasks.check {
    dependsOn(pluginTestTask)
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString()
    )

    inputs.properties(props)

    filesMatching("plugin.yml") {
        expand(props)
    }
}

val pluginArchiveName = "dynamic-biomes"

val repositoryRoot = if (rootDir.name == "java") {
    rootDir.parentFile
} else {
    rootDir
}

val dockerDirectory = repositoryRoot.resolve("docker")
val dockerComposeFile = dockerDirectory.resolve("compose.dev.yml")
val paperPluginsDirectory = dockerDirectory.resolve("server-data/plugins")

base {
    archivesName.set(pluginArchiveName)
}

tasks.register<InstallPaperPlugin>("copyPluginToDocker") {
    group = "docker"
    description = "Builds the plugin and copies the jar into the Docker Paper server plugins directory."

    archive.set(tasks.jar.flatMap { it.archiveFile })
    archiveBaseName.set(pluginArchiveName)
    pluginsDirectory.set(paperPluginsDirectory)
}

abstract class InstallPaperPlugin : DefaultTask() {
    @get:InputFile
    abstract val archive: RegularFileProperty

    @get:Input
    abstract val archiveBaseName: Property<String>

    @get:Internal
    abstract val pluginsDirectory: DirectoryProperty

    @TaskAction
    fun install() {
        val source = archive.get().asFile.toPath()
        val baseName = archiveBaseName.get()
        val plugins = Files.createDirectories(pluginsDirectory.get().asFile.toPath())
        val installed = plugins.resolve(source.fileName)
        val staged = Files.createTempFile(plugins, ".$baseName-", ".tmp")

        try {
            Files.copy(source, staged, REPLACE_EXISTING)
            Files.move(staged, installed, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(staged)
        }

        Files.newDirectoryStream(plugins, "{$baseName.jar,$baseName-*.jar}").use { archives ->
            archives.filterNot { it == installed || Files.isDirectory(it, NOFOLLOW_LINKS) }
                .forEach(Files::delete)
        }
    }
}

tasks.register<Exec>("startPaperDocker") {
    group = "docker"
    description = "Starts the Docker Paper server."

    workingDir = dockerDirectory
    commandLine("docker", "compose", "-f", dockerComposeFile.absolutePath, "up", "-d")
}

tasks.register<Exec>("stopPaperDocker") {
    group = "docker"
    description = "Stops the Docker Paper server."

    workingDir = dockerDirectory
    commandLine("docker", "compose", "-f", dockerComposeFile.absolutePath, "down")
}

tasks.register<Exec>("restartPaperDocker") {
    group = "docker"
    description = "Builds the plugin, copies it into the Paper server, and restarts Docker."

    dependsOn("copyPluginToDocker")

    workingDir = dockerDirectory
    commandLine(
        "docker", "compose", "-f", dockerComposeFile.absolutePath,
        "up", "-d", "--force-recreate", "paper"
    )
}
