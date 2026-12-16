/*
 * The CRML to Modelica translator for web browsers: the parser, crml.language
 * and org.openmodelica.crml.compiler.crmlcv2 compiled with TeaVM to JavaScript
 * (build/generated/teavm/js/crml.js) and WebAssembly
 * (build/generated/teavm/wasm-gc/crml.wasm + crml.wasm-runtime.js).
 * The sources are those of the language and compiler projects; the object
 * model comes from the model and modelica jars. Only the entry point,
 * crml.web.CrmlWeb, and what EMF needs to run in a browser are here: stand-ins
 * for log4j, Eclipse/OSGi and the JDK classes TeaVM lacks, and the TeaVM
 * plug-in and substitution policy in crml.web.teavm.
 */
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files

plugins {
    id("java")
    id("antlr")
    id("org.teavm") version "0.16.0"
}

dependencies {
    // ANTLR 4.9.2, used by the language project, reads its parser tables with
    // java.util.UUID, which TeaVM does not provide; 4.10 and later do not.
    antlr("org.antlr:antlr4:4.13.2")
    implementation("org.antlr:antlr4-runtime:4.13.2")
    implementation(teavm.libs.jsoApis)

    // The object model (EMF/Xcore) that crml.language builds and
    // org.openmodelica.crml.compiler.crmlcv2 translates, used as jars: only the parser has to
    // be regenerated here.
    implementation(project(":model"))
    implementation(project(":modelica"))
    implementation("org.apache.commons:commons-lang3:3.20.0")

    // For the plug-in and substitution policy in crml.web.teavm, which TeaVM
    // loads while it compiles.
    compileOnly("org.teavm:teavm-core:0.16.0")
    compileOnly("org.teavm:teavm-extension-spi:0.16.0")
}

// The antlr plugin makes api extend antlr, which would put the whole tool,
// with ICU4J, ST4 and antlr 3, on the classpath that TeaVM compiles from.
configurations.api {
    setExtendsFrom(extendsFrom.filter { it.name != "antlr" })
}

sourceSets {
    main {
        antlr {
            setSrcDirs(listOf("../language/src/main/antlr"))
        }
        java {
            srcDir("../language/src/main/java")
            srcDir("../compiler/src/main/java")
            include("crml/web/**", "org/apache/logging/log4j/**", "org/teavm/classlib/**",
                    "org/eclipse/core/runtime/**", "org/osgi/framework/**", "org/openmodelica/crml/language/**",
                    "crml/language/grammar/**",
                    "org/openmodelica/crml/compiler/crmlcv2/**",
                    "org/openmodelica/crml/compiler/externals/**")
        }
    }
}

tasks.generateGrammarSource {
    maxHeapSize = "64m"
    arguments.addAll(listOf("-visitor", "-package", "crml.language.grammar"))
}

// The sources are compiled for Java 8, as in the other projects, against the
// TeaVM and ANTLR libraries, which are built for newer Java versions.
java {
    disableAutoTargetJvm()
}

// TeaVM 0.16 optimizes the EMF code differently on each build, so that
// crml.js and crml.wasm change without their sources changing. Unoptimized,
// they are reproducible and as fast for the test models; crml.js is ~13%
// larger, crml.wasm ~20% smaller.
teavm {
    js {
        mainClass = "crml.web.CrmlWeb"
        targetFileName = "crml.js"
        moduleType = org.teavm.gradle.api.JSModuleType.ES2015
        obfuscated = true
        optimization = org.teavm.gradle.api.OptimizationLevel.NONE
    }
    wasmGC {
        mainClass = "crml.web.CrmlWeb"
        targetFileName = "crml.wasm"
        optimization = org.teavm.gradle.api.OptimizationLevel.NONE
    }
}

tasks.register("web") {
    group = "build"
    description = "Builds the JavaScript and WebAssembly translators."
    dependsOn("generateJavaScript", "buildWasmGC")
}

