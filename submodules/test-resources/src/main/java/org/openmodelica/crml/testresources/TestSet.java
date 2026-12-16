package org.openmodelica.crml.testresources;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.openmodelica.crml.util.NaturalCompare;

/**
 * A folder of CRML models that tests run as a whole, and the library path its
 * models are translated with. The constants are the sets of
 * {@code testModels/}; {@link #in(Path)} makes the same kind of set of any
 * folder, such as one of a project's own test resources.
 *
 * <p>Everything is listed in natural order of the file names, so that tests
 * and their reports keep the same order whether the resources are a folder or
 * a jar. Only the files directly in the folder are models of the set; its
 * subfolders are its {@link #cases()}.
 *
 * <p>A set only finds files. What a test does with them, and what their names
 * say about the expected outcome, is the test's business.
 */
public final class TestSet {

    private static final Path TEST_MODELS = TestResourcesRoot.RESOURCES.resolve("testModels");

    /** The CRML libraries of the test models: {@code ETL.crml}, {@code FORM-L.crml}, {@code Units.crml}. */
    public static final TestSet LIBRARIES = of("libraries");
    /** The models of the ETL library; they may use the {@link #LIBRARIES}. */
    public static final TestSet ETL_TEST = of("libraries/ETL_test", LIBRARIES);
    /** The models of the FORM-L library; they may use the {@link #LIBRARIES}. */
    public static final TestSet FORML_TEST = of("libraries/FORML_test", LIBRARIES);
    /** The models of the Units library: user-defined types and units on values. */
    public static final TestSet UNITS_TEST = of("libraries/Units_test");
    /** The examples of the specification document; {@link SpecDocExamples} sorts them by type. */
    public static final TestSet SPEC_DOC_EXAMPLES = of("spec-doc-examples");
    /** Examples to be added to the specification document. */
    public static final TestSet SPEC_DOC_TO_BE_ADDED = of("spec-doc-examples/to_be_added_to_spec");
    /** The use cases: the largest models. */
    public static final TestSet USE_CASES = of("use-cases");
    /** Lifting: an operator applied to {@code x.element}, for every element of {@code x}. */
    public static final TestSet LIFTING = of("lifting");
    /** Paths to members of objects ({@code sys.main.cav}), for translation. */
    public static final TestSet PATH_COMPILATION = of("path-compilation");
    /**
     * External variables and external sets, for the externals file
     * ({@code --externals-json}); a model may come with its expected file,
     * {@code <name>_externals.json}.
     */
    public static final TestSet EXTERNALS = of("externals");
    /**
     * Models spread over several files; each case is a subfolder, loaded as
     * its own library path (see {@link #cases()}).
     */
    public static final TestSet LIBRARY_LOADING = of("library-loading");
    /**
     * The models of the CRML tutorial ({@code resources/crml_tutorial} of the
     * repository). The larger examples are its {@link #cases()}; they are not
     * under {@code testModels/}, so they have no verification fixtures.
     */
    public static final TestSet TUTORIAL = new TestSet("tutorial", TestResourcesRoot.RESOURCES.resolve("tutorial"),
        Collections.<Path>emptyList());

    private final String name;
    private final Path directory;
    private final List<Path> libraryPath;

    private TestSet(String name, Path directory, List<Path> libraryPath) {
        this.name = name;
        this.directory = directory;
        this.libraryPath = Collections.unmodifiableList(new ArrayList<>(libraryPath));
    }

    /** A set of {@code testModels/<name>} that may use the models of {@code libraries}. */
    private static TestSet of(String name, TestSet... libraries) {
        List<Path> libraryPath = new ArrayList<>();
        for (TestSet library : libraries) {
            libraryPath.add(library.directory);
        }
        return new TestSet(name, TEST_MODELS.resolve(name), libraryPath);
    }

    /** The set of the models in {@code directory}, named after it, without a library path. */
    public static TestSet in(Path directory) {
        return new TestSet(directory.getFileName().toString(), directory, Collections.<Path>emptyList());
    }

    /**
     * The name of the set: for a set of {@code testModels/}, its path there
     * ({@code libraries/ETL_test}); otherwise the name of its folder.
     */
    public String name() {
        return name;
    }

    public Path directory() {
        return directory;
    }

    /**
     * The path of the folder under {@code testModels/}, with {@code /} between
     * its names ({@code libraries/ETL_test}), or null if the set is not there.
     * The fixtures of a model mirror it under {@code verificationModels/} and
     * {@code refResults/} (see {@link VerificationCase}).
     */
    String testModelsPath() {
        if (!directory.startsWith(TEST_MODELS) || directory.equals(TEST_MODELS)) {
            return null;
        }
        StringBuilder path = new StringBuilder();
        for (Path element : TEST_MODELS.relativize(directory)) {
            path.append(path.length() == 0 ? "" : "/").append(element.toString());
        }
        return path.toString();
    }

    /** The folders whose libraries the models may use ({@code model M is ETL union ...}); empty if none. */
    public List<Path> libraryPath() {
        return libraryPath;
    }

    /** Every model of the set, disabled ones included. */
    public List<TestModel> models() {
        return list(Files::isRegularFile).stream()
            .filter(TestModel::isModelFile)
            .map(TestModel::new)
            .collect(Collectors.toList());
    }

    /**
     * The model of the set in the file {@code fileName}, e.g. {@code ETL.crml}.
     *
     * @throws IllegalArgumentException if the set has no such model
     */
    public TestModel model(String fileName) {
        for (TestModel model : models()) {
            if (model.fileName().equals(fileName)) {
                return model;
            }
        }
        throw new IllegalArgumentException("the test set " + name + " has no model " + fileName + " (in " + directory + ")");
    }

    /** The files of the enabled models: what a test that does not report disabled models runs. */
    public List<Path> paths() {
        return TestModel.paths(models());
    }

    /**
     * Every subfolder as a set of its own, named after it, whose library path
     * is the subfolder itself: all its files are loaded together, as the
     * cases of {@link #LIBRARY_LOADING} are.
     */
    public List<TestSet> cases() {
        return list(Files::isDirectory).stream()
            .map(dir -> new TestSet(dir.getFileName().toString(), dir, Arrays.asList(dir)))
            .collect(Collectors.toList());
    }

    private List<Path> list(Predicate<Path> filter) {
        try (Stream<Path> list = Files.list(directory)) {
            return list.filter(filter)
                .sorted(Comparator.comparing((Path path) -> path.getFileName().toString(), new NaturalCompare()))
                .collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException("cannot list the test set " + name + " at " + directory, e);
        }
    }

    @Override
    public String toString() {
        return name;
    }
}
