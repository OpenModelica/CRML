package org.openmodelica.crml.compiler.crmlcv2.templates;

import java.util.ArrayList;
import java.util.List;

import org.openmodelica.crml.compiler.crmlcv2.Diagnostic;
import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.Set;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.modelica.metamodel.ArrayConstructor;
import org.openmodelica.crml.modelica.metamodel.ClassDefinition;
import org.openmodelica.crml.modelica.metamodel.ComponentDeclaration;
import org.openmodelica.crml.modelica.metamodel.Expression;
import org.openmodelica.crml.modelica.metamodel.Reference;
import org.openmodelica.crml.modelica.build.Modelica;

/**
 * A CRML set becomes a Modelica array.
 *
 * <p>The aggregators ({@code and S}, {@code or S}) do not use the library's
 * {@code CRMLtoModelica.Blocks.setAnd}: they fold over the array in the
 * generated model (BinaryOperatorTransformer), with the same Boolean4 result.
 */
public final class SetTransformer implements Modelica {

    private final Transformer transformer;

    public SetTransformer(Transformer transformer) {
        this.transformer = transformer;
    }

    /** The {@code {a, b, c}} literal for a set used as a value. */
    public ArrayConstructor literal(TransformationContext ctx, Set<?> set) {
        List<Expression> elements = new ArrayList<Expression>();
        for (Object element : set.getElements()) {
            if (!(element instanceof Value)) {
                throw CRMLCompilerException.unsupported(Diagnostics.error("Set",
                    "a set element is not a value: " + element, set));
            }
            elements.add(transformer.values().transform(ctx, (Value) element));
        }
        return array(elements);
    }

    /**
     * The Modelica type of a set's elements, or null when it cannot be worked
     * out.
     *
     * <p>A Modelica array is typed by its element, but a CRML set carries no
     * element type: {@code Set.domain} is never populated by the DOM builders,
     * and the declaring variable's domain names the set's own CRML type, which
     * is not the same thing - "Periods P3 is { P1, P2, Pn }" declares a set of
     * Periods, and it is Period that the array elements are. So the element type
     * comes from the elements themselves.
     */
    public Reference<ClassDefinition> elementType(Set<?> set) {
        for (Object element : set.getElements()) {
            if (element instanceof Value) {
                BuiltinType elementType = ((Value) element).getInferredType().getBuiltinType();
                if (elementType != null) {
                    return transformer.types().builtinReference(elementType);
                }
            }
        }
        return null;
    }

    /** A set declared on the model itself, rather than used as a value. */
    public void declare(TransformationContext ctx, Set<?> set) {
        Reference<ClassDefinition> elementType = elementType(set);
        if (elementType == null) {
            elementType = transformer.types().resolve(ctx, set.getDomain());
        }

        ArrayConstructor elements;
        try {
            elements = literal(ctx, set);
        } catch (CRMLCompilerException.UnsupportedConstruct e) {
            Diagnostic cause = e.diagnostic();
            ctx.reportWithPlaceholder(cause.withMessage("set '" + set.getName() + "' was dropped: " + cause.message(),
                    cause.crmlSource() == null ? set : cause.crmlSource()));
            return;
        }

        ComponentDeclaration component = component(elementType, set.getName());
        component.getArrayDimensions().add(dimension(integer(elements.getElements().size())));
        component.setBinding(elements);
        ctx.declare(component, set);
    }

    /** The array dimension a variable needs when its definition is a set. */
    public static int sizeOf(Set<?> set) {
        return set.getElements().size();
    }
}
