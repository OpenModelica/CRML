package org.openmodelica.crml.model.base;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.eclipse.emf.common.util.EList;
import org.eclipse.emf.ecore.InternalEObject;
import org.eclipse.emf.ecore.util.EcoreEList;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.TypeParameter;

/**
 * The implementation of the {@link Type} operations of {@code crml.xcore}
 * that are more than a line, which call these methods.
 */
public final class TypeSupport {

    /** The SI unit of a type, a string ({@code SIUnit = "Pa"}). */
    public static final String SI_UNIT = "SIUnit";
    /** The unit of the values of a type, a string ({@code userUnit = "bar"}). */
    public static final String USER_UNIT = "userUnit";
    /** Conversion rate to SI units, a number: SI value = rate * u + offset. */
    public static final String RATE = "rate";
    /** Offset of the conversion to SI units, a number. */
    public static final String OFFSET = "offset";
    /** Value in user units, a number. */
    public static final String U = "u";

    /** The parameters whose value is a string. */
    public static final Set<String> STRING_PARAMETERS =
        Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(SI_UNIT, USER_UNIT)));
    /** The parameters whose value is a number. */
    public static final Set<String> NUMBER_PARAMETERS =
        Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(RATE, OFFSET, U)));

    private TypeSupport() {
    }

    /** True if {@code name} is one of the parameters a type can have. */
    public static boolean isParameter(String name) {
        return STRING_PARAMETERS.contains(name) || NUMBER_PARAMETERS.contains(name);
    }

    /** See {@link Type#getParameter(String)}: the type's own parameter of that name. */
    public static TypeParameter parameter(Type type, String name) {
        for (TypeParameter parameter : type.getParameters()) {
            if (Objects.equals(name, parameter.getName())) {
                return parameter;
            }
        }
        return null;
    }

    /**
     * See {@link Type#findParameter(String)}: the type's own parameter of that
     * name, else the nearest one of its ancestors.
     */
    public static TypeParameter findParameter(Type type, String name) {
        TypeParameter own = parameter(type, name);
        if (own != null) {
            return own;
        }
        for (Type ancestor : ancestors(type)) {
            TypeParameter inherited = parameter(ancestor, name);
            if (inherited != null) {
                return inherited;
            }
        }
        return null;
    }

    /**
     * {@link Type#getAncestors()}: the parents that are types, nearest
     * first, stopping at a parent that is not a type, at a missing one, or
     * before a type repeats (a cycle, which the validator reports). An
     * unmodifiable list of the {@code ancestors} feature of {@code type}, as
     * EMF expects of a derived reference.
     */
    public static EList<Type> ancestors(Type type) {
        Set<Type> seen = new LinkedHashSet<>();
        seen.add(type);
        List<Type> result = new ArrayList<>();
        Object parent = type.getParent();
        while (parent instanceof Type && seen.add((Type) parent)) {
            result.add((Type) parent);
            parent = ((Type) parent).getParent();
        }
        return new EcoreEList.UnmodifiableEList<>((InternalEObject) type, CRMLPackage.Literals.TYPE__ANCESTORS,
            result.size(), result.toArray());
    }

    /**
     * The name an alias stands for, without the brackets around it:
     * {@code bar} for {@code [bar]}, and also for {@code bar}, {@code [bar}
     * and {@code bar]}, whose missing brackets the validator reports.
     *
     * @param alias an alias as written in the source; may be null
     * @return the name, or null if {@code alias} is null
     */
    public static String aliasName(String alias) {
        if (alias == null) {
            return null;
        }
        String name = alias.trim();
        if (name.startsWith("[")) {
            name = name.substring(1);
        }
        if (name.endsWith("]")) {
            name = name.substring(0, name.length() - 1);
        }
        return name.trim();
    }
}
