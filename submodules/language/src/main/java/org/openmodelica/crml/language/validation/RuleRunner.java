package org.openmodelica.crml.language.validation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.BasicDiagnostic;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;

/**
 * Runs CRML {@link ValidationRule rules} over a DOM by walking it, without
 * EMF's {@link org.eclipse.emf.ecore.util.Diagnostician} and without EMF's
 * own constraints. The findings are the same as those of the rules in
 * {@link CRMLValidator#validate(EObject)}.
 *
 * <p>It exists for the code that runs everywhere the language module does,
 * the web build (TeaVM) included: the Diagnostician and EMF's constraints
 * read their messages from resource bundles, which TeaVM does not support.
 * {@code CrmlWorkspace#resolve()} uses it; a full validation with
 * {@link CRMLValidator} adds EMF's constraints.
 */
public final class RuleRunner {

    private RuleRunner() {
    }

    /**
     * The findings of {@code rules} on {@code root} and everything it
     * contains, as children of the result, in tree order.
     *
     * @param context the validation context, e.g. with
     *        {@link org.openmodelica.crml.language.validation.rules.ReferenceNames#RENAMES}; may be null
     */
    public static Diagnostic check(EObject root, List<? extends ValidationRule<?>> rules, Map<Object, Object> context) {
        BasicDiagnostic result = new BasicDiagnostic(CRMLValidator.DIAGNOSTIC_SOURCE, 0, "CRML rules on " + root,
            new Object[] { root });
        Map<Object, Object> shared = context == null ? new HashMap<Object, Object>() : context;
        check(root, rules, result, shared);
        for (TreeIterator<EObject> contents = root.eAllContents(); contents.hasNext();) {
            check(contents.next(), rules, result, shared);
        }
        return result;
    }

    /** As {@link #check(EObject, List, Map)} with the {@link CRMLValidator#defaultRules() default rules}. */
    public static Diagnostic check(EObject root) {
        return check(root, CRMLValidator.INSTANCE.getRules(), null);
    }

    private static void check(EObject object, List<? extends ValidationRule<?>> rules, BasicDiagnostic result,
            Map<Object, Object> context) {
        for (ValidationRule<?> rule : rules) {
            if (rule.appliesTo(object)) {
                rule.run(object, result, context);
            }
        }
    }
}
