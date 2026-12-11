package org.openmodelica.crml.language.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Kind;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Severity;
import org.openmodelica.crml.model.metamodel.ComputedValue;
import org.openmodelica.crml.model.metamodel.CustomOperator;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * What the files that depend on a file see after it is added, edited,
 * renamed or removed: they are resolved again against its current content,
 * and nothing refers into its old content.
 */
public class InvalidationTest {

    private static final URI L = URI.createURI("inline:/L.crml");
    private static final URI A = URI.createURI("inline:/A.crml");
    private static final URI M = URI.createURI("inline:/M.crml");

    private static final String LIBRARY =
          "library L is {\n"
        + "Operator [ Boolean ] 'neg' Boolean a = not a;\n"
        + "Operator [ Boolean ] 'pos' Boolean a = a;\n"
        + "};";

    /** {@link #LIBRARY} with an operator inserted first: the positions of the others change. */
    private static final String LIBRARY_WITH_ID =
          "library L is {\n"
        + "Operator [ Boolean ] 'id' Boolean a = a;\n"
        + "Operator [ Boolean ] 'neg' Boolean a = not a;\n"
        + "Operator [ Boolean ] 'pos' Boolean a = a;\n"
        + "};";

    private static final String MODEL =
          "model M is L union {\n"
        + "Boolean x is external;\n"
        + "Boolean y is 'pos' x;\n"
        + "};";

    @Test
    void anEditedLibraryIsSeenByItsResolvedDependent() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();
        assertEquals("[]", errors(model));

        ws.load(L, LIBRARY_WITH_ID);
        ws.resolve();

