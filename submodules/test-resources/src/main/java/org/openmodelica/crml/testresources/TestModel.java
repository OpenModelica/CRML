package org.openmodelica.crml.testresources;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One model file of a {@link TestSet}: {@code <name>.crml}, or
 * {@code <name>.crml.disabled} for a model that is in the set but switched off.
 * What the file name says about the expected outcome (the markers of
 * {@code ModelExpectation} in {@code :util-test}) is left to the tests.
 */
public final class TestModel {

    /** The suffix that switches a model off. */
    public static final String DISABLED = ".disabled";

    private final Path path;

    TestModel(Path path) {
        this.path = path;
    }

    /** True if {@code file} is a model file, enabled or disabled. */
    static boolean isModelFile(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".crml") || name.endsWith(".crml" + DISABLED);
    }

    public Path path() {
        return path;
    }

    public String fileName() {
        return path.getFileName().toString();
    }

    /** True for a model that is switched off ({@code *.crml.disabled}). */
    public boolean disabled() {
        return fileName().endsWith(DISABLED);
    }

    /** The files of the enabled models among {@code models}: what a test that does not report disabled models runs. */
    public static List<Path> paths(List<TestModel> models) {
        return models.stream()
            .filter(model -> !model.disabled())
            .map(TestModel::path)
            .collect(Collectors.toList());
    }

    @Override
    public String toString() {
        return fileName();
    }
}
