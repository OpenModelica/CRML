package org.openmodelica.crml.language.workspace;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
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
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.util.InternalEList;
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
 * All CRML files of one run (one CLI invocation, one test case, one editor
 * workspace) in one {@link ResourceSet}, one {@link CrmlResource} per file.
 * A library is loaded once per workspace, however many models use it.
 *
 * <pre>{@code
 * CrmlWorkspace ws = new CrmlWorkspace(Collections.singletonList(libraryDir));
 * ws.loadLibraryPath();
 * CrmlResource model = ws.load(modelFile);
 * ws.resolve();
 * Diagnostic d = ws.validate(model);
 * }</pre>
 *
 * <p>Wraps a plain {@link ResourceSetImpl} instead of extending it. The
 * per-run state other code needs (the {@link RootIndex}) is attached to the
 * resource set as an adapter.
 */
public class CrmlWorkspace {

    private final ResourceSet resourceSet = new ResourceSetImpl();
    private final RootIndex index = new RootIndex();
    private final List<Path> libraryPath;
    private int inlineCount;

    /**
     * @param libraryPath folders searched for libraries; every {@code .crml}
     *        file in them is loaded by {@link #loadLibraryPath()}
     */
    public CrmlWorkspace(List<Path> libraryPath) {
        this.libraryPath = Collections.unmodifiableList(new ArrayList<>(libraryPath));
        resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap()
            .put(CrmlResourceFactory.EXTENSION, new CrmlResourceFactory());
        resourceSet.eAdapters().add(index);
    }

    public CrmlWorkspace() {
        this(Collections.<Path>emptyList());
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
     * Loads one file: parses it and builds its DOM, without linking. Loading
     * the same file twice returns the same resource. The file is read as
     * CRML whatever its extension. Its diagnostics name it by {@code file}
     * as given, its URI is absolute.
     *
     * @throws IOException if the file cannot be read
     */
    public CrmlResource load(Path file) throws IOException {
        CrmlResource resource = resourceFor(uri(file));
        if (!resource.isLoaded()) {
            // Diagnostics name the file as the caller did, e.g. relative to
            // the working directory on the command line.
            resource.setLocation(file.toString());
            // Read through the Path, not the URI: the file may be in a jar
            // (test resources), which EMF's URI converter cannot open.
            try (InputStream in = Files.newInputStream(file)) {
                resource.load(in, null);
            } catch (IOException e) {
                resourceSet.getResources().remove(resource);
                throw e;
            }
            index.add(resource);
            // A name declared by a new file can bind a dependency that was missing.
            invalidate(linkedDependents(declaredNames(resource), identitySetOf(resource)), null, new Changes());
        }
        index.add(resource);
        return resource;
    }

    /**
     * Loads CRML text that is not read from a file, e.g. an editor buffer or
     * a test model; see {@link #reload(URI, String)}.
     *
     * @param uri identifies the text in diagnostics; it is not read
     */
    public CrmlResource load(URI uri, String content) {
        return reload(uri, content).resource();
    }

    /**
     * Loads CRML text that is not read from a file, replacing what was loaded
     * under {@code uri} before, and invalidates what depended on it:
     *
     * <ol>
     * <li>The files that depend, directly or through other files, on the name
     *     the file declared are affected. Dependencies are read from the
     *     headers, so files whose DOM could not be built count too.</li>
     * <li>References into what goes away, held outside the affected files
     *     (e.g. by a model built in code), are removed
     *     ({@link Invalidation#cleared()}). What goes away is the old content
     *     of the file, and the expressions of the affected files. Other
     *     proxies are left alone.</li>
     * <li>Each affected file is {@linkplain Invalidation#unlinked() unlinked}:
     *     its declarations stay, its expressions are built again from the
     *     source and its references are linked again by name. A file whose
     *     expressions cannot all be built again is
     *     {@linkplain Invalidation#rebuilt() rebuilt} instead: unloaded and
     *     built again from its parse tree, so its declarations are new objects
     *     too, and references into them are removed as well.</li>
     * <li>The file is unloaded and loaded from {@code content}.</li>
     * <li>The same is done for the files that depend on the name the file
     *     declares now, if it changed: a dependency that was missing or
     *     ambiguous may bind now, or the other way round.</li>
     * </ol>
     *
     * The affected files are resolved again by the next {@link #resolve()},
     * after the file. Afterwards no reference into the old content is left,
     * not even as a proxy.
     *
     * @param uri identifies the text in diagnostics; it is not read
     */
    public Invalidation reload(URI uri, String content) {
        CrmlResource resource = resourceFor(uri);
        Changes changes = new Changes();
        if (resource.isLoaded()) {
            invalidate(linkedDependents(declaredNames(resource), identitySetOf(resource)), resource, changes);
        }
        try {
            resource.load(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), null);
        } catch (IOException e) {
            // Not expected when reading from memory.
            throw new UncheckedIOException(e);
        }
        index.add(resource);
        Set<CrmlResource> done = identitySetOf(resource);
        done.addAll(changes.rebuilt);
        done.addAll(changes.unlinked);
        invalidate(linkedDependents(declaredNames(resource), done), null, changes);
        return changes.result(resource);
    }

