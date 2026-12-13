plugins { `kotlin-dsl` }
repositories { gradlePluginPortal() }

dependencies {
    // Keep in step with spring-boot in gradle/libs.versions.toml.
    implementation("org.springframework.boot:spring-boot-gradle-plugin:${libs.versions.spring.boot.get()}")
}
