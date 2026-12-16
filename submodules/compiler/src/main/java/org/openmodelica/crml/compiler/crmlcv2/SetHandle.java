package org.openmodelica.crml.compiler.crmlcv2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.emf.ecore.util.EcoreUtil;
import org.openmodelica.crml.compiler.crmlcv2.util.ModelicaTypes;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.modelica.metamodel.BinaryOperatorKind;
import org.openmodelica.crml.modelica.metamodel.ClassDefinition;
import org.openmodelica.crml.modelica.metamodel.ComponentReference;
import org.openmodelica.crml.modelica.metamodel.Expression;
import org.openmodelica.crml.modelica.metamodel.Reference;
import org.openmodelica.crml.modelica.build.Modelica;

/**
 * What the generator knows about a collection in the generated Modelica: its
 * size, its elements, which of its slots currently hold a real element, and the
 * type of an element.
 *
 * <p>A collection is a fixed-size buffer, because Modelica array sizes are
 * fixed. A slot is <em>active</em> when it holds a real element; an inactive
 * slot is there, but whatever is computed from it must be ignored. A plain
 * array is always fully active.
 *
 * <p>Every accessor returns a new tree on each call, so a result can be put
 * anywhere in the Modelica object model without stealing it from another place.
 *
 * <p><b>Temporary design, to be reworked.</b> The four kinds are factory
 * methods over one class on purpose, to keep this small until the lifting
 * generator has been evaluated. Open for that evaluation: whether the kinds
 * should be subclasses, whether attribute projection ({@link #projected}, {@code set.attr.element})
 * fits as a decorator on {@link #element}, and whether {@link #size()} can
 * always be {@code size(values(), 1)}.
 */
public final class SetHandle implements Modelica {

    private enum Kind {
        ARRAY,
        PERIODS,
        LIFTED,
        PROJECTED
    }

    private static final String PERIOD_FIELD = "period";
    private static final String COUNTER_FIELD = "counter";

    private final Kind kind;
    /** The array, the CRMLPeriods record, or the values of a lifted result. */
    private final ComponentReference base;
    private final ComponentReference mask;
    private final ComponentReference size;
    private final Reference<ClassDefinition> elementType;
    private final BuiltinType elementBuiltin;
    /** The members taken of each element of a projected array, in order; empty for the other kinds. */
    private final List<String> members;

    private SetHandle(Kind kind, ComponentReference base, ComponentReference mask, ComponentReference size,
            Reference<ClassDefinition> elementType, BuiltinType elementBuiltin) {
        this(kind, base, mask, size, elementType, elementBuiltin, Collections.<String>emptyList());
    }

    private SetHandle(Kind kind, ComponentReference base, ComponentReference mask, ComponentReference size,
            Reference<ClassDefinition> elementType, BuiltinType elementBuiltin, List<String> members) {
        this.kind = kind;
        this.base = base;
        this.mask = mask;
        this.size = size;
        this.elementType = elementType;
        this.elementBuiltin = elementBuiltin;
        this.members = members;
    }

    /**
     * A plain array: {@code size(a, 1)}, {@code a[k]}, always active.
     *
     * @param elementBuiltin the CRML type of an element, or null if unknown
     */
    public static SetHandle array(ComponentReference array, Reference<ClassDefinition> elementType,
            BuiltinType elementBuiltin) {
        return new SetHandle(Kind.ARRAY, array, null, null, elementType, elementBuiltin);
    }

    /**
     * A {@code CRMLPeriods} record: {@code size(P.period, 1)},
     * {@code P.period[k]}, active while {@code k <= P.counter}.
     *
     * <p>This assumes a library contract: {@code CRMLPeriods} has a buffer
     * {@code CRMLPeriod period[...]} and an {@code Integer counter}, the number
     * of periods opened so far, with entries {@code 1..counter} valid.
     * {@code CRMLPeriods_build} in {@code libraries/modelica/CRMLtoModelica.mo}
     * fills them (see LIFTING_SPEC.md, section 7.1).
     */
    public static SetHandle periods(ComponentReference periods) {
        return new SetHandle(Kind.PERIODS, periods, null, null, null, BuiltinType.PERIOD);
    }

