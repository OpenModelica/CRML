package org.openmodelica.crml.compiler.crmlcv2.specification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.compiler.crmlcv2.Diagnostic;
import org.openmodelica.crml.compiler.crmlcv2.TranslationResult;
import org.openmodelica.crml.compiler.util.CodeWrapper;
import org.openmodelica.crml.compiler.util.CompilerRoot;
import org.openmodelica.crml.compiler.util.CrmlFrontEnd;
import org.openmodelica.crml.compiler.util.DiagnosticsWrapper;
import org.openmodelica.crml.compiler.util.ObjectModelWrapper;
import org.openmodelica.crml.compiler.util.ResourceDiagnosticsWrapper;
import org.openmodelica.crml.compiler.util.ThrowableWrapper;
import org.openmodelica.crml.compiler.util.TraceWrapper;
import org.openmodelica.crml.testutil.ReportedTest;

/**
 * Translation of paths to members of objects ({@code sys.main.cav}) to
 * Modelica, on the models of {@code testModels/path-compilation} in
 * {@code :test-resources} (PATH_ACCESS_SPEC.md, section 11).
 *
 * <p>Every model is valid CRML. Each is reported as by the other specification
 * tests (the CRML model, the object model, the Modelica, the trace and the
 * diagnostics), and fails as they do if the translation is incomplete: if the
 * front end reports an error, if the translation throws, or if it records an
 * ERROR diagnostic. A construct that is not translated yet is such an error
 * ({@code Path.SetOfObjects}, {@code Path.ObjectValue},
 * {@code CustomOperator.ObjectParameter}), so its model fails until it is
 * translated. The Modelica of a model must also contain the lines listed for
 * it in {@link #EXPECTED_LINES}.
 */
public class PathAccess extends ReportedTest {

    private static final Path FOLDER = CompilerRoot.RESOURCES.resolve("testModels").resolve("path-compilation");

    /** Lines the Modelica of a translated model must contain. */
    private static final Map<String, List<String>> EXPECTED_LINES = new HashMap<>();

    static {
        EXPECTED_LINES.put("members.crml", Arrays.asList(
            "mainOk = main.nocav;",
            "inletOpen = main.inlet.open;",
            "bigOk = main.cav;",
            "CRMLtoModelica.Types.Boolean4 r1 = sys.main.cav;",
            "CRMLtoModelica.Types.Boolean4 r2 = CRMLtoModelica.Functions.and4(p1.inlet.open, r1);",
            "Real t = p1.temp + sys.main.temp;"));
        EXPECTED_LINES.put("value-sets.crml", Arrays.asList(
            "CRMLtoModelica.Types.Boolean4 flags[:];",
            "CRMLtoModelica.Types.Boolean4 pair[2];",
            "pair = {cav, CRMLtoModelica.Functions.not4(cav)};",
            "CRMLtoModelica.Types.Boolean4 same[:] = flags;",
            "for i1 in 1:size(main.flags, 1) loop",
            "and_acc1[i1 + 1] = CRMLtoModelica.Functions.and4(and_acc1[i1], p1.flags[i1]);",
            "and_acc2[i2 + 1] = CRMLtoModelica.Functions.and4(and_acc2[i2], sys.main.pair[i2]);",
            "CRMLtoModelica.Types.Boolean4 r5[:] = p1.pair;",
            "CRMLtoModelica.Types.Boolean4 r8 = "));
    }

    static List<Path> fileNameSource() {
        return CompilerRoot.fileNameSourceHelper(FOLDER);
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    public void translateToModelica(final Path fileName) throws IOException {
        emit(fileName, "CRML model");
        String name = fileName.getFileName().toString();

        CrmlFrontEnd run = CrmlFrontEnd.run(fileName);
        if (run.hasSyntaxErrors()) {
            emit(CodeWrapper.of(String.join(System.lineSeparator(), run.syntaxErrors())), "Syntax errors");
        }
        if (run.dom() != null) {
            emit(ObjectModelWrapper.of(run.dom()), "Object Model");
        }
        if (!run.diagnostics().isEmpty()) {
            emit(ResourceDiagnosticsWrapper.of(run.diagnostics()), "Errors");
        }
        TranslationResult result = run.translation();
        if (result != null) {
            emit(CodeWrapper.of(result.text()), "Modelica");
            emit(TraceWrapper.of(result.trace()), "Trace");
            emit(DiagnosticsWrapper.of(result.diagnostics()), "Diagnostics");
        }
        if (run.translationError() != null) {
            emit(ThrowableWrapper.of(run.translationError()), "Error");
        }

        assertFalse(run.hasSyntaxErrors(), "the model failed to parse: " + run.syntaxErrors());
        assertTrue(run.diagnostics().isEmpty(), "the front end reported errors:" + System.lineSeparator()
            + run.diagnosticText());
        assertNull(run.translationError(), "the translation threw an exception");
        assertNotNull(result, "the model was not translated");

        assertEquals(Collections.<Diagnostic>emptyList(), run.errors(),
            "the translation recorded ERROR diagnostics: " + run.errors().stream()
                .map(d -> d.constructKind() + ": " + d.message()).collect(Collectors.toList()));

        String text = result.text();
        for (String line : EXPECTED_LINES.getOrDefault(name, Collections.<String>emptyList())) {
            assertTrue(text.contains(line), "missing: " + line + "\nin:\n" + text);
        }
    }
}
