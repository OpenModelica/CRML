package org.openmodelica.crml.language.validation.rules.types;

import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Domain;
import org.openmodelica.crml.model.metamodel.NamedEntity;
import org.openmodelica.crml.model.metamodel.Type;

/**
 * A type is based on {@code Quantity} or on another type, never on a class,
 * and never, through its parents, on itself.
 *
 * <pre>
 * type PressureBar is Pressure (...);  // valid
 * type T is SomeClass (...);           // error: a class
 * type A is B; type B is A;            // error: each is based on itself
 * </pre>
 */
public class TypeParent extends ValidationRule<Type> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 8;

    public TypeParent() {
        super(Type.class, CODE);
    }

    @Override
    public boolean check(Type type, DiagnosticChain diagnostics, Map<Object, Object> context) {
        Domain parent = type.getParent();
        if (parent == null || parent instanceof Type) {
            if (isInCycle(type)) {
                return error(diagnostics, "Type " + type.getName() + " is based on itself.",
                    type, CRMLPackage.Literals.TYPE__PARENT);
            }
            return true;
        }
        String name = parent instanceof NamedEntity ? ((NamedEntity) parent).getName() : String.valueOf(parent);
        return error(diagnostics, "Type " + type.getName() + " can only be based on Quantity or on another type, not on "
            + parent.eClass().getName().toLowerCase() + " " + name + ".",
            type, CRMLPackage.Literals.TYPE__PARENT);
    }

    /** True if following the parents from {@code type} comes back to it. */
    private static boolean isInCycle(Type type) {
        List<Type> ancestors = type.getAncestors();
        if (ancestors.isEmpty()) {
            return false;
        }
        // getAncestors stops before a type repeats: the cycle closes where the
        // last one points back into the chain.
        return ancestors.get(ancestors.size() - 1).getParent() == type;
    }
}
