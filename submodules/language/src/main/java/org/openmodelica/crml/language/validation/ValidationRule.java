package org.openmodelica.crml.language.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.BasicDiagnostic;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.DiagnosticChain;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;

/**
 * One validation rule over the CRML object model, run by {@link CRMLValidator}
 * on every object that is an instance of {@link #getTarget() its target type}.
 *
 * <p>A rule reports its findings with {@link #error} or {@link #warning}, which
 * follow the EMF conventions: the diagnostic's data is the offending object,
 * then the feature at fault (if any), then any other objects involved, so
 * tools can locate the problem. When the
 * caller passes no {@link DiagnosticChain}, nothing is reported and only the
 * returned verdict counts.
 *
 * @param <T> type of the objects the rule checks
 */
public abstract class ValidationRule<T extends EObject> {

    private final Class<T> target;
    private final int code;
    private final List<Integer> codes;

    /**
     * @param target     type of the objects the rule checks; subtypes are checked too
     * @param code       diagnostic code of the rule, unique among the rules of a validator
     * @param otherCodes further codes, for a rule that reports several kinds of finding
     *                   (see {@link #error(int, DiagnosticChain, String, EObject, EStructuralFeature)})
     */
    protected ValidationRule(Class<T> target, int code, int... otherCodes) {
        this.target = target;
        this.code = code;
        List<Integer> all = new ArrayList<>();
        all.add(code);
        for (int other : otherCodes) {
            all.add(other);
        }
        this.codes = Collections.unmodifiableList(all);
    }

    /** Type of the objects the rule checks. */
    public Class<T> getTarget() {
        return target;
    }

    /** Diagnostic code of the rule, reported in {@link Diagnostic#getCode()}. */
    public int getCode() {
        return code;
    }

    /** Every code the rule reports: {@link #getCode()}, then the others. */
    public List<Integer> getCodes() {
        return codes;
    }

    /**
     * True if {@code object} is an instance of {@link #getTarget() the target
     * type} or one of its subtypes. {@link CRMLValidator} calls
     * {@link #check} only on objects for which this returns true.
     *
     * <p>Override to narrow the rule further than its type allows, for example
     * to skip objects in a particular container. The override must still return
     * false for objects that are not instances of the target type, since
     * {@link #check} receives them cast to {@code T}.
     *
     * @param object any object of the model being validated
     * @return whether the rule checks {@code object}
     */
    public boolean appliesTo(EObject object) {
        return target.isInstance(object);
    }

    /**
     * Checks {@code object}, which {@link #appliesTo(EObject) the rule applies to}.
     *
     * @param object      the object to check
     * @param diagnostics where to report findings; may be {@code null}
     * @param context     the validation context shared by all validators of one run
     * @return false if the object violates the rule with severity error
     */
    public abstract boolean check(T object, DiagnosticChain diagnostics, Map<Object, Object> context);

    /** Type-checked entry point for {@link CRMLValidator}. */
    final boolean run(EObject object, DiagnosticChain diagnostics, Map<Object, Object> context) {
        return check(target.cast(object), diagnostics, context);
    }

    /** Reports an error on {@code object} (and {@code feature}, if not null); returns false. */
    protected boolean error(DiagnosticChain diagnostics, String message, EObject object, EStructuralFeature feature) {
        report(diagnostics, Diagnostic.ERROR, message, object, feature);
        return false;
    }

    /** As {@link #error(DiagnosticChain, String, EObject, EStructuralFeature)}, with one of {@link #getCodes()}. */
    protected boolean error(int code, DiagnosticChain diagnostics, String message, EObject object,
            EStructuralFeature feature) {
        report(code, diagnostics, Diagnostic.ERROR, message, object, feature);
        return false;
    }

    /**
     * Reports an error on {@code object.feature}, naming the objects
     * {@code related} to it in the data after the feature, e.g. the element
     * of a many-valued reference at fault; returns false.
     */
    protected boolean error(DiagnosticChain diagnostics, String message, EObject object, EStructuralFeature feature,
            Object... related) {
        report(diagnostics, Diagnostic.ERROR, message, object, feature, related);
        return false;
    }

    /** Reports a warning on {@code object} (and {@code feature}, if not null); returns true. */
    protected boolean warning(DiagnosticChain diagnostics, String message, EObject object, EStructuralFeature feature) {
        report(diagnostics, Diagnostic.WARNING, message, object, feature);
        return true;
    }

    private void report(DiagnosticChain diagnostics, int severity, String message, EObject object, EStructuralFeature feature,
            Object... related) {
        report(code, diagnostics, severity, message, object, feature, related);
    }

    private static void report(int code, DiagnosticChain diagnostics, int severity, String message, EObject object,
            EStructuralFeature feature, Object... related) {
        if (diagnostics == null) {
            return;
        }
        Object[] data = feature == null ? new Object[] { object } : new Object[] { object, feature };
        if (related.length > 0) {
            Object[] all = new Object[data.length + related.length];
            System.arraycopy(data, 0, all, 0, data.length);
            System.arraycopy(related, 0, all, data.length, related.length);
            data = all;
        }
        diagnostics.add(new BasicDiagnostic(severity, CRMLValidator.DIAGNOSTIC_SOURCE, code, message, data));
    }
}
