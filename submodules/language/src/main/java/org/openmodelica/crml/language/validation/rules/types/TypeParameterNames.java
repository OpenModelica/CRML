package org.openmodelica.crml.language.validation.rules.types;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.TypeParameter;

/**
 * The parameters of a type are {@code SIUnit}, {@code userUnit}, {@code rate},
 * {@code offset} and {@code u}, each given at most once. The grammar takes
 * any name, so that these are not keywords elsewhere.
 *
 * <pre>
 * type PressureBar is Pressure (userUnit = "bar", rate = 1.e5);  // valid
 * type T is Pressure (unit = "bar");                             // error: unknown parameter
 * type T is Pressure (rate = 1, rate = 2);                       // error: given twice
 * </pre>
 */
public class TypeParameterNames extends ValidationRule<Type> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 5;

    public TypeParameterNames() {
        super(Type.class, CODE);
    }

    @Override
    public boolean check(Type type, DiagnosticChain diagnostics, Map<Object, Object> context) {
        boolean valid = true;
        Set<String> seen = new HashSet<>();
        for (TypeParameter parameter : type.getParameters()) {
            String name = parameter.getName();
            if (!TypeSupport.isParameter(name)) {
                valid &= error(diagnostics, "Type " + type.getName() + " has no parameter " + name
                    + "; the parameters are " + String.join(", ", TypeSupport.STRING_PARAMETERS) + ", "
                    + String.join(", ", TypeSupport.NUMBER_PARAMETERS) + ".",
                    parameter, CRMLPackage.Literals.NAMED_ENTITY__NAME);
            } else if (!seen.add(name)) {
                valid &= error(diagnostics, "Parameter " + name + " of type " + type.getName() + " is given more than once.",
                    parameter, CRMLPackage.Literals.NAMED_ENTITY__NAME);
            }
        }
        return valid;
    }
}
