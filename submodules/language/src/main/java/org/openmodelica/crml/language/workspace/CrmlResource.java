package org.openmodelica.crml.language.workspace;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.CharStreams;
import org.eclipse.emf.common.notify.Notification;
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.resource.impl.ResourceImpl;
import org.openmodelica.crml.language.dom.DOMVisitor;
import org.openmodelica.crml.language.util.Parser;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Value;

/**
 * One CRML file: its parse result, its header and the root of its DOM
 * (a {@code Model} or {@code Library}).
 *
 * <p>Loading parses and builds only. The root is not linked: references into
 * other resources cannot be resolved before every file of the run is loaded.
 * The {@link CrmlWorkspace} links it later, see {@link #getState()}.
 *
 * <p>A file with syntax or build errors still gets a resource ("load as
 * much as possible"): its errors are in {@link #getDiagnostics()}, its
 * {@link #getHeader() header} may be readable, and it has a partial DOM if
 * the parser could recover enough of it: what could not be built is left
 * out (see {@link #isComplete()}). Its {@link #getSourceMap() source map}
 * tells where each object of the DOM is in the text.
 */
public class CrmlResource extends ResourceImpl {

    /** How far this resource has got in the pipeline. */
    public enum State {
        /** Not loaded yet. */
        NEW,
        /**
         * Parsed with syntax errors. The DOM, if any, is partial: built from
         * what the parser recovered. It is resolved like a complete one, but
         * the state stays.
         */
        SYNTAX_ERRORS,
        /**
         * Parsed, but building the DOM reported errors. The DOM, if any, is
         * partial: it lacks what could not be built. It is resolved like a
         * complete one, but the state stays.
         */
        BUILD_FAILED,
        /** Complete DOM built, not linked yet. */
        BUILT,
        /** Complete DOM linked, operator calls resolved, lifted. Done. */
        RESOLVED
    }

    private State state = State.NEW;
    /** What diagnostics name this file by; the URI if not set. */
    private String location;
    private Parser.ParserResult parsed;
    private RootHeader header;
    private SourceMap sourceMap;
    /** True once the workspace resolved the DOM, complete or partial. */
    private boolean resolved;
    /** True once the workspace linked the DOM: its references are set, or found to resolve to nothing. */
    private boolean linked;
    /** What loading and the stages reported, in order. */
    private final List<CrmlDiagnostic> reported = new ArrayList<>();
    /** What the last validation found. */
    private final List<CrmlDiagnostic> findings = new ArrayList<>();

    /**
     * The visitor that built the DOM. It holds the queued link tasks until
     * the workspace links this resource; dropped afterwards.
     */
    private DOMVisitor visitor;

    public CrmlResource(URI uri) {
        super(uri);
    }

    @Override
    protected void doLoad(InputStream inputStream, Map<?, ?> options) throws IOException {
        build(new Parser().parse(CharStreams.fromString(read(inputStream), location())));
    }

    /**
     * Drops the DOM and builds it again from the parse tree kept since
     * loading, without reading or parsing the text again. For a file whose
     * text did not change but whose dependencies did: its links and operator
     * calls depend on them, and the DOM is not undone in place (operator-call
     * resolution restructures it). Objects of the old DOM become proxies, as
     * with {@link #unload()}. Afterwards the resource needs resolving again.
     * Does nothing if the resource was never loaded.
     */
    void rebuild() {
        Parser.ParserResult kept = parsed;
        if (kept == null) {
            return;
        }
        unload();
        Notification notification = setLoaded(true);
        isLoading = true;
        try {
            build(kept);
        } finally {
            isLoading = false;
            if (notification != null) {
                eNotify(notification);
            }
        }
    }

