// SRP decision service (Discovery domain): decides what a bank's customer sees on the search
// results page. Pulls net offers from the supplier gateway, then applies the bank's policy:
// fare eligibility, cheapest source per fare, markup, promotions, guardrails and ranking.
plugins { id("tp.spring-service") }

dependencies {
    implementation(project(":travel-model"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(project(":mock"))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testRuntimeOnly(libs.h2)
}
