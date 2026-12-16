package org.openmodelica.crml.compiler.crmlcv2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openmodelica.crml.compiler.util.CrmlFrontEnd;
import org.openmodelica.crml.testresources.TestSet;

/**
 * External sets ({@code Pump {} pumps is external;}) as PR #99 translates
 * them, so that the verification model OMEdit generates for the externals
 * file instantiates the requirement model as {@code M req(pumps_n = 3)}:
 * a size parameter {@code <name>_n} with {@code min = 0} and default 0, then
 * an array of that size. Paths through such a set ({@code pumps.R2}) are
 * projections of the array.
 */
public class ExternalSetTest {

    @TempDir
    Path directory;

    private CrmlFrontEnd translate(String name, String text) throws IOException {
        Path file = directory.resolve(name + ".crml");
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
        return CrmlFrontEnd.run(file);
    }

    private static String translated(CrmlFrontEnd frontEnd) {
        assertFalse(frontEnd.hasSyntaxErrors(), () -> frontEnd.syntaxErrors().toString());
        assertTrue(frontEnd.diagnostics().isEmpty(), () -> frontEnd.diagnostics().toString());
        assertNotNull(frontEnd.translation(), () -> String.valueOf(frontEnd.translationError()));
        return frontEnd.translation().text();
    }

    private static boolean reports(CrmlFrontEnd frontEnd, String constructKind) {
        if (frontEnd.translation() == null) {
            return false;
        }
        for (Diagnostic diagnostic : frontEnd.translation().diagnostics()) {
            if (diagnostic.severity() == Diagnostic.Severity.ERROR && constructKind.equals(diagnostic.constructKind())) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void aSetOfObjectsBecomesASizeParameterAndAnArray() throws IOException {
        CrmlFrontEnd frontEnd = CrmlFrontEnd.run(TestSet.EXTERNALS.model("CoolingSystem_R.crml").path());
        String text = translated(frontEnd);
        assertFalse(frontEnd.translation().hasErrors(), frontEnd.translation().diagnostics().toString());

        assertTrue(text.contains("model CoolingSystem_R"), text);
        assertFalse(text.contains("partial model CoolingSystem_R"), text);
        assertTrue(text.contains(
            "parameter Integer pumps_n(min = 0) = 0 \"Number of elements of external set pumps\";"), text);
        assertTrue(text.contains("Pump_R pumps[pumps_n];"), text);
        assertTrue(text.contains("pumps[i1].R2"), text);
    }

    @Test
    public void aSetOfBooleansIsAnArrayTheSetOperatorsFold() throws IOException {
        String text = translated(translate("Flags",
            "model Flags is {\n"
            + "  Boolean {} rs is external;\n"
            + "  Boolean all is and rs;\n"
            + "};\n"));
        assertTrue(text.contains("parameter Integer rs_n(min = 0) = 0"), text);
        assertTrue(text.contains("CRMLtoModelica.Types.Boolean4 rs[rs_n];"), text);
        assertFalse(text.contains("partial model Flags"), text);
    }

    @Test
    public void externalSetsInClassesAndPathsThroughThem() throws IOException {
        CrmlFrontEnd frontEnd = CrmlFrontEnd.run(TestSet.EXTERNALS.model("PlantExternals.crml").path());
        String text = translated(frontEnd);
        assertFalse(frontEnd.translation().hasErrors(), frontEnd.translation().diagnostics().toString());

        assertFalse(text.contains("partial model PlantExternals"), text);
        assertTrue(text.contains("parameter Integer valves_n(min = 0) = 0"), text);
        assertTrue(text.contains("Valve valves[valves_n];"), text);
        assertTrue(text.contains("parameter Integer pumps_n(min = 0) = 0"), text);
        assertTrue(text.contains("Pump pumps[pumps_n];"), text);
        assertTrue(text.contains("parameter Integer flags_n(min = 0) = 0"), text);
    }

    @Test
    public void aModelOfExternalsOnlyIsNotPartial() throws IOException {
        String text = translated(translate("Inputs",
            "model Inputs is {\n"
            + "  Boolean alarm is external;\n"
            + "  Boolean ok is not alarm;\n"
            + "};\n"));
        assertTrue(text.contains("model Inputs"), text);
        assertFalse(text.contains("partial model Inputs"), text);
    }

    @Test
    public void aSizeParameterMayNotHideAVariable() throws IOException {
        CrmlFrontEnd frontEnd = translate("Clash",
            "model Clash is {\n"
            + "  Boolean {} rs is external;\n"
            + "  Boolean rs_n is external;\n"
            + "};\n");
        assertTrue(reports(frontEnd, "ExternalSet.SizeParameter"),
            () -> frontEnd.translation() == null ? String.valueOf(frontEnd.diagnostics())
                : frontEnd.translation().diagnostics().toString());
    }

    @Test
    public void aPathThroughTwoSetsIsNotTranslated() throws IOException {
        CrmlFrontEnd frontEnd = translate("TwoSets",
            "model TwoSets is {\n"
            + "  class Valve is { Boolean open is external; };\n"
            + "  class Pump is { Valve {} valves is external; };\n"
            + "  Pump {} pumps is external;\n"
            + "  Boolean allOpen is and pumps.valves.open;\n"
            + "};\n");
        assertTrue(reports(frontEnd, "Path.SetOfObjects"),
            () -> frontEnd.translation() == null ? String.valueOf(frontEnd.diagnostics())
                : frontEnd.translation().diagnostics().toString());
    }
}
