package org.openmodelica.crml.compiler.externals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.ecore.EObject;
import org.openmodelica.crml.compiler.crmlcv2.ExternalSets;
import org.openmodelica.crml.language.scope.BuiltIns;
import org.openmodelica.crml.language.workspace.SourcePosition;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.BuiltinTypeReference;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.IndirectTypeReference;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.model.metamodel.NamedEntity;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * Builds the {@link ExternalsManifest} of a CRML model or library from its
 * object model, once it is linked.
 *
 * <p>The rules are those of the externals file of PR #99 (schema
 * {@code crml-externals/0.1}), which the bindings editor of OMEdit reads; the
 * legacy implementation worked on the parse tree, and the tests of this class
 * compare the two on every test model. Only what the file itself declares is
 * listed: its own classes, their own variables, and the variables of the
 * model, in source order. Inherited members and the contents of dependencies
 * are not, as in PR #99.
 *
 * <ul>
 * <li>A class lists its external variables (sets included, without size
 * parameter) and its requirements.</li>
 * <li>The model lists its external variables that are not sets, its external
 * sets with their size parameter ({@link ExternalSets#sizeParameterName}),
 * its instances, and its requirements.</li>
 * <li>A requirement is a variable with a value that is not a set and whose
 * type is Boolean or Requirement.</li>
 * <li>An instance is a variable that is neither external nor a set, with a
 * value or not, whose type is a class of the model declared before it.</li>
 * </ul>
 */
public final class ExternalsExtractor {

    private ExternalsExtractor() {
    }

    /**
     * The manifest of {@code root}.
     *
     * @param root a linked model or library
     * @param sourceFileName the name of the CRML file, without directories
     */
    public static ExternalsManifest extract(Library root, String sourceFileName) {
        List<ExternalsManifest.ClassEntry> classes = new ArrayList<ExternalsManifest.ClassEntry>();
        for (Class clazz : root.getClasses()) {
            List<ExternalsManifest.Entry> externals = new ArrayList<ExternalsManifest.Entry>();
            List<ExternalsManifest.Entry> requirements = new ArrayList<ExternalsManifest.Entry>();
            for (Variable variable : clazz.getVariables()) {
                if (isExternal(variable)) {
                    externals.add(entry(variable, null));
                } else if (isRequirement(variable)) {
                    requirements.add(entry(variable, null));
                }
            }
            classes.add(new ExternalsManifest.ClassEntry(clazz.getName(), line(clazz), externals, requirements));
        }

        List<ExternalsManifest.Entry> externals = new ArrayList<ExternalsManifest.Entry>();
        List<ExternalsManifest.Entry> sets = new ArrayList<ExternalsManifest.Entry>();
        List<ExternalsManifest.Entry> instances = new ArrayList<ExternalsManifest.Entry>();
        List<ExternalsManifest.Entry> requirements = new ArrayList<ExternalsManifest.Entry>();
        List<Variable> variables = root instanceof Model ? ((Model) root).getVariables() : Collections.<Variable>emptyList();
        for (Variable variable : variables) {
            if (isExternal(variable)) {
                if (isSet(variable)) {
                    sets.add(entry(variable, ExternalSets.sizeParameterName(variable)));
                } else {
                    externals.add(entry(variable, null));
                }
            } else if (isRequirement(variable)) {
                requirements.add(entry(variable, null));
            } else if (!isSet(variable) && isInstance(root, variable)) {
                instances.add(entry(variable, null));
            }
        }
        return new ExternalsManifest(root.getName(), sourceFileName, classes, externals, sets, instances,
            requirements);
    }

    private static ExternalsManifest.Entry entry(Variable variable, String sizeParameter) {
        return new ExternalsManifest.Entry(variable.getName(), typeName(variable.getDomain()), sizeParameter,
            line(variable));
    }

    private static boolean isExternal(Variable variable) {
        return Boolean.TRUE.equals(variable.getExternal());
    }

    private static boolean isSet(Variable variable) {
        return Boolean.TRUE.equals(variable.getCollection());
    }

    private static boolean isRequirement(Variable variable) {
        if (variable.getDefinition() == null || isSet(variable)) {
            return false;
        }
        String type = typeName(variable.getDomain());
        return type.equals("Boolean") || type.equals("Requirement");
    }

    /** A variable whose type is a class of {@code root} declared before it, as the legacy export read the file. */
    private static boolean isInstance(Library root, Variable variable) {
        String type = typeName(variable.getDomain());
        for (Class clazz : root.getClasses()) {
            if (clazz.getName() != null && clazz.getName().equals(type) && before(clazz, variable)) {
                return true;
            }
        }
        return false;
    }

    /** True if {@code a} starts before {@code b} in the source, or if either position is unknown. */
    private static boolean before(EObject a, EObject b) {
        SourcePosition pa = SourcePosition.of(a);
        SourcePosition pb = SourcePosition.of(b);
        if (pa == null || pb == null) {
            return true;
        }
        return pa.getLine() < pb.getLine() || (pa.getLine() == pb.getLine() && pa.getColumn() < pb.getColumn());
    }

    /** The element type as written: a built-in type, or the name of a class or type; empty if unknown. */
    static String typeName(TypeReference reference) {
        TypeReference current = reference;
        for (int depth = 0; current instanceof IndirectTypeReference && depth < 32; depth++) {
            current = ((IndirectTypeReference) current).getReferredType();
        }
        if (current instanceof BuiltinTypeReference) {
            BuiltinType type = ((BuiltinTypeReference) current).getBuiltinType();
            for (Map.Entry<String, BuiltinType> entry : BuiltIns.TYPES.entrySet()) {
                if (entry.getValue() == type) {
                    return entry.getKey();
                }
            }
        }
        if (current instanceof UserTypereference) {
            Object domain = ((UserTypereference) current).getDomain();
            if (domain instanceof NamedEntity && ((NamedEntity) domain).getName() != null) {
                return ((NamedEntity) domain).getName();
            }
        }
        return "";
    }

    private static int line(EObject object) {
        SourcePosition position = SourcePosition.of(object);
        return position == null ? 0 : position.getLine();
    }
}
