// Mock suppliers for demos and tests: realistic, deterministic Indian domestic schedules from
// fictional airlines, with each mock supplier pricing and behaving differently.
plugins { id("tp.java-library") }

dependencies {
    api(project(":connector-kit"))
    testImplementation(project(":connector-certification"))
}
