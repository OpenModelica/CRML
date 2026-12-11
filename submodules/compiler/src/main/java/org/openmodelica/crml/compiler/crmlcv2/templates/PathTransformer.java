package org.openmodelica.crml.compiler.crmlcv2.templates;

import java.util.ArrayList;
import java.util.List;

import org.openmodelica.crml.compiler.crmlcv2.Diagnostics;
import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.util.CRMLCompilerException;
import org.openmodelica.crml.model.base.PathSupport;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;
import org.openmodelica.crml.modelica.build.Modelica;
import org.openmodelica.crml.modelica.metamodel.ComponentReference;

/**
 * A CRML reference ({@code x}) or path ({@code sys.main.cav}) becomes a
 * Modelica component reference: one part per segment, with the same names,
 * since a CRML class is a Modelica model and an object a component of it. The
 * context's {@link Mapping} makes the reference, so that a context can
 * redirect it (PATH_ACCESS_SPEC.md, section 11).
 *
 * <p>Modelica has no object values: a path whose value is an object
 * ({@code sys.main}) or a set of objects, or that goes through a set of
 * objects ({@code sys.pumps.nocav}), is not translated yet. A path to a set of
 * values held by single objects ({@code sys.main.flags}) is the array of that
 * member.
 */
public final class PathTransformer {

    /**
     * How a CRML reference or path becomes a Modelica component reference in
     * a {@link TransformationContext}: from its first variable and the members
     * after it, in text order.
     *
     * <p>{@link #DIRECT} names the components after the CRML variables, which
     * is how every model, class and operator body is generated today. A
     * context can be given another mapping
     * ({@link TransformationContext#withPathMapping}), so that the reference to
     * a variable that is not a component of the target class can be redirected
     * without touching the path translation. This is where an object parameter
     * of an operator would be handled: by mapping {@code p.temp} to an input
     * {@code p_temp} of the operator, or by mapping {@code p} to the argument
     * of an inlined call (PATH_ACCESS_SPEC.md, section 11.4).
     */
    public interface Mapping {

        /**
         * The Modelica reference of {@code first} followed by {@code members}.
         * Returns a new tree on each call.
         */
        ComponentReference reference(Variable first, List<Variable> members);

        /** {@code first.m1.m2...}: a component per CRML variable, with the same name. */
        Mapping DIRECT = new Mapping() {
            private final Modelica modelica = new Modelica() { };

            @Override
            public ComponentReference reference(Variable first, List<Variable> members) {
                ComponentReference reference = modelica.ref(first.getName());
                for (Variable member : members) {
                    reference = modelica.member(reference, member.getName());
                }
                return reference;
            }
        };
    }

    /**
     * The reference of {@code reference}, whatever its value: also for a path
     * whose value is an object, e.g. to pass the object's members to an
     * operator. Throws if a link is not set.
     */
    public ComponentReference reference(TransformationContext ctx, VariableReference reference) {
        Variable first = reference.getVariable();
        if (first == null) {
            // Linking left the reference unresolved (and reported it on the
            // CRML resource); the enclosing declaration becomes a placeholder.
            throw CRMLCompilerException.unsupported(Diagnostics.error("VariableReference",
                "the reference to a variable is unresolved", reference));
        }
        List<Variable> members = new ArrayList<Variable>();
        for (MemberSegment segment : reference.getSegments()) {
            if (segment.getMember() == null) {
                throw CRMLCompilerException.unsupported(Diagnostics.error("Path",
                    "a member of the path is unresolved", reference));
            }
            members.add(segment.getMember());
        }
        return ctx.pathMapping().reference(first, members);
    }

    /**
     * The reference of {@code reference} as a value: a single value, or a set
     * of values held by single objects. A path whose value is an object or a
     * set of objects, or that goes through a set of objects, throws as not
     * implemented yet.
     */
    public ComponentReference value(TransformationContext ctx, VariableReference reference) {
        if (reference.getNext() != null) {
            checkValue(reference);
        }
        return reference(ctx, reference);
    }

    /**
     * Throws unless the value of the path is a single value or a set of
     * values reached through single objects. Unset links are left to
     * {@link #reference}.
     */
    public void checkValue(VariableReference path) {
        Variable owner = path.getVariable();
        for (MemberSegment segment : path.getSegments()) {
            if (isCollection(owner)) {
                throw CRMLCompilerException.unsupported(Diagnostics.notYetImplemented("Path.SetOfObjects",
                    "the path goes through '" + owner.getName() + "', a set of objects: paths through sets of "
                    + "objects are not translated to Modelica yet", path));
            }
            owner = segment.getMember();
            if (owner == null) {
                return;
            }
        }
        if (PathSupport.classOf(owner) != null) {
            if (isCollection(owner)) {
                throw CRMLCompilerException.unsupported(Diagnostics.notYetImplemented("Path.SetOfObjects",
                    "the value of the path is a set of objects ('" + owner.getName() + "'): sets of objects are "
                    + "not translated to Modelica yet", path));
            }
            throw CRMLCompilerException.unsupported(Diagnostics.notYetImplemented("Path.ObjectValue",
                "the value of the path is an object ('" + owner.getName() + "'): objects as values are not "
                + "translated to Modelica yet", path));
        }
    }

    private static boolean isCollection(Variable variable) {
        return variable != null && Boolean.TRUE.equals(variable.getCollection());
    }
}
