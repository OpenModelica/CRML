package org.openmodelica.crml.compiler.crmlcv2.verification;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery.CaseDiscovery;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery.Level;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery.TestCase;
import org.openmodelica.crml.compiler.omc.OMCUtil;
import org.openmodelica.crml.testresources.TestSet;

/**
 * Lifting ({@code x.element}) end to end: the generated Modelica must pass
 * {@code checkModel} and simulate.
 *
 * <p>The cases are the models in {@code testModels/lifting}, which lift over
 * set variables and so work with the current {@code CRMLtoModelica.mo}:
 * {@code LiftOneAxis_no_ext} (a user function, a user block and a built-in
 * operator over one set, each aggregated) and {@code LiftTwoAxes_no_ext} (two
 * axes, and chaining).
 *
 * <p>{@code LiftClockBlock_no_ext} lifts a user block that builds a clock, so
 * it declares an array of instances of a block that holds a clock. It simulates
 * since {@code CRMLClock_build} assigns {@code ticks[]} entry by entry (see the
 * comment there).
 *
 * <p>Lifting over {@code Periods} needs a library in which {@code CRMLPeriods}
 * has the buffer {@code period[]} and its fill level {@code counter}
 * (see {@link org.openmodelica.crml.compiler.crmlcv2.SetHandle#periods}).
 * {@link #checkOverNoExt} is skipped if the bundled library has neither.
 *
 * <p>Not named {@code Verification*}, so {@code make test-verification} does not
 * run it. Run it with
 * {@code ./gradlew :compiler:verificationTest --tests "*LiftCheckModelTest"}.
 */
public class LiftCheckModelTest extends MonitorTest {

    /** There are no references for these models. */
    @Override
    protected Level level() {
        return Level.SIMULATE;
    }

    static List<TestCase> cases() {
        return CaseDiscovery.discover(TestSet.LIFTING);
    }

    /**
     * {@code ETL_test/CheckOver_no_ext.crml}, the model lifting was specified
     * for, at this suite's level: it must simulate. Skipped until the library
     * provides the {@code Periods} contract. {@code VerificationETL} also
     * verifies it against {@code CheckOver_no_ext_ref.mat}.
     */
    @Test
    public void checkOverNoExt() throws IOException, InterruptedException {
        Assumptions.assumeTrue(libraryHasPeriodsBuffer(),
            "CRMLtoModelica.mo: CRMLPeriods has no period[] and counter, so code lifted over Periods "
            + "cannot pass checkModel");

        TestCase checkOver = null;
        for (TestCase candidate : VerificationETL.cases()) {
            if (candidate.name().equals("CheckOver_no_ext")) {
                checkOver = candidate;
            }
        }
        assertTrue(checkOver != null, "CheckOver_no_ext.crml not found");
        verify(checkOver);
    }

    /** True if the record CRMLPeriods of the bundled library declares period[] and counter. */
    private static boolean libraryHasPeriodsBuffer() throws IOException {
        String library = new String(Files.readAllBytes(OMCUtil.getCRMLToModelicaFile()), StandardCharsets.UTF_8);
        int start = library.indexOf("record CRMLPeriods");
        int end = start < 0 ? -1 : library.indexOf("end CRMLPeriods;", start);
        if (end < 0) {
            return false;
        }
        String record = library.substring(start, end);
        return record.matches("(?s).*\\bperiod\\s*\\[.*") && record.contains("counter");
    }
}
