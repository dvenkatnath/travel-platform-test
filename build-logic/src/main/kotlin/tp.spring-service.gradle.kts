// Conventions for a deployable Spring Boot service: the shared Java conventions plus an
// executable boot jar. Libraries use tp.java-library only.
plugins {
    id("tp.java-library")
    id("org.springframework.boot")
}

tasks.named<Jar>("jar") { enabled = false }
