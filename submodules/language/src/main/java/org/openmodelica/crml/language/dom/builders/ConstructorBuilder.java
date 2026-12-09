package org.openmodelica.crml.language.dom.builders;

import java.util.List;

import org.eclipse.emf.ecore.EReference;

import crml.language.grammar.crmlParser.Arg_listContext;
import crml.language.grammar.crmlParser.ConstructorContext;
import crml.language.grammar.crmlParser.Constructor_headContext;
import crml.language.grammar.crmlParser.ExpContext;
import crml.language.grammar.crmlParser.IdContext;
import crml.language.grammar.crmlParser.TypeContext;

import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.util.ScopeResolutionOptions;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.language.dom.util.ScopeResolutionOptions.ResolutionStrategy;
import org.openmodelica.crml.model.metamodel.Binding;
import org.openmodelica.crml.model.metamodel.ConstructorValue;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.Value;

public class ConstructorBuilder {
    private final BuildContext builder;
    private final CRMLFactory factory;
    private final EReference bindingElement;

    public ConstructorBuilder(BuildContext builder) {
        this.builder = builder;
        this.factory = builder.factory();
        this.bindingElement = builder.metamodel().getBinding_Element();
    }

    /**
     * A constructor without a value: {@code new T}, the default constructor, or
     * {@code new T (x = e, ...)}, which binds the given elements.
     */
    public ConstructorValue get(ConstructorContext context){
        ConstructorValue constval = create(context.type());
        // Without an argument list this is the default constructor: nothing to bind.
        bind(constval, context.arg_list());
        return constval;
    }

    /**
     * The constructor a declaration with an argument list stands for:
     * {@code T o (x = e, ...)} is {@code T o is new T (x = e, ...)}.
     *
     * @param type the declared type, {@code T}
     * @param args {@code (x = e, ...)}
     */
    public ConstructorValue get(TypeContext type, Arg_listContext args){
        ConstructorValue constval = create(type);
        bind(constval, args);
        return constval;
    }

    /**
     * Adds a binding to {@code constval} for every {@code x = e} of
     * {@code args}; {@code x} is resolved among the members of the
     * constructed class. Nothing if {@code args} is null.
     */
    private void bind(ConstructorValue constval, Arg_listContext args){
        if (args == null) {
            return;
        }
        List<IdContext> ids = args.id();
        List<ExpContext> exps = args.exp();

        for(int i = 0; i < ids.size(); i++){
            Binding binding = factory.createBinding();
            builder.link(
                binding, 
                bindingElement, 
                ids.get(i).getText(),
                new ScopeResolutionOptions(ResolutionStrategy.CONSTRUCTOR_BINDING)
            );

            Value value = (Value) builder.build(exps.get(i), SingleBuildResult.class).<Value>result();
            binding.setValue(value);

            constval.getBindings().add(binding);
        }
    }

    /**
     * A constructor with a value, {@code new T e}: the prefix alternative
     * {@code head=constructor_head rhs=exp} of {@code exp}.
     *
     * @param head  {@code new T}
     * @param value {@code e}; null if the parser recovered from a missing value
     */
    public ConstructorValue get(Constructor_headContext head, ExpContext value){
        ConstructorValue constval = create(head.type());
        if (value != null) {
            constval.setValue((Value) builder.build(value, SingleBuildResult.class).<Value>result());
        }
        return constval;
    }

    private ConstructorValue create(TypeContext type){
        ConstructorValue constval = factory.createConstructorValue();
        TypeReference typeref = (TypeReference) builder.build(type, SingleBuildResult.class).<TypeReference>result();
        constval.setDomain(typeref);
        return constval;
    }
}
