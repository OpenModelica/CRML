package org.openmodelica.crml.model.base.typing;

import java.util.Objects;

import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.StringConstant;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.TypeParameter;

/**
 * The unit of a CRML value: the user-defined {@link Type} its number is
 * expressed in, or {@link #UNKNOWN}.
 *
 * <p>This is the computed unit, next to the computed {@link ValueType} and
 * size of a value. It is immutable and not an EMF object, so it can be
 * returned, stored and compared freely; it refers to the {@link Type} it
 * stands for.
 */
public final class Unit {

    /**
     * The unit of a value whose unit cannot be inferred: a value without a
     * unit, an incomplete or inconsistent expression, or one whose rules are
     * not implemented yet. Telling these apart is the validator's job.
     */
    // TODO: tell "no unit" (a plain number) apart from "unknown" once
    // arithmetic on units is inferred.
    public static final Unit UNKNOWN = new Unit(null);

    private final Type type;

    private Unit(Type type) {
        this.type = type;
    }

    /** The unit of the given type, or {@link #UNKNOWN} if it is null. */
    public static Unit of(Type type) {
        return type == null ? UNKNOWN : new Unit(type);
    }

    public boolean isUnknown() {
        return type == null;
    }

    /** The type the value is expressed in, null if unknown. */
    public Type getType() {
        return type;
    }

    /**
     * The SI unit, from the {@code SIUnit} parameter of the type or the
     * nearest of its ancestors, without the quotes; null if unknown, or if
     * no type declares it as a string.
     */
    public String getSIUnit() {
        if (type == null) {
            return null;
        }
        TypeParameter parameter = type.findParameter(TypeSupport.SI_UNIT);
        if (parameter == null || !(parameter.getValue() instanceof StringConstant)) {
            return null;
        }
        return ((StringConstant) parameter.getValue()).getRawString();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Unit && Objects.equals(type, ((Unit) other).type);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(type);
    }

    /** The name of the type, or {@code unknown}. */
    @Override
    public String toString() {
        return type == null ? "unknown" : String.valueOf(type.getName());
    }
}
