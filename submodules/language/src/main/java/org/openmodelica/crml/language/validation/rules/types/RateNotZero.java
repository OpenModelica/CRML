package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.IntegerConstant;
import org.openmodelica.crml.model.metamodel.RealConstant;
import org.openmodelica.crml.model.metamodel.TypeParameter;
import org.openmodelica.crml.model.metamodel.Value;

/**
 * The {@code rate} of a type is not zero, since values are converted to user
 * units by dividing by it.
 *
 * <pre>
 * type T is Pressure (rate = 0);  // error
 * </pre>
 */
// TODO: only a literal zero is found; rate = 1 - 1 needs the value evaluated
// (see TypeParameterBindings).
public class RateNotZero extends ValidationRule<TypeParameter> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 10;

    public RateNotZero() {
        super(TypeParameter.class, CODE);
    }

    @Override
    public boolean check(TypeParameter parameter, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (!TypeSupport.RATE.equals(parameter.getName()) || !isLiteralZero(parameter.getValue())) {
            return true;
        }
        return error(diagnostics, "The rate of a type cannot be zero.",
            parameter, CRMLPackage.Literals.TYPE_PARAMETER__VALUE);
    }

    private static boolean isLiteralZero(Value value) {
        if (value instanceof IntegerConstant) {
            return Integer.valueOf(0).equals(((IntegerConstant) value).getValue());
        }
        if (value instanceof RealConstant) {
            Double number = ((RealConstant) value).getValue();
            return number != null && number == 0.0;
        }
        return false;
    }
}
