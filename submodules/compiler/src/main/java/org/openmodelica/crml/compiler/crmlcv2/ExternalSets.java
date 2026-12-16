package org.openmodelica.crml.compiler.crmlcv2;

import org.openmodelica.crml.model.metamodel.Variable;

/**
 * The naming of external sets, shared by the translation and the externals
 * file so that they cannot disagree.
 *
 * <p>An external set ({@code Pump {} pumps is external;}) is filled from
 * outside the requirement model: by the set binding of a verification
 * configuration, for example the bindings editor of OMEdit. Its number of
 * elements is a parameter and each element an array element:
 *
 * <pre>
 * parameter Integer pumps_n(min = 0) = 0 "Number of elements of external set pumps";
 * Pump pumps[pumps_n];
 * </pre>
 *
 * <p>The size parameter is always {@code <name>_n}: OMEdit reads it as
 * {@code sizeParameter} from the externals file, falls back to that name when
 * it is missing, and sets it with a modifier ({@code M req(pumps_n = 3)}).
 * It is never renamed to avoid a clash; a clash is reported instead.
 */
public final class ExternalSets {

    private ExternalSets() {
    }

    /** True if {@code variable} is declared as an external set. */
    public static boolean isExternalSet(Variable variable) {
        return variable != null && Boolean.TRUE.equals(variable.getExternal())
            && Boolean.TRUE.equals(variable.getCollection());
    }

    /** The name of the size parameter of the external set {@code variable}. */
    public static String sizeParameterName(Variable variable) {
        return variable.getName() + "_n";
    }

    /** The description string of the size parameter of {@code variable}. */
    public static String sizeParameterComment(Variable variable) {
        return "Number of elements of external set " + variable.getName();
    }
}
