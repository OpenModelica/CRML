package org.openmodelica.crml.model.base;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.common.util.EList;
import org.eclipse.emf.ecore.InternalEObject;
import org.eclipse.emf.ecore.util.EcoreEList;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.PathElement;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;

/**
 * The derived features of paths ({@code sys.pumps.nocav}) in
 * {@code crml.xcore}, and what the scoping, the inference and the validation
 * need to know about the declarations along a path. Pure: everything is
 * computed from the stored features on every call.
 *
 * <p>A path is a {@link VariableReference}, its first segment, followed by a
 * chain of {@link MemberSegment}s linked by {@code next}. Its value is a set
 * exactly when one of its segments is declared as a set.
 * MULTISET: such a value has one entry per object reached, duplicates kept,
 * although the CRML specification says that a set has no duplicates. Open to
 * revision; see {@code submodules/language/PATH_ACCESS_SPEC.md}, section 5.4.
 *
 * <p>Until classes have a type of their own in {@code ValueType}, the class of
 * a segment comes from its declaration ({@link #classOf(Variable)}).
 */
public final class PathSupport {

    private PathSupport() {
    }

    /**
     * {@link VariableReference#getSegments()}: the member segments of the path,
     * in text order. An unmodifiable list of the {@code segments} feature of
     * {@code reference}, as EMF expects of a derived reference.
     */
    public static EList<MemberSegment> segments(VariableReference reference) {
        List<MemberSegment> result = new ArrayList<>();
        for (MemberSegment segment = reference.getNext(); segment != null; segment = segment.getNext()) {
            result.add(segment);
        }
        return new EcoreEList.UnmodifiableEList<>((InternalEObject) reference,
            CRMLPackage.Literals.VARIABLE_REFERENCE__SEGMENTS, result.size(), result.toArray());
    }

    /**
     * {@link MemberSegment#getOwnerVariable()}: the declaration of the previous
     * segment, null if it is not linked or the segment is in no path.
     */
    public static Variable ownerVariable(MemberSegment segment) {
        return variableOf(segment.getPrevious());
    }

    /**
     * The declaration an element of a path denotes: the variable of a
     * {@link VariableReference}, the member of a {@link MemberSegment}; null if
     * it is not linked, and for null.
     */
    public static Variable variableOf(PathElement element) {
        if (element instanceof VariableReference) {
            return ((VariableReference) element).getVariable();
        }
        if (element instanceof MemberSegment) {
            return ((MemberSegment) element).getMember();
        }
        return null;
    }

    /**
     * The class a variable is declared to be an object (or a set of objects)
     * of; null if its type is not a class, is not linked, and for null.
     */
    public static Class classOf(Variable variable) {
        if (variable != null && variable.getDomain() instanceof UserTypereference) {
            Object domain = ((UserTypereference) variable.getDomain()).getDomain();
            if (domain instanceof Class) {
                return (Class) domain;
            }
        }
        return null;
    }

    /**
     * The declaration of the last segment of the path: the member of the last
     * segment, or the variable for a single name; null if a link on the way is
     * not set.
     */
    public static Variable lastVariable(VariableReference reference) {
        Variable last = reference.getVariable();
        for (MemberSegment segment = reference.getNext(); segment != null; segment = segment.getNext()) {
            if (last == null) {
                return null;
            }
            last = segment.getMember();
        }
        return last;
    }

    /**
     * True if a segment of the path is declared as a set: the variable or the
     * member of any segment. Then the value of the path is a set (a multiset),
     * flat.
     */
    public static boolean setValued(VariableReference reference) {
        if (isCollection(reference.getVariable())) {
            return true;
        }
        for (MemberSegment segment = reference.getNext(); segment != null; segment = segment.getNext()) {
            if (isCollection(segment.getMember())) {
                return true;
            }
        }
        return false;
    }

    /** True if a member segment after the first segment is declared as a set. */
    public static boolean hasSetValuedMember(VariableReference reference) {
        for (MemberSegment segment = reference.getNext(); segment != null; segment = segment.getNext()) {
            if (isCollection(segment.getMember())) {
                return true;
            }
        }
        return false;
    }

    /** The {@link VariableReference} at the start of the path of {@code element}; null if there is none. */
    public static VariableReference reference(PathElement element) {
        PathElement current = element;
        while (current instanceof MemberSegment) {
            current = ((MemberSegment) current).getPrevious();
        }
        return current instanceof VariableReference ? (VariableReference) current : null;
    }

    private static boolean isCollection(Variable variable) {
        return variable != null && Boolean.TRUE.equals(variable.getCollection());
    }
}
