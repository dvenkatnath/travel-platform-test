// Supplier gateway (Supply domain): runs one search across every supplier a bank has switched
// on, in parallel, with a time budget and a circuit breaker per supplier. Connectors are
// plug-ins: adding one is a Gradle dependency plus a bean, removing one is a switch per bank.
plugins { id("tp.spring-service") }

dependencies {
    implementation(project(":connector-kit"))
    implementation(project(":mock"))
    implementation(project(":elkanio"))
    implementation(project(":aerticket"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testRuntimeOnly(libs.h2)
}