    /** Builds the DOM from {@code result}: the second half of loading. */
    private void build(Parser.ParserResult result) {
        parsed = result;
        header = RootHeader.read(parsed.ast());
        boolean syntaxErrors = parsed.syntax().hasErrors();
        for (CrmlDiagnostic error : parsed.syntax().errors()) {
            report(error);
        }

        // Built from what the parser recovered if there are syntax errors.
        sourceMap = new SourceMap((BufferedTokenStream) parsed.parser().getTokenStream());
        visitor = new DOMVisitor(sourceMap);
        EObject root = visitor.buildRoot(parsed.ast());
        List<CrmlDiagnostic> buildErrors = visitor.takeErrors();
        for (CrmlDiagnostic error : buildErrors) {
            report(error);
        }
        sourceMap.collectHoles(parsed.ast());
        eAdapters().add(sourceMap);

        if(syntaxErrors){
            state = State.SYNTAX_ERRORS;
        } else {
            if(buildErrors.isEmpty()){
                state = State.BUILT;
            } else {
                state = State.BUILD_FAILED;
            }
        }
        if (root == null) {
            visitor = null;
            sourceMap.prune();
            return;
        }
        getContents().add(root);
        // Fragments the builders made but did not keep are not part of the DOM.
        sourceMap.prune();
    }

    /**
     * The whole stream as UTF-8 text. Read by hand rather than with
     * {@code CharStreams.fromStream}, which needs {@code java.nio.channels}:
     * the web build (TeaVM) does not have it.
     */
    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            bytes.write(buffer, 0, n);
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    @Override
    protected void doUnload() {
        // The objects of the DOM become proxies. CrmlWorkspace clears the
        // references to them held outside the files it rebuilds, and rebuilds
        // the files that depend on this one, so no proxy outlives a reload.
        super.doUnload();
        state = State.NEW;
        parsed = null;
        header = null;
        visitor = null;
        resolved = false;
        linked = false;
        reported.clear();
        findings.clear();
        if (sourceMap != null) {
            eAdapters().remove(sourceMap);
            sourceMap = null;
        }
    }

    /** The root of the DOM, or null if the file did not get that far. */
    public EObject getRoot() {
        return getContents().isEmpty() ? null : getContents().get(0);
    }

    public State getState() { return state; }

    /**
     * True if the file was loaded without syntax or build errors, so its DOM
     * (if any) has all it declares. A file that is not complete is
     * {@link RootIndex.Lookup.Status#BROKEN broken} for its dependents, which
     * still see what its partial DOM has.
     */
    public boolean isComplete() {
        return state == State.BUILT || state == State.RESOLVED;
    }

    /** True if there is a DOM the workspace has not resolved yet. */
    public boolean needsResolving() {
        return getRoot() != null && !resolved;
    }

    /**
     * True once the workspace linked the DOM, and until it is unlinked or
     * loaded again: each reference written as a name is set, or its name
     * resolves to nothing usable. Validation checks the references then.
     */
    public boolean isLinked() { return linked; }

    /** Called by the workspace once the link stage ran without failing. */
    void markLinked() { linked = true; }

    /**
     * Every problem of the file, in this order: those reported while loading
     * (syntax, building) and by the stages of
     * {@link CrmlWorkspace#resolve()}, then the findings of the last
     * {@link CrmlWorkspace#validate(CrmlResource) validation}, each at its
     * position in the text (0:0 if it has none). Errors and warnings alike;
     * the errors of loading and of the stages are also in
     * {@link #getErrors()}.
     */
    public List<CrmlDiagnostic> getDiagnostics() {
        List<CrmlDiagnostic> all = new ArrayList<>(reported);
        all.addAll(findings);
        return Collections.unmodifiableList(all);
    }

    /** The {@link #getDiagnostics() diagnostics} of severity {@code severity}. */
    public List<CrmlDiagnostic> getDiagnostics(CrmlDiagnostic.Severity severity) {
        List<CrmlDiagnostic> result = new ArrayList<>();
        for (CrmlDiagnostic diagnostic : getDiagnostics()) {
            if (diagnostic.getSeverity() == severity) {
                result.add(diagnostic);
            }
        }
        return result;
    }

