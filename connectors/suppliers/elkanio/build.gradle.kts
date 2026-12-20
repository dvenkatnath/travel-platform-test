// ELKANIO consolidated flight API (https://dev-booking.elkanio.com): a real supplier behind the
// same SupplierConnector contract as the mocks. Off unless ELKANIO_REFRESH_TOKEN is set.
plugins { id("tp.java-library") }

dependencies {
    api(project(":connector-kit"))
    implementation("tools.jackson.core:jackson-databind")
    implementation(libs.slf4j)
    testImplementation(project(":connector-certification"))
}
