// Reusable JUnit suite every connector's tests extend. A connector that passes it is safe to
// enable: its offers are valid canonical data and it behaves well under the gateway's rules.
plugins { id("tp.java-library") }

dependencies {
    api(project(":connector-kit"))
    api(libs.junit.jupiter)
    api(libs.assertj)
}
