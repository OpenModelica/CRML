package org.openmodelica.crml.compiler.crmlcv2.templates;

import org.openmodelica.crml.compiler.crmlcv2.Diagnostic;
import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.model.metamodel.Set;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.modelica.metamodel.ClassDefinition;
import org.openmodelica.crml.modelica.metamodel.ComponentDeclaration;
import org.openmodelica.crml.modelica.metamodel.Expression;
import org.openmodelica.crml.modelica.metamodel.Reference;
import org.openmodelica.crml.modelica.metamodel.Variability;
import org.openmodelica.crml.modelica.build.Modelica;

/**
 * A CRML {@code Variable} becomes one Modelica component declaration, with the
 * variable's definition as its binding where it has one.
 *
 * <p>This is the declaration boundary: if the definition cannot be translated,
 * the whole declaration is dropped - an expression hole cannot produce valid
 * Modelica - and the gap is recorded once, naming this variable.
 */
public final class VariableTransformer implements Modelica {

    private final Transformer transformer;

    public VariableTransformer(Transformer transformer) {
        this.transformer = transformer;
    }

    public void transform(TransformationContext ctx, Variable variable) {
        Reference<ClassDefinition> declaredType = transformer.types().resolve(ctx, variable.getDomain());

        Expression binding = null;
        if (variable.getDefinition() != null && !ValueTransformer.isDeclarationOnly(variable.getDefinition())) {
            try {
                binding = transformer.values().transform(ctx, variable.getDefinition());
            } catch (CRMLCompilerException.UnsupportedConstruct e) {
                Diagnostic cause = e.diagnostic();
                ctx.reportWithPlaceholder(cause.withMessage("variable '" + variable.getName() + "' was dropped: " + cause.message(),
                    cause.crmlSource() == null ? variable : cause.crmlSource()));
                return;
            }
        }

        ComponentDeclaration declaration = component(declaredType, variable.getName(), binding);
        if (Boolean.TRUE.equals(variable.getConstant())) {
            declaration.setVariability(Variability.CONSTANT);
        }
        if (isArray(variable)) {
            Integer size = arraySize(variable);
            if (size == null) {
                ctx.reportWithPlaceholder(Diagnostics.notYetImplemented("Variable.CollectionSize",
                    "variable '" + variable.getName() + "' was dropped: it is a set whose size cannot be "
                    + "worked out before the model runs, and a Modelica array needs one", variable));
                return;
            }
            // The element type is the declared domain, already set from the
            // declaration above: "Boolean {} S" is an array of Boolean4.
            declaration.getArrayDimensions().add(dimension(integer(size)));
        }
        ctx.declare(declaration, variable);
    }

    /**
     * True when the variable becomes a Modelica array: a set by its declared
     * type ("Boolean {} S is not { a, b }"), or a variable defined by a set
     * literal. The latter includes "Periods P3 is { P1, P2, Pn }", which the
     * object model does not count as a collection (it builds one Periods).
     */
    private static boolean isArray(Variable variable) {
        return Boolean.TRUE.equals(variable.getCollection()) || variable.getDefinition() instanceof Set<?>;
    }

    /**
     * The number of elements of the array, or null when it is not known before
     * the model runs, for example for an external set.
     */
    private static Integer arraySize(Variable variable) {
        Value definition = variable.getDefinition();
        if (definition instanceof Set<?>) {
            return SetTransformer.sizeOf((Set<?>) definition);
        }
        return definition == null ? null : definition.inferSize();
    }

    /**
     * True when the variable has no value bound to it, so a class containing it
     * cannot be instantiated on its own.
     */
    public static boolean isUnbound(Variable variable) {
        return variable.getDefinition() == null
            || ValueTransformer.isDeclarationOnly(variable.getDefinition());
    }
}
