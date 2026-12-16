package org.openmodelica.crml.language.workspace;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.ecore.EObject;

/**
 * The roots of a run, by declared name, and the dependencies between them.
 *
 * <p>Built from the {@link RootHeader headers}, so a file with syntax errors
 * is indexed too: looking up its name gives {@link Lookup.Status#BROKEN},
 * not {@link Lookup.Status#MISSING}, and the names it depends on count as
 * dependency edges. The edges go from a file to the <em>names</em> it
 * depends on, so a file can depend on a name no file declares yet.
 *
 * <p>Only the {@link CrmlWorkspace} adds and removes files.
 */
public class RootIndex {

    /** The result of looking up a declared name. */
    public static final class Lookup {
        public enum Status {
            /** Exactly one file declares the name and its DOM was built completely. */
            FOUND,
            /**
             * One file declares the name, but it has syntax or build errors.
             * Its DOM, if any, is partial: {@link Lookup#root()} still gives it.
             */
            BROKEN,
            /** No file declares the name. */
            MISSING,
            /** Several files declare the name. Conflict rules are a later feature. */
            DUPLICATE
        }

        private final Status status;
        private final List<CrmlResource> resources;

        Lookup(Status status, List<CrmlResource> resources) {
            this.status = status;
            this.resources = resources;
        }

        public Status status() { return status; }

        /** The resources declaring the name; empty if missing. */
        public List<CrmlResource> resources() { return resources; }

        /**
         * The root if exactly one file declares the name: complete if
         * {@link Status#FOUND}, partial or null if {@link Status#BROKEN}.
         * Null otherwise.
         */
        public EObject root() {
            return status == Status.FOUND || status == Status.BROKEN ? resources.get(0).getRoot() : null;
        }
    }

    /** The files declaring each name, in the order they were added. */
    private final Map<String, List<CrmlResource>> byName = new LinkedHashMap<>();
    /** The files whose header depends on each name, in the order they were added. */
    private final Map<String, Set<CrmlResource>> usedBy = new LinkedHashMap<>();
    /** The header each file was added with: it is gone once the file is unloaded. */
    private final Map<CrmlResource, RootHeader> added = new IdentityHashMap<>();

    /**
     * Adds a loaded resource under its declared name, and its dependency
     * edges. Does nothing without a header. Adding a resource again first
     * removes what it was added with.
     */
    void add(CrmlResource resource) {
        RootHeader header = resource.getHeader();
        if (header == null) {
            return;
        }
        if (added.containsKey(resource)) {
            remove(resource);
        }
        added.put(resource, header);
        if (header.name() != null) {
            byName.computeIfAbsent(header.name(), name -> new ArrayList<>()).add(resource);
        }
        for (RootHeader.DependencyName dependency : header.dependencies()) {
            usedBy.computeIfAbsent(dependency.name(), name -> new LinkedHashSet<>()).add(resource);
        }
    }

    /** Removes a resource and its dependency edges, e.g. before it is loaded again. */
    void remove(CrmlResource resource) {
        RootHeader header = added.remove(resource);
        if (header == null) {
            return;
        }
        if (header.name() != null) {
            removeFrom(byName, header.name(), resource);
        }
        for (RootHeader.DependencyName dependency : header.dependencies()) {
            removeFrom(usedBy, dependency.name(), resource);
        }
    }

    private static <C extends java.util.Collection<CrmlResource>> void removeFrom(Map<String, C> map, String name,
            CrmlResource resource) {
        C resources = map.get(name);
        if (resources != null) {
            resources.remove(resource);
            if (resources.isEmpty()) {
                map.remove(name);
            }
        }
    }

    /** Looks up a declared name. */
    public Lookup lookup(String name) {
        List<CrmlResource> declaring = byName.getOrDefault(name, Collections.emptyList());
        if (declaring.isEmpty()) {
            return new Lookup(Lookup.Status.MISSING, Collections.emptyList());
        }
        List<CrmlResource> copy = Collections.unmodifiableList(new ArrayList<>(declaring));
        if (declaring.size() > 1) {
            return new Lookup(Lookup.Status.DUPLICATE, copy);
        }
        CrmlResource resource = declaring.get(0);
        boolean complete = resource.getRoot() != null && resource.isComplete();
        return new Lookup(complete ? Lookup.Status.FOUND : Lookup.Status.BROKEN, copy);
    }

    /** The declared names, in the order they were first indexed. */
    public Iterable<String> names() {
        return Collections.unmodifiableSet(byName.keySet());
    }

    /**
     * The files that depend on one of {@code names}, directly or through
     * other files, nearest first. A file that depends on itself through
     * {@code names} is included.
     */
    List<CrmlResource> dependents(Set<String> names) {
        Set<CrmlResource> found = Collections.newSetFromMap(new IdentityHashMap<>());
        List<CrmlResource> ordered = new ArrayList<>();
        Set<String> reached = new HashSet<>(names);
        Deque<String> pending = new ArrayDeque<>(names);
        while (!pending.isEmpty()) {
            for (CrmlResource dependent : usedBy.getOrDefault(pending.poll(), Collections.emptySet())) {
                if (!found.add(dependent)) {
                    continue;
                }
                ordered.add(dependent);
                String name = added.get(dependent).name();
                if (name != null && reached.add(name)) {
                    pending.add(name);
                }
            }
        }
        return ordered;
    }

    /**
     * The files {@code resource} depends on, directly or through other files,
     * nearest first: for each name in a header, the file declaring it, if
     * exactly one does (the dependencies that bind). Not {@code resource}
     * itself, even in a cycle.
     */
    List<CrmlResource> dependencies(CrmlResource resource) {
        Set<CrmlResource> found = Collections.newSetFromMap(new IdentityHashMap<>());
        found.add(resource);
        List<CrmlResource> ordered = new ArrayList<>();
        Deque<CrmlResource> pending = new ArrayDeque<>();
        pending.add(resource);
        while (!pending.isEmpty()) {
            RootHeader header = added.get(pending.poll());
            if (header == null) {
                continue;
            }
            for (RootHeader.DependencyName dependency : header.dependencies()) {
                List<CrmlResource> declaring = byName.getOrDefault(dependency.name(), Collections.emptyList());
                if (declaring.size() == 1 && found.add(declaring.get(0))) {
                    ordered.add(declaring.get(0));
                    pending.add(declaring.get(0));
                }
            }
        }
        return ordered;
    }

    /**
     * True if the root named {@code from}, or one it depends on, depends on
     * {@code to}, or if they are the same name. Only names exactly one file
     * declares are followed.
     */
    boolean reaches(String from, String to) {
        Set<String> visited = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.add(from);
        while (!pending.isEmpty()) {
            String name = pending.poll();
            if (name.equals(to)) {
                return true;
            }
            if (!visited.add(name)) {
                continue;
            }
            List<CrmlResource> declaring = byName.getOrDefault(name, Collections.emptyList());
            RootHeader header = declaring.size() == 1 ? added.get(declaring.get(0)) : null;
            if (header != null) {
                for (RootHeader.DependencyName dependency : header.dependencies()) {
                    pending.add(dependency.name());
                }
            }
        }
        return false;
    }
}
