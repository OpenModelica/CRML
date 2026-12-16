package org.openmodelica.crml.language.validation.rules;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.scope.BuiltIns;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.language.workspace.SourceMap;
import org.openmodelica.crml.model.base.PathSupport;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.BuiltinTypeReference;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.NamedEntity;
import org.openmodelica.crml.model.metamodel.PathElement;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;

/**
 * Only objects have members: a member segment of a path must follow a segment
 * whose declared type is a class.
 *
 * <pre>
 * class Pump is { Real temp is external; };
 * Pump p;
 * Real t is p.temp;      // valid
 * Real u is p.temp.x;    // error at x: 'p.temp' is a Real, not an object
 * </pre>
 *
 * <p>Reported at the first such segment only. Nothing is reported when the
 * previous segment is not linked (the name lookup reported it, see
 * {@link ReferenceNames}), or when its type names a class that is not linked
 * (the type reference is reported). See {@code PATH_ACCESS_SPEC.md}, section
 * 10.
 */
public class MemberSegmentOwner extends ValidationRule<MemberSegment> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 19;

    public MemberSegmentOwner() {
        super(MemberSegment.class, CODE);
    }

    @Override
    public boolean check(MemberSegment segment, DiagnosticChain diagnostics, Map<Object, Object> context) {
        Variable owner = segment.getOwnerVariable();
        if (owner == null || PathSupport.classOf(owner) != null) {
            return true;
        }
        String type = describe(owner.getDomain());
        if (type == null) {
            return true;
        }
        return error(diagnostics, "'" + memberName(segment) + "' cannot be accessed: '"
            + pathBefore(segment) + "' is " + type + ", not an object", segment,
            CRMLPackage.Literals.MEMBER_SEGMENT__MEMBER);
    }

    /**
     * The type as a phrase ({@code a Real}, {@code of type Pressure}); null if
     * it is missing, or names a class or a type that is not linked, which is
     * reported where the type is written.
     */
    private static String describe(TypeReference type) {
        if (type instanceof BuiltinTypeReference) {
            BuiltinType builtin = ((BuiltinTypeReference) type).getBuiltinType();
            for (Map.Entry<String, BuiltinType> entry : BuiltIns.TYPES.entrySet()) {
                if (entry.getValue() == builtin) {
                    return "a " + entry.getKey();
                }
            }
            return "a " + builtin;
        }
        if (type instanceof UserTypereference) {
            Object domain = ((UserTypereference) type).getDomain();
            if (domain instanceof NamedEntity) {
                return "of type " + ((NamedEntity) domain).getName();
            }
        }
        return null;
    }

    /** The member's name as written, else the linked member's name. */
    private static String memberName(MemberSegment segment) {
        String written = SourceMap.nameOf(segment, CRMLPackage.Literals.MEMBER_SEGMENT__MEMBER);
        if (written != null) {
            return written;
        }
        return segment.getMember() == null ? "?" : segment.getMember().getName();
    }

    /** The path up to the segment before {@code segment}, e.g. {@code sys.main.temp}. */
    private static String pathBefore(MemberSegment segment) {
        StringBuilder text = new StringBuilder();
        VariableReference reference = PathSupport.reference(segment);
        if (reference == null) {
            return "?";
        }
        text.append(name(reference.getVariable()));
        for (PathElement element = reference.getNext(); element != null && element != segment;
                element = ((MemberSegment) element).getNext()) {
            text.append('.').append(name(((MemberSegment) element).getMember()));
        }
        return text.toString();
    }

    private static String name(Variable variable) {
        return variable == null ? "?" : variable.getName();
    }
}
