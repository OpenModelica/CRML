package org.openmodelica.crml.testresources;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One model of a {@link TestSet} and where its verification fixtures are
 * expected. The fixtures are in two trees parallel to {@code testModels/},
 * under the same path as the set (the suite, e.g. {@code libraries/ETL_test}):
 * <pre>
 * testModels/&lt;suite&gt;/&lt;Name&gt;.crml
 * verificationModels/&lt;suite&gt;/&lt;Name&gt;/            harness: &lt;Name&gt;_verif.mo extends &lt;Name&gt; and binds its externals
 * refResults/&lt;suite&gt;/&lt;Name&gt;_verif_ref.mat        reference for the harness
 * refResults/&lt;suite&gt;/&lt;Name&gt;_no_ext_ref.mat       reference for a *_no_ext model
 * refResults/&lt;suite&gt;/&lt;reference&gt;.aliases          optional: signals the reference records under another name
 * </pre>
 * The references are Dymola simulations of hand-written reference models
 * ({@code libraries/modelica/CRML_test}), so they are independent of any CRML
 * compiler.
 *
 * <p>A model named {@code *_no_ext} binds all its variables itself, so it needs
 * no harness. Every other model has externals, and cannot be simulated without
 * the harness that binds them.
 *
 * <p>This class only says where the fixtures are and whether they exist; how
 * far a case can then be verified is the test's business.
 */
public final class VerificationCase {

    /** The suffix of a model that needs no harness. */
    public static final String NO_EXTERNALS = "_no_ext";
    /** The suffix of the harness class, {@code <Name>_verif}. */
    public static final String HARNESS = "_verif";

    private static final Path VERIFICATION_MODELS = TestResourcesRoot.RESOURCES.resolve("verificationModels");
    private static final Path REFERENCES = TestResourcesRoot.RESOURCES.resolve("refResults");

    private final String suite;
    private final String name;
    private final Path source;
    private final Path harness;
    private final Path reference;
    private final List<Path> libraryPath;

    private VerificationCase(String suite, String name, Path source, Path harness, Path reference,
            List<Path> libraryPath) {
        this.suite = suite;
        this.name = name;
        this.source = source;
        this.harness = harness;
        this.reference = reference;
        this.libraryPath = Collections.unmodifiableList(new ArrayList<>(libraryPath));
    }

    /**
     * A case for every enabled model of {@code set}, in the order of the set,
     * each with the set's library path.
     *
     * @throws IllegalArgumentException if the set is not under {@code testModels/},
     *         where the fixtures are looked for
     */
    public static List<VerificationCase> of(TestSet set) {
        String suite = set.testModelsPath();
        if (suite == null) {
            throw new IllegalArgumentException("the test set " + set + " is not under testModels/, so it has no fixtures");
        }
        List<VerificationCase> cases = new ArrayList<>();
        for (Path source : set.paths()) {
            cases.add(of(suite, source, set.libraryPath()));
        }
        return cases;
    }

    /** The case of the model {@code source} of {@code suite}, translated with {@code libraryPath}. */
    public static VerificationCase of(String suite, Path source, List<Path> libraryPath) {
        String file = source.getFileName().toString();
        String name = file.endsWith(".crml") ? file.substring(0, file.length() - ".crml".length()) : file;
        Path references = REFERENCES.resolve(suite);
        if (name.endsWith(NO_EXTERNALS)) {
            return new VerificationCase(suite, name, source, null, references.resolve(name + "_ref.mat"), libraryPath);
        }
        return new VerificationCase(suite, name, source, VERIFICATION_MODELS.resolve(suite).resolve(name),
            references.resolve(name + HARNESS + "_ref.mat"), libraryPath);
    }

    /** The path of the set under {@code testModels/}, e.g. {@code libraries/ETL_test}. */
    public String suite() {
        return suite;
    }

    /** The model name, which is also the name of the generated class. */
    public String name() {
        return name;
    }

    public Path source() {
        return source;
    }

    /** Where the harness is expected, or null for a {@code *_no_ext} model. */
    public Path harness() {
        return harness;
    }

    /** Where the reference is expected. */
    public Path reference() {
        return reference;
    }

    /** Where the alias file of the reference is expected: {@code X_ref.mat} has {@code X_ref.aliases}. */
    public Path aliasFile() {
        String file = reference.getFileName().toString();
        String base = file.endsWith(".mat") ? file.substring(0, file.length() - ".mat".length()) : file;
        return reference.resolveSibling(base + ".aliases");
    }

    /**
     * The folders whose libraries the model may use ({@code model M is ETL union ...}),
     * loaded before it is translated; empty if the set gives none.
     */
    public List<Path> libraryPath() {
        return libraryPath;
    }

    /** True for a model with externals; false for a {@code *_no_ext} model. */
    public boolean needsHarness() {
        return harness != null;
    }

    public boolean hasHarness() {
        return harness != null && Files.isDirectory(harness);
    }

    public boolean hasReference() {
        return Files.isRegularFile(reference);
    }

    /** The class to check and simulate, unqualified: the harness's if there is one, else the model. */
    public String simulatedClass() {
        return hasHarness() ? name + HARNESS : name;
    }

    @Override
    public String toString() {
        return suite + "/" + name + ".crml";
    }
}
