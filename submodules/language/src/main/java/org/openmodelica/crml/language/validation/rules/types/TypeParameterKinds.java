package org.openmodelica.crml.language.validation.rules.types;

import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.scope.BuiltIns;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.base.typing.ValueType;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.TypeParameter;

/**
 * {@code SIUnit} and {@code userUnit} are strings; {@code rate}, {@code offset}
 * and {@code u} are numbers.
 *
 * <pre>
 * type T is Pressure (userUnit = "bar", rate = 1.e5);  // valid
 * type T is Pressure (userUnit = 3);                   // error: a string is expected
 * type T is Pressure (rate = "fast");                  // error: a number is expected
 * </pre>
 *
 * <p>A value whose type cannot be inferred is left to the other rules: it is
 * either not allowed ({@link TypeParameterBindings}) or incomplete.
 */
public class TypeParameterKinds extends ValidationRule<TypeParameter> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 6;

    public TypeParameterKinds() {
        super(TypeParameter.class, CODE);
    }

    @Override
    public boolean check(TypeParameter parameter, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (parameter.getValue() == null) {
            return true;
        }
        ValueType type = parameter.getValue().getInferredType();
        if (type.isUnknown()) {
            return true;
        }
        String name = parameter.getName();
        if (TypeSupport.STRING_PARAMETERS.contains(name) && !type.isSingle(BuiltinType.STRING)) {
            return error(diagnostics, "Parameter " + name + " is a String, not " + spelling(type) + ".",
                parameter, CRMLPackage.Literals.TYPE_PARAMETER__VALUE);
        }
        if (TypeSupport.NUMBER_PARAMETERS.contains(name)
                && !type.isSingle(BuiltinType.INTEGER) && !type.isSingle(BuiltinType.REAL)) {
            return error(diagnostics, "Parameter " + name + " is a number, not " + spelling(type) + ".",
                parameter, CRMLPackage.Literals.TYPE_PARAMETER__VALUE);
        }
        return true;
    }

    /** The type as written in CRML: {@code Integer}, {@code set of Integer}. */
    private static String spelling(ValueType type) {
        BuiltinType builtin = type.getBuiltinType();
        if (builtin == null) {
            return type.toString();
        }
        for (Map.Entry<String, BuiltinType> entry : BuiltIns.TYPES.entrySet()) {
            if (entry.getValue() == builtin) {
                return type.isSet() ? "set of " + entry.getKey() : entry.getKey();
            }
        }
        return type.toString();
    }
}
