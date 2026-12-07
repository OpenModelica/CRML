package org.openmodelica.crml.language.dom.util;

public class ScopeResolutionOptions {
    public final ResolutionStrategy strategy;

    public ScopeResolutionOptions(){
        this(ResolutionStrategy.DEFAULT);
    }

    
    public ScopeResolutionOptions(ResolutionStrategy strategy){
        this.strategy = strategy;
    }

    public enum ResolutionStrategy {
        DEFAULT,
        CONSTRUCTOR_BINDING,
        /** A member segment of a path: {@link org.openmodelica.crml.language.scope.MemberAccessScopeStrategy}. */
        MEMBER_ACCESS
    }
    
}
