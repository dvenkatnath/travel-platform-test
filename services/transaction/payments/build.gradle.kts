// Payments service (Transaction domain): one API over each bank's payment gateway, with
// authorise, capture and void for the booking saga. Demo banks use the mock gateway.
plugins { id("tp.spring-service") }

dependencies {
    implementation(project(":payments-kit"))
    implementation(project(":mock-psp"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
}