    /**
     * Records a problem found while loading or by a stage: in
     * {@link #getDiagnostics()}, and in {@link #getErrors()} or
     * {@link #getWarnings()}.
     */
    void report(CrmlDiagnostic diagnostic) {
        reported.add(diagnostic);
        (diagnostic.isError() ? getErrors() : getWarnings()).add(diagnostic);
    }

    /** Replaces the findings of the last validation with {@code found}. */
    void setFindings(List<CrmlDiagnostic> found) {
        findings.clear();
        findings.addAll(found);
    }

    /** The findings of the last validation; empty if it was not validated since it was loaded or unlinked. */
    List<CrmlDiagnostic> findings() {
        return Collections.unmodifiableList(findings);
    }

    /** What loading and the stages reported, without the findings of validation. */
    List<CrmlDiagnostic> reported() {
        return Collections.unmodifiableList(reported);
    }

    /** Where each object of the DOM is in the text; null before loading. */
    public SourceMap getSourceMap() { return sourceMap; }

    /** The parse result, or null before loading. */
    public Parser.ParserResult getParsed() { return parsed; }

    /** What the file declares, or null if not even the header could be read. */
    public RootHeader getHeader() { return header; }

    /**
     * Records an error found by a stage after loading, such as the
     * translation to Modelica, at the position {@code at} was built from, or
     * that of its closest container that has one. The state of the resource
     * does not change. An equal error recorded before is not added again, so
     * running the stage twice reports it once.
     *
     * @return the recorded error
     */
    public CrmlDiagnostic reportError(EObject at, CrmlDiagnostic.Kind kind, String message) {
        SourcePosition position = at != null && at.eResource() == this ? SourcePosition.of(at) : null;
        CrmlDiagnostic diagnostic = position == null
            ? new CrmlDiagnostic(kind, message, location(), 0, 0)
            : new CrmlDiagnostic(kind, message, location(), position.getLine(), position.getColumn());
        for (CrmlDiagnostic existing : reported) {
            if (sameAs(existing, diagnostic)) {
                return existing;
            }
        }
        report(diagnostic);
        return diagnostic;
    }

    private static boolean sameAs(CrmlDiagnostic a, CrmlDiagnostic b) {
        return a.getKind() == b.getKind() && a.getLine() == b.getLine() && a.getColumn() == b.getColumn()
            && Objects.equals(a.getMessage(), b.getMessage())
            && Objects.equals(a.getLocation(), b.getLocation());
    }

    /**
     * The visitor holding the pending link tasks. Only for the workspace;
     * null once resolved or if building failed.
     */
    DOMVisitor getVisitor() { return visitor; }

    // ---------------------------------------------------------------------
    // Unlink
    // ---------------------------------------------------------------------

    /** The kinds of error found while parsing and building, which unlinking does not recompute. */
    private static final Set<CrmlDiagnostic.Kind> BUILD_KINDS =
        EnumSet.of(CrmlDiagnostic.Kind.SYNTAX, CrmlDiagnostic.Kind.DOM_BUILD);

