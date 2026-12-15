package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.Omc;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.OmcRun;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal.Encoding;

/**
 * Compares the checks of a case in omc, with the comparisons and conversions of
 * {@code CRMLVerification.mo}, which is copied into the case's directory. One
 * script, {@code verify.mos}, reads every signal and prints one verdict per
 * check, {@code @@CHECK <n> <verdict>}, in order, where the verdict is
 * <ul>
 * <li>{@code NOT_IN_REFERENCE}: the reference does not record the expected signal;</li>
 * <li>{@code MISSING}: the result does not record the actual signal;</li>
 * <li>{@code MATCH}, or {@code DIFFERS <how>}.</li>
 * </ul>
 * The script runs on its own in the case's directory ({@code omc verify.mos}).
 */
final class Comparison {

    private static final String LIBRARY = "CRMLVerification.mo";

    private Comparison() {
    }

    /** Runs the comparison of {@code checks}; failed unless it printed a verdict for each. */
    static OmcRun run(Path directory, Path result, Path reference, double tolerance, List<Observation.Check> checks)
            throws IOException, InterruptedException {
        Path library = library(directory);
        StringBuilder script = new StringBuilder()
            .append("ok := loadFile(").append(Omc.literal(library)).append(");\n")
            .append("if not ok then print(getErrorString() + \"\\n\"); exit(1); end if;\n")
            .append("resultFile := ").append(Omc.literal(result)).append(";\n")
            .append("referenceFile := ").append(Omc.literal(reference)).append(";\n")
            .append("resultNames := readSimulationResultVars(resultFile);\n")
            .append("referenceNames := readSimulationResultVars(referenceFile);\n")
            // A file omc cannot read has no names: stop, rather than find nothing in it.
            .append("if size(resultNames, 1) == 0 or size(referenceNames, 1) == 0 then ")
            .append("print(getErrorString() + \"\\n\"); exit(1); end if;\n")
            .append("tolerance := ").append(tolerance).append(";\n");
        for (int i = 0; i < checks.size(); i++) {
            Observation.Check check = checks.get(i);
            String actual = check.actual.signal();
            String expected = check.expected.signal();
            script.append("\n// ").append(check.describe()).append('\n')
                .append("if not CRMLVerification.contains(referenceNames, ").append(Omc.literal(expected))
                .append(") then\n  verdict := \"NOT_IN_REFERENCE\";\n")
                .append("elseif not CRMLVerification.contains(resultNames, ").append(Omc.literal(actual))
                .append(") then\n  verdict := \"MISSING\";\n")
                .append("else\n")
                .append("  actual := readSimulationResult(resultFile, {time, ").append(actual).append("});\n")
                .append("  expected := readSimulationResult(referenceFile, {time, ").append(expected).append("});\n")
                .append("  verdict := ").append(call(check.actual.encoding(), "actual", check.expected.encoding(),
                    "expected", "tolerance")).append(";\n")
                .append("end if;\n")
                .append("print(\"@@CHECK ").append(i + 1).append(" \" + verdict + \"\\n\");\n");
        }
        script.append("print(\"@@END\\n\" + getErrorString() + \"\\n\");\n");
        OmcRun run = Omc.run(directory, "verify.mos", script.toString());
        return run.withProblem(run.value("END") == null || run.values("CHECK").size() != checks.size()
            ? "the comparison stopped: " + run.errors() : null);
    }

    /**
     * The call that compares {@code actual} with {@code expected}, two Modelica
     * expressions of signals in the given encodings, which must have the same form:
     * {@code trajectory} for Reals, {@code steps} for the rest, each signal
     * converted first if its encoding needs it.
     */
    static String call(Encoding actualEncoding, String actual, Encoding expectedEncoding, String expected,
            String tolerance) {
        String comparison = actualEncoding.form() == Encoding.Form.TRAJECTORY ? "trajectory" : "steps";
        return "CRMLVerification." + comparison + "(" + converted(actualEncoding, actual) + ", "
            + converted(expectedEncoding, expected) + ", " + tolerance + ")";
    }

    /** {@code signal}, converted to the canonical representation of its encoding's form. */
    private static String converted(Encoding encoding, String signal) {
        switch (encoding) {
            case BOOLEAN:
                return "CRMLVerification.Compat.booleanToBoolean4(" + signal + ")";
            case PULSES:
                return "CRMLVerification.Compat.pulsesToCount(" + signal + ")";
            default:
                return signal;
        }
    }

    /** The verdicts of a {@link #run} that succeeded, one per check, in order. */
    static List<String> verdicts(OmcRun run) {
        List<String> verdicts = new ArrayList<>();
        for (String line : run.values("CHECK")) {
            verdicts.add(line.substring(line.indexOf(' ') + 1));
        }
        return verdicts;
    }

    /** {@code CRMLVerification.mo}, copied into {@code directory}. */
    static Path library(Path directory) throws IOException {
        Path library = directory.resolve(LIBRARY);
        try (InputStream in = Comparison.class.getResourceAsStream(LIBRARY)) {
            Files.copy(in, library, StandardCopyOption.REPLACE_EXISTING);
        }
        return library;
    }
}
