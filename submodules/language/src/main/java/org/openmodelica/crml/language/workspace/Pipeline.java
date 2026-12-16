package org.openmodelica.crml.language.workspace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.openmodelica.crml.language.dom.DomModification;
import org.openmodelica.crml.language.dom.UnresolvedLink;
import org.openmodelica.crml.language.dom.builders.LiftBuilder;
import org.openmodelica.crml.language.dom.builders.UnitBuilder;
import org.openmodelica.crml.language.opcall.MixfixParser;
import org.openmodelica.crml.language.validation.CRMLValidator;
import org.openmodelica.crml.language.validation.RuleRunner;
import org.openmodelica.crml.language.validation.rules.ReferenceNames;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Kind;
import org.openmodelica.crml.language.workspace.StageResult.BindResult;
import org.openmodelica.crml.language.workspace.StageResult.Binding;
import org.openmodelica.crml.language.workspace.StageResult.CallResult;
import org.openmodelica.crml.language.workspace.StageResult.LiftResult;
import org.openmodelica.crml.language.workspace.StageResult.LinkResult;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Liftable;
import org.openmodelica.crml.model.metamodel.Sequence;

/**
 * The stages that resolve built files: bind, link, operator calls, lift and
 * check. It links the DOMs of the resources it is given in place, and keeps
 * no state between calls: what it found is in the {@link Analysis} it
 * returns for each file, which the {@link CrmlWorkspace} installs.
 *
 * <p>A test can subclass it to look at each stage, or to stop after one: a
 * stage method that returns null stops the resolution of that file, which
 * then gets no analysis and still needs resolving.
 */
class Pipeline {

    /** What the stages did to one file so far. */
    private static final class Run {
        final List<StageResult> stages = new ArrayList<>();
        final List<CrmlDiagnostic> reported = new ArrayList<>();

        void add(StageResult stage) {
            stages.add(stage);
            reported.addAll(stage.diagnostics());
        }
    }

    /**
     * Resolves {@code resources}:
     *
     * <ol>
     * <li>{@link #bind}: the dependencies of every root are bound to the roots
     *     of their names, before any root is linked;</li>
     * <li>the roots are ordered dependencies first, so a model is linked after
     *     the libraries it uses (cycles are cut, the order of
     *     {@code resources} breaks ties);</li>
     * <li>per root, in that order: {@link #link}, {@link #operatorParser},
     *     {@link #resolveOperatorCalls} and {@link #lift};</li>
     * <li>after all of them, since a rule may look into the files a file
     *     depends on: {@link #check} each.</li>
     * </ol>
     *
     * <p>A file without a DOM is only checked: the problems of its
     * dependencies. A stage that fails reports its problems as diagnostics
     * (no exception), and the next stages still run ("load as much as
     * possible").
     *
     * @return the analysis of each file whose stages all ran, dependencies
     *         first
     */
    List<Analysis> resolve(List<CrmlResource> resources, RootIndex index) {
        Map<CrmlResource, Run> runs = new IdentityHashMap<>();
        List<CrmlResource> bound = new ArrayList<>();
        for (CrmlResource resource : resources) {
            BindResult bind = bind(resource, index);
            if (bind != null) {
                Run run = new Run();
                run.add(bind);
                runs.put(resource, run);
                bound.add(resource);
            }
        }
        List<CrmlResource> resolved = new ArrayList<>();
        for (CrmlResource resource : dependenciesFirst(bound)) {
            if (runStages(resource, runs.get(resource))) {
                resolved.add(resource);
            }
        }
        List<Analysis> analyses = new ArrayList<>();
        for (CrmlResource resource : resolved) {
            Run run = runs.get(resource);
            List<CrmlDiagnostic> findings = check(resource, index);
            if (findings != null) {
                analyses.add(new Analysis(resource, run.stages, run.reported, findings));
            }
        }
        return analyses;
    }

    /** Runs the stages after binding on one file; false if a stage stopped it. */
    private boolean runStages(CrmlResource resource, Run run) {
        if (resource.getRoot() == null) {
            return true;
        }
        LinkResult link = link(resource);
        if (link == null) {
            return false;
        }
        run.add(link);
        MixfixParser parser = null;
        try {
            parser = operatorParser(resource);
        } catch (RuntimeException | StackOverflowError e) {
            run.reported.add(CrmlDiagnostic.of(Kind.OPERATOR_CALL, e, resource.location()));
        }
        CallResult calls = resolveOperatorCalls(resource, parser);
        if (calls == null) {
            return false;
        }
        run.add(calls);
        LiftResult lift = lift(resource);
        if (lift == null) {
            return false;
        }
        run.add(lift);
        return true;
    }

