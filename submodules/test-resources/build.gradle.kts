plugins {
    id("java")
}

dependencies {
    implementation(project(":util"))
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