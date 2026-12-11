package org.openmodelica.crml.compiler.crmlcv2.templates.value;


import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.templates.Transformer;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.model.base.typing.TypeInference;
import org.openmodelica.crml.model.metamodel.Binding;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.ConstructorValue;
import org.openmodelica.crml.model.metamodel.Element;
import org.openmodelica.crml.model.metamodel.PeriodsValue;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.modelica.metamodel.ComponentDeclaration;
import org.openmodelica.crml.modelica.metamodel.ComponentReference;
import org.openmodelica.crml.modelica.metamodel.Expression;
import org.openmodelica.crml.modelica.build.Modelica;

/**
 * CRML constructors ("new T e") to Modelica.
 *
 * <p>Clock and Event are records with a companion {@code _build} record that
 * initialises them, so they hoist two component declarations onto the target
 * class and the expression becomes a reference to the first. The remaining
 * domains are casts, which stay inline.
 */
public final class ConstructorTransformer implements Modelica {

    private final Transformer transformer;

    public ConstructorTransformer(Transformer transformer) {
        this.transformer = transformer;
    }

    /** True for a bare {@code new} - nothing to translate as an expression. */
    public static boolean isDefaultConstructor(ConstructorValue constructor) {
        return constructor.getValue() == null && constructor.getBindings().isEmpty();
    }

    public Expression transform(TransformationContext ctx, ConstructorValue constructor) {
        if (!constructor.getBindings().isEmpty()) {
            return instantiate(ctx, constructor);
        }
        if (constructor.getValue() == null) {
            throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue",
                "default constructor ('new') has no expression to translate; a variable "
                + "declared with it is emitted as a plain declaration instead", constructor));
        }

        BuiltinType domain = TypeInference.toType(constructor.getDomain()).getBuiltinType();
        Expression operand = transformer.values().transform(ctx, constructor.getValue());

        if (domain == BuiltinType.CLOCK) {
            return transformer.records().clock(ctx, operand, constructor);
        } else if (domain == BuiltinType.EVENT) {
            return transformer.records().event(ctx, operand, constructor);
        } else if (domain == BuiltinType.STRING) {
            return stringCast(constructor, operand);
        } else if (domain == BuiltinType.INTEGER) {
            return integerCast(constructor, operand);
        } else if (domain == BuiltinType.REAL) {
            return realCast(constructor, operand);
        } else if (domain == BuiltinType.BOOLEAN) {
            return booleanCast(constructor, operand);
        } else if (domain == BuiltinType.PERIOD || domain == BuiltinType.PERIODS) {
            // "new Periods ] ev, ev + d ]" names the type of a period literal
            // that has already built its own component; the constructor adds
            // nothing of its own.
            if (constructor.getValue() instanceof PeriodsValue) {
                return operand;
            }
            throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue." + domain,
                "a " + domain + " can only be constructed from a period literal", constructor));
        } else {
            throw CRMLCompilerException.unsupported(Diagnostics.notYetImplemented("ConstructorValue." + domain,
                "no constructor mapping for domain " + domain, constructor));
        }
    }

    /**
     * True for a constructor with an argument list - "new Contract(ecs is ecs,
     * consumer is consumer)" - which instantiates a class.
     */
    public static boolean instantiatesClass(Value value) {
        return value instanceof ConstructorValue && !((ConstructorValue) value).getBindings().isEmpty();
    }

    /**
     * A constructor with an argument list used as a value. A Modelica model
     * instance is not a value, so it becomes a component of the class whose
     * modifications bind the named members, hoisted onto the target class so
     * the expression can be a reference to it.
     */
    private ComponentReference instantiate(TransformationContext ctx, ConstructorValue constructor) {
        return ctx.declare(instance(ctx, constructor, ctx.allocateName("inst")), constructor);
    }

    /**
     * The component {@code name} of the class a constructor with an argument
     * list instantiates, with a modification per binding: "C o(x = 1, y = 2)".
     * Also how a variable defined by such a constructor is declared, since a
     * model component cannot have a binding equation.
     */
    public ComponentDeclaration instance(TransformationContext ctx, ConstructorValue constructor, String name) {
        ComponentDeclaration instance = component(transformer.types().resolve(ctx, constructor.getDomain()), name);
        for (Binding binding : constructor.getBindings()) {
            Element member = binding.getElement();
            if (member == null || member.getName() == null) {
                throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue.bindings",
                    "a constructor argument does not name the member it binds", constructor));
            }
            if (binding.getValue() == null) {
                throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue.bindings",
                    "member '" + member.getName() + "' is bound to nothing", constructor));
            }
            instance.getModifications().add(
                mod(member.getName(), transformer.values().transform(ctx, binding.getValue())));
        }
        return instance;
    }

    private Expression stringCast(ConstructorValue constructor, Expression operand) {
        BuiltinType sourceType = constructor.getValue().getInferredType().getBuiltinType();
        // Modelica's String() converts Integer, Real, Boolean and enumerations,
        // not String: a String is already the value.
        if (sourceType == BuiltinType.STRING) {
            return operand;
        }
        if (TypeCategories.isBoolean(sourceType)) {
            return call(libraryRef("CRMLtoModelica.Functions.Bool4toString"), operand);
        }
        return call(builtinRef("String"), operand);
    }

    private Expression integerCast(ConstructorValue constructor, Expression operand) {
        BuiltinType sourceType = constructor.getValue().getInferredType().getBuiltinType();
        if (sourceType == BuiltinType.REAL) {
            return call(builtinRef("integer"), operand);
        }
        // Modelica's Integer() converts enumerations only, and Boolean4 is the one
        // enumeration in play. A String or Event operand has no conversion.
        if (sourceType == null || sourceType == BuiltinType.BOOLEAN
                || sourceType == BuiltinType.REQUIREMENT || sourceType == BuiltinType.INTEGER) {
            return call(builtinRef("Integer"), operand);
        }
        throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue.INTEGER",
            "Modelica's Integer() converts enumerations and Real only; operand type is " + sourceType, constructor));
    }

    private Expression realCast(ConstructorValue constructor, Expression operand) {
        BuiltinType sourceType = constructor.getValue().getInferredType().getBuiltinType();
        // The string generator emitted real(x)/Real(x); neither exists as a
        // conversion function. Real -> Real is a no-op, and Integer -> Real is
        // Modelica's own implicit conversion, so the operand stands on its own.
        if (sourceType == null || sourceType == BuiltinType.REAL || sourceType == BuiltinType.INTEGER) {
            return operand;
        }
        throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue.REAL",
            "Modelica has no conversion to Real from " + sourceType, constructor));
    }

    private Expression booleanCast(ConstructorValue constructor, Expression operand) {
        // The only defined Boolean constructor is from an Event; an operand of
        // unknown type is passed on optimistically.
        BuiltinType sourceType = constructor.getValue().getInferredType().getBuiltinType();
        if (sourceType == null || sourceType == BuiltinType.EVENT) {
            return call(libraryRef("CRMLtoModelica.Functions.Event2Boolean"), operand);
        }
        if (sourceType == BuiltinType.CLOCK) {
            throw CRMLCompilerException.unsupported(Diagnostics.libraryGap("ConstructorValue.BOOLEAN",
                "the Boolean of a Clock has no implementation in CRMLtoModelica.mo", constructor));
        }
        throw CRMLCompilerException.unsupported(Diagnostics.error("ConstructorValue.BOOLEAN",
            "the Boolean constructor is only defined for an Event operand (got " + sourceType + ")", constructor));
    }
}
