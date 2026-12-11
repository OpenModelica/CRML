plugins {
    id("java")
}

dependencies {
    implementation(project(":util"))

    // The report on the test sets (TestResourcesReport), a reported test.
    // util-test depends on :util only, so this adds no cycle.
    testImplementation(project(":util-test"))
    testImplementation("com.j2html:j2html:1.6.0")
    testImplementation(platform("org.junit:junit-bom:5.10.1"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

/**
 * The report on the test sets and on how their files are set up, in
 * build/test_report.html. A finding fails its test but not the build.
 */
tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
    ignoreFailures = true
}

/**
 * The EDF CRML library, which the verification harnesses (verificationModels/)
 * are built on. Its only copy is in libraries/modelica; it is packaged as the
 * package directory modelica_libraries/CRML/ (load CRML/package.mo).
 *
 * The CRML tutorial, packaged as tutorial/ (TestSet.TUTORIAL), without its slides.
 */
tasks.processResources {
    from(rootProject.file("libraries/modelica/CRML")) {
        into("modelica_libraries/CRML")
    }
    from(rootProject.file("resources/crml_tutorial")) {
        into("tutorial")
        exclude("*.pdf")
    }
}

tasks.register("debugResources") {
    doLast {
        sourceSets["main"].resources.srcDirs.forEach {
            println("resource dir: $it")
            println("exists: ${it.exists()}")
        }
    }
}