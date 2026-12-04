package org.openmodelica.crml.language.workspace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.resource.Resource;

/**
 * What loading a file changed beyond the file itself: see
 * {@link CrmlWorkspace#reload(org.eclipse.emf.common.util.URI, String)}.
 *
 * <p>A file is affected if it depends, directly or through other files, on
 * a name the loaded file declares now or declared before. Affected files are
 * unlinked (or, if that is not possible, rebuilt) and resolved again by the
 * next {@link CrmlWorkspace#resolve()}. Objects outside the affected files
 * that referred to objects that no longer exist, e.g. a model built in code,
 * lose those references.
 */
public final class Invalidation {

    /** A reference that was removed because its target was unloaded. */
    public static final class ClearedReference {
        private final EObject holder;
        private final EReference reference;
        private final EObject target;
        private final Resource holderResource;

        ClearedReference(EObject holder, EReference reference, EObject target, Resource holderResource) {
            this.holder = holder;
            this.reference = reference;
            this.target = target;
            this.holderResource = holderResource;
        }

        /** The resource the holder was in when the reference was cleared. */
        Resource holderResource() { return holderResource; }

        /** The object that held the reference. */
        public EObject holder() { return holder; }

        /** The reference; for a many-valued one, only {@link #target} was removed from it. */
        public EReference reference() { return reference; }

        /** The unloaded object it referred to; a proxy now. */
        public EObject target() { return target; }

        @Override
        public String toString() {
            return holder.eClass().getName() + "." + reference.getName() + " -> " + target.eClass().getName();
        }
    }

    private final CrmlResource resource;
    private final List<CrmlResource> rebuilt;
    private final List<CrmlResource> unlinked;
    private final List<ClearedReference> cleared;

    Invalidation(CrmlResource resource, List<CrmlResource> rebuilt, List<CrmlResource> unlinked,
            List<ClearedReference> cleared) {
        this.resource = resource;
        this.rebuilt = Collections.unmodifiableList(new ArrayList<>(rebuilt));
        this.unlinked = Collections.unmodifiableList(new ArrayList<>(unlinked));
        this.cleared = Collections.unmodifiableList(new ArrayList<>(cleared));
    }

    /** The loaded file. */
    public CrmlResource resource() { return resource; }

    /**
     * The files that depend on it and were unlinked in place: their
     * declarations are the same objects, their expressions were built again.
     */
    public List<CrmlResource> unlinked() { return unlinked; }

    /**
     * The files that depend on it and could not be unlinked, so they were
     * built again from their parse tree: all their objects are new.
     */
    public List<CrmlResource> rebuilt() { return rebuilt; }

    /** The references outside the affected files that were removed. */
    public List<ClearedReference> cleared() { return cleared; }
}
