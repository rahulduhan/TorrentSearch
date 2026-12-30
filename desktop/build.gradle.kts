plugins {
    kotlin("jvm") version "2.2.10"
    application
}

version = "1.0.0"

application {
    applicationName = "TorrentSearch"
    mainClass.set("io.github.rahulduhan.torrentsearch.MainKt")
    applicationDefaultJvmArgs = listOf("-Dapple.laf.useScreenMenuBar=true")
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    sourceSets.main {
        kotlin.srcDirs(".", "../core")
        kotlin.include("*.kt")
    }
}

tasks.withType<JavaCompile>().configureEach { options.release.set(17) }

dependencies {
    val localLibs = providers.gradleProperty("localLibs").orNull
    if (localLibs != null) {
        implementation(files("$localLibs/jsoup.jar", "$localLibs/gson.jar"))
    } else {
        implementation("org.jsoup:jsoup:1.22.1")
        implementation("com.google.code.gson:gson:2.11.0")
    }
}

tasks.jar {
    archiveFileName.set("TorrentSearch.jar")
    manifest.attributes("Main-Class" to application.mainClass.get())
}

val offlineTests = tasks.register<JavaExec>("offlineTests") {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(application.mainClass)
    args("--test")
    systemProperty("java.awt.headless", "true")
}
val preview = tasks.register<JavaExec>("preview") {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(application.mainClass)
    args("--smoke")
    systemProperty("java.awt.headless", "true")
    val destination = layout.buildDirectory.dir("preview")
    doFirst {
        destination.get().asFile.mkdirs()
        workingDir(destination)
    }
}
tasks.check { dependsOn(offlineTests, preview) }

distributions.main {
    contents {
        from("..") { include("README.md", "LICENSE", "NOTICE", "Apache-2.0.txt") }
    }
}
