plugins {
    java
}

group = "dev.center2055"
version = "1.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
    // Paper / Folia API. The Folia regionized schedulers live in the Paper API jar,
    // so we can compile a single artifact that runs on BOTH Paper and Folia.
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // compileOnly: the server provides the API at runtime. We bundle nothing.
    // No NMS, no ProtocolLib, no shaded libraries.
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

tasks {
    processResources {
        // Inject the project version into plugin.yml's ${version} token.
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    compileJava {
        options.encoding = "UTF-8"
        // Compile for Java 21 bytecode.
        options.release.set(21)
    }

    jar {
        archiveBaseName.set("SafeWorldsInventory")
        archiveClassifier.set("")
    }

    // Keep the default `build` producing a single, dependency-free plugin jar.
    build {
        dependsOn(jar)
    }
}
