package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Type;

/**
 * A partial type has no alias: it has no user unit, so no value can be
 * written in it.
 *
 * <pre>
 * partial type Pressure is Quantity (SIUnit = "Pa");            // valid
 * partial type Pressure is Quantity (SIUnit = "Pa") alias [Pa]; // error
 * </pre>
 */
public class PartialTypeAlias extends ValidationRule<Type> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 11;

    public PartialTypeAlias() {
        super(Type.class, CODE);
    }

    @Override
    public boolean check(Type type, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (!Boolean.TRUE.equals(type.getPartial()) || type.getAlias() == null) {
            return true;
        }
        return error(diagnostics, "Type " + type.getName() + " is partial and cannot have an alias.",
            type, CRMLPackage.Literals.TYPE__ALIAS);
    }
}
