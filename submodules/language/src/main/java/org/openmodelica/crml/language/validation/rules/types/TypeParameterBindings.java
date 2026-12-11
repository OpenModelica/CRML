package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.eclipse.emf.ecore.EObject;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.BinaryOperator;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.ConstantValue;
import org.openmodelica.crml.model.metamodel.TimeValue;
import org.openmodelica.crml.model.metamodel.TypeParameter;
import org.openmodelica.crml.model.metamodel.UnaryOperator;
import org.openmodelica.crml.model.metamodel.Value;

/**
 * The value of a type parameter is made of constants and built-in operators
 * only, so that it is known before the model runs: no variables, no calls of
 * user operators, no constructors, no {@code time}.
 *
 * <pre>
 * type Celsius is Temperature (offset = -273.15, rate = 1);  // valid
 * type Hour is Time (rate = 60 * 60);                       // valid
 * type T is Time (rate = r);                                // error: a variable
 * </pre>
 */
// TODO: evaluate the value (constant folding), so that rules such as
// RateNotZero can check rate = 1 - 1, and code generation can use the number.
public class TypeParameterBindings extends ValidationRule<TypeParameter> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 7;

    public TypeParameterBindings() {
        super(TypeParameter.class, CODE);
    }

    @Override
    public boolean check(TypeParameter parameter, DiagnosticChain diagnostics, Map<Object, Object> context) {
        Value offending = firstNotAllowed(parameter.getValue());
        if (offending == null) {
            return true;
        }
        return error(diagnostics, "The value of parameter " + parameter.getName()
            + " can only use constants and built-in operators, not " + describe(offending) + ".",
            offending, null);
    }

    /** The first part of {@code value}, outermost first, that is not allowed; null if all are. */
    static Value firstNotAllowed(Value value) {
        if (value == null) {
            return null;
        }
        if (value instanceof TimeValue) {
            return value;
        }
        if (value instanceof ConstantValue) {
            return null;
        }
        if (value instanceof UnaryOperator) {
            return firstNotAllowed(((UnaryOperator) value).getValue());
        }
        if (value instanceof BinaryOperator) {
            Value left = firstNotAllowed(((BinaryOperator) value).getLhs());
            return left != null ? left : firstNotAllowed(((BinaryOperator) value).getRhs());
        }
        return value;
    }

    private static String describe(EObject value) {
        if (value instanceof TimeValue) {
            return "time";
        }
        String kind = value.eClass().getName();
        switch (kind) {
            case "VariableReference": return "a variable";
            case "ComputedValue": return "a call of a user operator";
            case "SequenceValue":
            case "SequenceKeyword": return "a call of a user operator";
            case "ConstructorValue": return "a constructor";
            case "UnitCast": return "a value with a unit";
            default: return "a " + kind;
        }
    }
}
