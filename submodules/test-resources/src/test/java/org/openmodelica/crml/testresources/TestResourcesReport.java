package org.openmodelica.crml.testresources;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.testutil.ModelExpectation;
import org.openmodelica.crml.testutil.ReportedTest;
import org.openmodelica.crml.util.NaturalCompare;

/**
 * A report on what {@code :test-resources} offers and on whether its files are
 * set up the way the sets and fixtures expect them: one entry per named
 * {@link TestSet}, and checks across all of {@code testModels/},
 * {@code verificationModels/} and {@code refResults/}. A test fails for each
 * finding; the report says what was found.
 *
 * <p>It checks file names and folders only. Whether a model parses, translates
 * or verifies is for the tests of the other projects.
 */
public class TestResourcesReport extends ReportedTest {

    private static final Path TEST_MODELS = TestResourcesRoot.RESOURCES.resolve("testModels");
    private static final Path VERIFICATION_MODELS = TestResourcesRoot.RESOURCES.resolve("verificationModels");
    private static final Path REFERENCES = TestResourcesRoot.RESOURCES.resolve("refResults");

    /** Every constant of {@link TestSet}, by its name, in the order of declaration. */
    static List<Arguments> namedSets() {
        List<Arguments> sets = new ArrayList<>();
        for (Field field : TestSet.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == TestSet.class) {
                try {
                    sets.add(Arguments.of(field.getName(), field.get(null)));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        return sets;
    }

    /**
     * A named set: its models, cases and library path, and for a set under
     * {@code testModels/}, which fixtures its models have. A finding is a
     * missing folder, a set without models, a library path entry that is not
     * a folder, or a file name with a marker that is no longer used.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("namedSets")
    void testSet(String constant, TestSet set) {
        List<String> findings = new ArrayList<>();
        emit(TestResourcesRoot.RESOURCES.relativize(set.directory()).toString(), "Folder");
        if (!Files.isDirectory(set.directory())) {
            findings.add("the folder " + set.directory() + " does not exist");
            report(findings);
            return;
        }

        List<TestModel> models = set.models();
        List<TestSet> cases = set.cases();
        Table summary = new Table("", "");
        summary.row("models", models.size());
        summary.row("of which disabled", models.stream().filter(TestModel::disabled).count());
        summary.row("cases (subfolders)", cases.isEmpty() ? "none"
            : cases.stream().map(TestSet::name).collect(Collectors.joining(", ")));
        List<String> emptyCases = cases.stream().filter(c -> c.models().isEmpty()).map(TestSet::name)
            .collect(Collectors.toList());
        if (!emptyCases.isEmpty()) {
            summary.row("cases without models", String.join(", ", emptyCases));
        }
        summary.row("library path", set.libraryPath().isEmpty() ? "none"
            : set.libraryPath().stream().map(p -> TestResourcesRoot.RESOURCES.relativize(p).toString())
                .collect(Collectors.joining(", ")));
        emit(summary, "Summary");

        if (models.isEmpty() && cases.isEmpty()) {
            findings.add("the set has no models and no cases");
        }
        for (Path entry : set.libraryPath()) {
            if (!Files.isDirectory(entry)) {
                findings.add("the library path entry " + entry + " is not a folder");
            }
        }

        Table modelTable = new Table("case", "model", "expectation", "disabled");
        describeModels("", set, modelTable, findings);
        for (TestSet testCase : cases) {
            describeModels(testCase.name(), testCase, modelTable, findings);
        }
        emit(modelTable, "Models");

        Table others = new Table("file");
        for (Path file : files(set.directory(), path -> !TestModel.isModelFile(path))) {
            others.row(file.getFileName());
        }
        if (!others.isEmpty()) {
            emit(others, "Other files");
        }

        if (set.testModelsPath() != null && !models.isEmpty()) {
            Table fixtures = new Table("model", "harness", "reference", "aliases");
            for (VerificationCase verification : VerificationCase.of(set)) {
                fixtures.row(verification.name(),
                    harnessState(verification),
                    verification.hasReference() ? "present" : "missing",
                    Files.isRegularFile(verification.aliasFile()) ? "present" : "-");
            }
            emit(fixtures, "Verification fixtures");
        }
        report(findings);
    }

    private static String harnessState(VerificationCase verification) {
        if (verification.needsHarness()) {
            return verification.hasHarness() ? "present" : "missing";
        }
        return "not needed";
    }

    private static void describeModels(String caseName, TestSet set, Table table, List<String> findings) {
        for (TestModel model : set.models()) {
            String expectation;
            try {
                expectation = ModelExpectation.fromFileName(model.fileName()).toString();
            } catch (IllegalArgumentException e) {
                expectation = "invalid";
                findings.add(e.getMessage());
            }
            table.row(caseName, model.fileName(), expectation, model.disabled() ? "yes" : "");
        }
    }

    /**
     * Every model under {@code testModels/} is in a named set: in its folder,
     * in one of its cases, or in a folder of its library path. Others are
     * offered to no test.
     */
    @Test
    void everyModelIsInANamedSet() {
        Set<Path> covered = new HashSet<>();
        for (Arguments arguments : namedSets()) {
            TestSet set = (TestSet) arguments.get()[1];
            covered.add(set.directory());
            covered.addAll(set.libraryPath());
            if (Files.isDirectory(set.directory())) {
                for (TestSet testCase : set.cases()) {
                    covered.add(testCase.directory());
                }
            }
        }
        List<String> findings = new ArrayList<>();
        for (Path model : walk(TEST_MODELS, path -> Files.isRegularFile(path) && TestModel.isModelFile(path))) {
            if (!covered.contains(model.getParent())) {
                findings.add(TEST_MODELS.relativize(model) + " is in no named set");
            }
        }
        report(findings);
    }

    /**
     * Every file under {@code verificationModels/} is in the harness folder of
     * a model, and every file under {@code refResults/} is the reference or
     * the alias file of one, as {@link VerificationCase} names them. A
     * fixture that is not is never used: misnamed, misplaced, or left over.
     * The harness files of no model are reported by the highest folder that
     * holds no harness folder, so that a misplaced library is one finding.
     */
    @Test
    void everyFixtureBelongsToAModel() {
        Set<Path> harnesses = new HashSet<>();
        Set<Path> references = new HashSet<>();
        for (Path folder : walk(TEST_MODELS, Files::isDirectory)) {
            String suite = TestSet.in(folder).testModelsPath();
            if (suite == null) {
                continue;
            }
            for (TestModel model : TestSet.in(folder).models()) {
                String fileName = model.fileName();
                if (model.disabled()) {
                    fileName = fileName.substring(0, fileName.length() - TestModel.DISABLED.length());
                }
                VerificationCase verification = VerificationCase.of(suite, folder.resolve(fileName),
                    Collections.<Path>emptyList());
                if (verification.harness() != null) {
                    harnesses.add(verification.harness());
                }
                references.add(verification.reference());
                references.add(verification.aliasFile());
            }
        }

        Map<Path, Integer> strayHarnessFiles = new TreeMap<>(Comparator.comparing(Path::toString, new NaturalCompare()));
        for (Path file : walk(VERIFICATION_MODELS, Files::isRegularFile)) {
            if (harnesses.stream().noneMatch(file::startsWith)) {
                strayHarnessFiles.merge(strayRoot(file, harnesses), 1, Integer::sum);
            }
        }
        List<String> findings = new ArrayList<>();
        for (Map.Entry<Path, Integer> stray : strayHarnessFiles.entrySet()) {
            Path relative = TestResourcesRoot.RESOURCES.relativize(stray.getKey());
            findings.add(Files.isDirectory(stray.getKey())
                ? relative + "/ (" + stray.getValue() + " files) is in the harness folder of no model"
                : relative + " is in the harness folder of no model");
        }
        for (Path file : walk(REFERENCES, Files::isRegularFile)) {
            if (!references.contains(file)) {
                findings.add(TestResourcesRoot.RESOURCES.relativize(file) + " is the reference of no model");
            }
        }
        report(findings);
    }

    /** The highest folder above {@code file}, or {@code file} itself, that holds no harness folder. */
    private static Path strayRoot(Path file, Set<Path> harnesses) {
        Path root = file;
        for (Path parent = file.getParent(); !parent.equals(VERIFICATION_MODELS); parent = parent.getParent()) {
            Path folder = parent;
            if (harnesses.stream().anyMatch(harness -> harness.startsWith(folder))) {
                break;
            }
            root = parent;
        }
        return root;
    }

    /** Every example of the specification document has a type, so that a test of its type runs it. */
    @Test
    void everySpecDocExampleHasAType() {
        Map<SpecDocExamples, Integer> counts = new EnumMap<>(SpecDocExamples.class);
        Table table = new Table("type", "file names start with", "examples");
        for (SpecDocExamples type : SpecDocExamples.values()) {
            counts.put(type, type.models().size());
            table.row(type, type.prefix(), counts.get(type));
        }
        emit(table, "Examples by type");
        emit(TestSet.SPEC_DOC_TO_BE_ADDED.models().size() + " examples to be added to the document",
            "To be added");

        List<String> findings = new ArrayList<>();
        for (TestModel model : SpecDocExamples.unclassified()) {
            findings.add(model.fileName() + " starts with the name of no type");
        }
        for (Map.Entry<SpecDocExamples, Integer> count : counts.entrySet()) {
            if (count.getValue() == 0) {
                findings.add("no example is of the type " + count.getKey());
            }
        }
        report(findings);
    }

    /** Puts the findings in the report and fails if there is any. */
    private void report(List<String> findings) {
        Table table = new Table("finding");
        for (String finding : findings) {
            table.row(finding);
        }
        emit(findings.isEmpty() ? "none" : table, "Findings");
        assertTrue(findings.isEmpty(), findings.size() + " findings:" + System.lineSeparator()
            + String.join(System.lineSeparator(), findings));
    }

    /** The entries of {@code folder} that pass {@code filter}, in natural order. */
    private static List<Path> files(Path folder, Predicate<Path> filter) {
        try (Stream<Path> list = Files.list(folder)) {
            return sorted(list.filter(Files::isRegularFile).filter(filter));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Everything under {@code root}, {@code root} included, that passes {@code filter}, in natural order. */
    private static List<Path> walk(Path root, Predicate<Path> filter) {
        try (Stream<Path> walk = Files.walk(root)) {
            return sorted(walk.filter(filter));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Path> sorted(Stream<Path> paths) {
        return paths.sorted(Comparator.comparing(Path::toString, new NaturalCompare())).collect(Collectors.toList());
    }
}
