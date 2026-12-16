plugins {
    kotlin("jvm") version "2.5.0"
    application
}

repositories { mavenCentral() }
kotlin { jvmToolchain(21) }
application { mainClass = "MainKt" }

dependencies {
    implementation(kotlin("reflect"))
    for (module in listOf("server-cio", "server-auth-jwt", "server-content-negotiation",
        "serialization-gson", "server-status-pages", "server-body-limit")) {
        implementation("io.ktor:ktor-$module:3.6.2")
    }
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    implementation("at.favre.lib:bcrypt:0.10.2")
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")
}

dependencyLocking { lockAllConfigurations() }
