plugins {
    id("java-library")
    id("application")
    id("org.xtext.builder") version "4.0.0"
}

application {
    mainClass.set("crml.model.Main")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

repositories {
    mavenCentral()
}

// ─────────────────────────────────────────────
//  Configurations
// ─────────────────────────────────────────────
val plantUml by configurations.creating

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
    // These go on the classpath used by the Xtext builder to process .xcore
    // files and drive the EMF code generator.
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.ecore.xcore:$xcoreVersion")
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.ecore.xcore.lib:$xcoreLibVersion")
    xtextLanguages("org.eclipse.emf:org.eclipse.emf.codegen.ecore:$emfCoreVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext:$xtextVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext.common.types:$xtextVersion")
    xtextLanguages("org.eclipse.xtext:org.eclipse.xtext.ecore:$xtextVersion")

    // ── Runtime dependencies exposed as api ───────────────────────────────
    // Declared api so dependents (e.g. :language) get EObject, EList, etc.
    // on their compile classpath without re-declaring these artifacts.
    api("org.eclipse.emf:org.eclipse.emf.ecore:$emfCoreVersion")
    api("org.eclipse.emf:org.eclipse.emf.common:$emfCommonVersion")
    api("org.eclipse.emf:org.eclipse.emf.ecore.xcore.lib:$xcoreLibVersion")

    // xcore.lib asks for xbase.lib [2.18.0,3.0.0), which would resolve to the
    // newest Xtext release. Xtext 2.26 and later are compiled for Java 11+, so
    // hold xbase.lib at the last Java 8 release. strictly() is published with
    // the api variant, so :language and :compiler get the same version.
    constraints {
        api("org.eclipse.xtext:org.eclipse.xtext.xbase.lib") {
            version { strictly(xbaseLibVersion) }
        }
    }

    testImplementation(platform("org.junit:junit-bom:5.10.1"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
    testImplementation("org.junit.jupiter:junit-jupiter-params:5.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Reported tests (ReportedTest) and the HTML of their report entries.
    // util-test depends on :util only, so this adds no cycle.
    testImplementation(project(":util-test"))
    testImplementation("com.j2html:j2html:1.6.0")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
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

// Fixes generateXtext failing after a change to the .xcore files (or to the
// Java sources or classpath) when the build runs in a new Gradle daemon, with
//   ERROR:GenModel cannot be resolved.
//   ERROR:A generic type in this context must refer to a classifier or a type parameter
//   ERROR:Type mismatch: cannot convert from Object to boolean
// and passing on the next run.
//
// Cause, in the Xtext Gradle plugin: the builder keeps its index of the
// classpath jars in the daemon's memory, and on an incremental run indexes only
// the jars Gradle reports as changed. In a new daemon, an incremental run leaves
// the Xcore library unindexed, so @GenModel and the String and Boolean types do
// not resolve. The failure discards the task's history, which is why the next
// run is a full one and passes.
//
// The fix registers the sources and the classpath again, as non-incremental
// inputs: a run with changes is then always a full one and indexes every jar,
// and a run without changes is still up to date.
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

// GenModel generation, kept out of main because EMF codegen pulls
// in Eclipse platform and JDT jars compiled for Java 17, which must not reach
// the Java 8 runtime classpath. Only generateGenModel uses it, and that runs on
// Gradle's own JVM.
sourceSets.create("genmodel") {
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}

configurations["genmodelImplementation"].extendsFrom(configurations["implementation"])
configurations["genmodelRuntimeOnly"].extendsFrom(configurations["runtimeOnly"])

dependencies {
    "genmodelImplementation"("org.eclipse.emf:org.eclipse.emf.codegen.ecore:$emfCodegenVersion")
}

tasks.register<JavaExec>("generateGenModel") {
    group = "code generation"
    description = "Generates EMF GenModel"
    
    val outputFile = layout.buildDirectory.file("generated/model.genmodel")

    outputs.file(outputFile)

    classpath = sourceSets["genmodel"].runtimeClasspath
    mainClass.set("org.openmodelica.crml.model.GenmodelMain")

    args = listOf(
        outputFile.get().asFile.absolutePath
    )
}

