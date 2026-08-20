plugins {
    java
}

group = "tw.crestnetwork.boardgames"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    withSourcesJar()
}

dependencies {
    compileOnly(files("api/boardgames-api.jar"))
    testImplementation(files("api/boardgames-api.jar"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("crest-boardgame-module.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("CrestMahjong.jar")
}

val distributionZip by tasks.registering(Zip::class) {
    dependsOn(tasks.jar)
    archiveFileName.set("CrestMahjong-distribution.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(tasks.jar.map { it.archiveFile }) {
        into("CrestBoardGames/modules")
    }
    from("oraxen") {
        into("Oraxen")
    }
}

tasks.build {
    dependsOn(distributionZip)
}
