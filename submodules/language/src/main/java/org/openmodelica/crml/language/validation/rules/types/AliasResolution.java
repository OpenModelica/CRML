package org.openmodelica.crml.language.validation.rules.types;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.UnitCast;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * An alias names exactly one type among the types of the library or model
 * it is in and of its dependencies: a unit written after a value or after
 * {@code is external} names a type that declares it, and no two of these
 * types declare the same alias.
 *
 * <pre>
 * type PressureBar is Pressure (...) alias [bar];
 * Pressure P2 is 3 [bar];   // valid
 * Pressure P7 is 3 [K];     // error: no type has the alias K
 * type Bar2 is Pressure (...) alias [bar];   // error: bar is already the alias of PressureBar
 * </pre>
 *
 * <p>The aliases are resolved after linking, by {@code UnitBuilder.linkAll};
 * this rule reports those it left unresolved.
 */
public class AliasResolution extends ValidationRule<EObject> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 13;

    public AliasResolution() {
        super(EObject.class, CODE);
    }

    @Override
    public boolean appliesTo(EObject object) {
        return object instanceof Type || object instanceof UnitCast || object instanceof Variable;
    }

    @Override
    public boolean check(EObject object, DiagnosticChain diagnostics, Map<Object, Object> context) {
        if (object instanceof Type) {
            return checkDeclaration((Type) object, diagnostics);
        }
        if (object instanceof UnitCast) {
            UnitCast cast = (UnitCast) object;
            return checkUse(cast.getAlias(), cast.getUnit(), cast, CRMLPackage.Literals.UNIT_CAST__ALIAS, diagnostics);
        }
        Variable variable = (Variable) object;
        return checkUse(variable.getExternalAlias(), variable.getExternalUnit(), variable,
            CRMLPackage.Literals.VARIABLE__EXTERNAL_ALIAS, diagnostics);
    }

    private boolean checkUse(String alias, Type resolved, EObject object, EStructuralFeature feature,
            DiagnosticChain diagnostics) {
        String name = TypeSupport.aliasName(alias);
        if (resolved != null || name == null || name.isEmpty()) {
            return true;
        }
        List<Type> matching = declaring(visibleTypes(object), name);
        if (matching.isEmpty()) {
            return error(diagnostics, "No type has the alias " + name + ".", object, feature);
        }
        return error(diagnostics, "The alias " + name + " is ambiguous: it is the alias of " + names(matching) + ".",
            object, feature);
    }

    private boolean checkDeclaration(Type type, DiagnosticChain diagnostics) {
        String name = TypeSupport.aliasName(type.getAlias());
        if (name == null || name.isEmpty()) {
            return true;
        }
        List<Type> others = declaring(visibleTypes(type), name);
        others.remove(type);
        if (others.isEmpty()) {
            return true;
        }
        return error(diagnostics, "The alias " + name + " of type " + type.getName() + " is also the alias of "
            + names(others) + ".", type, CRMLPackage.Literals.TYPE__ALIAS);
    }

    /** The types of the library or model {@code object} is in, then those of its dependencies. */
    private static List<Type> visibleTypes(EObject object) {
        EObject root = EcoreUtil.getRootContainer(object);
        return root instanceof Library ? ((Library) root).getAllTypes() : new ArrayList<>();
    }

    private static List<Type> declaring(List<Type> types, String name) {
        List<Type> found = new ArrayList<>();
        for (Type type : types) {
            if (name.equals(TypeSupport.aliasName(type.getAlias()))) {
                found.add(type);
            }
        }
        return found;
    }

    private static String names(List<Type> types) {
        List<String> names = new ArrayList<>();
        for (Type type : types) {
            names.add(type.getName());
        }
        return String.join(", ", names);
    }
}
