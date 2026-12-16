package org.openmodelica.crml.language.dom;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;

/**
 * One applied DOM change: {@code host.feature} is now {@code newValue}.
 * Operator-call resolution produces these when it replaces a
 * {@code Sequence} with the call it spells out.
 *
 * <p>The replaced value is not kept: what is left of a replaced Sequence is
 * hollow (its operands have moved into the call) and no longer part of the
 * DOM. Its source is that of the call, see
 * {@link org.openmodelica.crml.language.workspace.SourceMap#node}.
 */
public final class DomModification {
    private final EObject host;
    private final EStructuralFeature feature;
    private final EObject newValue;

    public DomModification(EObject host, EStructuralFeature feature, EObject newValue) {
        this.host = host;
        this.feature = feature;
        this.newValue = newValue;
    }

    public EObject host() { return host; }
    public EStructuralFeature feature() { return feature; }

    /** The value after the change, e.g. the {@code ComputedValue}. */
    public EObject newValue() { return newValue; }

    @Override
    public String toString() {
        return host.eClass().getName() + "." + feature.getName() + " -> " + newValue;
    }
}
