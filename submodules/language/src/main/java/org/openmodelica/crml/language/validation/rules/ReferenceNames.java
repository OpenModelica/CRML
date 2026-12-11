package org.openmodelica.crml.language.validation.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.DiagnosticChain;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.resource.Resource;
import org.openmodelica.crml.language.dom.util.ScopeResolver;
import org.openmodelica.crml.language.scope.MemberAccessScopeStrategy;
import org.openmodelica.crml.language.scope.Resolution;
import org.openmodelica.crml.language.scope.ScopeEntry;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.SourceMap;
import org.openmodelica.crml.model.base.Namespace;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.NamedEntity;

/**
 * A reference written as a name denotes, by name, the declaration it is set
 * to. Checks every reference that has its name in the {@link SourceMap}
 * (variables, types, superclasses, constructor bindings) by looking the
 * name up again where the reference is, as the linker does, and comparing
 * the result with the target:
 * <ul>
 * <li>set: the target's <em>current</em> name must denote the target here.
 *     It does not if, since the file was resolved, a declaration was added
 *     that hides it or makes it ambiguous, the target was moved out of
 *     scope, or it was renamed to a name that denotes something else here
 *     (capture). Printing the DOM would then give a model that means
 *     something else;</li>
 * <li>set, and the target was renamed since the file was read (the name in
 *     the source map is not the target's): see {@link Renames};</li>
 * <li>not set: the name denotes nothing ({@link #UNRESOLVED}), several
 *     declarations ({@link #AMBIGUOUS}), only the declaration it is written
 *     in ({@link #SELF_REFERENCE}) or only declarations that cannot be used
 *     here ({@link #INACCESSIBLE}). The linker does not report these: this
 *     rule is where they are reported. If the name denotes one declaration
 *     now, the DOM was changed after linking and not linked again.</li>
 * </ul>
 * Each kind of finding has its code, mapped to a {@link CrmlDiagnostic.Kind}
 * by {@link #kind(int)}.
 *
 * <p>Not checked here:
 * <ul>
 * <li>a target that is a proxy or in no resource: EMF's default constraints
 *     (run before the rules) report it as an unresolved proxy or a dangling
 *     reference;</li>
 * <li>the dependencies of a root ({@code superlibs}): the workspace binds
 *     them by the names in the file headers, not from scope, and reports
 *     their problems itself;</li>
 * <li>operator calls and unit aliases, which have no name in the source
 *     map;</li>
 * <li>objects built in code, which have no names to check;</li>
 * <li>a file that is not linked yet (built or rebuilt, not resolved yet), see
 *     {@link CrmlResource#isLinked()}: there is nothing to compare.</li>
 * </ul>
 */
public class ReferenceNames extends ValidationRule<EObject> {

    /** Diagnostic code of the rule: a reference that does not match its name any more. */
    public static final int CODE = 14;
    /** Code of a name that denotes nothing. */
    public static final int UNRESOLVED = 15;
    /** Code of a name that denotes several declarations. */
    public static final int AMBIGUOUS = 16;
    /** Code of a name that only denotes the declaration it is written in. */
    public static final int SELF_REFERENCE = 17;
    /** Code of a name that only denotes declarations that cannot be used where it is written. */
    public static final int INACCESSIBLE = 18;

    /**
     * Key of the validation context (see
     * {@link org.openmodelica.crml.language.validation.CRMLValidator#validate(EObject, Map)})
     * whose value, a {@link Renames}, overrides the rule's policy for one run.
     */
    public static final String RENAMES = ReferenceNames.class.getName() + ".renames";

    /**
     * What to report for a reference whose target was renamed in the DOM
     * after the file was read, while the new name still denotes the target
     * where the reference is. The reference follows the declaration (it is
     * an object reference), so the DOM is consistent; only the text is out
     * of date.
     */
    public enum Renames {
        /** Nothing: the DOM is the truth, e.g. it is printed or translated next. */
        FOLLOW,
        /** A warning: the text still has the old name. */
        WARN,
        /** An error: the DOM must match its text, e.g. in an editor. */
        ERROR
    }

    private final ScopeResolver resolver = new ScopeResolver();
    private final Renames renames;

    /** The rule with {@link Renames#FOLLOW}. */
    public ReferenceNames() {
        this(Renames.FOLLOW);
    }

    /** @param renames what to report for a renamed target, unless the context says otherwise */
    public ReferenceNames(Renames renames) {
        super(EObject.class, CODE, UNRESOLVED, AMBIGUOUS, SELF_REFERENCE, INACCESSIBLE);
        this.renames = renames;
    }

