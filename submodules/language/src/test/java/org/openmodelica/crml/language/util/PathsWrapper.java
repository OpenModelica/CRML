package org.openmodelica.crml.language.util;

import static j2html.TagCreator.code;
import static j2html.TagCreator.pre;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.openmodelica.crml.language.scope.BuiltIns;
import org.openmodelica.crml.language.workspace.SourceMap;
import org.openmodelica.crml.model.base.Namespace;
import org.openmodelica.crml.model.metamodel.BuiltinType;
import org.openmodelica.crml.model.metamodel.BuiltinTypeReference;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.MemberSegment;
import org.openmodelica.crml.model.metamodel.NamedEntity;
import org.openmodelica.crml.model.metamodel.PathElement;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;
import org.openmodelica.crml.testutil.CustomHtmlReporter;

/**
 * The paths of a DOM ({@code sys.main.cav}, see {@code PATH_ACCESS_SPEC.md}):
 * for each, where it is written, its inferred type and size, and what each
 * segment is linked to.
 *
 * <pre>
 * r1: sys.main.cav : BOOLEAN (size 1)
 *     sys  -> sys : CoolingSystem (of Plant)
 *     main -> main : Pump (of CoolingSystem)
 *     cav  -> cav : Boolean (of Pump)
 * </pre>
 */
public class PathsWrapper implements CustomHtmlReporter {
    private final List<VariableReference> paths = new ArrayList<>();

    private PathsWrapper(EObject dom) {
        if (dom == null) {
            return;
        }
        TreeIterator<EObject> it = dom.eAllContents();
        while (it.hasNext()) {
            EObject object = it.next();
            if (object instanceof VariableReference && ((VariableReference) object).getNext() != null) {
                paths.add((VariableReference) object);
            }
        }
    }

    public static PathsWrapper of(EObject dom) {
        return new PathsWrapper(dom);
    }

    @Override
    public Object report() {
        StringBuilder text = new StringBuilder();
        for (VariableReference path : paths) {
            List<PathElement> elements = new ArrayList<>();
            elements.add(path);
            elements.addAll(path.getSegments());

            List<String> written = new ArrayList<>();
            int width = 0;
            for (PathElement element : elements) {
                String name = writtenName(element);
                written.add(name);
                width = Math.max(width, name.length());
            }

            text.append(holder(path)).append(": ").append(String.join(".", written))
                .append(" : ").append(path.getInferredType())
                .append(" (size ").append(path.getInferredSize() == null ? "unknown" : path.getInferredSize())
                .append(')').append(System.lineSeparator());
            for (int i = 0; i < elements.size(); i++) {
                text.append("    ").append(pad(written.get(i), width)).append(" -> ")
                    .append(describe(variableOf(elements.get(i)))).append(System.lineSeparator());
            }
        }
        return pre(code(text.length() == 0 ? "no paths" : text.toString()));
    }

    @Override
    public boolean collapsible() {
        return true;
    }

    @Override
    public String summary() {
        return paths.size() + (paths.size() == 1 ? " path" : " paths");
    }

    private static EStructuralFeature linkOf(PathElement element) {
        return element instanceof VariableReference ? CRMLPackage.Literals.VARIABLE_REFERENCE__VARIABLE
            : CRMLPackage.Literals.MEMBER_SEGMENT__MEMBER;
    }

    private static Variable variableOf(PathElement element) {
        return element instanceof VariableReference ? ((VariableReference) element).getVariable()
            : ((MemberSegment) element).getMember();
    }

    /** The name as written; the linked declaration's name for a model built in code. */
    private static String writtenName(PathElement element) {
        String name = SourceMap.nameOf(element, linkOf(element));
        if (name == null) {
            Variable variable = variableOf(element);
            name = variable == null ? "?" : variable.getName();
        }
        return name;
    }

    /** The name of the nearest named element containing the path, e.g. the variable it defines. */
    private static String holder(EObject path) {
        for (EObject container = path.eContainer(); container != null; container = container.eContainer()) {
            if (container instanceof NamedEntity && ((NamedEntity) container).getName() != null) {
                return ((NamedEntity) container).getName();
            }
        }
        return "?";
    }

    private static String describe(Variable variable) {
        if (variable == null) {
            return "unresolved";
        }
        String type = type(variable.getDomain()) + (Boolean.TRUE.equals(variable.getCollection()) ? " {}" : "");
        Namespace namespace = variable.getNamespace();
        String in = namespace instanceof NamedEntity ? " (of " + ((NamedEntity) namespace).getName() + ")" : "";
        return variable.getName() + " : " + type + in;
    }

    private static String type(TypeReference type) {
        if (type instanceof BuiltinTypeReference) {
            BuiltinType builtin = ((BuiltinTypeReference) type).getBuiltinType();
            for (Map.Entry<String, BuiltinType> entry : BuiltIns.TYPES.entrySet()) {
                if (entry.getValue() == builtin) {
                    return entry.getKey();
                }
            }
            return String.valueOf(builtin);
        }
        if (type instanceof UserTypereference && ((UserTypereference) type).getDomain() instanceof NamedEntity) {
            return ((NamedEntity) ((UserTypereference) type).getDomain()).getName();
        }
        return "?";
    }

    private static String pad(String text, int width) {
        StringBuilder padded = new StringBuilder(text);
        while (padded.length() < width) {
            padded.append(' ');
        }
        return padded.toString();
    }
}
