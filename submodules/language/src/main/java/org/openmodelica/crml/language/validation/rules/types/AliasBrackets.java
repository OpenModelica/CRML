package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.UnitCast;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * An alias is written in square brackets: after {@code alias} in a type,
 * after a value, and after {@code is external}. The grammar takes the
 * brackets as optional, so that a missing one is reported here, by name.
 *
 * <pre>
 * type PressureBar is Pressure (...) alias [bar];  // valid
 * Pressure P2 is 3 [bar];                          // valid
 * Pressure P2 is 3 bar;                            // error: '[' and ']' missing
 * </pre>
 */
public class AliasBrackets extends ValidationRule<EObject> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 12;

    public AliasBrackets() {
        super(EObject.class, CODE);
    }

    @Override
    public boolean appliesTo(EObject object) {
        return object instanceof Type || object instanceof UnitCast || object instanceof Variable;
    }

    @Override
    public boolean check(EObject object, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (object instanceof Type) {
            return check(((Type) object).getAlias(), object, CRMLPackage.Literals.TYPE__ALIAS, diagnostics);
        }
        if (object instanceof UnitCast) {
            return check(((UnitCast) object).getAlias(), object, CRMLPackage.Literals.UNIT_CAST__ALIAS, diagnostics);
        }
        return check(((Variable) object).getExternalAlias(), object, CRMLPackage.Literals.VARIABLE__EXTERNAL_ALIAS,
            diagnostics);
    }

    private boolean check(String alias, EObject object, EStructuralFeature feature, DiagnosticChain diagnostics) {
        if (alias == null) {
            return true;
        }
        String written = alias.trim();
        boolean open = written.startsWith("[");
        boolean close = written.endsWith("]");
        if (open && close) {
            return true;
        }
        String missing = !open && !close ? "'[' and ']' are" : !open ? "'[' is" : "']' is";
        return error(diagnostics, "The alias " + written + " must be written in square brackets: " + missing + " missing.",
            object, feature);
    }
}
