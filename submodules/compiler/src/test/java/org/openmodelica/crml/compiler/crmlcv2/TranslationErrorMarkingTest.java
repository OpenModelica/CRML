package org.openmodelica.crml.compiler.crmlcv2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;
import org.openmodelica.crml.language.workspace.SourcePosition;
import org.openmodelica.crml.model.metamodel.BinaryOperator;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Severity;

/**
 * A dropped element fails the translation, and the error is anchored at the
 * CRML object that triggered it, whose position the source map gives. The
 * error is only in the translation result: the resources of the CRML model
 * are not changed.
 */
public class TranslationErrorMarkingTest {

    /** Line 5 holds the one variable that cannot be translated: CRMLtoModelica.mo has no 'at'. */
    private static final String SOURCE = "model M is {\n"
        + "\tBoolean b is external;\n"
        + "\tEvent e is external;\n"
        + "\tBoolean kept is not b;\n"
        + "\tBoolean sampled is b at e;\n"
        + "};\n";

    private static CrmlResource load() {
        CrmlWorkspace workspace = new CrmlWorkspace();
        CrmlResource resource = workspace.load(SOURCE);
        workspace.resolve();
        assertTrue(resource.getDiagnostics(Severity.ERROR).isEmpty(), resource.getDiagnostics(Severity.ERROR).toString());
        return resource;
    }

    private static List<CrmlDiagnostic> translationErrors(CrmlResource resource) {
        List<CrmlDiagnostic> found = new ArrayList<CrmlDiagnostic>();
        for (CrmlDiagnostic error : resource.getDiagnostics(Severity.ERROR)) {
            if (error.getKind() == CrmlDiagnostic.Kind.TRANSLATION) {
                found.add(error);
            }
        }
        return found;
    }

    @Test
    public void aDroppedVariableIsAnErrorAtItsTrigger() {
        CrmlResource resource = load();

        TranslationResult result = new OMCv2().translateModel((Model) resource.getRoot());

        // The translation fails, with the reason kept.
        assertTrue(result.hasErrors(), result.diagnostics().toString());
        assertEquals(1, result.diagnostics().size(), result.diagnostics().toString());
        Diagnostic diagnostic = result.diagnostics().get(0);
        assertEquals(Diagnostic.Severity.ERROR, diagnostic.severity());
        assertEquals(Diagnostic.Category.UNSUPPORTED, diagnostic.category());
        assertTrue(diagnostic.crmlSource() instanceof BinaryOperator, String.valueOf(diagnostic.crmlSource()));
        assertTrue(diagnostic.constructKind().contains("BinaryOperator.AT"), diagnostic.constructKind());

        // Its trigger is found in the text through the source map: 'b at e' on line 5.
        SourcePosition position = SourcePosition.of(diagnostic.crmlSource());
        assertNotNull(position, "the trigger was loaded from the text");
        assertEquals(5, position.getLine());
        assertEquals(20, position.getColumn());

        // The rest is still translated, and the gap is still visible in the .mo.
        String text = result.text();
        assertTrue(text.contains("kept ="), text);
        assertTrue(text.contains("// BinaryOperator.AT: variable 'sampled' was dropped"), text);
    }

    @Test
    public void translatingLeavesTheResourceAlone() {
        CrmlResource resource = load();
        Model model = (Model) resource.getRoot();

        new OMCv2().translateModel(model);
        TranslationResult again = new OMCv2().translateModel(model);

        assertTrue(again.hasErrors());
        assertEquals(1, again.diagnostics().size(), again.diagnostics().toString());
        assertTrue(translationErrors(resource).isEmpty(), resource.getDiagnostics(Severity.ERROR).toString());
        assertTrue(resource.getErrors().isEmpty(), resource.getErrors().toString());
        assertTrue(resource.isComplete(), "a translation error leaves the DOM complete");
    }
}