    /**
     * True if {@link #unlink()} can be used: the DOM was built from text and
     * every expression in it can be built again from its source.
     */
    boolean canUnlink() {
        EObject root = getRoot();
        if (root == null || sourceMap == null) {
            return false;
        }
        for (EObject value : topLevelValues(root)) {
            if (!DOMVisitor.canRebuild(sourceMap, value)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Undoes the resolution in place: puts the DOM back in the state building
     * left it in, for a file whose text did not change but whose dependencies
     * did. Everything resolving derived from other files is dropped. Unlike
     * {@link #rebuild()},
     * declarations (the root, classes, types, operators, variables) keep their
     * identity, so references to them from elsewhere stay valid:
     *
     * <ul>
     * <li>references held outside expressions (a superclass, the parent of a
     *     type, the type of a variable) are unset and queued to be linked again
     *     by the names in the source map; dependencies are bound again by
     *     {@link CrmlWorkspace#resolve()};</li>
     * <li>every expression that is not inside another one (a variable
     *     definition, an operator body, ...) is built again from its source,
     *     since operator-call resolution restructured it: what a chain of
     *     keywords and operands means depends on the operators in scope;</li>
     * <li>the diagnostics of the stages and the findings of validation are
     *     dropped; those of parsing and building stay.</li>
     * </ul>
     *
     * Afterwards the resource needs resolving again. Call {@link #canUnlink()}
     * first. Objects outside the resource that refer into the replaced
     * expressions keep referring to the old ones.
     *
     * @throws IllegalStateException if an expression cannot be built again;
     *         the DOM is then partly unlinked, {@link #rebuild()} it
     */
    void unlink() {
        EObject root = getRoot();
        DOMVisitor unlinking = new DOMVisitor(sourceMap, root);
        relinkDeclarations(unlinking);
        for (EObject value : topLevelValues(root)) {
            EObject fresh = unlinking.rebuild(value);
            if (fresh == null) {
                throw new IllegalStateException("Cannot build again: " + value);
            }
            EcoreUtil.replace(value, fresh);
            sourceMap.forget(value);
        }
        // Reported when the file was built; building the same text again gives the same.
        unlinking.takeErrors();
        getErrors().removeIf(error -> error instanceof CrmlDiagnostic
            && !BUILD_KINDS.contains(((CrmlDiagnostic) error).getKind()));
        getWarnings().removeIf(warning -> warning instanceof CrmlDiagnostic
            && !BUILD_KINDS.contains(((CrmlDiagnostic) warning).getKind()));
        reported.removeIf(diagnostic -> !BUILD_KINDS.contains(diagnostic.getKind()));
        findings.clear();
        visitor = unlinking;
        resolved = false;
        linked = false;
        if (state == State.RESOLVED) {
            state = State.BUILT;
        }
    }

    /** Unsets the references recorded in the source map that are held outside expressions, and queues them. */
    private void relinkDeclarations(DOMVisitor unlinking) {
        for (EObject host : sourceMap.linkHosts()) {
            if (host.eResource() != this || insideValue(host)) {
                continue;
            }
            Set<EStructuralFeature> unset = new HashSet<>();
            for (SourceMap.Link link : sourceMap.links(host)) {
                if (link.feature() == CRMLPackage.Literals.LIBRARY__SUPERLIBS) {
                    continue; // bound by the workspace, not looked up in scope
                }
                if (unset.add(link.feature())) {
                    host.eUnset(link.feature());
                }
                unlinking.relink(host, link.feature(), link.name(), link.options());
            }
        }
    }

    private static boolean insideValue(EObject object) {
        for (EObject current = object; current != null; current = current.eContainer()) {
            if (current instanceof Value) {
                return true;
            }
        }
        return false;
    }

    /** The values in {@code root} that are inside no other value: the expressions unlinking builds again. */
    static List<EObject> topLevelValues(EObject root) {
        List<EObject> values = new ArrayList<>();
        for (TreeIterator<EObject> it = root.eAllContents(); it.hasNext();) {
            EObject object = it.next();
            if (object instanceof Value) {
                values.add(object);
                it.prune();
            }
        }
        return values;
    }

    /** Called by the workspace once linking and operator-call resolution are done. */
    void markResolved() {
        if (state == State.BUILT) {
            state = State.RESOLVED;
        }
        resolved = true;
        visitor = null;
    }

    /**
     * The location the diagnostics of this resource report: the one set with
     * {@link #setLocation}, else its URI.
     */
    public String location() {
        if (location != null) {
            return location;
        }
        return getURI() == null ? null : getURI().toString();
    }

    /**
     * Sets the location diagnostics report, e.g. the path as the user gave it
     * rather than the absolute URI. Set it before loading: the parser and the
     * DOM builder take it when the file is loaded.
     */
    void setLocation(String location) {
        this.location = location;
    }
}
