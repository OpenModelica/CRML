plugins {
    id("java-library")
    id("org.xtext.builder") version "4.0.0"
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

repositories {
    mavenCentral()
}

// ─────────────────────────────────────────────
//  Dependency resolution rules
// ─────────────────────────────────────────────
configurations.all {
    resolutionStrategy {
        // antlr-runtime is published as "3.2" on Maven Central but the Xcore
        // POM declares the range [3.2.0, 3.2.1).  Force the available version.
        force("org.antlr:antlr-runtime:3.2")
    }
}

// ─────────────────────────────────────────────
//  Version catalogue (defined in root build.gradle.kts)
// ─────────────────────────────────────────────
val emfCoreVersion:    String by rootProject.extra
val emfCommonVersion:  String by rootProject.extra
val emfCodegenVersion: String by rootProject.extra
val xcoreVersion:      String by rootProject.extra
val xcoreLibVersion:   String by rootProject.extra
val xtextVersion:      String by rootProject.extra
val xbaseLibVersion:   String by rootProject.extra

// ─────────────────────────────────────────────
//  Dependencies
// ─────────────────────────────────────────────
dependencies {
    // ── Xcore language support (build-time only) ──────────────────────────
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.ecore.xcore:$xcoreVersion")
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.ecore.xcore.lib:$xcoreLibVersion")
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.codegen.ecore:$emfCoreVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext:$xtextVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext.common.types:$xtextVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext.ecore:$xtextVersion")

    // ── Runtime dependencies exposed as api ───────────────────────────────
    // Declared api so dependents (e.g. :compiler) get EObject, EList, etc.
    // on their compile classpath without re-declaring these artifacts.
    api("org.eclipse.emf:org.eclipse.emf.ecore:$emfCoreVersion")
    api("org.eclipse.emf:org.eclipse.emf.common:$emfCommonVersion")
    api("org.eclipse.emf:org.eclipse.emf.ecore.xcore.lib:$xcoreLibVersion")

    // Hold xbase.lib at the last Java 8 release, as :model does (see there):
    // :modelica does not depend on :model, so without this xcore.lib's range
    // resolves to the newest Xtext, compiled for Java 21.
    constraints {
        api("org.eclipse.xtext:org.eclipse.xtext.xbase.lib") {
            version { strictly(xbaseLibVersion) }
        }
    }

    testImplementation(platform("org.junit:junit-bom:5.10.1"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// ─────────────────────────────────────────────
//  Xtext / Xcore builder configuration
// ─────────────────────────────────────────────
xtext {
    // Must match the Xtext artifacts declared above.
    version.set(xtextVersion)

    // ── Source directories containing .xcore model files ──────────────────
    sourceSets {
        getByName("main") {
            srcDir("src/main/model")
        }
    }

    languages {
        // Ecore language support – needed as a base for Xcore
        create("ecore") {
            setup.set("org.eclipse.xtext.ecore.EcoreSupport")
        }
        // Xcore language – generates Java implementation classes
        create("xcore") {
            setup.set("org.eclipse.emf.ecore.xcore.XcoreStandaloneSetup")
            generator {
                // producesJava = true registers the outlet as a Java source
                // root so javac picks up the generated classes automatically.
                outlet {
                    producesJava.set(true)
                }
            }
        }
    }
}

// Fixes generateXtext failing after a change to the .xcore files when the build
// runs in a new Gradle daemon, with "GenModel cannot be resolved" and
// "EObject cannot be resolved to a type", and passing on the next run. The
// cause and the fix are explained at the same block in model/build.gradle.kts.
tasks.withType<org.xtext.gradle.tasks.XtextGenerate>().configureEach {
    // Lazily: the plugin sets the sources after this block has run.
    inputs.files(provider { allSources })
        .withPropertyName("fullBuildSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(classpath)
        .withPropertyName("fullBuildClasspath")
        .withNormalizer(ClasspathNormalizer::class)
}

// ─────────────────────────────────────────────
//  Source sets
// ─────────────────────────────────────────────
sourceSets {
    main {
        java {
            srcDir("src/main/java")
        }
        // Prevent .xcore files from being copied into the output JAR
        resources {
            exclude("**/*.xcore")
        }
    }
}

// GenModel generation, kept out of main because EMF codegen pulls in the
// Eclipse platform and JDT, which must not reach the runtime classpath of
// :compiler and so its distributed jar. Only generateGenModel uses it.
sourceSets.create("genmodel") {
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}

configurations["genmodelImplementation"].extendsFrom(configurations["implementation"])
configurations["genmodelRuntimeOnly"].extendsFrom(configurations["runtimeOnly"])

dependencies {
    "genmodelImplementation"("org.eclipse.emf:org.eclipse.emf.codegen.ecore:$emfCodegenVersion")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.register<JavaExec>("generateGenModel") {
    group = "code generation"
    description = "Generates EMF GenModel for the Modelica and trace metamodels"

    val outputFile = layout.buildDirectory.file("generated/modelica.genmodel")

    outputs.file(outputFile)

    classpath = sourceSets["genmodel"].runtimeClasspath
    mainClass.set("org.openmodelica.crml.modelica.genmodel.GenmodelMain")

    args = listOf(
        outputFile.get().asFile.absolutePath
    )
}
