// Tenant config service (Platform domain): the control-plane registry of banks and how each
// one looks: theme, brand colours, logo, fonts, points name and widget layout.
// Holds non-personal configuration only, so it lives in the shared control-plane database.
plugins { id("tp.spring-service") }

dependencies {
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