    /**
     * Stage 0: sets the {@code superlibs} of the root to the roots its
     * dependency names (in the source map) are declared by, in order. A name
     * is bound if exactly one file declares it and it has a DOM, even a
     * partial one: a dependent then gets what of it could be built. Other
     * names are left out, and a root named twice is added once. Reporting
     * problems, a broken dependency included, is left to {@link #check}. A
     * root built in code (no source map) keeps its {@code superlibs}.
     *
     * @return what the stage did; null stops the resolution of {@code resource}
     */
    BindResult bind(CrmlResource resource, RootIndex index) {
        List<Binding> bindings = new ArrayList<>();
        if (!(resource.getRoot() instanceof Library) || resource.getSourceMap() == null) {
            return new BindResult(bindings, Collections.<CrmlDiagnostic>emptyList());
        }
        Library dependent = (Library) resource.getRoot();
        List<Library> bound = new ArrayList<>();
        for (String name : resource.getSourceMap().names(dependent, CRMLPackage.Literals.LIBRARY__SUPERLIBS)) {
            RootIndex.Lookup lookup = index.lookup(name);
            EObject root = lookup.root();
            Library library = root instanceof Library && !bound.contains(root) ? (Library) root : null;
            if (library != null) {
                bound.add(library);
            }
            bindings.add(new Binding(name, lookup.status(), library));
        }
        // Not ECollections.setEList: it compares by get(), which would resolve a stale proxy.
        dependent.getSuperlibs().clear();
        dependent.getSuperlibs().addAll(bound);
        return new BindResult(bindings, Collections.<CrmlDiagnostic>emptyList());
    }

    /** The {@code superlibs} of the root of {@code resource}; empty if it has none. */
    private static List<Library> superlibs(CrmlResource resource) {
        return resource.getRoot() instanceof Library
            ? ((Library) resource.getRoot()).getSuperlibs() : Collections.<Library>emptyList();
    }

    /**
     * {@code resources} ordered so that each comes after the resources its
     * bound dependencies are in: depth first over the dependencies, in the
     * given order; a cycle is cut where it closes.
     */
    private static List<CrmlResource> dependenciesFirst(List<CrmlResource> resources) {
        Set<CrmlResource> wanted = identitySet(resources);
        Set<CrmlResource> visited = identitySet(Collections.<CrmlResource>emptyList());
        List<CrmlResource> ordered = new ArrayList<>();
        for (CrmlResource resource : resources) {
            visit(resource, wanted, visited, ordered);
        }
        return ordered;
    }

    private static void visit(CrmlResource resource, Set<CrmlResource> wanted, Set<CrmlResource> visited,
            List<CrmlResource> ordered) {
        if (!visited.add(resource)) {
            return;
        }
        for (Library library : superlibs(resource)) {
            Resource file = library.eResource();
            if (file instanceof CrmlResource) {
                visit((CrmlResource) file, wanted, visited, ordered);
            }
        }
        if (wanted.contains(resource)) {
            ordered.add(resource);
        }
    }

    /**
     * Stage 1: resolves the references queued while building the DOM, then
     * the unit aliases ({@code 3 [bar]}) to their types (see
     * {@link UnitBuilder#linkAll}). A reference or alias left unresolved is
     * not reported here but by the rules ({@code ReferenceNames},
     * {@code AliasResolution}), which {@link #check} runs; the stage result
     * lists the unresolved references. Only a failure of the stage itself is
     * reported.
     *
     * @return what the stage did; null stops the resolution of {@code resource}
     */
    LinkResult link(CrmlResource resource) {
        List<CrmlDiagnostic> diagnostics = new ArrayList<>();
        List<UnresolvedLink> unresolved = new ArrayList<>();
        try {
            unresolved = resource.getVisitor().link();
            UnitBuilder.linkAll(resource.getRoot());
            resource.markLinked();
        } catch (RuntimeException | StackOverflowError e) {
            diagnostics.add(CrmlDiagnostic.of(Kind.LINKING, e, resource.location()));
        }
        return new LinkResult(unresolved, diagnostics);
    }

