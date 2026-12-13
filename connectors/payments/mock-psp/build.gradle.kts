// A stand-in payment gateway for demos and tests, with test tokens that approve or decline.
plugins { id("tp.java-library") }

dependencies {
    api(project(":payments-kit"))
}
