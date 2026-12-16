package org.openmodelica.crml.compiler.crmlcv2.templates;

import org.openmodelica.crml.compiler.crmlcv2.Diagnostic;
import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.ExternalSets;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.ConstructorTransformer;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.ConstructorValue;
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
        if (ConstructorTransformer.instantiatesClass(variable.getDefinition())) {
            declareInstance(ctx, variable);
            return;
        }
        Reference<ClassDefinition> declaredType = transformer.types().resolve(ctx, variable.getDomain());
        if (ExternalSets.isExternalSet(variable)) {
            declareExternalSet(ctx, variable, declaredType);
            return;
        }

        // TODO(units): an external variable with a unit (is external [bar], see
        // Variable.getExternalUnit) is given in that unit; convert it to the declared
        // type like a UnitCast (ValueTransformer). If types map to Real (no Modelica
        // type), add the unit here: declaration.getModifications().add(mod("unit", string(...)))
        // after the declaration is built. See submodules/language/TYPES_TRACKER.md, Code generation.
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
            // The element type is the declared domain, already set from the
            // declaration above: "Boolean {} S" is an array of Boolean4.
            // When the size is not known here, the dimension is ":" and the
            // binding fixes it: the definition for an internal set, a modifier
            // from the harness (extends M(S = ...)) for an external one.
            Integer size = arraySize(variable);
            declaration.getArrayDimensions().add(dimension(size == null ? null : integer(size)));
        }
        ctx.declare(declaration, variable);
    }

    /**
     * An external set, {@code T {} s is external;}, as a size parameter and an
     * array of that size (see {@link ExternalSets}):
     *
     * <pre>
     * parameter Integer s_n(min = 0) = 0 "Number of elements of external set s";
     * T s[s_n];
     * </pre>
     *
     * The same in a model and in a class. The verification model sets
     * {@code s_n} and binds the members of {@code s[i]}.
     *
     * @param elementType the Modelica type of an element: the declared domain
     */
    void declareExternalSet(TransformationContext ctx, Variable variable, Reference<ClassDefinition> elementType) {
        String sizeName = ExternalSets.sizeParameterName(variable);
        ComponentDeclaration size = parameter(transformer.types().builtinReference(BuiltinType.INTEGER), sizeName,
            integer(0));
        size.getModifications().add(mod("min", integer(0)));
        size.setComment(ExternalSets.sizeParameterComment(variable));
        ctx.declare(size, variable);

        ComponentDeclaration set = component(elementType, variable.getName());
        set.getArrayDimensions().add(dimension(ref(sizeName)));
        ctx.declare(set, variable);
    }

    /**
     * Reserves the size parameter names of the external sets among
     * {@code variables}, the members of one class or model, whose names are
     * already reserved. A size parameter name that is also the name of one of
     * these variables is reported: it cannot be renamed, since the
     * verification model sets it by name.
     */
    static void reserveSizeParameters(TransformationContext ctx, Iterable<Variable> variables) {
        java.util.Set<String> names = new java.util.HashSet<String>();
        for (Variable variable : variables) {
            names.add(variable.getName());
        }
        for (Variable variable : variables) {
            if (!ExternalSets.isExternalSet(variable)) {
                continue;
            }
            String sizeName = ExternalSets.sizeParameterName(variable);
            if (names.contains(sizeName)) {
                ctx.report(Diagnostics.error("ExternalSet.SizeParameter",
                    "the size parameter '" + sizeName + "' of external set '" + variable.getName()
                    + "' has the name of another variable; rename one of them", variable));
            }
            ctx.reserveName(sizeName);
        }
    }

    /**
     * A variable defined by a constructor with an argument list - "C o is new
     * C (x is 1)", or "C o (x is 1)" - is the instance itself, "C o(x = 1)":
     * a model component cannot have a binding equation. Its type is the
     * constructed class, which may be a subclass of the declared one.
     */
    private void declareInstance(TransformationContext ctx, Variable variable) {
        ComponentDeclaration declaration;
        try {
            declaration = transformer.constructors().instance(ctx, (ConstructorValue) variable.getDefinition(),
                variable.getName());
        } catch (CRMLCompilerException.UnsupportedConstruct e) {
            Diagnostic cause = e.diagnostic();
            ctx.reportWithPlaceholder(cause.withMessage("variable '" + variable.getName() + "' was dropped: " + cause.message(),
                cause.crmlSource() == null ? variable : cause.crmlSource()));
            return;
        }
        ctx.declare(declaration, variable);
    }

    /**
     * True when the variable becomes a Modelica array: a set by its declared
     * type ("Boolean {} S is not { a, b }"), or a variable defined by a set
     * literal. The latter includes "Periods P3 is { P1, P2, Pn }", which the
     * object model does not count as a collection (it builds one Periods).
     */
    static boolean isArray(Variable variable) {
        return Boolean.TRUE.equals(variable.getCollection()) || variable.getDefinition() instanceof Set<?>;
    }

    /**
     * The number of elements of the array, or null when it is not known before
     * the model runs, for example for an external set.
     */
    static Integer arraySize(Variable variable) {
        Value definition = variable.getDefinition();
        if (definition instanceof Set<?>) {
            return SetTransformer.sizeOf((Set<?>) definition);
        }
        return definition == null ? null : definition.getInferredSize();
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