    /** The kind of diagnostic a code of this rule stands for; null for a code of another rule. */
    public static CrmlDiagnostic.Kind kind(int code) {
        switch (code) {
            case CODE: return CrmlDiagnostic.Kind.STALE_REFERENCE;
            case UNRESOLVED: return CrmlDiagnostic.Kind.UNRESOLVED_REFERENCE;
            case AMBIGUOUS: return CrmlDiagnostic.Kind.AMBIGUOUS_REFERENCE;
            case SELF_REFERENCE: return CrmlDiagnostic.Kind.SELF_REFERENCE;
            case INACCESSIBLE: return CrmlDiagnostic.Kind.INACCESSIBLE_REFERENCE;
            default: return null;
        }
    }

    /** Applies to a traced reference of a file that is linked: before, there is nothing to compare. */
    @Override
    public boolean appliesTo(EObject object) {
        Resource resource = object.eResource();
        if (!(resource instanceof CrmlResource) || !((CrmlResource) resource).isLinked()) {
            return false;
        }
        SourceMap map = SourceMap.of(resource);
        return map != null && !map.links(object).isEmpty();
    }

    @Override
    public boolean check(EObject host, DiagnosticChain diagnostics, Map<Object, Object> context) {
        Renames policy = policy(context);
        boolean result = true;
        for (Map.Entry<EStructuralFeature, List<SourceMap.Link>> written : byFeature(host).entrySet()) {
            EStructuralFeature feature = written.getKey();
            if (feature == CRMLPackage.Literals.LIBRARY__SUPERLIBS) {
                continue;
            }
            List<SourceMap.Link> links = written.getValue();
            List<EObject> targets = targets(host, feature);
            for (int i = 0; i < links.size(); i++) {
                SourceMap.Link link = links.get(i);
                EObject target = targets.size() == links.size() ? targets.get(i) : named(targets, link.name());
                result &= check(host, link, target, policy, diagnostics);
            }
        }
        return result;
    }

    private boolean check(EObject host, SourceMap.Link link, EObject target, Renames policy,
            DiagnosticChain diagnostics) {
        String written = link.name();
        EStructuralFeature feature = link.feature();
        if (written == null) {
            // The parser recovered from a missing name; the syntax error says so.
            return true;
        }
        if (target == null) {
            return unset(host, feature, written, resolver.resolve(host, feature, written, link.options()),
                diagnostics);
        }
        if (target.eIsProxy() || target.eResource() == null) {
            return true;
        }
        String current = target instanceof NamedEntity ? ((NamedEntity) target).getName() : null;
        String as = written.equals(current) ? "'" + written + "'" : "'" + written + "' (renamed to '" + current + "')";
        if (current == null) {
            return error(diagnostics, as + " refers to " + describe(target) + ", which has no name now", host,
                feature);
        }
        Resolution now = resolver.resolve(host, feature, current, link.options());
        if (now.target() != target) {
            return error(diagnostics, as + " refers to " + describe(target) + ", but '" + current + "' denotes "
                + describe(now) + " here", host, feature);
        }
        if (written.equals(current) || policy == Renames.FOLLOW) {
            return true;
        }
        String message = "'" + written + "' refers to " + describe(target) + ", renamed to '" + current
            + "': the text is out of date";
        return policy == Renames.ERROR ? error(diagnostics, message, host, feature)
            : warning(diagnostics, message, host, feature);
    }

    /**
     * Reports an unset reference, written {@code written}, by what its name
     * denotes. A member segment of a path is reported only if the segment
     * before it is an object of a known class: otherwise that segment, its
     * type reference or {@link MemberSegmentOwner} is reported, and the
     * segments after it are not (PATH_ACCESS_SPEC.md, section 10).
     */
    private boolean unset(EObject host, EStructuralFeature feature, String written, Resolution resolution,
            DiagnosticChain diagnostics) {
        String reference = "'" + written + "' (" + host.eClass().getName() + "." + feature.getName() + ")";
        if (feature == CRMLPackage.Literals.MEMBER_SEGMENT__MEMBER) {
            org.openmodelica.crml.model.metamodel.Class owner = MemberAccessScopeStrategy.ownerClass(host);
            if (owner == null) {
                return true;
            }
            if (resolution.status() == Resolution.Status.NOT_FOUND) {
                return error(UNRESOLVED, diagnostics, "Class '" + owner.getName() + "' has no member '" + written
                    + "'", host, feature);
            }
        }
        switch (resolution.status()) {
            case FOUND:
                return error(diagnostics, "'" + written + "' is not linked, but denotes "
                    + describe(resolution.target()) + " now: resolve the file again", host, feature);
            case AMBIGUOUS:
                return error(AMBIGUOUS, diagnostics, "Ambiguous reference " + reference + ", it can denote: "
                    + candidates(resolution), host, feature);
            case SELF_REFERENCE:
                return error(SELF_REFERENCE, diagnostics, "'" + written + "' cannot refer to itself ("
                    + host.eClass().getName() + "." + feature.getName() + ")", host, feature);
            case NOT_ACCESSIBLE:
                return error(INACCESSIBLE, diagnostics, "'" + written + "' cannot be used here: "
                    + restricted(resolution), host, feature);
            default:
                return error(UNRESOLVED, diagnostics, "Unresolved reference " + reference, host, feature);
        }
    }

