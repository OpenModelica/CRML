package org.openmodelica.crml.language.dom.builders;

import org.eclipse.emf.ecore.EReference;

import crml.language.grammar.crmlParser.IdContext;
import crml.language.grammar.crmlParser.Type_aliasContext;
import crml.language.grammar.crmlParser.Type_defContext;
import crml.language.grammar.crmlParser.Type_paramContext;
import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.Recovery;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.TypeParameter;
import org.openmodelica.crml.model.metamodel.Value;

/**
 * Builds a {@link Type} from a type definition:
 * {@code partial? type T is P (name = value, ...)? (alias [a])? ;}.
 *
 * <p>Forked from {@link ClassBuilder}. Only the structure is built here: the
 * parameter names and values, the parent and the alias are checked by the
 * validator.
 */
public class TypeBuilder {

    /**
     * The built-in root of the user-defined types. A type based on it has no
     * {@link Type#getParent() parent}.
     */
    // TODO: Quantity is implicit, as in the old compiler. The specification
    // declares it as a class (partial type Quantity is (Real q is rate*u + offset) {...}),
    // which the grammar does not parse.
    public static final String QUANTITY = "Quantity";

    private final BuildContext builder;
    private final CRMLFactory factory;
    private final EReference parentReference;

    public TypeBuilder(BuildContext builder) {
        this.builder = builder;
        this.factory = builder.factory();
        this.parentReference = builder.metamodel().getType_Parent();
    }

    public Type buildType(Type_defContext context) {
        Type type = factory.createType();
        type.setName(Recovery.required(context.id(0), "type name"));

        type.setPartial(context.partial != null);

        IdContext parent = context.id().size() > 1 ? context.id(1) : null;
        if (parent != null && !Recovery.isMissing(parent) && !QUANTITY.equals(parent.getText())) {
            builder.link(type, parentReference, parent.getText());
        }

        for (Type_paramContext param : context.type_param()) {
            TypeParameter parameter = parameter(param);
            if (parameter != null) {
                type.getParameters().add(parameter);
            }
        }

        if (context.type_alias() != null) {
            type.setAlias(alias(context.type_alias()));
        }

        return type;
    }

    /** One parameter; null if its name is missing, which the syntax error reports. */
    private TypeParameter parameter(Type_paramContext context) {
        if (context.name == null || Recovery.isMissing(context.name)) {
            return null;
        }
        TypeParameter parameter = factory.createTypeParameter();
        parameter.setName(context.name.getText());
        // Left out if it cannot be built: the parameter is still declared.
        SingleBuildResult<?> value = builder.buildPart(context.value, SingleBuildResult.class);
        if (value != null) {
            parameter.setValue(value.<Value>result());
        }
        builder.position(parameter, context);
        return parameter;
    }

    /**
     * The alias as written, brackets included if present. The grammar takes
     * the {@code alias} keyword and the alias each as optional, so that a
     * missing one is reported here rather than as a syntax error; the model
     * has no place for either.
     *
     * @return the alias, or null if it is missing
     */
    private String alias(Type_aliasContext context) {
        if (context.prefix == null) {
            builder.reportError(context, "The keyword 'alias' is missing before the alias " + context.getText()
                + " (e.g. 'alias " + context.getText() + "')");
        }
        if (context.alias() == null) {
            builder.reportError(context, "The alias is missing after 'alias' (e.g. 'alias [s]')");
            return null;
        }
        return context.alias().getText();
    }
}
