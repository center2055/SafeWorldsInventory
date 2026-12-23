plugins {
    java
}

group = "dev.center2055"
version = "1.1.0"

// Compile against the oldest supported API so one jar runs on 1.21.1 through 26.x.
// Check against the newest API with:  ./gradlew compileJava -PapiTarget=latest
val latest = (findProperty("apiTarget") ?: "oldest") == "latest"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Provided by the server; nothing is bundled. The Folia schedulers are part of the Paper API.
    val api = if (latest) "io.papermc.paper:paper-api:26.4.1.build.85-alpha"
              else "io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT"
    compileOnly(api)

    testImplementation(api)
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // Java 21 bytecode runs on every supported server. The 26.x API jars are Java 25 class files,
    // so checking against them needs release 25.
    options.release.set(if (latest) 25 else 21)
    options.compilerArgs.add("-Xlint:all,-processing,-serial,-options,-classfile")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") { expand(props) }
}

tasks.jar {
    archiveBaseName.set("SafeWorldsInventory")
}

tasks.test {
    useJUnitPlatform()
}
