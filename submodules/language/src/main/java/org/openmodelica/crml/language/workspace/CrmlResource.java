package org.openmodelica.crml.language.workspace;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.CharStreams;
import org.eclipse.emf.common.notify.Notification;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.impl.ResourceImpl;
import org.openmodelica.crml.language.dom.DOMVisitor;
import org.openmodelica.crml.language.util.Parser;

/**
 * One CRML file: its text, its parse result, its header and the root of its
 * DOM (a {@code Model} or {@code Library}).
 *
 * <p>Loading parses and builds only. The root is not linked: references into
 * other resources cannot be resolved before every file of the run is loaded.
 * The {@link CrmlWorkspace} resolves it later and installs what it found as
 * the file's {@link #getAnalysis() analysis}.
 *
 * <p>A file with syntax or build errors still gets a resource ("load as
 * much as possible"): its errors are in {@link #getDiagnostics()}, its
 * {@link #getHeader() header} may be readable, and it has a partial DOM if
 * the parser could recover enough of it: what could not be built is left
 * out (see {@link #isComplete()}). Its {@link #getSourceMap() source map}
 * tells where each object of the DOM is in the text.
 *
 * <p>The lifecycle of a file is not an enum: it is loaded once it has a
 * parse result, and resolved while it has an analysis. Whether it was built
 * completely is {@link #isComplete()}, whether it had syntax errors
 * {@code getParsed().syntax().hasErrors()}.
 */
public class CrmlResource extends ResourceImpl {

    /** What diagnostics name this file by; the URI if not set. */
    private String location;
    private String text;
    private Parser.ParserResult parsed;
    private RootHeader header;
    private SourceMap sourceMap;
    /** True if loading reported no syntax or build error. */
    private boolean complete;
    /** True once the workspace linked the DOM: its references are set, or found to resolve to nothing. */
    private boolean linked;
    /** What loading reported: syntax and build errors, in order. */
    private final List<CrmlDiagnostic> loading = new ArrayList<>();
    /** What the last resolution or validation found; null while the file needs resolving. */
    private Analysis analysis;

    /**
     * The visitor that built the DOM. It holds the queued link tasks until
     * the workspace resolves this resource; dropped afterwards.
     */
    private DOMVisitor visitor;

    public CrmlResource(URI uri) {
        super(uri);
    }

    @Override
    protected void doLoad(InputStream inputStream, Map<?, ?> options) throws IOException {
        String read = read(inputStream);
        Parser.ParserResult result = new Parser().parse(CharStreams.fromString(read, location()));
        text = read;
        build(result);
    }

