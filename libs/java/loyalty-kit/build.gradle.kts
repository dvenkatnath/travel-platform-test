// The contract every bank loyalty (LMS) adapter implements: balance, and the hold, commit and
// release steps the booking saga needs to spend points safely. Built like supplier connectors.
plugins { id("tp.java-library") }

dependencies {
    api(project(":travel-model"))
}
