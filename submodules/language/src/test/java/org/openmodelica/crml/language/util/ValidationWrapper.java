package org.openmodelica.crml.language.util;

import static j2html.TagCreator.p;
import static j2html.TagCreator.table;
import static j2html.TagCreator.tbody;
import static j2html.TagCreator.td;
import static j2html.TagCreator.th;
import static j2html.TagCreator.thead;
import static j2html.TagCreator.tr;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.antlr.v4.runtime.Token;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EValidator;
import org.eclipse.emf.ecore.resource.Resource;
import org.openmodelica.crml.language.validation.CRMLValidator;
import org.openmodelica.crml.language.validation.ValidationRule;
import org.openmodelica.crml.language.workspace.SourceMap;
import org.openmodelica.crml.testutil.CustomHtmlReporter;

import j2html.tags.DomContent;

/**
 * Reports the findings of validating a DOM ({@code CrmlWorkspace.validate}):
 * one row per finding, with its severity, the rule that reported it (a CRML
 * rule by name, or EMF's own constraints), its position in the source and its
 * message.
 *
 * <p>Findings that only repeat a diagnostic of the resource (its build and
 * link errors, reported elsewhere) are left out.
 */
public class ValidationWrapper implements CustomHtmlReporter {

    private static final Map<Integer, String> RULES = new HashMap<>();

    static {
        for (ValidationRule<?> rule : CRMLValidator.INSTANCE.getRules()) {
            for (int code : rule.getCodes()) {
                RULES.put(code, rule.getClass().getSimpleName());
            }
        }
    }

    private final List<Diagnostic> findings = new ArrayList<>();
    private final SourceMap sources;

    private ValidationWrapper(Diagnostic result, SourceMap sources, Collection<? extends Resource.Diagnostic> known) {
        this.sources = sources;
        collect(result, known);
    }

    /**
     * @param result  the result of validating a DOM
     * @param sources where the objects of the DOM are in the source; may be null
     * @param known   diagnostics already reported, e.g. the resource's errors
     */
    public static ValidationWrapper of(Diagnostic result, SourceMap sources,
            Collection<? extends Resource.Diagnostic> known) {
        return new ValidationWrapper(result, sources, known);
    }

    /** The findings, without those that repeat a known diagnostic. */
    public List<Diagnostic> findings() {
        return findings;
    }

    private void collect(Diagnostic diagnostic, Collection<? extends Resource.Diagnostic> known) {
        if (diagnostic.getChildren().isEmpty()) {
            Object subject = diagnostic.getData().isEmpty() ? null : diagnostic.getData().get(0);
            boolean repeated = subject instanceof Resource.Diagnostic && known.contains(subject);
            if (diagnostic.getSeverity() != Diagnostic.OK && !repeated) {
                findings.add(diagnostic);
            }
            return;
        }
        for (Diagnostic child : diagnostic.getChildren()) {
            collect(child, known);
        }
    }

    @Override
    public Object report() {
        if (findings.isEmpty()) {
            return p("No findings.");
        }
        List<DomContent> rows = new ArrayList<>();
        for (Diagnostic finding : findings) {
            rows.add(tr(
                td(severity(finding.getSeverity())),
                td(rule(finding)),
                td(position(finding)),
                td(finding.getMessage())));
        }
        return table(
            thead(tr(th("Severity"), th("Rule"), th("Line:column"), th("Message"))),
            tbody(rows.toArray(new DomContent[0])));
    }

    private static String severity(int severity) {
        switch (severity) {
            case Diagnostic.ERROR: return "ERROR";
            case Diagnostic.WARNING: return "WARNING";
            case Diagnostic.INFO: return "INFO";
            case Diagnostic.CANCEL: return "CANCEL";
            default: return String.valueOf(severity);
        }
    }

    /** The CRML rule by name; EMF's constraints and others by source and code. */
    private static String rule(Diagnostic finding) {
        if (CRMLValidator.DIAGNOSTIC_SOURCE.equals(finding.getSource()) && RULES.containsKey(finding.getCode())) {
            return RULES.get(finding.getCode()) + " (" + finding.getCode() + ")";
        }
        if (EValidator.MARKER.equals(finding.getSource()) || "org.eclipse.emf.ecore".equals(finding.getSource())) {
            return "EMF (" + finding.getCode() + ")";
        }
        return finding.getSource() + " (" + finding.getCode() + ")";
    }

    private String position(Diagnostic finding) {
        if (sources == null || finding.getData().isEmpty() || !(finding.getData().get(0) instanceof EObject)) {
            return "";
        }
        Token token = sources.position((EObject) finding.getData().get(0));
        return token == null ? "" : token.getLine() + ":" + (token.getCharPositionInLine() + 1);
    }
}
