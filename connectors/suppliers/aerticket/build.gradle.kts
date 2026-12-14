// AerTicket (India) flights connector. Speaks AerTicket's session-based REST API: search with
// polling, fare details, pricing, booking with asynchronous ticketing, and cancellation. Tests
// run against an in-process stand-in that follows AerTicket's documented behaviour, until
// sandbox credentials arrive.
plugins { id("tp.java-library") }

dependencies {
    api(project(":connector-kit"))
    implementation(libs.jackson.databind)
    implementation(libs.slf4j)
    testImplementation(project(":connector-certification"))
}