    /**
     * The result of a lifted application: {@code size} slots, {@code values[k]},
     * active where {@code mask[k]}.
     *
     * @param elementBuiltin the CRML type of a result, or null if unknown
     */
    public static SetHandle lifted(ComponentReference values, ComponentReference mask, ComponentReference size,
            Reference<ClassDefinition> elementType, BuiltinType elementBuiltin) {
        return new SetHandle(Kind.LIFTED, values, mask, size, elementType, elementBuiltin);
    }

    /**
     * A member of every element of an array of objects: {@code size(a, 1)},
     * {@code a[k].m1.m2}, always active. The whole array of values is
     * {@code a.m1.m2}, which Modelica allows on an array of components. This
     * is the path {@code a.m1.m2} of CRML with {@code a} a set of objects
     * (PATH_ACCESS_SPEC.md, section 5): the member must be subscripted
     * through the array, {@code a[k].m1}, never {@code a.m1[k]}.
     *
     * @param array the array of objects
     * @param members the members taken of each element, at least one
     * @param elementType the Modelica type of the last member
     * @param elementBuiltin the CRML type of the last member, or null if unknown
     */
    public static SetHandle projected(ComponentReference array, List<String> members,
            Reference<ClassDefinition> elementType, BuiltinType elementBuiltin) {
        if (members.isEmpty()) {
            throw new IllegalArgumentException("a projection takes at least one member");
        }
        return new SetHandle(Kind.PROJECTED, array, null, null, elementType, elementBuiltin,
            Collections.unmodifiableList(new ArrayList<String>(members)));
    }

    /** The number of slots. */
    public Expression size() {
        switch (kind) {
            case PERIODS:
                return call(this.<ClassDefinition>builtinRef("size"), member(base, PERIOD_FIELD), integer(1));
            case LIFTED:
                return EcoreUtil.copy(size);
            default:
                return call(this.<ClassDefinition>builtinRef("size"), EcoreUtil.copy(base), integer(1));
        }
    }

    /** The element in slot {@code k}; {@code k} becomes part of the result. */
    public Expression element(Expression k) {
        return kind == Kind.PERIODS ? subscripted(member(base, PERIOD_FIELD), k) : project(subscripted(base, k));
    }

    /**
     * Whether slot {@code k} holds a real element, as a Modelica Boolean, or
     * null if every slot always does. {@code k} becomes part of the result.
     */
    public Expression active(Expression k) {
        switch (kind) {
            case PERIODS:
                return binary(BinaryOperatorKind.LE, k, member(base, COUNTER_FIELD));
            case LIFTED:
                return subscripted(mask, k);
            default:
                return null;
        }
    }

    /** The whole array of elements. */
    public Expression values() {
        return kind == Kind.PERIODS ? member(base, PERIOD_FIELD) : project(EcoreUtil.copy(base));
    }

    /** {@code reference} followed by the {@link #members} of a projection; unchanged for the other kinds. */
    private ComponentReference project(ComponentReference reference) {
        ComponentReference result = reference;
        for (String name : members) {
            result = member(result, name);
        }
        return result;
    }

    /** The whole array of {@link #active} flags, or null if there is no such array. */
    public Expression mask() {
        return mask == null ? null : EcoreUtil.copy(mask);
    }

    /**
     * True if an inactive slot already holds {@code Boolean4.undefined}, the
     * identity of the Boolean4 operators, so a fold over {@link #element} can
     * ignore {@link #active}: the Boolean or Requirement result of a lifted
     * application.
     */
    public boolean inactiveIsUndefined() {
        return kind == Kind.LIFTED
            && (elementBuiltin == BuiltinType.BOOLEAN || elementBuiltin == BuiltinType.REQUIREMENT);
    }

    /** The Modelica type of an element. */
    public Reference<ClassDefinition> elementType() {
        if (kind == Kind.PERIODS) {
            return this.<ClassDefinition>libraryRef(ModelicaTypes.name(BuiltinType.PERIOD));
        }
        return EcoreUtil.copy(elementType);
    }

    /** The CRML type of an element, or null if unknown. */
    public BuiltinType elementBuiltin() {
        return elementBuiltin;
    }
}
