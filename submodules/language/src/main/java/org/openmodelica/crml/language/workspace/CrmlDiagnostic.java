package org.openmodelica.crml.language.workspace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.eclipse.emf.ecore.resource.Resource;

/**
 * A problem of a {@link CrmlResource}, at a position in its text: a syntax
 * error, a DOM building failure, an exception thrown by a stage, or a finding
 * of validation. All of them are in {@link CrmlResource#getDiagnostics()}; the
 * errors of loading and of the stages are also in {@link Resource#getErrors()}.
 */
public class CrmlDiagnostic implements Resource.Diagnostic {

    /** What kind of problem it is, so tests can match on it. */
    public enum Kind {
        /** Rejected by the parser. */
        SYNTAX,
        /** Building the DOM failed. */
        DOM_BUILD,
        /** Nothing in scope has the name. Reported by validation. */
        UNRESOLVED_REFERENCE,
        /** The linker failed with an exception. */
        LINKING,
        /**
         * A name denotes several declarations at the same level, e.g. one in
         * each of two libraries. Reported by validation.
         */
        AMBIGUOUS_REFERENCE,
        /** A name is used in its own declaration, e.g. {@code Boolean x is x;}. Reported by validation. */
        SELF_REFERENCE,
        /**
         * A name denotes a declaration that cannot be used where it is
         * written, e.g. a variable of the model in an operator body. Reported
         * by validation.
         */
        INACCESSIBLE_REFERENCE,
        /**
         * A reference does not match its name any more, after the DOM was
         * changed in code: its target's name denotes something else where it
         * is, or an unset reference's name now denotes a declaration.
         * Reported by validation.
         */
        STALE_REFERENCE,
        DUPLICATE_DECLARATION,
        /** Operator-call resolution failed: an ambiguous call, or one that no operator in scope matches. */
        OPERATOR_CALL,
        /** Linking the lifted values failed. */
        LIFTING,
        /**
         * A dependency is declared by a file that has syntax or build errors.
         * Reported by validation, on the dependent; the dependency's own
         * errors are not repeated.
         */
        BROKEN_DEPENDENCY,
        /** No file of the run declares a dependency's name. Reported by validation. */
        MISSING_DEPENDENCY,
        /** Several files of the run declare a dependency's name. Reported by validation. */
        AMBIGUOUS_DEPENDENCY,
        /** A root depends on itself, directly or through others. Reported by validation. */
        DEPENDENCY_CYCLE,
        /** A library depends on a model. Reported by validation. */
        LIBRARY_DEPENDS_ON_MODEL,
        /**
         * Translating a model to Modelica dropped an element. Reported by the
         * compiler at the object that triggered it, which may be in another
         * file than the translated model, e.g. an operator of a library. It
         * does not change the state of the resource: the DOM is still complete.
         */
        TRANSLATION,
        /** Any other finding of validation: a CRML rule or one of EMF's own constraints. */
        VALIDATION;

        /**
         * True for a problem of a dependency of the file (missing, broken,
         * ambiguous, cyclic, a library depending on a model), read from its
         * header by validation.
         */
        public boolean isDependencyProblem() {
            return this == MISSING_DEPENDENCY || this == BROKEN_DEPENDENCY || this == AMBIGUOUS_DEPENDENCY
                || this == DEPENDENCY_CYCLE || this == LIBRARY_DEPENDS_ON_MODEL;
        }
    }

    /** How bad it is. */
    public enum Severity {
        ERROR,
        WARNING,
        INFO
    }

    /** How much of the location {@link #format} shows. */
    public enum LocationStyle {
        /** The location as the file was loaded, e.g. the path given on the command line. */
        FULL,
        /** Only the file name: enough when the files of a run sit in one folder. */
        FILE_NAME,
        /** No location: enough when a run has a single file. */
        NONE
    }

    private final Kind kind;
    private final Severity severity;
    private final List<?> data;
    private final String message;
    private final String location;
    private final int line;
    private final int column;
    private final Throwable cause;

    public CrmlDiagnostic(Kind kind, String message, String location, int line, int column) {
        this(kind, message, location, line, column, null);
    }

    /**
     * @param cause the exception behind this diagnostic, kept for reports
     *        and {@code --stacktrace}; may be null
     */
    public CrmlDiagnostic(Kind kind, String message, String location, int line, int column, Throwable cause) {
        this(kind, Severity.ERROR, message, location, line, column, cause, Collections.emptyList());
    }

    /**
     * @param data  the objects the diagnostic is about, the first one being
     *        where it is; e.g. the object and the feature a validation rule
     *        reported. Empty if none.
     */
    public CrmlDiagnostic(Kind kind, Severity severity, String message, String location, int line, int column,
            Throwable cause, List<?> data) {
        this.kind = kind;
        this.severity = severity;
        this.data = Collections.unmodifiableList(new ArrayList<>(data));
        this.message = message;
        this.location = location;
        this.line = line;
        this.column = column;
        this.cause = cause;
    }

    /** A diagnostic for an exception, without a source position. */
    public static CrmlDiagnostic of(Kind kind, Throwable cause, String location) {
        String message = cause.getMessage() != null ? cause.getMessage() : cause.toString();
        return new CrmlDiagnostic(kind, message, location, 0, 0, cause);
    }

    public Kind getKind() { return kind; }

    public Severity getSeverity() { return severity; }

    /** True if it is an {@link Severity#ERROR error}. */
    public boolean isError() { return severity == Severity.ERROR; }

    /** The objects it is about, the first one being where it is; empty for most loading problems. */
    public List<?> getData() { return data; }

    /** The exception behind this diagnostic, or null if there is none. */
    public Throwable getCause() { return cause; }

    @Override public String getMessage() { return message; }
    @Override public String getLocation() { return location; }
    @Override public int getLine() { return line; }
    @Override public int getColumn() { return column; }

    /**
     * {@code location:line:column: KIND: message}, the location as
     * {@code style} says; a warning or info shows its severity before the kind.
     */
    public String format(LocationStyle style) {
        String shown = null;
        if(style != LocationStyle.NONE) {
            if(style == LocationStyle.FILE_NAME)
                shown = fileName(location);
            else 
                shown = location;
        }
        String level = severity == Severity.ERROR ? "" : severity + " ";
        return (shown == null ? "" : shown + ":") + line + ":" + column + ": " + level + kind + ": " + message;
    }

    /**
     * {@code diagnostic} as {@link #format} shows it if it is a
     * CrmlDiagnostic, as its {@code toString} otherwise.
     */
    public static String format(Resource.Diagnostic diagnostic, LocationStyle style) {
        return diagnostic instanceof CrmlDiagnostic ? ((CrmlDiagnostic) diagnostic).format(style) : String.valueOf(diagnostic);
    }

    /** The last segment of a path or URI; null for null. */
    public static String fileName(String location) {
        if (location == null) {
            return null;
        }
        int slash = Math.max(location.lastIndexOf('/'), location.lastIndexOf('\\'));
        return location.substring(slash + 1);
    }

    /** With the full location, see {@link LocationStyle#FULL}. */
    @Override
    public String toString() {
        return format(LocationStyle.FULL);
    }
}
