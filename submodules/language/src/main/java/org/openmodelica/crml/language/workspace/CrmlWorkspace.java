package org.openmodelica.crml.language.workspace;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.emf.common.util.BasicDiagnostic;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.util.InternalEList;
import org.openmodelica.crml.language.validation.CRMLValidator;
import org.openmodelica.crml.model.metamodel.Library;

/**
 * All CRML files of one run (one CLI invocation, one test case, one editor
 * workspace) in one {@link ResourceSet}, one {@link CrmlResource} per file.
 * A library is loaded once per workspace, however many models use it.
 *
 * <pre>{@code
 * CrmlWorkspace ws = new CrmlWorkspace(Collections.singletonList(libraryDir));
 * ws.loadLibraryPath();
 * CrmlResource model = ws.load(modelFile);
 * ws.resolve(model.getURI());
 * Diagnostic d = ws.validate(model);
 * }</pre>
 *
 * <p>The workspace coordinates: it hands each text to its resource, which
 * parses it and builds its DOM; it keeps the {@link RootIndex} of declared
 * names and dependencies; it has the stages run (by a package-private
 * pipeline) and installs what they found in each resource as its
 * {@link Analysis}. A change is never repaired in place: the files it
 * affects are rebuilt from their parse trees and resolved again.
 *
 * <p>Wraps a plain {@link ResourceSetImpl} instead of extending it.
 */
public class CrmlWorkspace {

    private final ResourceSet resourceSet = new ResourceSetImpl();
    private final RootIndex index = new RootIndex();
    private final Pipeline pipeline;
    private final List<Path> libraryPath;
    private int inlineCount;

    /**
     * @param libraryPath folders searched for libraries; every {@code .crml}
     *        file in them is loaded by {@link #loadLibraryPath()}
     */
    public CrmlWorkspace(List<Path> libraryPath) {
        this(libraryPath, new Pipeline());
    }

    public CrmlWorkspace() {
        this(Collections.<Path>emptyList());
    }

    /** A workspace that runs the stages with {@code pipeline}, e.g. one of a test that inspects them. */
    CrmlWorkspace(List<Path> libraryPath, Pipeline pipeline) {
        this.libraryPath = Collections.unmodifiableList(new ArrayList<>(libraryPath));
        this.pipeline = pipeline;
        resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap()
            .put(CrmlResourceFactory.EXTENSION, new CrmlResourceFactory());
    }

    /** The resource set holding every file of the run. */
    public ResourceSet getResourceSet() { return resourceSet; }

    /** The roots of the run by declared name. */
    public RootIndex getIndex() { return index; }

    public List<Path> getLibraryPath() { return libraryPath; }

