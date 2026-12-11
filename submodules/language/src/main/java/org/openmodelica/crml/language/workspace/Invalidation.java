package org.openmodelica.crml.language.workspace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.resource.Resource;

/**
 * What one {@link CrmlWorkspace#put put} or
 * {@link CrmlWorkspace#remove remove} did beyond the file itself.
 *
 * <p>A file is affected if it depends, directly or through other files, on
 * a name the changed file declares now or declared before. Affected files
 * that were linked are {@linkplain #invalidated() rebuilt} from their parse
 * tree and resolved again when next asked for. Objects outside the affected
 * files that referred to objects that no longer exist, e.g. a model built in
 * code, lose those references ({@link #cleared()}).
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
    private final boolean changed;
    private final List<CrmlResource> invalidated;
    private final List<ClearedReference> cleared;

    Invalidation(CrmlResource resource, boolean changed, List<CrmlResource> invalidated,
            List<ClearedReference> cleared) {
        this.resource = resource;
        this.changed = changed;
        this.invalidated = Collections.unmodifiableList(new ArrayList<>(invalidated));
        this.cleared = Collections.unmodifiableList(new ArrayList<>(cleared));
    }

    /** What a change that changed nothing did: nothing. */
    static Invalidation unchanged(CrmlResource resource) {
        return new Invalidation(resource, false, Collections.<CrmlResource>emptyList(),
            Collections.<ClearedReference>emptyList());
    }

    /**
     * The file that was put or removed. For a {@code remove} of a URI that
     * was not loaded, null.
     */
    public CrmlResource resource() { return resource; }

    /**
     * False if nothing was done: {@code put} got the text the file already
     * had, or {@code remove} a URI that was not loaded.
     */
    public boolean changed() { return changed; }

    /**
     * The files that depend on it and were rebuilt from their parse tree:
     * all their objects are new, and they need resolving again.
     */
    public List<CrmlResource> invalidated() { return invalidated; }

    /** The references outside the affected files that were removed. */
    public List<ClearedReference> cleared() { return cleared; }
}
