package org.openmodelica.crml.compiler.crmlcv2.templates;

import org.openmodelica.crml.compiler.crmlcv2.Diagnostic;
import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.ExternalSets;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.model.base.PathSupport;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.ConstructorValue;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.ConstructorTransformer;
import org.openmodelica.crml.modelica.metamodel.ClassDefinition;
import org.openmodelica.crml.modelica.metamodel.ComponentDeclaration;
import org.openmodelica.crml.modelica.metamodel.Expression;
import org.openmodelica.crml.modelica.metamodel.Reference;
import org.openmodelica.crml.modelica.metamodel.Variability;
import org.openmodelica.crml.modelica.build.Modelica;

/**
 * A CRML class becomes a nested Modelica {@code model}.
 *
 * <p>Not a {@code record}: a CRML class variable may carry an expression
 * ("Boolean nostart is (...)", "Requirement noStartProb is ..."), and those
 * become equations, which a Modelica record cannot hold. Where a class happens
 * to have only external variables a record would work, but mixing record and
 * model in one extends hierarchy is illegal in Modelica, so every class is a
 * model.
 *
 * <p>A CRML partial class - one that "cannot have any instances because [it is]
 * incompletely defined" - is a Modelica {@code partial} model.
 */
public final class ClassTransformer implements Modelica {

    private final Transformer transformer;

    public ClassTransformer(Transformer transformer) {
        this.transformer = transformer;
    }

    /**
     * The empty class, name and kind only. Every class is shelled before any
     * body is populated, so a member or a super-class that names a class
     * declared later in the model still resolves to an object.
     */
    public ClassDefinition shell(org.openmodelica.crml.model.metamodel.Class clazz) {
        ClassDefinition definition = model(clazz.getName());
        definition.setPartial(Boolean.valueOf(Boolean.TRUE.equals(clazz.getPartial())));
        return definition;
    }

    /** Fills in the extends clauses and members of an already-shelled class. */
    public void populate(TransformationContext ctx, org.openmodelica.crml.model.metamodel.Class clazz,
            ClassDefinition definition) {
        for (org.openmodelica.crml.model.metamodel.Class superClass : clazz.getSuperClasses()) {
            ClassDefinition superDefinition = ctx.generatedClass(superClass);
            if (superDefinition == null) {
                ctx.report(Diagnostics.error("Class.superClasses",
                    "class '" + clazz.getName() + "' extends a class with no generated counterpart",
                    clazz));
                continue;
            }
            definition.getExtendsClauses().add(extendsClause(resolvedRef(superDefinition)));
        }

        TransformationContext body = ctx.nested(definition);
        for (Variable variable : clazz.getVariables()) {
            body.reserveName(variable.getName());
        }
        VariableTransformer.reserveSizeParameters(body, clazz.getVariables());
        for (Variable variable : clazz.getVariables()) {
            declare(body, variable);
        }
    }

    /**
     * One component per class variable, and an equation for each variable that
     * has a definition. The definition becomes an equation rather than a binding
     * because that is what makes the enclosing class a model rather than a
     * record.
     *
     * <p>A set of values ({@code Boolean {} flags}) is an array, as for a
     * variable of a model (see {@link VariableTransformer}): of the size of its
     * definition when that is known before the model runs, else unsized
     * ({@code flags[:]}), and Modelica deduces the size when the object is
     * instantiated. It deduces it from a binding only: the modification of the
     * object ({@code Pump p(flags = {...})}, from a constructor or a harness),
     * or the declaration's own binding. So an unsized member that has a
     * definition gets it as a binding, not as an equation.
     */
    private void declare(TransformationContext ctx, Variable variable) {
        if (ConstructorTransformer.instantiatesClass(variable.getDefinition())) {
            // "D d (x is 1)": the member is the instance itself, "D d(x = 1)",
            // as for a variable of a model.
            try {
                ctx.declare(transformer.constructors().instance(ctx, (ConstructorValue) variable.getDefinition(),
                    variable.getName()), variable);
            } catch (CRMLCompilerException.UnsupportedConstruct e) {
                Diagnostic cause = e.diagnostic();
                ctx.reportWithPlaceholder(cause.withMessage("member '" + variable.getName() + "' was dropped: " + cause.message(),
                    cause.crmlSource() == null ? variable : cause.crmlSource()));
            }
            return;
        }
        Reference<ClassDefinition> declaredType = transformer.types().resolve(ctx, variable.getDomain());
        if (ExternalSets.isExternalSet(variable)) {
            // A size parameter and an array of that size, as in a model.
            transformer.variables().declareExternalSet(ctx, variable, declaredType);
            return;
        }

        Expression definition = null;
        if (variable.getDefinition() != null && !ValueTransformer.isDeclarationOnly(variable.getDefinition())) {
            try {
                definition = transformer.values().transform(ctx, variable.getDefinition());
            } catch (CRMLCompilerException.UnsupportedConstruct e) {
                Diagnostic cause = e.diagnostic();
                ctx.reportWithPlaceholder(cause.withMessage("member '" + variable.getName() + "' was dropped: " + cause.message(),
                    cause.crmlSource() == null ? variable : cause.crmlSource()));
                return;
            }
        }

        // Sets of objects are left as they were: not translated yet (PATH_ACCESS_SPEC.md, section 11).
        boolean array = VariableTransformer.isArray(variable) && PathSupport.classOf(variable) == null;
        Integer size = array ? VariableTransformer.arraySize(variable) : null;
        boolean unsized = array && size == null;

        ComponentDeclaration component = definition != null && unsized
            ? component(declaredType, variable.getName(), definition)
            : component(declaredType, variable.getName());
        if (array) {
            component.getArrayDimensions().add(dimension(size == null ? null : integer(size)));
        }
        if (Boolean.TRUE.equals(variable.getConstant())) {
            component.setVariability(Variability.CONSTANT);
        }
        ctx.declare(component, variable);

        if (definition != null && !unsized) {
            ctx.equate(eq(ref(variable.getName()), definition), variable);
        }
    }
}
