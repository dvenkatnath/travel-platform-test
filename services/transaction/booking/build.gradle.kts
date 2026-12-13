// Booking service (Transaction domain): runs each booking as a saga on Temporal (check price,
// hold points, authorise payment, book with the airline, then commit and capture), undoing
// earlier steps when a later one fails. Bookings live in each bank's own database.
plugins { id("tp.spring-service") }

dependencies {
    implementation(project(":tenancy"))
    implementation(project(":travel-model"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.flyway.core)
    implementation(libs.temporal.sdk)
    // In-process Temporal for local demos without Docker (tp.booking.temporal.mode=embedded) and for tests.
    implementation(libs.temporal.testing)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(project(":mock"))
    testImplementation(project(":connector-kit"))
    testImplementation(project(":mock-lms"))
    testImplementation(project(":mock-psp"))
    testRuntimeOnly(libs.h2)
}