    /**
     * The declarations of a {@link Resolution.Status#NOT_ACCESSIBLE} resolution, e.g.
     * "it is the Variable x of M, and of the namespaces around this one,
     * only constants can be used".
     */
    private static String restricted(Resolution resolution) {
        ScopeEntry first = resolution.candidates().get(0);
        String in = first.namespace() instanceof NamedEntity ? " of " + ((NamedEntity) first.namespace()).getName() : "";
        return "it is the " + first.element().eClass().getName() + " " + first.name() + in
            + ", and " + first.restriction().explanation();
    }

    /** The candidates of an ambiguous resolution: each with the namespace declaring it and its file name. */
    private static String candidates(Resolution resolution) {
        StringBuilder text = new StringBuilder();
        for (ScopeEntry candidate : resolution.candidates()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(candidate.element().eClass().getName()).append(' ').append(candidate.name());
            Namespace declaring = candidate.element().getNamespace();
            if (declaring instanceof NamedEntity) {
                text.append(" of ").append(((NamedEntity) declaring).getName());
            }
            Resource file = candidate.element().eResource();
            if (file instanceof CrmlResource) {
                text.append(" (").append(CrmlDiagnostic.fileName(((CrmlResource) file).location())).append(')');
            }
        }
        return text.toString();
    }

    private Renames policy(Map<Object, Object> context) {
        Object value = context == null ? null : context.get(RENAMES);
        return value instanceof Renames ? (Renames) value : renames;
    }

    /** The links of {@code host}, per reference, each in source order. */
    private static Map<EStructuralFeature, List<SourceMap.Link>> byFeature(EObject host) {
        Map<EStructuralFeature, List<SourceMap.Link>> result = new LinkedHashMap<>();
        for (SourceMap.Link link : SourceMap.of(host).links(host)) {
            result.computeIfAbsent(link.feature(), f -> new ArrayList<>()).add(link);
        }
        return result;
    }

    /** The declarations {@code host.feature} is set to, without resolving proxies. */
    @SuppressWarnings("unchecked")
    private static List<EObject> targets(EObject host, EStructuralFeature feature) {
        Object value = host.eGet(feature, false);
        if (feature.isMany()) {
            return (List<EObject>) value;
        }
        return value == null ? Collections.<EObject>emptyList() : Collections.singletonList((EObject) value);
    }

    /**
     * For a many-valued reference that did not get one declaration per name
     * (a name did not resolve): the declaration named {@code name}, if any.
     */
    private static EObject named(List<EObject> targets, String name) {
        for (EObject target : targets) {
            if (target instanceof NamedEntity && name != null && name.equals(((NamedEntity) target).getName())) {
                return target;
            }
        }
        return null;
    }

    private static String describe(Resolution resolution) {
        switch (resolution.status()) {
            case FOUND:
                return describe(resolution.target());
            case AMBIGUOUS:
                List<String> candidates = new ArrayList<>();
                for (ScopeEntry entry : resolution.candidates()) {
                    candidates.add(entry.builtIn() ? entry.toString() : describe(entry.element()));
                }
                return "several declarations (" + String.join(", ", candidates) + ")";
            case SELF_REFERENCE:
                return "the declaration it is written in";
            case NOT_ACCESSIBLE:
                return "only " + describe(resolution.candidates().get(0).element()) + ", which cannot be used here";
            default:
                return "nothing";
        }
    }

    private static String describe(EObject declaration) {
        StringBuilder text = new StringBuilder("the ").append(declaration.eClass().getName());
        if (declaration instanceof NamedEntity) {
            text.append(' ').append(((NamedEntity) declaration).getName());
            Namespace namespace = ((NamedEntity) declaration).getNamespace();
            if (namespace instanceof NamedEntity && ((NamedEntity) namespace).getName() != null) {
                text.append(" of ").append(((NamedEntity) namespace).getName());
            }
        }
        return text.toString();
    }
}
