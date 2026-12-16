package org.openmodelica.crml.language.dom.builders;

import org.openmodelica.crml.language.dom.Recovery;

import crml.language.grammar.crmlParser.Var_defContext;

import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Set;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.Variable;

public class VariableBuilder {
    private final BuildContext builder;
    private final CRMLFactory factory;
    private final ConstructorBuilder constructors;

    public VariableBuilder(BuildContext builder) { 
        this.builder = builder;  
        this.factory = builder.factory();
        this.constructors = new ConstructorBuilder(builder);
    }

    /**
     * The definition of the variable declared by {@code context}; null if it
     * has none or it cannot be built (the variable is still declared). In
     * constructor form, {@code T o (x = e, ...)} is {@code T o is new T (x = e, ...)}:
     * that value is made from the type and the arguments, and has no node of
     * its own in the source map.
     */
    public Value definition(Var_defContext context) {
        if (context.arg_list() != null) {
            return constructors.get(context.type(), context.arg_list());
        }
        SingleBuildResult<?> definition = builder.buildPart(context.exp(), SingleBuildResult.class);
        return definition == null ? null : definition.<Value>result();
    }

    public Variable variable(Var_defContext context){
        //TODO: what is fixed qualifier?
        Variable var = factory.createVariable();

        var.setName(Recovery.required(context.id(), "variable name"));

        var.setConstant(context.cnst!=null);

        var.setExternal(context.is_external!=null);
        if (context.is_external != null && context.alias() != null) {
            // is external [bar]; resolved to its Type by UnitBuilder.linkAll.
            var.setExternalAlias(context.alias().getText());
        }

        TypeReference typeref = (TypeReference) builder.build(context.type(), SingleBuildResult.class).<TypeReference>result();
        var.setDomain(typeref);

        Value definition = definition(context);
        if (definition != null) {
            var.setDefinition(definition);
        }

        var.setCollection(isCollection(context, var));
        
        return var;

    }

    /**
     * A variable is a set of its domain when its type says so, "Real {} S", or
     * when it is defined by a set literal, "Boolean S is { a, b }". Except
     * "Periods P is { P1, P2 }", which builds one Periods from Period elements.
     */
    private static boolean isCollection(Var_defContext context, Variable var) {
        if (context.type() != null && context.type().isset != null) {
            return true;
        }
        boolean periods = var.getDomain() != null && var.getDomain().getValueType().isSingle(BuiltinType.PERIODS);
        return var.getDefinition() instanceof Set<?> && !periods;
    }
}
