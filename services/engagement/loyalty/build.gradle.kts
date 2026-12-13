// Loyalty service (Engagement domain): one API over each bank's loyalty system for balances and
// the hold, commit and release steps of a booking. Holds no data of its own: the bank's LMS is
// the record. Demo banks use the mock LMS.
plugins { id("tp.spring-service") }

dependencies {
    implementation(project(":loyalty-kit"))
    implementation(project(":mock-lms"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
}
