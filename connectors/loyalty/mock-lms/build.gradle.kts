// A stand-in for a bank's loyalty system, for demos and tests. Real banks plug in their own
// LoyaltyAdapter (API or file based) behind the same contract.
plugins { id("tp.java-library") }

dependencies {
    api(project(":loyalty-kit"))
}