    /**
     * Drops the DOM and builds it again from the parse tree kept since
     * loading, without reading or parsing the text again. For a file whose
     * text did not change but whose dependencies did: its links and operator
     * calls depend on them. Objects of the old DOM become proxies, as with
     * {@link #unload()}. Afterwards the resource needs resolving again.
     * Does nothing if the resource was never loaded.
     *
     * <p>Only the workspace calls it, after removing the references into the
     * file held elsewhere.
     */
    void rebuild() {
        Parser.ParserResult kept = parsed;
        String keptText = text;
        if (kept == null) {
            return;
        }
        unload();
        Notification notification = setLoaded(true);
        isLoading = true;
        try {
            text = keptText;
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
        for (CrmlDiagnostic error : parsed.syntax().errors()) {
            loaded(error);
        }

        // Built from what the parser recovered if there are syntax errors.
        sourceMap = new SourceMap((BufferedTokenStream) parsed.parser().getTokenStream());
        visitor = new DOMVisitor(sourceMap);
        EObject root = visitor.buildRoot(parsed.ast());
        List<CrmlDiagnostic> buildErrors = visitor.takeErrors();
        for (CrmlDiagnostic error : buildErrors) {
            loaded(error);
        }
        sourceMap.collectHoles(parsed.ast());
        eAdapters().add(sourceMap);

        complete = !parsed.syntax().hasErrors() && buildErrors.isEmpty();
        if (root == null) {
            visitor = null;
            sourceMap.prune();
            return;
        }
        getContents().add(root);
        // Fragments the builders made but did not keep are not part of the DOM.
        sourceMap.prune();
    }

    /** Records a problem found while loading: in {@link #getDiagnostics()}, and in {@link #getErrors()} or {@link #getWarnings()}. */
    private void loaded(CrmlDiagnostic diagnostic) {
        loading.add(diagnostic);
        (diagnostic.isError() ? getErrors() : getWarnings()).add(diagnostic);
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
        // the files that depend on this one, so no proxy outlives a change.
        super.doUnload();
        text = null;
        parsed = null;
        header = null;
        visitor = null;
        complete = false;
        linked = false;
        loading.clear();
        analysis = null;
        if (sourceMap != null) {
            eAdapters().remove(sourceMap);
            sourceMap = null;
        }
    }

    /** The root of the DOM, or null if the file did not get that far. */
    public EObject getRoot() {
        return getContents().isEmpty() ? null : getContents().get(0);
    }

    /**
     * The text the file was loaded from, or null before loading. The
     * workspace compares a new text with it, so that loading the same text
     * again does nothing.
     */
    public String getText() { return text; }

    /**
     * True if the file was loaded without syntax or build errors, so its DOM
     * (if any) has all it declares. A file that is not complete is
     * {@link RootIndex.Lookup.Status#BROKEN broken} for its dependents, which
     * still see what its partial DOM has.
     */
    public boolean isComplete() {
        return complete;
    }

    /**
     * What the last resolution or validation of the file found; null until
     * the file is resolved, and again once it is loaded or rebuilt.
     */
    public Analysis getAnalysis() { return analysis; }

    /**
     * True if the file is loaded but not resolved: it has no
     * {@link #getAnalysis() analysis}. A file without a DOM is resolved too:
     * its analysis then has the problems of its dependencies.
     */
    public boolean needsResolving() {
        return parsed != null && analysis == null;
    }

    /**
     * Installs what a resolution or validation of the file found, replacing
     * the analysis before. The diagnostics the stages reported go to
     * {@link #getErrors()} and {@link #getWarnings()} as well.
     */
    void install(Analysis found) {
        if (analysis != null) {
            getErrors().removeAll(analysis.reported());
            getWarnings().removeAll(analysis.reported());
        }
        analysis = found;
        for (CrmlDiagnostic diagnostic : found.reported()) {
            (diagnostic.isError() ? getErrors() : getWarnings()).add(diagnostic);
        }
        // Holds the link tasks, which are done.
        visitor = null;
    }

    /**
     * True once the workspace linked the DOM, and until it is loaded or
     * rebuilt: each reference written as a name is set, or its name resolves
     * to nothing usable. Validation checks the references then. The rules run
     * before the analysis is installed, so this is not
     * {@code getAnalysis() != null}.
     */
    public boolean isLinked() { return linked; }

    /** Called by the pipeline once the link stage ran without failing. */
    void markLinked() { linked = true; }

    /**
     * Every problem of the file, in this order: those reported while loading
     * (syntax, building), then those of its {@link #getAnalysis() analysis}:
     * what the stages reported, the problems of its dependencies and the
     * findings of the rules, each at its position in the text (0:0 if it has
     * none). Errors and warnings alike; the problems of loading and of the
     * stages are also in {@link #getErrors()} and {@link #getWarnings()}.
     */
    public List<CrmlDiagnostic> getDiagnostics() {
        List<CrmlDiagnostic> all = new ArrayList<>(loading);
        if (analysis != null) {
            all.addAll(analysis.diagnostics());
        }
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

    /** What loading reported: syntax and build errors. */
    List<CrmlDiagnostic> loadingDiagnostics() {
        return Collections.unmodifiableList(loading);
    }

    /** Where each object of the DOM is in the text; null before loading. */
    public SourceMap getSourceMap() { return sourceMap; }

    /** The parse result, or null before loading. */
    public Parser.ParserResult getParsed() { return parsed; }

    /** What the file declares, or null if not even the header could be read. */
    public RootHeader getHeader() { return header; }

    /**
     * The visitor holding the pending link tasks. Only for the workspace;
     * null once resolved or if building failed.
     */
    DOMVisitor getVisitor() { return visitor; }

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
