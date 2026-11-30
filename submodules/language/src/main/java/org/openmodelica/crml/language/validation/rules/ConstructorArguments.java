package org.openmodelica.crml.language.validation.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.model.metamodel.Binding;
import org.openmodelica.crml.model.metamodel.BuiltinTypeReference;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.ConstructorValue;
import org.openmodelica.crml.model.metamodel.Element;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * The argument list of a constructor (CRML specification, objects:
 * constructors):
 *
 * <pre>
 * class C is { Real x is external; Real y; Real z is 1; };
 * C o is new C (x is 1, y is 2);       // valid
 * C o (x is 1, y is 2);                // valid, the same object
 * Real r is new Real (x is 1);         // error: Real is not a class
 * C q is new C (y is 1, y is 2);       // error: y is bound twice
 * C u is new C (x is 1);               // warning: y has no value
 * </pre>
 *
 * Checked, per {@link ConstructorValue}:
 * <ul>
 * <li>it has either a value ({@code new T e}) or an argument list
 * ({@code new T (a = e)}), not both (error);</li>
 * <li>an argument list constructs a class, not a built-in type (error);</li>
 * <li>each member of the class is bound at most once (error);</li>
 * <li>with an argument list, every member of the class that is neither
 * external nor defined in the class is bound: the object has no value for
 * it otherwise (warning). The specification also allows the member to be
 * set afterwards ({@code o.a is e}), which the parser does not support yet.
 * The default constructor {@code new T} is not checked: it is the form that
 * leaves the members to be set afterwards.</li>
 * </ul>
 * A member that does not name a variable of the class is reported by the
 * linker, not here.
 */
public class ConstructorArguments extends ValidationRule<ConstructorValue> {

    /** Diagnostic code of this rule. */
    public static final int CODE = 3;

    public ConstructorArguments() {
        super(ConstructorValue.class, CODE);
    }

    @Override
    public boolean check(ConstructorValue constructor, DiagnosticChain diagnostics, Map<Object, Object> context) {
        boolean hasArguments = !constructor.getBindings().isEmpty();
        if (constructor.getValue() != null && hasArguments) {
            return error(diagnostics, "A constructor has either a value (new T e) or an argument list "
                + "(new T (a is e)), not both.", constructor, CRMLPackage.Literals.CONSTRUCTOR_VALUE__VALUE);
        }
        if (!hasArguments) {
            return true;
        }
        if (constructor.getDomain() instanceof BuiltinTypeReference) {
            return error(diagnostics, "Only an object of a class can be constructed with an argument list; "
                + ((BuiltinTypeReference) constructor.getDomain()).getBuiltinType() + " is a built-in type.",
                constructor, CRMLPackage.Literals.CONSTRUCTOR_VALUE__DOMAIN);
        }
        Class cls = constructedClass(constructor);
        if (cls == null) {
            // Unresolved (reported by the linker) or a user type that is not a
            // class, whose members the bindings could not have resolved to.
            return true;
        }
        boolean valid = checkBoundOnce(constructor, diagnostics);
        checkAllBound(constructor, cls, diagnostics);
        return valid;
    }

    /** Each member bound at most once; reported on the later binding. */
    private boolean checkBoundOnce(ConstructorValue constructor, DiagnosticChain diagnostics) {
        boolean valid = true;
        List<Element> bound = new ArrayList<>();
        for (Binding binding : constructor.getBindings()) {
            Element member = binding.getElement();
            if (member == null) {
                continue; // unresolved, reported by the linker
            }
            if (bound.contains(member)) {
                valid = error(diagnostics, "Member " + member.getName() + " is bound more than once.",
                    binding, CRMLPackage.Literals.BINDING__ELEMENT);
            } else {
                bound.add(member);
            }
        }
        return valid;
    }

    /** Members that get no value; a warning on the constructor. */
    private void checkAllBound(ConstructorValue constructor, Class cls, DiagnosticChain diagnostics) {
        List<Element> bound = new ArrayList<>();
        for (Binding binding : constructor.getBindings()) {
            bound.add(binding.getElement());
        }
        List<String> missing = new ArrayList<>();
        for (Variable member : cls.getAllVariables()) {
            if (member.getDefinition() == null && !Boolean.TRUE.equals(member.getExternal()) && !bound.contains(member)) {
                missing.add(member.getName());
            }
        }
        if (!missing.isEmpty()) {
            warning(diagnostics, "The object of class " + cls.getName() + " has no value for " + String.join(", ", missing)
                + ": bind " + (missing.size() == 1 ? "it" : "them") + " in the argument list.",
                constructor, CRMLPackage.Literals.CONSTRUCTOR_VALUE__BINDINGS);
        }
    }

    /** The class the constructor constructs, or null if it does not construct a (resolved) class. */
    static Class constructedClass(ConstructorValue constructor) {
        if (constructor.getDomain() instanceof UserTypereference) {
            Object domain = ((UserTypereference) constructor.getDomain()).getDomain();
            if (domain instanceof Class) {
                return (Class) domain;
            }
        }
        return null;
    }
}
