// DevPulse backend build (Gradle Kotlin DSL). Replaces the Maven pom.xml; see
// docs/decisions/006-gradle.md for why.
//
// Every plugin version below is pinned exactly. The Spring Boot plugin's dependency management
// supplies matching versions for every Spring, Jackson, Flyway, PostgreSQL, H2 and JUnit
// dependency, so those are deliberately written without versions.

plugins {
    java
    checkstyle
    jacoco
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

// Security overrides (see docs/security/dependency-alerts.md). Spring Boot 3.5.16 is the last
// open-source 3.5 release, so its own pins no longer receive fixes. These raise individual
// libraries to patched releases in the same major/minor line, each public for at least 7 days.
// Remove every line here when moving to Spring Boot 4 (its versions are newer).
extra["tomcat.version"] = "10.1.62"           // 7 alerts, 5 critical (fixed in 10.1.56 to 10.1.59)
extra["jackson-bom.version"] = "2.21.8"       // 11 alerts (fixed in 2.21.5 to 2.21.7)
extra["postgresql.version"] = "42.7.14"       // channel-binding downgrade (fixed in 42.7.12)
extra["httpclient5.version"] = "5.6.5"        // connection leak (fixed in 5.6.3)
extra["httpcore5.version"] = "5.4.4"          // header and HPACK memory exhaustion (fixed in 5.4.3)
extra["log4j2.version"] = "2.25.5"            // MapMessage JSON encoding (fixed in 2.25.5)
extra["commons-lang3.version"] = "3.22.0"     // uncontrolled recursion (fixed in 3.18.0)

dependencyManagement {
    dependencies {
        // Not managed by Spring Boot; arrives through Testcontainers (test classpath only).
        dependency("org.apache.commons:commons-compress:1.28.0") // 2 alerts (fixed in 1.26.0)
    }
}

dependencies {
    // Web server (Tomcat), REST controllers and JSON conversion
    implementation("org.springframework.boot:spring-boot-starter-web")

    // JDBC, the HikariCP connection pool and JdbcClient for plain SQL (analytics, logs, bulk writes)
    implementation("org.springframework.boot:spring-boot-starter-jdbc")

    // Spring Data JPA with Hibernate, for the entity tables (ADR 007). Includes the JDBC starter.
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")

    // Jakarta Bean Validation (Hibernate Validator): @Min, @NotBlank, ... on settings and request parameters
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // Flyway applies the versioned SQL files in src/main/resources/db/migration on startup.
    // Since Flyway 10, PostgreSQL support lives in its own module.
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")

    // PostgreSQL driver, needed only at runtime
    runtimeOnly("org.postgresql:postgresql")

    // JUnit 5, Mockito, AssertJ and MockMvc
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // In-memory database, so the fast unit tests need neither PostgreSQL nor Docker
    testRuntimeOnly("com.h2database:h2")
    // Real PostgreSQL in Docker for the integration tests (version managed by Spring Boot)
    testImplementation("org.testcontainers:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // Warn about unchecked generics and deprecated APIs, and fail the build on any warning, so
    // warnings get fixed instead of piling up unread.
    options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation", "-Werror"))
}

// Settings shared by both test tasks.
tasks.withType<Test>().configureEach {
    // Silences harmless JVM warnings that Mockito triggers on Java 21, so real problems stand out.
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Fast tests: H2 and fakes, no Docker. This is what `./gradlew test` and `./gradlew build` run.
tasks.test {
    useJUnitPlatform {
        excludeTags("integration")
    }
    finalizedBy(tasks.jacocoTestReport)
}

// Integration tests: the same and extra tests against real PostgreSQL in Docker (Testcontainers).
// Run with `./gradlew integrationTest`; needs Docker running. CI runs it on every push.
val integrationTest by tasks.registering(Test::class) {
    description = "Runs the integration tests against PostgreSQL in Docker."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("integration")
    }
    shouldRunAfter(tasks.test)
}

// Coverage report from the fast tests: backend/build/reports/jacoco/test/html/index.html
jacoco {
    toolVersion = "0.8.13"
}

tasks.jacocoTestReport {
    reports {
        xml.required = true     // for CI and coverage services
        html.required = true    // for people
    }
}

// Java style and bug-pattern rules: config/checkstyle/checkstyle.xml (see ADR 012).
checkstyle {
    toolVersion = "14.4.0"
    configFile = rootProject.file("config/checkstyle/checkstyle.xml")
    maxWarnings = 0
}

// The runnable jar is backend/build/libs/devpulse.jar.
tasks.bootJar {
    archiveFileName = "devpulse.jar"
}

// Only the Spring Boot jar is useful; skip the plain jar so there is one obvious artifact.
tasks.jar {
    enabled = false
}
