package org.openmodelica.crml.language.dom.builders;

import java.util.Collections;
import java.util.List;

import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.Recovery;
import org.openmodelica.crml.language.dom.util.ScopeResolutionOptions;
import org.openmodelica.crml.language.dom.util.ScopeResolutionOptions.ResolutionStrategy;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.PathElement;
import org.openmodelica.crml.model.metamodel.VariableReference;

import crml.language.grammar.crmlParser.Crml_component_referenceContext;
import crml.language.grammar.crmlParser.IdContext;

/**
 * Builds a name ({@code x}) or a path ({@code sys.pumps.nocav}): a
 * {@link VariableReference} for the first segment, followed by one
 * {@link MemberSegment} per member, in text order. The first segment is
 * linked with the default lookup, each member with
 * {@link ResolutionStrategy#MEMBER_ACCESS}. See {@code PATH_ACCESS_SPEC.md},
 * section 7.2.
 */
public class PathBuilder {
    private static final ScopeResolutionOptions MEMBER_ACCESS =
        new ScopeResolutionOptions(ResolutionStrategy.MEMBER_ACCESS);

    private final BuildContext builder;
    private final CRMLFactory factory;

    public PathBuilder(BuildContext builder) {
        this.builder = builder;
        this.factory = builder.factory();
    }

    /** A single name. */
    public VariableReference get(IdContext name) {
        return build(Collections.singletonList(name));
    }

    /** A path: a name followed by one or more members. */
    public VariableReference get(Crml_component_referenceContext path) {
        return build(path.id());
    }

    /**
     * The reference for the names, the first one required. A member name the
     * parser recovered from a syntax error ends the path at the segment before
     * it; the syntax error reports it.
     */
    private VariableReference build(List<IdContext> names) {
        VariableReference reference = factory.createVariableReference();
        builder.link(reference, CRMLPackage.Literals.VARIABLE_REFERENCE__VARIABLE,
            Recovery.required(names.get(0), "name"));

        PathElement last = reference;
        for (IdContext name : names.subList(1, names.size())) {
            if (Recovery.isMissing(name)) {
                break;
            }
            MemberSegment segment = factory.createMemberSegment();
            last.setNext(segment);
            builder.position(segment, name);
            builder.link(segment, CRMLPackage.Literals.MEMBER_SEGMENT__MEMBER, name.getText(), MEMBER_ACCESS);
            last = segment;
        }
        return reference;
    }
}