// The TeaVM 0.16 wasm-gc runtime makes each java.lang.ref.WeakReference a JS
// WeakRef, and new WeakRef(null) throws, but new WeakReference(null) is legal
// Java and EMF makes one (WeakInterningHashSet.NULL_ENTRY). A null referent
// becomes an object whose deref() is undefined, which the runtime reads as null.
tasks.named("copyWasmGCRuntime") {
    doLast {
        outputs.files.asFileTree.matching { include("*.js") }.forEach { file ->
            val text = file.readText()
            val patched = text.replace(Regex("""return new WeakRef\((\w+)\)""")) {
                val v = it.groupValues[1]
                "return $v === null ? { deref() { } } : new WeakRef($v)"
            }
            check(patched != text) { "No WeakRef to patch in ${file.name}; check the TeaVM runtime" }
            file.writeText(patched)
        }
    }
}

// A page that translates the CRML typed into it with crml.js or crml.wasm.
val demoDir = layout.buildDirectory.dir("demo")

// The CRML models the page offers, by the directory under models/ they are
// served from. Every .crml file in these trees is taken, so new models appear
// in the page on the next build.
val demoModelTrees = mapOf(
    "testModels" to fileTree("../test-resources/src/main/resources/testModels") { include("**/*.crml") },
    "specs" to fileTree("../language/src/test/resources/specs") { include("**/*.crml") }
)

// models.json, the list of the models for the page, which cannot list a
// directory over HTTP.
val demoModels by tasks.registering {
    description = "Lists the CRML models of the demo page in models.json."
    val trees = demoModelTrees
    trees.forEach { (dir, tree) ->
        inputs.files(tree).withPropertyName(dir).withPathSensitivity(PathSensitivity.RELATIVE)
    }
    val index = layout.buildDirectory.file("demo-models/models.json")
    outputs.file(index)
    doLast {
        val paths = trees.flatMap { (dir, tree) ->
            val files = mutableListOf<String>()
            tree.visit { if (!isDirectory) files.add("$dir/$path") }
            files
        }.sorted()
        val json = paths.joinToString(",\n  ", "[\n  ", "\n]\n") {
            "\"" + it.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }
        index.get().asFile.apply { parentFile.mkdirs() }.writeText(json)
    }
}

val demo by tasks.registering(Sync::class) {
    group = "build"
    description = "Assembles the demo page with the JavaScript and WebAssembly translators in build/demo."
    dependsOn("generateJavaScript", "buildWasmGC")
    from("demo")
    from(layout.buildDirectory.dir("generated/teavm/js")) { into("js") }
    from(layout.buildDirectory.dir("generated/teavm/wasm-gc")) { into("wasm-gc") }
    from(demoModels)
    demoModelTrees.forEach { (dir, tree) -> from(tree) { into("models/$dir") } }
    into(demoDir)
}

// Browsers load ES modules and WebAssembly only over HTTP, so the demo is
// served, by the JDK's HTTP server, until the build is stopped with Ctrl+C:
//   ./gradlew :web:serveDemo [-Pport=8000]
tasks.register("serveDemo") {
    group = "application"
    description = "Serves the demo page on http://localhost:<port>/ (-Pport, default 8000) until stopped."
    dependsOn(demo)
    val port = (project.findProperty("port") ?: "8000").toString().toInt()
    val root = demoDir.map { it.asFile.toPath().toAbsolutePath().normalize() }
    doLast {
        val dir = root.get()
        val types = mapOf(
            "html" to "text/html; charset=utf-8",
            "js" to "text/javascript; charset=utf-8",
            "wasm" to "application/wasm",
            "json" to "application/json; charset=utf-8",
            "crml" to "text/plain; charset=utf-8"
        )
        val server = HttpServer.create(InetSocketAddress(port), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                val path = it.requestURI.path.removePrefix("/").ifEmpty { "index.html" }
                val file = dir.resolve(path).normalize()
                if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
                    it.sendResponseHeaders(404, -1)
                } else {
                    val bytes = Files.readAllBytes(file)
                    it.responseHeaders.add("Content-Type",
                        types[file.fileName.toString().substringAfterLast('.')] ?: "application/octet-stream")
                    // So that a page reloaded after a rebuild gets the new translator.
                    it.responseHeaders.add("Cache-Control", "no-store")
                    it.sendResponseHeaders(200, bytes.size.toLong())
                    it.responseBody.write(bytes)
                }
            }
        }
        server.start()
        logger.lifecycle("Serving $dir on http://localhost:$port/ — stop with Ctrl+C")
        try {
            Thread.currentThread().join()
        } finally {
            server.stop(0)
        }
    }
}
