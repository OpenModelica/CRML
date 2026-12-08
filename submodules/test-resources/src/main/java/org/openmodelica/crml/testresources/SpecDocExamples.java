package org.openmodelica.crml.testresources;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The examples of the specification document ({@link TestSet#SPEC_DOC_EXAMPLES}),
 * by the type they are about. A file name starts with the name of its type
 * ({@code BooleanAnd.crml}, {@code PeriodsWhile.crml}); the longest one that
 * matches wins, so {@code PeriodsWhile.crml} is a {@link #PERIODS} example, not
 * a {@link #PERIOD} one.
 *
 * <p>The examples still to be added to the document are a set of their own,
 * {@link TestSet#SPEC_DOC_TO_BE_ADDED}.
 */
public enum SpecDocExamples {
    BOOLEAN("Boolean"),
    CATEGORY("Category"),
    CLOCK("Clock"),
    EVENT("Event"),
    INTEGER("Integer"),
    OPERATOR("Operator"),
    /** The partial types. */
    PARTIAL("Partial"),
    PERIOD("Period"),
    PERIODS("Periods"),
    PROBABILITY("Probability"),
    REAL("Real"),
    SET("Set"),
    STRING("String"),
    TEMPLATE("Template");

    private final String prefix;

    SpecDocExamples(String prefix) {
        this.prefix = prefix;
    }

    /** What the file names of the examples start with, e.g. {@code Boolean}. */
    public String prefix() {
        return prefix;
    }

    /** The examples of this type, disabled ones included. */
    public List<TestModel> models() {
        return TestSet.SPEC_DOC_EXAMPLES.models().stream()
            .filter(model -> typeOf(model) == this)
            .collect(Collectors.toList());
    }

    /** The files of the enabled examples of this type. */
    public List<Path> paths() {
        return TestModel.paths(models());
    }

    /**
     * The examples of every type but {@code types}, and those of no type at
     * all: what a test of the other types covers, so that an example of a new
     * type is not left out.
     */
    public static List<TestModel> except(SpecDocExamples... types) {
        List<SpecDocExamples> excluded = Arrays.asList(types);
        return TestSet.SPEC_DOC_EXAMPLES.models().stream()
            .filter(model -> !excluded.contains(typeOf(model)))
            .collect(Collectors.toList());
    }

    /** The examples whose file name starts with no type's name. */
    public static List<TestModel> unclassified() {
        return except(values());
    }

    /** The type of an example, or null if its file name starts with no type's name. */
    public static SpecDocExamples typeOf(TestModel model) {
        SpecDocExamples type = null;
        for (SpecDocExamples candidate : values()) {
            if (model.fileName().startsWith(candidate.prefix)
                && (type == null || candidate.prefix.length() > type.prefix.length())) {
                type = candidate;
            }
        }
        return type;
    }
}