    /**
     * The parser for the operator calls of {@code resource}: today the
     * operators declared in its root. An exception thrown here is reported as
     * an {@link Kind#OPERATOR_CALL} error, and calls are then not resolved.
     */
    MixfixParser operatorParser(CrmlResource resource) {
        return resource.getVisitor().operatorParser();
    }

    /**
     * Stage 2: replaces each Sequence that spells out a call to an operator
     * in scope with that call. A call that can be read in several ways is an
     * {@link Kind#OPERATOR_CALL} error at its position, and stays a Sequence.
     * A Sequence that names no operator in scope also stays in the DOM, and
     * is an {@link Kind#OPERATOR_CALL} error at its first element. If the
     * stage itself fails, only that failure is reported.
     *
     * @param parser the parser from {@link #operatorParser}; null resolves nothing
     * @return what the stage did; null stops the resolution of {@code resource}
     */
    CallResult resolveOperatorCalls(CrmlResource resource, MixfixParser parser) {
        List<CrmlDiagnostic> diagnostics = new ArrayList<>();
        List<DomModification> replaced = new ArrayList<>();
        boolean completed = false;
        try {
            replaced = resource.getVisitor().resolveOperatorCalls(parser);
            completed = true;
        } catch (RuntimeException | StackOverflowError e) {
            diagnostics.add(CrmlDiagnostic.of(Kind.OPERATOR_CALL, e, resource.location()));
        }
        if (resource.getSourceMap() != null) {
            // The replacements forget the Sequences they replace; this also
            // drops the calls a failed stage built but never put in the DOM.
            resource.getSourceMap().prune();
        }
        diagnostics.addAll(resource.getVisitor().takeErrors());
        List<Sequence> unresolved = sequences(resource.getRoot());
        if (completed && parser != null) {
            for (Sequence call : unresolved) {
                if (!parser.isAmbiguous(call)) {
                    diagnostics.add(resource.getVisitor().diagnosticAt(call, Kind.OPERATOR_CALL,
                        "Unresolved operator call " + MixfixParser.describe(call)
                        + ": no operator in scope matches it", null));
                }
            }
        }
        return new CallResult(replaced, unresolved, diagnostics);
    }

    /**
     * Stage 3: links each {@code x.element} to the application it lifts.
     * Needs the calls of stage 2 in the DOM.
     *
     * @return what the stage did; null stops the resolution of {@code resource}
     */
    LiftResult lift(CrmlResource resource) {
        List<CrmlDiagnostic> diagnostics = new ArrayList<>();
        List<Liftable> linked = new ArrayList<>();
        try {
            linked = LiftBuilder.linkAll(resource.getRoot());
        } catch (RuntimeException | StackOverflowError e) {
            diagnostics.add(CrmlDiagnostic.of(Kind.LIFTING, e, resource.location()));
        }
        return new LiftResult(linked, diagnostics);
    }

    /**
     * Stage 4: the problems of the dependencies of {@code resource} and what
     * the CRML rules find, unresolved references included, as
     * {@link CrmlWorkspace#validate(CrmlResource)} does but without EMF's
     * own constraints (see {@link RuleRunner}), which the web build cannot
     * run.
     *
     * @return the findings; null stops the resolution of {@code resource}
     */
    List<CrmlDiagnostic> check(CrmlResource resource, RootIndex index) {
        List<CrmlDiagnostic> findings = new ArrayList<>(dependencyProblems(resource, index));
        EObject root = resource.getRoot();
        if (root != null) {
            locate(RuleRunner.check(root), resource, findings);
        }
        return findings;
    }

    /** The Sequences below {@code root}: the first element of each, not its continuation. */
    private static List<Sequence> sequences(EObject root) {
        List<Sequence> found = new ArrayList<>();
        if (root == null) {
            return found;
        }
        TreeIterator<EObject> contents = EcoreUtil.getAllContents(root, true);
        while (contents.hasNext()) {
            EObject object = contents.next();
            if (object instanceof Sequence && !(object.eContainer() instanceof Sequence)) {
                found.add((Sequence) object);
            }
        }
        return found;
    }

