// DevPulse is one Gradle build with one subproject: the Spring Boot backend.
// The React frontend in frontend/ is built by npm, not Gradle (see docs/decisions/006-gradle.md).
rootProject.name = "devpulse"

include("backend")
