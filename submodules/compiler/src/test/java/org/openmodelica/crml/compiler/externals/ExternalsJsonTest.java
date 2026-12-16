package org.openmodelica.crml.compiler.externals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.compiler.util.CrmlFrontEnd;
import org.openmodelica.crml.language.util.Parser;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.model.metamodel.Set;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.testresources.TestSet;

import crml.language.grammar.crmlParser;

/**
 * The externals file ({@code --externals-json}) that OMEdit reads to generate
 * a verification model: schema {@code crml-externals/0.1}, as PR #99 wrote it
 * from the legacy parse tree.
 *
 * <p>Two checks: the files under {@code testModels/externals} next to their
 * model ({@code <stem>_externals.json}) are matched byte for byte, and every
 * model of the corpus that both front ends accept gives the same text as the
 * PR #99 exporter ({@link LegacyExternalsExport}), so tools that read the
 * file see no difference.
 */
public class ExternalsJsonTest {

    private static final List<TestSet> CORPUS = Arrays.asList(TestSet.EXTERNALS, TestSet.SPEC_DOC_EXAMPLES,
        TestSet.USE_CASES, TestSet.LIFTING, TestSet.PATH_COMPILATION, TestSet.ETL_TEST, TestSet.FORML_TEST,
        TestSet.UNITS_TEST, TestSet.LIBRARIES);

    static Stream<Arguments> goldenFiles() throws IOException {
        List<Arguments> arguments = new ArrayList<>();
        for (Path model : TestSet.EXTERNALS.paths()) {
            Path golden = golden(model);
            if (Files.isRegularFile(golden)) {
                arguments.add(Arguments.of(model.getFileName().toString(), model, golden));
            }
        }
        return arguments.stream();
    }

    static Stream<Arguments> corpus() {
        List<Arguments> arguments = new ArrayList<>();
        for (TestSet set : CORPUS) {
            for (Path model : set.paths()) {
                arguments.add(Arguments.of(set.name() + "/" + model.getFileName(), set, model));
            }
        }
        return arguments.stream();
    }

    private static Path golden(Path model) {
        return model.resolveSibling(stem(model) + ExternalsJson.FILE_SUFFIX);
    }

    private static String stem(Path model) {
        String name = model.getFileName().toString();
        return name.endsWith(".crml") ? name.substring(0, name.length() - ".crml".length()) : name;
    }

    private static CrmlFrontEnd frontEnd(CrmlWorkspace workspace, Path model) throws IOException {
        CrmlFrontEnd frontEnd = CrmlFrontEnd.run(workspace, model);
        assumeFalse(frontEnd.hasSyntaxErrors(), () -> "syntax errors: " + frontEnd.syntaxErrors());
        assumeTrue(frontEnd.diagnostics().isEmpty(), () -> "front-end errors: " + frontEnd.diagnostics());
        assumeTrue(frontEnd.dom() instanceof Library, "not a library or model");
        return frontEnd;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("goldenFiles")
    public void matchesTheGoldenFile(String name, Path model, Path golden) throws IOException {
        String expected = new String(Files.readAllBytes(golden), StandardCharsets.UTF_8);
        CrmlFrontEnd frontEnd = CrmlFrontEnd.run(model);
        assertTrue(frontEnd.diagnostics().isEmpty() && !frontEnd.hasSyntaxErrors(),
            () -> "front-end errors: " + frontEnd.syntaxErrors() + frontEnd.diagnostics());
        String actual = ExternalsJson.write(ExternalsExtractor.extract((Library) frontEnd.dom(), name));
        assertEquals(expected, actual);
    }

    @Test
    public void thereIsAGoldenFile() throws IOException {
        assertTrue(goldenFiles().count() > 0, "no <stem>_externals.json under " + TestSet.EXTERNALS.directory());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("corpus")
    public void matchesThePullRequest99Exporter(String name, TestSet set, Path model) throws IOException {
        Parser.ParserResult parsed = new Parser().parse(model);
        assumeFalse(parsed.syntax().hasErrors(), "the legacy parser rejects the model");
        String legacy = new LegacyExternalsExport((crmlParser.DefinitionContext) parsed.ast())
            .toJson(model.getFileName().toString());

        CrmlWorkspace workspace = new CrmlWorkspace(set.libraryPath());
        workspace.loadLibraryPath();
        CrmlFrontEnd frontEnd = frontEnd(workspace, model);
        String actual = ExternalsJson.write(ExternalsExtractor.extract((Library) frontEnd.dom(),
            model.getFileName().toString()));
        assertEquals(withoutSetLiteralRequirements(legacy, frontEnd.dom()), withoutTrailingCommas(actual));
    }

    /**
     * The one deliberate difference from PR #99: it tells a set by the
     * {@code {}} of the declaration, so {@code Boolean S is { b1, b2 };} is a
     * requirement there, and OMEdit would bind the array {@code req.S} to a
     * scalar status. Here a variable defined by a set literal is a set, as
     * the language says, and is not listed. Those entries are dropped from
     * the PR #99 text, and trailing commas from both, before comparing.
     */
    private static String withoutSetLiteralRequirements(String legacy, EObject root) {
        java.util.Set<String> sets = new java.util.HashSet<>();
        if (root instanceof Model) {
            for (Variable variable : ((Model) root).getVariables()) {
                if (Boolean.TRUE.equals(variable.getCollection()) && variable.getDefinition() instanceof Set) {
                    sets.add(variable.getName());
                }
            }
        }
        StringBuilder text = new StringBuilder();
        boolean requirements = false;
        for (String line : legacy.split("\n", -1)) {
            if (line.startsWith("  \"")) {
                requirements = line.startsWith("  \"requirements\"");
            }
            if (requirements && line.startsWith("    {\"name\": \"")) {
                String name = line.substring("    {\"name\": \"".length(), line.indexOf('"', "    {\"name\": \"".length()));
                if (sets.contains(name)) {
                    continue;
                }
            }
            text.append(line).append('\n');
        }
        return withoutTrailingCommas(text.substring(0, text.length() - 1));
    }

    private static String withoutTrailingCommas(String text) {
        return text.replaceAll("(?m),$", "");
    }

    /** Externals of a model that declares none: empty lists, but the keys are there. */
    @Test
    public void aModelWithoutExternalsHasEmptyLists() {
        String text = ExternalsJson.write(new ExternalsManifest("M", "M.crml",
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        assertTrue(text.contains("\"schema\": \"" + ExternalsJson.SCHEMA + "\""), text);
        assertTrue(text.contains("\"externals\": []"), text);
        assertTrue(text.contains("\"sets\": []"), text);
    }
}
