package org.openmodelica.crml.language.dom.util;

import org.eclipse.emf.common.util.EList;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.openmodelica.crml.language.dom.util.ScopeResolutionOptions.ResolutionStrategy;
import org.openmodelica.crml.language.scope.ConstructorBindingScopeStrategy;
import org.openmodelica.crml.language.scope.MemberAccessScopeStrategy;
import org.openmodelica.crml.language.scope.Resolution;
import org.openmodelica.crml.language.scope.ScopeStrategy;
import org.openmodelica.crml.language.scope.Scopes;

/**
 * Links a reference of the DOM: resolves the name with {@link Scopes} and,
 * if it denotes exactly one declaration, sets the reference to it.
 */
public class ScopeResolver {
    private final Scopes scopes;
    private final ScopeStrategy constructorBinding = new ConstructorBindingScopeStrategy();
    private final ScopeStrategy memberAccess = new MemberAccessScopeStrategy();

    public ScopeResolver() {
        this(new Scopes());
    }

    public ScopeResolver(Scopes scopes) {
        this.scopes = scopes;
    }

    /**
     * Resolves {@code id} for {@code host.feature} and sets the reference if
     * it was {@link Resolution#found() found}; a many-valued reference gets
     * the declaration added.
     *
     * @return the resolution, whether found or not
     */
    @SuppressWarnings("unchecked")
    public Resolution link(EObject host, EStructuralFeature feature, String id, ScopeResolutionOptions options) {
        Resolution resolution = resolve(host, feature, id, options);
        if (resolution.found()) {
            if (feature.isMany()) {
                ((EList<EObject>) host.eGet(feature)).add(resolution.target());
            } else {
                host.eSet(feature, resolution.target());
            }
        }
        return resolution;
    }

    /**
     * What {@code id} denotes for {@code host.feature}, looked up as
     * {@link #link} does, without setting anything.
     */
    public Resolution resolve(EObject host, EStructuralFeature feature, String id, ScopeResolutionOptions options) {
        return scopes.resolve(host, (EReference) feature, id, strategy(options));
    }

    private ScopeStrategy strategy(ScopeResolutionOptions options) {
        if (options != null && options.strategy == ResolutionStrategy.CONSTRUCTOR_BINDING) {
            return constructorBinding;
        }
        if (options != null && options.strategy == ResolutionStrategy.MEMBER_ACCESS) {
            return memberAccess;
        }
        return scopes.upward();
    }
}
