package org.openmodelica.crml.language.validation.rules;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.ConstructorValue;

/**
 * A partial class cannot be instantiated (CRML specification, objects:
 * constructors, example 1), with any form of constructor:
 *
 * <pre>
 * partial class Equipment is { String id; };
 * class Pump is { String id; } extends Equipment;
 * Equipment e is new Equipment (id is "E1");   // error
 * Equipment e (id is "E1");                     // error, the same
 * Pump p is new Pump (id is "P1");              // valid
 * </pre>
 */
public class PartialClassInstantiation extends ValidationRule<ConstructorValue> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 4;

    public PartialClassInstantiation() {
        super(ConstructorValue.class, CODE);
    }

    @Override
    public boolean check(ConstructorValue constructor, DiagnosticChain diagnostics, Map<Object, Object> context) {
        Class cls = ConstructorArguments.constructedClass(constructor);
        if (cls == null || !Boolean.TRUE.equals(cls.getPartial())) {
            return true;
        }
        return error(diagnostics, "Class " + cls.getName() + " is partial and cannot be instantiated.",
            constructor, CRMLPackage.Literals.CONSTRUCTOR_VALUE__DOMAIN);
    }
}
