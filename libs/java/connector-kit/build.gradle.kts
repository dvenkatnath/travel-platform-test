// The contract every supplier connector implements. Depends only on the canonical model, so a
// connector can be built, tested and certified without the rest of the platform.
plugins { id("tp.java-library") }

dependencies {
    api(project(":travel-model"))
}
