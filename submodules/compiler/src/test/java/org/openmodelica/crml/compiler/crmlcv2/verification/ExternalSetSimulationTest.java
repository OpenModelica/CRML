package org.openmodelica.crml.compiler.crmlcv2.verification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.Omc;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.OmcRun;
import org.openmodelica.crml.compiler.omc.OMCUtil;
import org.openmodelica.crml.compiler.util.CrmlFrontEnd;
import org.openmodelica.crml.testresources.TestSet;

/**
 * The verification model OMEdit generates from the externals file
 * (PR #99): the requirement model instantiated with the size of its external
 * set, {@code CoolingSystem_R req(pumps_n = 3)}, and the externals of every
 * element bound. The model is checked and simulated with omc, and the
 * requirements of the elements and their conjunction read back.
 */
@Tag("omc")
public class ExternalSetSimulationTest {

    private static final int UNDEFINED = 1;
    private static final int FALSE4 = 3;
    private static final int TRUE4 = 4;

    @TempDir
    Path directory;

    @Test
    public void aSetOfPumpsSizedAndBoundByTheVerificationModel() throws IOException, InterruptedException {
        Assumptions.assumeTrue(Omc.available(), "omc not found");
        CrmlFrontEnd frontEnd = CrmlFrontEnd.run(TestSet.EXTERNALS.model("CoolingSystem_R.crml").path());
        assertNotNull(frontEnd.translation(), () -> frontEnd.diagnostics() + " " + frontEnd.translationError());
        Files.write(directory.resolve("req.mo"), frontEnd.translation().text().getBytes(StandardCharsets.UTF_8));
        Files.write(directory.resolve("V.mo"), (""
            + "package V\n"
            + "  model Verification\n"
            + "    CoolingSystem_R req(pumps_n = 3);\n"
            + "  equation\n"
            + "    req.pumps[1].inOperation = CRMLtoModelica.Types.Boolean4.true4;\n"
            + "    req.pumps[1].cavitate = CRMLtoModelica.Types.Boolean4.false4;\n"
            + "    req.pumps[2].inOperation = CRMLtoModelica.Types.Boolean4.true4;\n"
            + "    req.pumps[2].cavitate = CRMLtoModelica.Types.Boolean4.true4;\n"
            + "    req.pumps[3].inOperation = CRMLtoModelica.Types.Boolean4.false4;\n"
            + "    req.pumps[3].cavitate = CRMLtoModelica.Types.Boolean4.true4;\n"
            + "  end Verification;\n"
            + "  model Empty\n"
            + "    CoolingSystem_R req;\n"
            + "  end Empty;\n"
            + "end V;\n").getBytes(StandardCharsets.UTF_8));

        String script = "loadFile(" + Omc.literal(OMCUtil.getCRMLToModelicaFile()) + "); getErrorString();\n"
            + "loadFile(\"req.mo\"); getErrorString();\n"
            + "loadFile(\"V.mo\"); print(getErrorString());\n"
            + "simulate(V.Verification, stopTime = 1); print(getErrorString());\n"
            + "print(\"R2=\" + String(val(req.R2, 1)) + \"\\n\");\n"
            + "print(\"P1=\" + String(val(req.pumps[1].R2, 1)) + \"\\n\");\n"
            + "print(\"P2=\" + String(val(req.pumps[2].R2, 1)) + \"\\n\");\n"
            + "print(\"P3=\" + String(val(req.pumps[3].R2, 1)) + \"\\n\");\n"
            + "simulate(V.Empty, stopTime = 1); print(getErrorString());\n"
            + "print(\"E=\" + String(val(req.R2, 1)) + \"\\n\");\n";
        OmcRun run = Omc.run(directory, "run.mos", script);
        String log = run.log();

        // pumps[1] runs without cavitation, pumps[2] cavitates while running,
        // pumps[3] is off: R2 of a pump is "cavitate is false while in operation".
        assertEquals(TRUE4, read(log, "P1"), log);
        assertEquals(FALSE4, read(log, "P2"), log);
        assertEquals(UNDEFINED, read(log, "P3"), log);
        assertEquals(FALSE4, read(log, "R2"), log);
        // No pumps: the conjunction of an empty set is undefined.
        assertEquals(UNDEFINED, read(log, "E"), log);
    }

    private static int read(String log, String key) {
        Matcher matcher = Pattern.compile("(?m)^" + key + "=([0-9.eE+-]+)$").matcher(log);
        assertTrue(matcher.find(), "no " + key + " in the omc output");
        return (int) Math.round(Double.parseDouble(matcher.group(1)));
    }
}
