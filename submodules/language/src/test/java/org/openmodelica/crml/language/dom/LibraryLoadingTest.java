package org.openmodelica.crml.language.dom;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.LanguageModelsRoot;
import org.openmodelica.crml.testresources.TestResourcesRoot;

/**
 * Models spread over several files: the library-loading cases, checked as
 * described in {@link CaseFolderTest}. They are in two folders:
 * <ul>
 * <li>{@code testModels/library-loading} in {@code :test-resources}: the cases
 *     with a valid model, which {@code LibraryLoading} in {@code :compiler}
 *     also translates;</li>
 * <li>{@code languageModels/library-loading} of this project: the cases with
 *     only error files, which only this project checks.</li>
 * </ul>
 */
public class LibraryLoadingTest extends CaseFolderTest {

    static final Path CASES = TestResourcesRoot.RESOURCES.resolve("testModels").resolve("library-loading");
    static final Path ERROR_CASES = LanguageModelsRoot.RESOURCES.resolve("library-loading");

    static List<Arguments> cases() throws IOException {
        return casesIn(CASES, ERROR_CASES);
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("cases")
    void parseAndBuild(final String caseName, final Path caseDir) throws IOException {
        check(caseDir);
    }
}
