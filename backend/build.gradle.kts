// DevPulse backend build (Gradle Kotlin DSL). Replaces the Maven pom.xml; see
// docs/decisions/006-gradle.md for why.
//
// Every plugin version below is pinned exactly. The Spring Boot plugin's dependency management
// supplies matching versions for every Spring, Jackson, Flyway, PostgreSQL, H2 and JUnit
// dependency, so those are deliberately written without versions.

plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.devpulse"
version = "0.1.0-SNAPSHOT"
description = "Code-review health analytics for GitHub repositories"

java {
    // Gradle compiles with exactly Java 21, whatever JDK happens to be on the PATH.
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Web server (Tomcat), REST controllers and JSON conversion
    implementation("org.springframework.boot:spring-boot-starter-web")

    // JDBC, the HikariCP connection pool and JdbcClient for plain SQL
    implementation("org.springframework.boot:spring-boot-starter-jdbc")

    // Flyway applies the versioned SQL files in src/main/resources/db/migration on startup.
    // Since Flyway 10, PostgreSQL support lives in its own module.
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")

    // PostgreSQL driver, needed only at runtime
    runtimeOnly("org.postgresql:postgresql")

    // JUnit 5, Mockito, AssertJ and MockMvc
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // In-memory database, so tests need no PostgreSQL (Testcontainers arrives in Milestone 6)
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // Warn about unchecked generics and deprecated APIs instead of hiding them.
    options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
}

tasks.test {
    useJUnitPlatform()
    // Silences harmless JVM warnings that Mockito triggers on Java 21, so real problems stand out.
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// The runnable jar is backend/build/libs/devpulse.jar.
tasks.bootJar {
    archiveFileName = "devpulse.jar"
}

// Only the Spring Boot jar is useful; skip the plain jar so there is one obvious artifact.
tasks.jar {
    enabled = false
}