    /**
     * Loads CRML text under a fresh {@code inline:} URI, see
     * {@link #load(URI, String)}.
     */
    public CrmlResource load(String content) {
        return load(URI.createURI("inline:/text" + (++inlineCount) + "." + CrmlResourceFactory.EXTENSION), content);
    }

    // ---------------------------------------------------------------------
    // Invalidation
    // ---------------------------------------------------------------------

    /** What an invalidation did so far. */
    private static final class Changes {
        final List<CrmlResource> rebuilt = new ArrayList<>();
        final List<CrmlResource> unlinked = new ArrayList<>();
        final List<Invalidation.ClearedReference> cleared = new ArrayList<>();

        Invalidation result(CrmlResource resource) {
            // A holder in an affected file is linked again, not left without its reference.
            Set<Resource> affected = identitySet(rebuilt);
            affected.addAll(unlinked);
            List<Invalidation.ClearedReference> outside = new ArrayList<>(cleared);
            outside.removeIf(reference -> affected.contains(reference.holderResource()));
            return new Invalidation(resource, rebuilt, unlinked, outside);
        }
    }

    /**
     * Unlinks {@code dependents}, or rebuilds those that cannot be unlinked,
     * and unloads {@code unloading} (a file about to be loaded again) if not
     * null, after removing the references into what goes away that are held
     * elsewhere. Adds to {@code changes}.
     */
    private void invalidate(List<CrmlResource> dependents, CrmlResource unloading, Changes changes) {
        List<CrmlResource> unlinkable = new ArrayList<>();
        List<CrmlResource> notUnlinkable = new ArrayList<>();
        for (CrmlResource dependent : dependents) {
            (dependent.canUnlink() ? unlinkable : notUnlinkable).add(dependent);
        }
        Set<CrmlResource> unloaded = identitySet(notUnlinkable);
        if (unloading != null) {
            unloaded.add(unloading);
        }
        List<EObject> replaced = new ArrayList<>();
        for (CrmlResource dependent : unlinkable) {
            replaced.addAll(CrmlResource.topLevelValues(dependent.getRoot()));
        }
        if (unloaded.isEmpty() && replaced.isEmpty()) {
            return;
        }
        changes.cleared.addAll(clearReferencesInto(unloaded, replaced));
        if (unloading != null) {
            index.remove(unloading);
            unloading.unload();
        }
        for (CrmlResource dependent : unlinkable) {
            try {
                dependent.unlink();
                changes.unlinked.add(dependent);
            } catch (RuntimeException e) {
                // Partly unlinked: start over from the parse tree.
                changes.cleared.addAll(clearReferencesInto(identitySetOf(dependent), Collections.emptyList()));
                dependent.rebuild();
                changes.rebuilt.add(dependent);
            }
        }
        for (CrmlResource dependent : notUnlinkable) {
            dependent.rebuild();
            changes.rebuilt.add(dependent);
        }
    }

