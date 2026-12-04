package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Type;

/**
 * Every type has an SI unit: its own {@code SIUnit}, or that of a type it is
 * based on. So a type based directly on {@code Quantity} gives one.
 *
 * <pre>
 * partial type Pressure is Quantity (SIUnit = "Pa");  // valid
 * type PressureBar is Pressure (userUnit = "bar");    // valid, Pa from Pressure
 * type T is Quantity (userUnit = "bar");              // error
 * </pre>
 *
 * <p>Not checked for a type based on a class, which {@link TypeParent}
 * reports. A type whose parent is not found is reported here too, since its
 * parent cannot give the SI unit.
 */
public class RootTypeHasSIUnit extends ValidationRule<Type> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 9;

    public RootTypeHasSIUnit() {
        super(Type.class, CODE);
    }

    @Override
    public boolean check(Type type, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (type.getParent() != null && !(type.getParent() instanceof Type)) {
            return true;
        }
        if (type.findParameter(TypeSupport.SI_UNIT) != null) {
            return true;
        }
        return error(diagnostics, "Type " + type.getName() + " has no " + TypeSupport.SI_UNIT
            + ": neither it nor a type it is based on gives one.",
            type, CRMLPackage.Literals.TYPE__PARAMETERS);
    }
}
