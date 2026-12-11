package org.openmodelica.crml.language.dom.builders;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;

import crml.language.grammar.crmlParser.AliasContext;
import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.model.base.TypeSupport;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.UnitCast;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * Units written after values ({@code 3 [bar]}, {@code (P1 + P2) [bar]},
 * {@code is external [bar]}): builds them, and resolves their aliases to the
 * {@link Type}s that declare them.
 *
 * <p>An alias is not a name, so the linker, which resolves names, cannot
 * resolve it; {@link #linkAll} does, once the names are linked.
 */
public class UnitBuilder {
    private final CRMLFactory factory;

    public UnitBuilder(BuildContext builder) {
        this.factory = builder.factory();
    }

    /**
     * {@code value} with the unit {@code alias} written after it: a
     * {@link UnitCast} of it, or {@code value} itself if there is no alias.
     */
    public Value withUnit(Value value, AliasContext alias) {
        if (alias == null) {
            return value;
        }
        UnitCast cast = factory.createUnitCast();
        cast.setValue(value);
        cast.setAlias(alias.getText());
        return cast;
    }

    /**
     * Resolves the aliases below {@code root}: sets the {@link UnitCast#getUnit() unit}
     * of each unit cast and the {@link Variable#getExternalUnit() external unit}
     * of each variable to the type whose alias matches, among the types of the
     * library or model they are in, then those of its dependencies.
     *
     * <p>An alias that matches no type, or more than one, is left unresolved;
     * the validator reports it. Run this after the names are linked, so that
     * the dependencies of {@code root} are bound.
     *
     * @return the objects whose alias was resolved
     */
    public static List<EObject> linkAll(EObject root) {
        List<EObject> linked = new ArrayList<>();
        if (!(root instanceof Library)) {
            return linked;
        }
        List<Type> types = ((Library) root).getAllTypes();
        TreeIterator<EObject> contents = root.eAllContents();
        while (contents.hasNext()) {
            EObject object = contents.next();
            if (object instanceof UnitCast) {
                UnitCast cast = (UnitCast) object;
                Type unit = matching(types, cast.getAlias());
                if (unit != null) {
                    cast.setUnit(unit);
                    linked.add(cast);
                }
            } else if (object instanceof Variable && ((Variable) object).getExternalAlias() != null) {
                Variable variable = (Variable) object;
                Type unit = matching(types, variable.getExternalAlias());
                if (unit != null) {
                    variable.setExternalUnit(unit);
                    linked.add(variable);
                }
            }
        }
        return linked;
    }

    /**
     * The only type of {@code types} whose alias is {@code alias}, both
     * without brackets; null if there is none, or more than one.
     */
    public static Type matching(List<Type> types, String alias) {
        String name = TypeSupport.aliasName(alias);
        if (name == null || name.isEmpty()) {
            return null;
        }
        Type found = null;
        for (Type type : types) {
            if (name.equals(TypeSupport.aliasName(type.getAlias()))) {
                if (found != null) {
                    return null;
                }
                found = type;
            }
        }
        return found;
    }
}