    /**
     * The files that depend on one of {@code names}, directly or through other
     * files, read from their headers, and that are linked: resolved, or with a
     * dependency bound. A file that was never linked refers to nothing and has
     * nothing to undo. {@code excluded} are left out, but followed.
     */
    private List<CrmlResource> linkedDependents(Set<String> names, Set<CrmlResource> excluded) {
        Set<String> reached = new HashSet<>(names);
        Set<CrmlResource> dependents = identitySet(Collections.<CrmlResource>emptyList());
        boolean grew = true;
        while (grew) {
            grew = false;
            for (CrmlResource resource : resources()) {
                RootHeader header = resource.getHeader();
                if (header == null || dependents.contains(resource)
                        || header.dependencies().stream().noneMatch(d -> reached.contains(d.name()))) {
                    continue;
                }
                dependents.add(resource);
                reached.add(header.name());
                grew = true;
            }
        }
        List<CrmlResource> linked = new ArrayList<>();
        for (CrmlResource resource : dependents) {
            if (!excluded.contains(resource) && linked(resource)) {
                linked.add(resource);
            }
        }
        return linked;
    }

    /** True if {@code resource} was resolved or has a dependency bound, i.e. may refer into other files. */
    private static boolean linked(CrmlResource resource) {
        if (resource.getRoot() == null) {
            return false;
        }
        if (!resource.needsResolving()) {
            return true;
        }
        // The size, not the elements: they may be unloaded already, and are not resolved.
        return resource.getRoot() instanceof Library && !((Library) resource.getRoot()).getSuperlibs().isEmpty();
    }

    /** The name {@code resource} declares, if its header could be read. */
    private static Set<String> declaredNames(CrmlResource resource) {
        RootHeader header = resource.getHeader();
        return header == null || header.name() == null
            ? new HashSet<>() : new HashSet<>(Collections.singleton(header.name()));
    }

