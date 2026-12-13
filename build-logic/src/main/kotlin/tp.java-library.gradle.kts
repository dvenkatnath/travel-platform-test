// Shared conventions for every Java module: Java 21, Spring Boot BOM, JUnit 5, strict compiler.
plugins {
    `java-library`
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

group = "com.travelplatform"
version = "0.1.0-SNAPSHOT"

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
    withSourcesJar()
}


dependencies {
    val bom = platform(catalog.findLibrary("spring-boot-bom").get())
    api(bom)
    annotationProcessor(bom)
    testImplementation(catalog.findLibrary("junit-jupiter").get())
    testImplementation(catalog.findLibrary("assertj").get())
    testRuntimeOnly(catalog.findLibrary("junit-launcher").get())
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-try", "-Werror", "-parameters"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
