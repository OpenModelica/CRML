package org.openmodelica.crml.compiler.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openmodelica.crml.testresources.TestSet;

/**
 * The command line as OMEdit calls it (PR #99 and the CRML translator
 * widget): {@code --externals-json -o <dir> <file.crml>}, sometimes with the
 * paths in literal double quotes, reading {@code <dir>/<stem>/<stem>.mo} and
 * {@code <dir>/<stem>/<stem>_externals.json}.
 */
public class ExternalsCommandLineTest {

    @TempDir
    Path out;

    @TempDir
    Path sources;

    private static final class Run {
        final int exit;
        final String output;

        Run(int exit, String output) {
            this.exit = exit;
            this.output = output;
        }
    }

    private static Run run(String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream stream = new PrintStream(bytes, true);
        int exit = CompilerMain.run(stream, stream, args);
        return new Run(exit, new String(bytes.toByteArray(), StandardCharsets.UTF_8));
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    /** A copy on disk: the test models may be inside a jar, where the compiler cannot read them. */
    private Path model(String fileName) throws IOException {
        Path model = sources.resolve(fileName);
        Files.write(model, Files.readAllBytes(TestSet.EXTERNALS.model(fileName).path()));
        return model;
    }

    private static String golden(String stem) throws IOException {
        return read(TestSet.EXTERNALS.directory().resolve(stem + "_externals.json"));
    }

    @Test
    public void writesTheModelAndTheExternalsFileUnderTheStem() throws IOException {
        Path model = model("CoolingSystem_R.crml");
        Run run = run("--externals-json", "-o", out.toString(), model.toString());
        assertEquals(CompilerMain.EXIT_OK, run.exit, run.output);

        Path mo = out.resolve("CoolingSystem_R").resolve("CoolingSystem_R.mo");
        Path json = out.resolve("CoolingSystem_R").resolve("CoolingSystem_R_externals.json");
        assertTrue(Files.isRegularFile(mo), run.output);
        assertTrue(read(mo).contains("Pump_R pumps[pumps_n];"));
        assertEquals(golden("CoolingSystem_R"), read(json));
    }

    @Test
    public void acceptsPathsInDoubleQuotes() throws IOException {
        Path model = model("CoolingSystem_R.crml");
        Run run = run("--externals-json", "-o", "\"" + out + "\"", "\"" + model + "\"");
        assertEquals(CompilerMain.EXIT_OK, run.exit, run.output);
        assertTrue(Files.isRegularFile(out.resolve("CoolingSystem_R").resolve("CoolingSystem_R_externals.json")),
            run.output);
    }

    @Test
    public void writesNoExternalsFileWithoutTheOption() throws IOException {
        Run run = run("-o", out.toString(), model("CoolingSystem_R.crml").toString());
        assertEquals(CompilerMain.EXIT_OK, run.exit, run.output);
        assertTrue(Files.isRegularFile(out.resolve("CoolingSystem_R").resolve("CoolingSystem_R.mo")), run.output);
        assertFalse(Files.exists(out.resolve("CoolingSystem_R").resolve("CoolingSystem_R_externals.json")));
    }

    @Test
    public void anUnknownOptionIsAUsageError() throws IOException {
        Run run = run("--no-such-option", model("CoolingSystem_R.crml").toString());
        assertEquals(CompilerMain.EXIT_USAGE, run.exit, run.output);
    }
}
