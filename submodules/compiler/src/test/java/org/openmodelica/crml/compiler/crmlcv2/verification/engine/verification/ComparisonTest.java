package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.Omc;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.OmcRun;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal.Encoding;

/**
 * Converting and comparing two signals sampled differently by two simulators, with
 * the calls {@link Comparison} generates. Needs omc, so it runs from {@code verificationTest}.
 */
@Tag("omc")
public class ComparisonTest {

    private static final double TOLERANCE = 1e-3;

    @TempDir
    Path directory;

    @Test
    public void stepsIgnoreSamplingAndEventDuplicates() throws Exception {
        // false4 until t=1, then true4; the reference has a before/after pair at the event.
        String actual = points(0, 3, 0.4, 3, 0.9, 3, 1.0, 4, 1.5, 4, 2, 4);
        String expected = points(0, 3, 0.5, 3, 1.0, 3, 1.0, 4, 2, 4);
        assertEquals("MATCH", compare(Encoding.VALUE, actual, Encoding.VALUE, expected));
    }

    @Test
    public void stepsAtDifferentInstantsDiffer() throws Exception {
        assertDiffers(compare(Encoding.VALUE, points(0, 3, 1.1, 4, 2, 4), Encoding.VALUE, points(0, 3, 1.0, 4, 2, 4)));
    }

    @Test
    public void pulsesAreCountedAgainstATickCounter() throws Exception {
        // Clock out is true4 for an instant at t=1 and t=2; the reference counts the ticks.
        String actual = points(0, 3, 1, 4, 1, 3, 2, 4, 2, 3, 3, 3);
        String ticks = points(0, 0, 1, 1, 2, 2, 3, 2);
        assertEquals("MATCH", compare(Encoding.PULSES, actual, Encoding.COUNTER, ticks));
        assertEquals("MATCH", compare(Encoding.PULSES, actual, Encoding.PULSES, actual));
        assertDiffers(compare(Encoding.PULSES, points(0, 3, 1, 4, 1, 3, 3, 3), Encoding.COUNTER, ticks));
    }

    @Test
    public void aPlainBooleanIsReadAsBoolean4() throws Exception {
        // false4/true4 in the compiled model, 0/1 in a reference that uses a Boolean block.
        String actual = points(0, 3, 2.5, 3, 2.5, 4, 5, 4, 5, 3, 10, 3);
        String expected = points(0, 0, 2.5, 0, 2.5, 1, 5, 1, 5, 0, 10, 0);
        assertEquals("MATCH", compare(Encoding.VALUE, actual, Encoding.BOOLEAN, expected));
        assertDiffers(compare(Encoding.VALUE, actual, Encoding.VALUE, expected));
    }

    @Test
    public void trajectoriesAreInterpolated() throws Exception {
        String actual = "{{i * 0.01 for i in 0:100}, {sin(i * 0.01) for i in 0:100}}";
        String expected = "{{i / 37.0 for i in 0:37}, {sin(i / 37.0) for i in 0:37}}";
        String shifted = "{{i / 37.0 for i in 0:37}, {sin(i / 37.0) + 0.1 for i in 0:37}}";
        assertEquals("MATCH", compare(Encoding.REAL, actual, Encoding.REAL, expected));
        assertDiffers(compare(Encoding.REAL, actual, Encoding.REAL, shifted));
    }

    private static void assertDiffers(String verdict) {
        assertTrue(verdict.startsWith("DIFFERS "), verdict);
    }

    /** The verdict of comparing two {time, value} matrices, given as Modelica expressions, as {@code verify.mos} would. */
    private String compare(Encoding actualEncoding, String actual, Encoding expectedEncoding, String expected)
            throws IOException, InterruptedException {
        Assumptions.assumeTrue(Omc.available(), "omc not found");
        Path library = Comparison.library(directory);
        OmcRun run = Omc.run(directory, "compare.mos",
            "loadFile(" + Omc.literal(library) + ");\n"
            + "verdict := " + Comparison.call(actualEncoding, actual, expectedEncoding, expected, "" + TOLERANCE) + ";\n"
            + "print(\"@@VERDICT \" + verdict + \"\\n\" + getErrorString() + \"\\n\");\n");
        String verdict = run.value("VERDICT");
        assertTrue(verdict != null, run.log());
        return verdict;
    }

    /** (time, value) pairs as a {time, value} matrix. */
    private static String points(double... values) {
        StringBuilder times = new StringBuilder();
        StringBuilder data = new StringBuilder();
        for (int i = 0; i < values.length; i += 2) {
            times.append(i == 0 ? "" : ", ").append(values[i]);
            data.append(i == 0 ? "" : ", ").append(values[i + 1]);
        }
        return "{{" + times + "}, {" + data + "}}";
    }
}
