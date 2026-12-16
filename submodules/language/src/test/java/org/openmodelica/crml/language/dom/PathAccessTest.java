package org.openmodelica.crml.language.dom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.CRMLSyntaxResultsWrapper;
import org.openmodelica.crml.language.util.DOMWrapper;
import org.openmodelica.crml.language.util.DiagnosticsWrapper;
import org.openmodelica.crml.language.util.PathsWrapper;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Severity;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.InspectingWorkspace;
import org.openmodelica.crml.model.base.typing.ValueType;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.ComputedValue;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;
import org.openmodelica.crml.language.util.LanguageModelsRoot;
import org.openmodelica.crml.testresources.TestSet;
import org.openmodelica.crml.testutil.ModelExpectation;
import org.openmodelica.crml.testutil.ReportedTest;

/**
 * Paths to members of objects ({@code sys.main.cav}, see
 * {@code submodules/language/PATH_ACCESS_SPEC.md}), on the models of
 * {@code languageModels/path-access} (see {@link LanguageModelsRoot}):
 * <ul>
 * <li>every model: parsed, built, linked and validated as by the workspace,
 *     and reported (model, syntax, DOM, paths, diagnostics). A correct model
 *     has no error; a model with a semantic error has exactly the diagnostics
 *     listed in {@link #EXPECTED} (the first failing segment of a path only);
 *     a model with a syntax error is rejected by the parser;</li>
 * <li>the correct model: what each path is linked to, its type and its size.</li>
 * </ul>
 */
public class PathAccessTest extends ReportedTest {

    private static final Path FOLDER = LanguageModelsRoot.RESOURCES.resolve("path-access");

    /** The errors of each model with a semantic error, as {@code line:column message}. */
    private static final Map<String, List<String>> EXPECTED = new HashMap<>();

    static {
        EXPECTED.put("path2.semantic-error.crml",
            Collections.singletonList("9:22 Unresolved reference 'mian' (VariableReference.variable)"));
        EXPECTED.put("path3.semantic-error.crml",
            Collections.singletonList("9:27 Class 'Pump' has no member 'nocv'"));
        EXPECTED.put("path4.semantic-error.crml",
            Collections.singletonList("9:28 'x' cannot be accessed: 'main.temp' is a Real, not an object"));
        EXPECTED.put("path5.semantic-error.crml",
            Collections.singletonList("10:20 Class 'Pump' has no member 'extra'"));
    }

    static List<Arguments> fileNameSource() {
        return TestSetArguments.of(TestSet.in(FOLDER));
    }

    /** Loads and resolves {@code file} in a workspace of its own: all stages and validation. */
    private static CrmlResource resolve(Path file) throws IOException {
        InspectingWorkspace workspace = new InspectingWorkspace();
        CrmlResource resource = workspace.load(file);
        workspace.resolve();
        return resource;
    }

    private static List<String> errors(CrmlResource resource) {
        return resource.getDiagnostics(Severity.ERROR).stream()
            .map(d -> d.getLine() + ":" + d.getColumn() + " " + d.getMessage())
            .collect(Collectors.toList());
    }

