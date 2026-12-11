package org.openmodelica.crml.language.scope;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.openmodelica.crml.model.base.PathSupport;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.NamedEntity;

/**
 * The lookup for a member segment of a path ({@code .pumps} in
 * {@code sys.pumps.nocav}): the members of the class that the previous
 * segment is declared to be, inherited ones included (static typing). Whether
 * the previous segment is a set does not matter: the members of a set of
 * {@code C} are the members of {@code C}.
 *
 * <p>There is no upward walk and no self-reference. Empty while the previous
 * segment or its type is not linked yet, so the linker retries later, and if
 * its type is not a class, which the validation reports. See
 * {@code PATH_ACCESS_SPEC.md}, section 7.4.
 */
public class MemberAccessScopeStrategy implements ScopeStrategy {

    @Override
    public List<ScopeEntry> entries(EObject context) {
        Class cls = ownerClass(context);
        if (cls == null) {
            return Collections.emptyList();
        }
        List<ScopeEntry> result = new ArrayList<>();
        for (NamedEntity member : cls.getMembers()) {
            result.add(ScopeEntry.of(member, cls));
        }
        return result;
    }

    /** The class whose members {@code context}, a member segment, is looked up in; null if none. */
    public static Class ownerClass(EObject context) {
        if (!(context instanceof MemberSegment)) {
            return null;
        }
        return PathSupport.classOf(((MemberSegment) context).getOwnerVariable());
    }
}