    /**
     * Loads every {@code .crml} file of the library path (not recursive),
     * in file-name order, whether or not a model uses it: libraries are found
     * by their declared name, which is only known once a file is parsed. A
     * file that does not parse is loaded too, with its errors, so a dependent
     * can be told the dependency is broken.
     */
    public List<CrmlResource> loadLibraryPath() throws IOException {
        List<CrmlResource> loaded = new ArrayList<>();
        for (Path folder : libraryPath) {
            List<Path> files;
            try (Stream<Path> list = Files.list(folder)) {
                files = list.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith("." + CrmlResourceFactory.EXTENSION))
                    .sorted()
                    .collect(Collectors.toList());
            }
            for (Path file : files) {
                loaded.add(load(file));
            }
        }
        return loaded;
    }

    /**
     * Loads one file: reads it once, parses it and builds its DOM, without
     * linking, as {@link #put} does with its text. Loading the same file
     * again returns the same resource without reading it. The file is read
     * as CRML whatever its extension. Its diagnostics name it by
     * {@code file} as given, its URI is absolute.
     *
     * @throws IOException if the file cannot be read
     */
    public CrmlResource load(Path file) throws IOException {
        URI uri = uri(file);
        CrmlResource existing = resource(uri);
        if (existing != null && existing.isLoaded()) {
            return existing;
        }
        // Read through the Path, not the URI: the file may be in a jar
        // (test resources), which EMF's URI converter cannot open.
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        CrmlResource resource = resourceFor(uri);
        // Diagnostics name the file as the caller did, e.g. relative to
        // the working directory on the command line.
        resource.setLocation(file.toString());
        return change(resource, text).resource();
    }

    /**
     * Loads CRML text that is not read from a file, e.g. an editor buffer or
     * a test model: {@link #put(URI, String)}, then the resource.
     *
     * @param uri identifies the text in diagnostics; it is not read
     */
    public CrmlResource load(URI uri, String text) {
        return put(uri, text).resource();
    }

    /**
     * Loads CRML text under a fresh {@code inline:} URI, see
     * {@link #load(URI, String)}.
     */
    public CrmlResource load(String text) {
        return load(URI.createURI("inline:/text" + (++inlineCount) + "." + CrmlResourceFactory.EXTENSION), text);
    }

    /**
     * Makes {@code text} the content of the file {@code uri}, and invalidates
     * what depended on what it had before. If {@code text} is the text the
     * file already has, nothing is done ({@link Invalidation#changed()} is
     * false), so a client may put a document as often as it likes.
     * Otherwise:
     *
     * <ol>
     * <li>The files that depend, directly or through other files, on the name
     *     the file declared are affected. Dependencies are read from the
     *     headers, so files whose DOM could not be built count too. Only the
     *     affected files that are linked (resolved, or with a dependency
     *     bound) count: one that was never linked refers to nothing.</li>
     * <li>References into the file and into the affected files, held outside
     *     them (e.g. by a model built in code), are removed
     *     ({@link Invalidation#cleared()}). Other proxies are left alone.</li>
     * <li>The file is unloaded and loaded from {@code text}.</li>
     * <li>Each affected file is {@linkplain Invalidation#invalidated() rebuilt}
     *     from its parse tree: all its objects are new.</li>
     * <li>The same is done for the files that depend on the name the file
     *     declares now, if it changed: a dependency that was missing or
     *     ambiguous may bind now, or the other way round.</li>
     * </ol>
     *
     * The affected files are resolved again when next asked for, after the
     * file. Afterwards no reference into the old content is left, not even
     * as a proxy.
     *
     * <p>A DOM changed in code is not reset by putting its text again: the
     * text did not change. {@link #remove} it first.
     *
     * @param uri identifies the text in diagnostics; it is not read
     */
    public Invalidation put(URI uri, String text) {
        CrmlResource resource = resourceFor(uri);
        if (resource.isLoaded() && text.equals(resource.getText())) {
            return Invalidation.unchanged(resource);
        }
        return change(resource, text);
    }

    /**
     * Removes the file {@code uri}: references into it and into the files
     * that depend on it, held outside them, are removed; it is unloaded and
     * taken out of the resource set; and the files that depend on it and are
     * linked are {@linkplain Invalidation#invalidated() rebuilt}, so that
     * resolving them again reports the dependency as missing. Does nothing if
     * no file is loaded under {@code uri}.
     */
    public Invalidation remove(URI uri) {
        CrmlResource resource = resource(uri);
        if (resource == null) {
            return Invalidation.unchanged(null);
        }
        Changes changes = new Changes();
        List<CrmlResource> dependents = resource.isLoaded()
            ? linkedDependents(declaredNames(resource), identitySetOf(resource))
            : Collections.<CrmlResource>emptyList();
        Set<CrmlResource> going = identitySet(dependents);
        going.add(resource);
        changes.cleared.addAll(clearReferencesInto(going));
        index.remove(resource);
        resource.unload();
        resourceSet.getResources().remove(resource);
        rebuild(dependents, changes);
        return changes.result(resource);
    }

    /** Loads {@code text} into {@code resource}, which may be loaded already, and invalidates its dependents. */
    private Invalidation change(CrmlResource resource, String text) {
        Changes changes = new Changes();
        List<CrmlResource> before = Collections.emptyList();
        if (resource.isLoaded()) {
            before = linkedDependents(declaredNames(resource), identitySetOf(resource));
            Set<CrmlResource> going = identitySet(before);
            going.add(resource);
            changes.cleared.addAll(clearReferencesInto(going));
            index.remove(resource);
            resource.unload();
        }
        try {
            resource.load(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), null);
        } catch (IOException e) {
            // Not expected when reading from memory.
            throw new UncheckedIOException(e);
        }
        index.add(resource);
        rebuild(before, changes);
        // A name declared now, and not before, can bind a dependency that was missing.
        Set<CrmlResource> done = identitySet(before);
        done.add(resource);
        List<CrmlResource> after = linkedDependents(declaredNames(resource), done);
        if (!after.isEmpty()) {
            changes.cleared.addAll(clearReferencesInto(identitySet(after)));
            rebuild(after, changes);
        }
        return changes.result(resource);
    }

    // ---------------------------------------------------------------------
    // Invalidation
    // ---------------------------------------------------------------------

    /** What a change did so far. */
    private static final class Changes {
        final List<CrmlResource> invalidated = new ArrayList<>();
        final List<Invalidation.ClearedReference> cleared = new ArrayList<>();

        Invalidation result(CrmlResource resource) {
            // A holder in an affected file is built again, not left without its reference.
            Set<Resource> affected = identitySet(invalidated);
            List<Invalidation.ClearedReference> outside = new ArrayList<>(cleared);
            outside.removeIf(reference -> affected.contains(reference.holderResource()));
            return new Invalidation(resource, true, invalidated, outside);
        }
    }

    /** Rebuilds {@code dependents}, whose references from elsewhere are removed already. */
    private static void rebuild(List<CrmlResource> dependents, Changes changes) {
        for (CrmlResource dependent : dependents) {
            dependent.rebuild();
            changes.invalidated.add(dependent);
        }
    }

    /**
     * The files that depend on one of {@code names}, directly or through other
     * files, read from their headers, and that are linked. {@code excluded}
     * are left out, but followed.
     */
    private List<CrmlResource> linkedDependents(Set<String> names, Set<CrmlResource> excluded) {
        List<CrmlResource> linked = new ArrayList<>();
        for (CrmlResource resource : index.dependents(names)) {
            if (!excluded.contains(resource) && linked(resource)) {
                linked.add(resource);
            }
        }
        return linked;
    }

    /**
     * True if {@code resource} may refer into other files, or has findings
     * about them: it was resolved, or it was linked or has a dependency
     * bound. A file that was never linked refers to nothing and has nothing
     * to undo, so loading a library path before the first resolution costs
     * nothing.
     */
    private static boolean linked(CrmlResource resource) {
        if (resource.getAnalysis() != null) {
            return true;
        }
        EObject root = resource.getRoot();
        if (root == null) {
            return false;
        }
        // The size, not the elements: they may be unloaded already, and are not resolved.
        return resource.isLinked() || root instanceof Library && !((Library) root).getSuperlibs().isEmpty();
    }

    /** The name {@code resource} declares, if its header could be read. */
    private static Set<String> declaredNames(CrmlResource resource) {
        RootHeader header = resource.getHeader();
        return header == null || header.name() == null
            ? new HashSet<>() : new HashSet<>(Collections.singleton(header.name()));
    }

    /**
     * Removes every reference that objects outside {@code unloading} hold to
     * objects inside it. Run before unloading or rebuilding, so the targets
     * are still real objects and no proxy is resolved; proxies the holders
     * have to anything else are not touched. Derived references are
     * computed, so they are left alone.
     */
    private List<Invalidation.ClearedReference> clearReferencesInto(Set<CrmlResource> unloading) {
        Set<EObject> targets = identitySet(Collections.<EObject>emptyList());
        for (CrmlResource resource : unloading) {
            for (TreeIterator<EObject> it = resource.getAllContents(); it.hasNext();) {
                targets.add(it.next());
            }
        }
        List<Resource> holders = new ArrayList<>();
        for (Resource resource : resourceSet.getResources()) {
            if (!unloading.contains(resource)) {
                holders.add(resource);
            }
        }
        List<Invalidation.ClearedReference> cleared = new ArrayList<>();
        if (targets.isEmpty() || holders.isEmpty()) {
            return cleared;
        }
        for (Map.Entry<EObject, Collection<EStructuralFeature.Setting>> usage
                : new Usages(holders).usagesOf(targets).entrySet()) {
            for (EStructuralFeature.Setting setting : usage.getValue()) {
                Invalidation.ClearedReference reference = clear(setting, usage.getKey());
                if (reference != null) {
                    cleared.add(reference);
                }
            }
        }
        return cleared;
    }

    /**
     * Removes {@code target} from {@code setting}; null if it is a derived or
     * unchangeable reference, which is left alone.
     */
    private static Invalidation.ClearedReference clear(EStructuralFeature.Setting setting, EObject target) {
        EStructuralFeature feature = setting.getEStructuralFeature();
        if (!(feature instanceof EReference) || feature.isDerived() || !feature.isChangeable()) {
            return null;
        }
        EObject holder = setting.getEObject();
        Resource holderResource = holder.eResource();
        if (feature.isMany()) {
            // Found without resolving, so other proxies in the list stay as they are.
            InternalEList<?> list = (InternalEList<?>) holder.eGet(feature, false);
            for (int i = list.basicIndexOf(target); i >= 0; i = list.basicIndexOf(target)) {
                list.remove(i);
            }
        } else {
            holder.eUnset(feature);
        }
        return new Invalidation.ClearedReference(holder, (EReference) feature, target, holderResource);
    }

    /** Finds the references to given objects without resolving a proxy or loading a resource. */
    private static final class Usages extends EcoreUtil.UsageCrossReferencer {
        private static final long serialVersionUID = 1L;

        Usages(Collection<?> holders) {
            super(holders);
        }

        @Override
        protected boolean resolve() {
            return false;
        }

        Map<EObject, Collection<EStructuralFeature.Setting>> usagesOf(Collection<?> targets) {
            return findAllUsage(targets);
        }
    }

    private static <T> Set<T> identitySet(Collection<? extends T> elements) {
        Set<T> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(elements);
        return set;
    }

    private static <T> Set<T> identitySetOf(T element) {
        return identitySet(Collections.singletonList(element));
    }

    /** A file URI for a file of the default file system, the Path's own URI otherwise (e.g. in a jar). */
    private static URI uri(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        if (normalized.getFileSystem() == FileSystems.getDefault()) {
            return URI.createFileURI(normalized.toString());
        }
        return URI.createURI(normalized.toUri().toString());
    }

    /**
     * The resource loaded under {@code uri}, or null if there is none. Looked
     * up by hand rather than with {@link ResourceSet#getResource}, which
     * normalizes the URI with EMF's URI converter; that needs the Eclipse
     * platform, which the web build (TeaVM) does not have. The workspace
     * makes its URIs itself, so they need no normalizing.
     *
     * @throws IllegalStateException if {@code uri} is a resource of another kind
     */
    public CrmlResource resource(URI uri) {
        for (Resource resource : resourceSet.getResources()) {
            if (uri.equals(resource.getURI())) {
                if (resource instanceof CrmlResource) {
                    return (CrmlResource) resource;
                }
                throw new IllegalStateException(uri + " is already loaded as a " + resource.getClass().getName());
            }
        }
        return null;
    }

    /** The resource for {@code uri}: the one in the resource set, or a new, unloaded one. */
    private CrmlResource resourceFor(URI uri) {
        CrmlResource existing = resource(uri);
        if (existing != null) {
            return existing;
        }
        CrmlResource resource = new CrmlResource(uri);
        resourceSet.getResources().add(resource);
        return resource;
    }

    /** All CRML resources of the run, in load order. */
    public List<CrmlResource> resources() {
        List<CrmlResource> result = new ArrayList<>();
        for (Resource resource : resourceSet.getResources()) {
            if (resource instanceof CrmlResource) {
                result.add((CrmlResource) resource);
            }
        }
        return result;
    }

    // ---------------------------------------------------------------------
    // Resolution
    // ---------------------------------------------------------------------

    /**
     * Resolves the file {@code uri} and the files it depends on, directly or
     * through other files, that need it, dependencies first. Nothing else is
     * resolved, so an editor request costs the document and its
     * dependencies. The DOMs are built already: resolving binds the
     * dependencies, links, resolves operator calls, lifts and checks (see
     * {@link #resolve()}).
     *
     * @return the analysis of the file; null if no file is loaded under
     *         {@code uri}
     */
    public Analysis resolve(URI uri) {
        CrmlResource resource = resource(uri);
        if (resource == null) {
            return null;
        }
        if (resource.needsResolving()) {
            Set<CrmlResource> wanted = identitySet(index.dependencies(resource));
            wanted.add(resource);
            List<CrmlResource> pending = new ArrayList<>();
            for (CrmlResource candidate : resources()) {
                if (wanted.contains(candidate) && candidate.needsResolving()) {
                    pending.add(candidate);
                }
            }
            install(pipeline.resolve(pending, index));
        }
        return resource.getAnalysis();
    }

    /**
     * Resolves every loaded file that is not resolved yet, with or without a
     * DOM. Resolved files are skipped, so a library shared by several models
     * is resolved once.
     *
     * <ol>
     * <li>the dependencies of every root are bound to the roots of their
     *     names, before any root is linked;</li>
     * <li>the roots are ordered dependencies first, so a model is linked after
     *     the libraries it uses (cycles are cut, load order breaks ties);</li>
     * <li>per root, in that order: links, operator calls and lifting;</li>
     * <li>every file is checked: the problems of its dependencies and the
     *     findings of the CRML rules, unresolved references included. This is
     *     {@link #validate(CrmlResource)} without EMF's own constraints, which
     *     the web build cannot run.</li>
     * </ol>
     *
     * <p>What each file got is installed as its {@link Analysis}, so it is in
     * its {@link CrmlResource#getDiagnostics()}. A stage that fails reports
     * its problems as diagnostics (no exception), and the next stages still
     * run ("load as much as possible").
     *
     * @return the analyses made, dependencies first
     */
    public List<Analysis> resolve() {
        List<CrmlResource> pending = new ArrayList<>();
        for (CrmlResource resource : resources()) {
            if (resource.needsResolving()) {
                pending.add(resource);
            }
        }
        List<Analysis> analyses = pipeline.resolve(pending, index);
        install(analyses);
        return analyses;
    }

    private static void install(List<Analysis> analyses) {
        for (Analysis analysis : analyses) {
            analysis.resource().install(analysis);
        }
    }

    // ---------------------------------------------------------------------
    // Validation
    // ---------------------------------------------------------------------

    /**
     * Validates {@code root}. For the root of a {@link CrmlResource}, as
     * {@link #validate(CrmlResource)}; for any other object, the diagnostics
     * of its resource (if any) and the CRML validation rules, nothing stored.
     */
    public Diagnostic validate(EObject root) {
        Resource resource = root.eResource();
        if (resource instanceof CrmlResource && ((CrmlResource) resource).getRoot() == root) {
            return validate((CrmlResource) resource);
        }
        BasicDiagnostic result = new BasicDiagnostic(CRMLValidator.DIAGNOSTIC_SOURCE, 0,
            "Validation of " + root, new Object[] { root });
        if (resource instanceof CrmlResource) {
            addAll(result, ((CrmlResource) resource).getDiagnostics());
        }
        result.add(CRMLValidator.validate(root));
        return result;
    }

    /**
     * Validates one resource, resolving it first if it needs it, and installs
     * a new {@link Analysis} in it whose findings replace those of the last
     * resolution or validation (see {@link CrmlResource#getDiagnostics()}):
     * <ul>
     * <li>the problems of its dependencies (missing, broken, ambiguous,
     *     cyclic, a library depending on a model), read from the header, so
     *     also for a file that has no DOM. The errors of the dependencies
     *     themselves are not included; they are reported when the dependency
     *     is validated;</li>
     * <li>if it has a root, the CRML validation rules, unresolved references
     *     included. Each finding is placed where the object it is about was
     *     built from (see {@link SourcePosition}), or at 0:0 if it has no
     *     position.</li>
     * </ul>
     * Resolution records the same findings, except those of EMF's own
     * constraints (multiplicities, unresolved proxies, dangling references),
     * which only this method checks. So it is needed after changing a DOM in
     * code, or to check those constraints.
     *
     * @return everything the resource reports: the diagnostics of loading and
     *         of the stages, each wrapped with itself as its data, the
     *         dependency problems likewise, then the result of the rules as
     *         EMF reports it
     */
    public Diagnostic validate(CrmlResource resource) {
        if (resource.needsResolving() && resource(resource.getURI()) == resource) {
            resolve(resource.getURI());
        }
        BasicDiagnostic result = new BasicDiagnostic(CRMLValidator.DIAGNOSTIC_SOURCE, 0,
            "Validation of " + resource.getURI(), new Object[] { resource });
        Analysis analysis = resource.getAnalysis();
        addAll(result, resource.loadingDiagnostics());
        if (analysis != null) {
            addAll(result, analysis.reported());
        }
        List<CrmlDiagnostic> findings = new ArrayList<>(Pipeline.dependencyProblems(resource, index));
        addAll(result, findings);
        EObject root = resource.getRoot();
        if (root != null) {
            Diagnostic rules = CRMLValidator.validate(root);
            result.add(rules);
            Pipeline.locate(rules, resource, findings);
        }
        // Not resolved only if a test pipeline stopped early: then there is no analysis to replace.
        if (analysis != null) {
            resource.install(analysis.withFindings(findings));
        }
        return result;
    }

    /** Adds each of {@code source} to {@code target}, wrapped with itself (and its cause, if any) as its data. */
    private static void addAll(BasicDiagnostic target, List<CrmlDiagnostic> source) {
        for (CrmlDiagnostic diagnostic : source) {
            Throwable cause = diagnostic.getCause();
            Object[] data = cause == null ? new Object[] { diagnostic } : new Object[] { diagnostic, cause };
            int severity = diagnostic.getSeverity() == CrmlDiagnostic.Severity.ERROR ? Diagnostic.ERROR
                : diagnostic.getSeverity() == CrmlDiagnostic.Severity.WARNING ? Diagnostic.WARNING : Diagnostic.INFO;
            target.add(new BasicDiagnostic(severity, CRMLValidator.DIAGNOSTIC_SOURCE, 0, diagnostic.toString(), data));
        }
    }
}