    /**
     * Adds a {@link CrmlDiagnostic} to {@code found} for each finding of
     * {@code diagnostic} (its leaves that are not OK), at the position of the
     * object it is about, 0:0 if that has none.
     */
    static void locate(Diagnostic diagnostic, CrmlResource resource, List<CrmlDiagnostic> found) {
        if (!diagnostic.getChildren().isEmpty()) {
            for (Diagnostic child : diagnostic.getChildren()) {
                locate(child, resource, found);
            }
            return;
        }
        if (diagnostic.getSeverity() == Diagnostic.OK) {
            return;
        }
        List<?> data = diagnostic.getData();
        Object subject = data.isEmpty() ? null : data.get(0);
        SourcePosition at = subject instanceof EObject ? SourcePosition.of((EObject) subject) : null;
        Kind kind = CRMLValidator.DIAGNOSTIC_SOURCE.equals(diagnostic.getSource())
            ? ReferenceNames.kind(diagnostic.getCode()) : null;
        found.add(new CrmlDiagnostic(kind == null ? Kind.VALIDATION : kind, severity(diagnostic.getSeverity()),
            diagnostic.getMessage(), at == null ? resource.location() : at.getLocation(),
            at == null ? 0 : at.getLine(), at == null ? 0 : at.getColumn(), diagnostic.getException(), data));
    }

    private static CrmlDiagnostic.Severity severity(int severity) {
        if ((severity & Diagnostic.ERROR) != 0 || (severity & Diagnostic.CANCEL) != 0) {
            return CrmlDiagnostic.Severity.ERROR;
        }
        return (severity & Diagnostic.WARNING) != 0 ? CrmlDiagnostic.Severity.WARNING : CrmlDiagnostic.Severity.INFO;
    }

    /**
     * The problems of the dependencies of {@code resource}, each at the
     * dependency's name in the header. Read from the headers, so they are
     * also found for files whose DOM was not built.
     * <ul>
     * <li>{@link Kind#MISSING_DEPENDENCY}: no file declares the name;</li>
     * <li>{@link Kind#BROKEN_DEPENDENCY}: the file declaring it has syntax or
     *     build errors (they are not repeated here);</li>
     * <li>{@link Kind#AMBIGUOUS_DEPENDENCY}: several files declare it;</li>
     * <li>{@link Kind#DEPENDENCY_CYCLE}: the dependency leads back to this root;</li>
     * <li>{@link Kind#LIBRARY_DEPENDS_ON_MODEL}: a library depends on a model.</li>
     * </ul>
     * Listing the same dependency twice is not a problem.
     */
    @java.lang.SuppressWarnings("squid:S135")
    static List<CrmlDiagnostic> dependencyProblems(CrmlResource resource, RootIndex index) {
        List<CrmlDiagnostic> problems = new ArrayList<>();
        RootHeader header = resource.getHeader();
        if (header == null) {
            return problems;
        }
        for (RootHeader.DependencyName dependency : header.dependencies()) {
            RootIndex.Lookup lookup = index.lookup(dependency.name());
            String name = dependency.name();
            switch (lookup.status()) {
                case MISSING:
                    problems.add(problem(resource, dependency, Kind.MISSING_DEPENDENCY,
                        "No file declares the dependency " + name));
                    continue;
                case BROKEN:
                    problems.add(problem(resource, dependency, Kind.BROKEN_DEPENDENCY,
                        "Dependency " + name + " has errors: " + lookup.resources().get(0).location()));
                    break;
                case DUPLICATE:
                    problems.add(problem(resource, dependency, Kind.AMBIGUOUS_DEPENDENCY,
                        "Dependency " + name + " is declared by several files: " + locations(lookup.resources())));
                    continue;
                default:
                    break;
            }
            RootHeader target = lookup.resources().get(0).getHeader();
            if (!header.isModel() && target != null && target.isModel()) {
                problems.add(problem(resource, dependency, Kind.LIBRARY_DEPENDS_ON_MODEL,
                    header.kind() + " " + header.name() + " cannot depend on the model " + name));
            }
            if (header.name() != null && index.reaches(name, header.name())) {
                problems.add(problem(resource, dependency, Kind.DEPENDENCY_CYCLE,
                    header.name() + " depends on itself through " + name));
            }
        }
        return problems;
    }

    private static CrmlDiagnostic problem(CrmlResource resource, RootHeader.DependencyName dependency, Kind kind,
            String message) {
        return new CrmlDiagnostic(kind, message, resource.location(), dependency.line(), dependency.column());
    }

    private static String locations(List<CrmlResource> resources) {
        StringBuilder text = new StringBuilder();
        for (CrmlResource resource : resources) {
            text.append(text.length() == 0 ? "" : ", ").append(resource.location());
        }
        return text.toString();
    }

    private static <T> Set<T> identitySet(List<? extends T> elements) {
        Set<T> set = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(elements);
        return set;
    }
}