    /**
     * Removes every reference that objects outside {@code unloading} hold to
     * objects inside it, or inside the {@code replaced} subtrees. Run before
     * unloading and replacing, so the targets are still real
     * objects and no proxy is resolved; proxies the holders have to anything
     * else are not touched. Derived references are computed, so they are
     * left alone.
     */
    private List<Invalidation.ClearedReference> clearReferencesInto(Set<CrmlResource> unloading,
            Collection<EObject> replaced) {
        Set<EObject> targets = identitySet(Collections.<EObject>emptyList());
        for (CrmlResource resource : unloading) {
            for (TreeIterator<EObject> it = resource.getAllContents(); it.hasNext();) {
                targets.add(it.next());
            }
        }
        for (EObject value : replaced) {
            targets.add(value);
            for (TreeIterator<EObject> it = value.eAllContents(); it.hasNext();) {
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
     * The resource for {@code uri}: the one in the resource set, or a new,
     * unloaded one. Looked up by hand rather than with
     * {@link ResourceSet#getResource}, which normalizes the URI with EMF's URI
     * converter; that needs the Eclipse platform, which the web build (TeaVM)
     * does not have. The workspace makes its URIs itself, so they need no
     * normalizing.
     */
    private CrmlResource resourceFor(URI uri) {
        Resource existing = null;
        for (Resource resource : resourceSet.getResources()) {
            if (uri.equals(resource.getURI())) {
                existing = resource;
                break;
            }
        }
        if (existing instanceof CrmlResource) {
            return (CrmlResource) existing;
        }
        if (existing != null) {
            throw new IllegalStateException(uri + " is already loaded as a " + existing.getClass().getName());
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

    /**
     * Resolves every resource that has a DOM, complete or partial, but is not
     * resolved yet. Resolved resources are skipped, so a library shared by
     * several models is resolved once.
     *
     * <ol>
     * <li>{@link #bind}: the dependencies of every root are bound to the roots
     *     of their names, before any root is linked;</li>
     * <li>the roots are ordered dependencies first, so a model is linked after
     *     the libraries it uses (cycles are cut, load order breaks ties);</li>
     * <li>per root, in that order: {@link #link}, {@link #operatorParser},
     *     {@link #resolveOperatorCalls} and {@link #lift};</li>
     * <li>every root of the first steps is checked: the problems of its
     *     dependencies and the findings of the CRML rules, unresolved
     *     references included, are recorded in its
     *     {@link CrmlResource#getDiagnostics()}. This is
     *     {@link #validate(CrmlResource)} without EMF's own constraints, which
     *     the web build cannot run.</li>
     * </ol>
     *
     * <p>A stage that fails reports its problems as diagnostics of the
     * resource (no exception), and the next stages still run ("load as much
     * as possible").
     */
    public void resolve() {
        List<CrmlResource> bound = new ArrayList<>();
        for (CrmlResource resource : resources()) {
            if (resource.needsResolving() && bind(resource) != null) {
                bound.add(resource);
            }
        }
        List<CrmlResource> ordered = dependenciesFirst(bound);
        for (CrmlResource resource : ordered) {
            resolve(resource);
        }
        // After all of them: a rule may look into the resources a file depends on.
        for (CrmlResource resource : ordered) {
            recordFindings(resource);
        }
    }

    /**
     * Stage 0: sets the {@code superlibs} of the root to the roots its
     * dependency names (in the source map) are declared by, in order. A name
     * is bound if exactly one file declares it and it has a DOM, even a
     * partial one: a dependent then gets what of it could be built. Other
     * names are left out, and a root named twice is added once. Reporting
     * problems, a broken dependency included, is left to validation. A root
     * built in code (no source map) keeps its {@code superlibs}.
     *
     * @return what the stage did; null stops the resolution of {@code resource}
     */
    BindResult bind(CrmlResource resource) {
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
    private static List<Library> dependencies(CrmlResource resource) {
        return resource.getRoot() instanceof Library
            ? ((Library) resource.getRoot()).getSuperlibs() : Collections.<Library>emptyList();
    }

    /**
     * {@code resources} ordered so that each comes after the resources its
     * bound dependencies are in: depth first over the dependencies, in load
     * order; a cycle is cut where it closes.
     */
    private static List<CrmlResource> dependenciesFirst(List<CrmlResource> resources) {
        Set<CrmlResource> wanted = new HashSet<>(resources);
        Set<CrmlResource> visited = new HashSet<>();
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
        for (Library library : dependencies(resource)) {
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
     * Runs the stages on one resource. A stage method that returns null stops
     * here and leaves the resource {@link CrmlResource.State#BUILT built}, so
     * a subclass in a test can stop after a given stage. A later
     * {@link #resolve()} then runs all stages again.
     */
    private void resolve(CrmlResource resource) {
        if (link(resource) == null) {
            return;
        }
        MixfixParser parser = null;
        try {
            parser = operatorParser(resource);
        } catch (RuntimeException | StackOverflowError e) {
            report(resource, CrmlDiagnostic.of(Kind.OPERATOR_CALL, e, resource.location()), new ArrayList<>());
        }
        if (resolveOperatorCalls(resource, parser) == null) {
            return;
        }
        if (lift(resource) == null) {
            return;
        }
        resource.markResolved();
    }

    /**
     * Stage 1: resolves the references queued while building the DOM, then
     * the unit aliases ({@code 3 [bar]}) to their types (see
     * {@link UnitBuilder#linkAll}). A reference or alias left unresolved is
     * not reported here but by validation ({@code ReferenceNames},
     * {@code AliasResolution}), which {@link #resolve()} runs at the end; the
     * stage result lists the unresolved references. Only a failure of the
     * stage itself is reported.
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
            report(resource, CrmlDiagnostic.of(Kind.LINKING, e, resource.location()), diagnostics);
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
            report(resource, CrmlDiagnostic.of(Kind.OPERATOR_CALL, e, resource.location()), diagnostics);
        }
        if (resource.getSourceMap() != null) {
            // The replacements forget the Sequences they replace; this also
            // drops the calls a failed stage built but never put in the DOM.
            resource.getSourceMap().prune();
        }
        for (CrmlDiagnostic error : resource.getVisitor().takeErrors()) {
            report(resource, error, diagnostics);
        }
        List<Sequence> unresolved = sequences(resource.getRoot());
        if (completed && parser != null) {
            for (Sequence call : unresolved) {
                if (!parser.isAmbiguous(call)) {
                    report(resource, resource.getVisitor().diagnosticAt(call, Kind.OPERATOR_CALL,
                        "Unresolved operator call " + MixfixParser.describe(call)
                        + ": no operator in scope matches it", null), diagnostics);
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
            report(resource, CrmlDiagnostic.of(Kind.LIFTING, e, resource.location()), diagnostics);
        }
        return new LiftResult(linked, diagnostics);
    }

    /** Reports {@code diagnostic} on {@code resource} (see {@link CrmlResource#report}) and adds it to {@code stage}. */
    private static void report(CrmlResource resource, CrmlDiagnostic diagnostic, List<CrmlDiagnostic> stage) {
        resource.report(diagnostic);
        stage.add(diagnostic);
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
     * Validates one resource and records the findings in it, replacing those
     * of its last validation (see {@link CrmlResource#getDiagnostics()}):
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
     * {@link #resolve()} records the same findings for every resource it
     * resolved, except those of EMF's own constraints (multiplicities,
     * unresolved proxies, dangling references), which only this method
     * checks. So it is needed after changing a DOM in code, or to check those
     * constraints.
     *
     * @return everything the resource reports: the diagnostics of loading and
     *         of the stages, each wrapped with itself as its data, the
     *         dependency problems likewise, then the result of the rules as
     *         EMF reports it
     */
    public Diagnostic validate(CrmlResource resource) {
        BasicDiagnostic result = new BasicDiagnostic(CRMLValidator.DIAGNOSTIC_SOURCE, 0,
            "Validation of " + resource.getURI(), new Object[] { resource });
        addAll(result, resource.reported());
        List<CrmlDiagnostic> findings = new ArrayList<>(dependencyProblems(resource));
        addAll(result, findings);
        EObject root = resource.getRoot();
        if (root != null) {
            Diagnostic rules = CRMLValidator.validate(root);
            result.add(rules);
            locate(rules, resource, findings);
        }
        resource.setFindings(findings);
        return result;
    }

    /**
     * Records in {@code resource} the problems of its dependencies and what
     * the CRML rules find, as {@link #validate(CrmlResource)} does but without
     * EMF's own constraints (see {@link RuleRunner}).
     */
    private void recordFindings(CrmlResource resource) {
        List<CrmlDiagnostic> findings = new ArrayList<>(dependencyProblems(resource));
        EObject root = resource.getRoot();
        if (root != null) {
            locate(RuleRunner.check(root), resource, findings);
        }
        resource.setFindings(findings);
    }

    /**
     * Adds a {@link CrmlDiagnostic} to {@code found} for each finding of
     * {@code diagnostic} (its leaves that are not OK), at the position of the
     * object it is about, 0:0 if that has none.
     */
    private static void locate(Diagnostic diagnostic, CrmlResource resource, List<CrmlDiagnostic> found) {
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
    private List<CrmlDiagnostic> dependencyProblems(CrmlResource resource) {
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
            if (reaches(name, header.name(), new HashSet<String>())) {
                problems.add(problem(resource, dependency, Kind.DEPENDENCY_CYCLE,
                    header.name() + " depends on itself through " + name));
            }
        }
        return problems;
    }

    /** True if the root named {@code from}, or one it depends on, depends on {@code target}. */
    private boolean reaches(String from, String target, Set<String> visited) {
        if (from.equals(target)) {
            return true;
        }
        if (!visited.add(from)) {
            return false;
        }
        RootIndex.Lookup lookup = index.lookup(from);
        if (lookup.resources().size() != 1 || lookup.resources().get(0).getHeader() == null) {
            return false;
        }
        for (RootHeader.DependencyName dependency : lookup.resources().get(0).getHeader().dependencies()) {
            if (reaches(dependency.name(), target, visited)) {
                return true;
            }
        }
        return false;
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