        assertEquals("[]", errors(model));
        CustomOperator called = callIn(model, "y").getOperator();
        assertSame(library, called.eResource(), "a real object of the current library, not a proxy");
        assertSame(((Library) library.getRoot()).getOperators().get(2), called,
            "'pos', found by its keyword, not 'neg' at its old position");
        assertEquals(1, ((Library) model.getRoot()).getSuperlibs().size());
        assertSame(library.getRoot(), ((Library) model.getRoot()).getSuperlibs().get(0));
    }

    @Test
    void transitiveDependentsAreResolvedAgain() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource middle = ws.load(A, "library A is L union { };");
        CrmlResource model = ws.load(M, "model M is A union {\nBoolean x is external;\nBoolean y is 'pos' x;\n};");
        ws.resolve();
        assertEquals("[]", errors(model));

        ws.load(L, LIBRARY_WITH_ID);
        ws.resolve();

        assertEquals("[]", errors(middle));
        assertEquals("[]", errors(model));
        assertSame(library.getRoot(), ((Library) middle.getRoot()).getSuperlibs().get(0));
        assertSame(middle.getRoot(), ((Library) model.getRoot()).getSuperlibs().get(0));
        assertSame(library, callIn(model, "y").getOperator().eResource());
    }

    @Test
    void renamingALibraryLeavesItsDependentWithAMissingDependency() {
        CrmlWorkspace ws = new CrmlWorkspace();
        ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();

        ws.load(L, LIBRARY.replace("library L", "library Renamed"));
        ws.resolve();

        assertTrue(errors(model).contains(Kind.MISSING_DEPENDENCY.name()), errors(model));
        assertTrue(((Library) model.getRoot()).getSuperlibs().isEmpty());

        // And back: the dependency binds again.
        ws.load(L, LIBRARY);
        ws.resolve();

        assertEquals("[]", errors(model));
    }

    @Test
    void addingALibraryBindsTheDependentThatMissedIt() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();
        assertTrue(errors(model).contains(Kind.MISSING_DEPENDENCY.name()), errors(model));

        CrmlResource library = ws.load(L, LIBRARY);
        ws.resolve();

        assertEquals("[]", errors(model));
        assertSame(library, callIn(model, "y").getOperator().eResource());
    }

    @Test
    void aFileThatWasNeverResolvedCostsNothing() {
        CrmlWorkspace ws = new CrmlWorkspace();
        ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        EObject root = model.getRoot();

        ws.load(L, LIBRARY_WITH_ID);

        assertSame(root, model.getRoot(), "a dependent that was never linked is left as it is");
    }

    @Test
    void aReferenceFromAModelBuiltInCodeIsCleared() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        ws.resolve();
        Model inCode = CodeModels.modelInResourceSet(ws.getResourceSet());
        inCode.getSuperlibs().add((Library) library.getRoot());

        ws.load(L, LIBRARY_WITH_ID);

        assertTrue(inCode.getSuperlibs().isEmpty(), "no reference into the old content is left");
        assertNotNull(library.getRoot());
    }

    // ---------------------------------------------------------------------
    // put, remove, resolve(uri)
    // ---------------------------------------------------------------------

    @Test
    void puttingTheSameTextAgainDoesNothing() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();
        EObject libraryRoot = library.getRoot();
        EObject modelRoot = model.getRoot();
        Analysis analysis = model.getAnalysis();

        Invalidation again = ws.put(L, LIBRARY);

        assertFalse(again.changed());
        assertSame(library, again.resource());
        assertTrue(again.invalidated().isEmpty());
        assertSame(libraryRoot, library.getRoot(), "not loaded again");
        assertSame(modelRoot, model.getRoot(), "the dependent is not rebuilt");
        assertSame(analysis, model.getAnalysis(), "and stays resolved");
        assertEquals(LIBRARY, library.getText());
    }

    @Test
    void puttingChangedTextRebuildsTheLinkedDependents() {
        CrmlWorkspace ws = new CrmlWorkspace();
        ws.load(L, LIBRARY);
        CrmlResource middle = ws.load(A, "library A is L union { };");
        CrmlResource model = ws.load(M, "model M is A union { };");
        CrmlResource unrelated = ws.load("library U is { };");
        ws.resolve();
        EObject modelRoot = model.getRoot();

        Invalidation changed = ws.put(L, LIBRARY_WITH_ID);

        assertTrue(changed.changed());
        assertEquals(2, changed.invalidated().size(), () -> "invalidated: " + changed.invalidated());
        assertTrue(changed.invalidated().contains(middle));
        assertTrue(changed.invalidated().contains(model));
        assertNotSame(modelRoot, model.getRoot(), "rebuilt: all its objects are new");
        assertTrue(model.needsResolving());
        assertNull(model.getAnalysis());
        assertFalse(unrelated.needsResolving(), "a file that does not depend on L stays resolved");
        assertTrue(changed.cleared().isEmpty(), "references between text files are not reported");
    }

    @Test
    void removingALibraryLeavesItsDependentWithAMissingDependency() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();
        assertEquals("[]", errors(model));

        Invalidation removed = ws.remove(L);

        assertTrue(removed.changed());
        assertSame(library, removed.resource());
        assertEquals(Collections.singletonList(model), removed.invalidated());
        assertNull(ws.resource(L));
        assertFalse(ws.getResourceSet().getResources().contains(library));
        assertEquals(RootIndex.Lookup.Status.MISSING, ws.getIndex().lookup("L").status());
        assertTrue(((Library) model.getRoot()).getSuperlibs().isEmpty(), "rebuilt, not yet resolved");

        ws.resolve();

        assertTrue(errors(model).contains(Kind.MISSING_DEPENDENCY.name()), errors(model));
    }

    @Test
    void removingAFileThatIsNotLoadedDoesNothing() {
        Invalidation removed = new CrmlWorkspace().remove(L);

        assertFalse(removed.changed());
        assertNull(removed.resource());
    }

    @Test
    void removingClearsReferencesFromModelsBuiltInCode() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        ws.resolve();
        Model inCode = CodeModels.modelInResourceSet(ws.getResourceSet());
        inCode.getSuperlibs().add((Library) library.getRoot());

        Invalidation removed = ws.remove(L);

        assertTrue(inCode.getSuperlibs().isEmpty());
        assertEquals(1, removed.cleared().size(), () -> "cleared: " + removed.cleared());
        assertSame(inCode, removed.cleared().get(0).holder());
    }

    @Test
    void resolvingOneFileResolvesItsDependenciesOnly() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource middle = ws.load(A, "library A is L union { };");
        CrmlResource model = ws.load(M, "model M is A union {\nBoolean x is external;\nBoolean y is 'pos' x;\n};");
        CrmlResource other = ws.load("model Other is L union { };");

        Analysis analysis = ws.resolve(M);

        assertSame(model.getAnalysis(), analysis);
        assertSame(model, analysis.resource());
        assertEquals("[]", errors(model));
        assertFalse(library.needsResolving());
        assertFalse(middle.needsResolving());
        assertTrue(other.needsResolving(), "not a dependency of M");
        assertSame(analysis, ws.resolve(M), "resolved once");
        assertNull(ws.resolve(URI.createURI("inline:/Nothing.crml")));
    }

    @Test
    void resolveReturnsTheAnalysesItMade() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);

        List<Analysis> analyses = ws.resolve();

        assertEquals(2, analyses.size());
        assertSame(library, analyses.get(0).resource(), "dependencies first");
        assertSame(model, analyses.get(1).resource());
        assertTrue(ws.resolve().isEmpty(), "nothing left to resolve");
    }

    @Test
    void aFileWithoutADomIsResolvedForItsDependencyProblems() {
        CrmlWorkspace ws = new CrmlWorkspace();
        // The header is read, the root cannot be built: a package is not a model or library.
        CrmlResource broken = ws.load(URI.createURI("inline:/P.crml"), "package P is Missing union {\n};");
        assertNotNull(broken.getHeader());
        assertNull(broken.getRoot());

        ws.resolve();

        assertNotNull(broken.getAnalysis());
        assertTrue(errors(broken).contains(Kind.MISSING_DEPENDENCY.name()), errors(broken));

        // Its dependency problems are computed again when the dependency appears.
        Invalidation added = ws.put(URI.createURI("inline:/Missing.crml"), "library Missing is { };");
        assertEquals(Collections.singletonList(broken), added.invalidated());
        assertTrue(broken.needsResolving());
        ws.resolve();
        assertFalse(errors(broken).contains(Kind.MISSING_DEPENDENCY.name()), errors(broken));
    }

    @Test
    void validationReplacesTheFindingsOfTheAnalysis() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();
        Analysis resolved = model.getAnalysis();

        ws.validate(model);

        assertNotSame(resolved, model.getAnalysis(), "a new analysis, not the old one changed");
        assertEquals(resolved.reported(), model.getAnalysis().reported());
        assertTrue(errors(model).contains(Kind.MISSING_DEPENDENCY.name()), errors(model));
    }

    @Test
    void validationResolvesAFileThatNeedsIt() {
        CrmlWorkspace ws = new CrmlWorkspace();
        ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);

        ws.validate(model);

        assertNotNull(model.getAnalysis());
        assertEquals("[]", errors(model));
    }

    @Test
    void theTextIsKeptUntilTheFileChanges() {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource library = ws.load(L, LIBRARY);
        CrmlResource model = ws.load(M, MODEL);
        ws.resolve();

        ws.put(L, LIBRARY_WITH_ID);

        assertEquals(LIBRARY_WITH_ID, library.getText());
        assertEquals(MODEL, model.getText(), "a rebuilt dependent keeps its text");
        ws.remove(L);
        assertNull(library.getText());
    }

    // ---------------------------------------------------------------------

    /** The kinds of the errors of {@code resource}, in order. */
    static String errors(CrmlResource resource) {
        List<String> kinds = resource.getDiagnostics(Severity.ERROR).stream()
            .map(d -> d.getKind() + (d.getKind() == Kind.VALIDATION ? " " + d.getMessage() : ""))
            .collect(Collectors.toList());
        return kinds.toString();
    }

    /** The call that is the value of the variable {@code name} of the model of {@code resource}. */
    static ComputedValue callIn(CrmlResource resource, String name) {
        for (Variable variable : ((Model) resource.getRoot()).getVariables()) {
            if (name.equals(variable.getName())) {
                return (ComputedValue) variable.getDefinition();
            }
        }
        throw new AssertionError("no variable " + name);
    }
}