    /** Resolves {@code file} and reports what came of it. */
    private CrmlResource resolveAndReport(Path file) throws IOException {
        emit(file, "CRML model");
        CrmlResource resource = resolve(file);
        emit(CRMLSyntaxResultsWrapper.of(resource.getParsed().syntax()), "Syntax Errors");
        if (resource.getRoot() != null) {
            emit(DOMWrapper.of(resource.getRoot()), "DOM");
            emit(PathsWrapper.of(resource.getRoot()), "Paths");
        }
        if (!resource.getDiagnostics().isEmpty()) {
            emit(DiagnosticsWrapper.of(resource.getDiagnostics()), "Diagnostics");
        }
        return resource;
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    void checkModel(final Path file, final ModelExpectation expectation, final Boolean isDisabled)
            throws IOException {
        Assumptions.assumeFalse(isDisabled);
        CrmlResource resource = resolveAndReport(file);
        String name = file.getFileName().toString();
        switch (expectation) {
            case SYNTAX_ERROR:
                assertTrue(resource.getParsed().syntax().hasErrors(), name + " parsed");
                break;
            case SEMANTIC_ERROR:
                assertFalse(resource.getParsed().syntax().hasErrors(), name + " did not parse");
                assertNotNull(EXPECTED.get(name), "no expected diagnostics for " + name);
                assertEquals(EXPECTED.get(name), errors(resource));
                break;
            default:
                assertEquals("[]", errors(resource).toString());
        }
    }

    // ---------------------------------------------------------------------
    // The correct model
    // ---------------------------------------------------------------------

    private static Variable variable(EObject root, String name) {
        TreeIterator<EObject> it = root.eAllContents();
        while (it.hasNext()) {
            EObject object = it.next();
            if (object instanceof Variable && name.equals(((Variable) object).getName())) {
                return (Variable) object;
            }
        }
        throw new AssertionError("no variable " + name);
    }

    private static VariableReference path(EObject root, String variable) {
        Value definition = variable(root, variable).getDefinition();
        assertTrue(definition instanceof VariableReference, variable + " is " + definition);
        return (VariableReference) definition;
    }

    /** The paths whose first segment is {@code first} and last segment {@code last}. */
    private static List<VariableReference> paths(EObject root, Variable first, Variable last) {
        List<VariableReference> found = new java.util.ArrayList<>();
        TreeIterator<EObject> it = root.eAllContents();
        while (it.hasNext()) {
            EObject object = it.next();
            if (object instanceof VariableReference) {
                VariableReference reference = (VariableReference) object;
                List<MemberSegment> segments = reference.getSegments();
                if (reference.getVariable() == first && !segments.isEmpty()
                        && segments.get(segments.size() - 1).getMember() == last) {
                    found.add(reference);
                }
            }
        }
        return found;
    }

    @Test
    void pathsAreLinkedAndTyped() throws IOException {
        CrmlResource resource = resolveAndReport(FOLDER.resolve("path1.correct.crml"));
        assertEquals("[]", errors(resource).toString());
        EObject root = resource.getRoot();

        // sys.main.cav, written before sys is declared: the chain, its links, its type
        VariableReference r1 = path(root, "r1");
        assertSame(variable(root, "sys"), r1.getVariable());
        List<MemberSegment> segments = r1.getSegments();
        assertEquals(2, segments.size());
        assertSame(variable(root, "main"), segments.get(0).getMember());
        assertSame(variable(root, "cav"), segments.get(1).getMember());
        assertSame(r1, segments.get(0).getPrevious());
        assertSame(segments.get(0), segments.get(1).getPrevious());
        assertSame(variable(root, "main"), segments.get(1).getOwnerVariable());
        assertEquals(ValueType.of(BuiltinType.BOOLEAN), r1.getInferredType());
        assertEquals(Integer.valueOf(1), r1.getInferredSize());

        // the first segment: a member of the class, an inherited member
        assertSame(variable(root, "main"), path(root, "mainOk").getVariable());
        assertSame(variable(root, "main"), path(root, "bigOk").getVariable());

        // the first segment: an operator parameter
        assertEquals(1, paths(root, variable(root, "p"), variable(root, "temp")).size(), "p.temp");

        // the value of a constructor binding: p1 resolves where the constructor is, not in the class
        assertEquals(1, paths(root, variable(root, "p1"), variable(root, "nocav")).size(), "p1.nocav");

        // a set of objects: a set; a set member in the middle: a flat set of unknown size
        VariableReference allOk = (VariableReference) ((org.openmodelica.crml.model.metamodel.BinaryOperator)
            variable(root, "allOk").getDefinition()).getRhs();
        assertEquals(ValueType.setOf(BuiltinType.BOOLEAN), allOk.getInferredType());
        VariableReference allOpen = path(root, "allOpen");
        assertEquals(ValueType.setOf(BuiltinType.BOOLEAN), allOpen.getInferredType());
        assertNull(allOpen.getInferredSize());
        assertSame(variable(root, "open"), allOpen.getSegments().get(1).getMember());

        // a path that ends in an object, as an operand of an operator call
        ComputedValue r3 = (ComputedValue) variable(root, "r3").getDefinition();
        VariableReference argument = (VariableReference) r3.getBindings().get(0).getValue();
        assertEquals(1, argument.getSegments().size());
        assertTrue(argument.getInferredType().isUnknown());

        // a single name: no segments
        VariableReference r4 = path(root, "r4");
        assertNull(r4.getNext());
        assertTrue(r4.getSegments().isEmpty());
    }
}
