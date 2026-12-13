// The contract every payment gateway adapter implements: authorise, capture and void, so the
// booking saga only takes money once the airline has confirmed. Card data never reaches us:
// the gateway's own hosted fields turn it into a token first.
plugins { id("tp.java-library") }

dependencies {
    api(project(":travel-model"))
}
