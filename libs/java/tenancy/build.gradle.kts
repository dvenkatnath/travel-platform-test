// Tenant context and routing to each bank's physically separate database.
// Every data-owning service depends on this; it is the only way to get a tenant connection.
plugins { id("tp.java-library") }

dependencies {
    api(libs.spring.jdbc)
    implementation(libs.hikari)
    implementation(libs.slf4j)
    compileOnly(libs.spring.boot.autoconfigure)
    compileOnly(libs.flyway.core)
    compileOnly(libs.spring.web)
    compileOnly(libs.jakarta.servlet)

    testImplementation(libs.spring.boot.autoconfigure)
    testImplementation(libs.spring.boot.test)
    testImplementation(libs.spring.web)
    testImplementation(libs.spring.test)
    testImplementation(libs.jakarta.servlet)
    testImplementation(libs.flyway.core)
    testRuntimeOnly(libs.h2)
}
