package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery.TestCase;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.OmcRun;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.Simulation;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation.Translation;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.reference.Aliases;

/**
 * Stage III: the model's outputs against the reference.
 * <ol>
 * <li>What is compared: the model's CRML variables ({@link Outputs}).</li>
 * <li>How each is seen in the two results ({@link Observation}): the signals the
 * compiler generates ({@link Contract}), and their counterparts in the reference
 * ({@link Aliases}).</li>
 * <li>Whether they agree: one omc script checks that both results record the
 * signals and compares them ({@link Comparison}).</li>
 * </ol>
 * An output the reference records but the simulation does not produce is
 * {@code MISSING}, not skipped. A wrong alias file of the reference throws.
 */
public final class Verifier {

    private Verifier() {
    }

    public static VerificationResult verify(TestCase testCase, Translation translation, Simulation simulation)
            throws IOException, InterruptedException {
        Path directory = simulation.workspace().directory();
        Aliases aliases = Aliases.load(testCase.aliasFile());
        List<Outputs.Output> outputs = Outputs.of(translation.model(), translation.trace());
        List<List<Observation.Check>> observations = new ArrayList<>();
        List<Observation.Check> checks = new ArrayList<>();
        for (Outputs.Output output : outputs) {
            boolean compared = output.kind != Outputs.Kind.INPUT && output.kind != Outputs.Kind.NO_RULE;
            List<Observation.Check> observation = compared
                ? Observation.of(output, aliases) : Collections.<Observation.Check>emptyList();
            observations.add(observation);
            checks.addAll(observation);
        }
        aliases.checkAllUsed();

        double tolerance = 1e-4 * Math.max(1, parse(simulation.stopTime()));
        OmcRun run = Comparison.run(directory, simulation.resultFile(), simulation.reference(), tolerance, checks);
        if (!run.ok()) {
            return new VerificationResult(directory, Collections.<OutputResult>emptyList(),
                Collections.singletonList(run), run.reason());
        }
        List<String> verdicts = Comparison.verdicts(run);
        List<OutputResult> results = new ArrayList<>();
        int n = 0;
        for (int i = 0; i < outputs.size(); i++) {
            List<Observation.Check> observation = observations.get(i);
            results.add(result(outputs.get(i), observation, verdicts.subList(n, n += observation.size()), aliases));
        }
        return new VerificationResult(directory, results, Collections.singletonList(run), null);
    }

    /**
     * What came of {@code output}, from the verdicts of its checks, in order: the
     * first check whose counterpart the reference does not record makes it
     * {@code NOT_IN_REFERENCE} (an optional one is left out), unless a check before
     * it lacked its signal in the result, which makes it {@code DROPPED} if the
     * translation dropped it, else {@code MISSING}.
     */
    private static OutputResult result(Outputs.Output output, List<Observation.Check> checks, List<String> verdicts,
            Aliases aliases) {
        switch (output.kind) {
            case INPUT:
                return OutputResult.of(output, OutputResult.Status.INPUT, "", "");
            case NO_RULE:
                return OutputResult.of(output, OutputResult.Status.NO_RULE, "", "");
            default:
                break;
        }
        StringBuilder comparedAs = new StringBuilder();
        StringBuilder differences = new StringBuilder();
        String missing = null;
        for (int i = 0; i < checks.size() && missing == null; i++) {
            Observation.Check check = checks.get(i);
            String verdict = verdicts.get(i);
            if (verdict.equals("NOT_IN_REFERENCE")) {
                String why = aliases.notFound(check.actual, check.expected);
                if (check.actual.isOptional()) {
                    continue;
                }
                return OutputResult.of(output, OutputResult.Status.NOT_IN_REFERENCE, "", why);
            }
            if (verdict.equals("MISSING")) {
                missing = check.actual.signal();
            } else if (verdict.startsWith("DIFFERS ")) {
                differences.append(differences.length() == 0 ? "" : "; ")
                    .append(check.describe()).append(": ").append(verdict.substring("DIFFERS ".length()));
            } else if (!verdict.equals("MATCH")) {
                throw new IllegalStateException("unknown verdict for " + check.describe() + ": " + verdict);
            }
            comparedAs.append(comparedAs.length() == 0 ? "" : ", ").append(check.describe());
        }
        if (output.dropped) {
            return OutputResult.of(output, OutputResult.Status.DROPPED, "", "the translation produced no component for it");
        }
        if (missing != null) {
            return OutputResult.of(output, OutputResult.Status.MISSING, "", "the result has no " + missing);
        }
        return OutputResult.of(output,
            differences.length() == 0 ? OutputResult.Status.MATCH : OutputResult.Status.DIFFERS,
            comparedAs.toString(), differences.toString());
    }

    private static double parse(String number) {
        try {
            return number == null ? 0 : Double.parseDouble(number.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
