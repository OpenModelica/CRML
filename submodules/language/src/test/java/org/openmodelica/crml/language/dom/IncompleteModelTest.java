package org.openmodelica.crml.language.dom;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.LanguageModelsRoot;
import org.openmodelica.crml.testresources.TestSet;

/**
 * Models with syntax errors, as an editor sees them while they are being
 * written: the cases of {@code languageModels/incomplete} (see
 * {@link LanguageModelsRoot}). Each case states in its {@code expected.constraints}
 * what of the partial DOM must be there, checked as described in
 * {@link CaseFolderTest}.
 */
public class IncompleteModelTest extends CaseFolderTest {

    static final TestSet CASES = TestSet.in(LanguageModelsRoot.RESOURCES.resolve("incomplete"));

    static List<Arguments> cases() {
        return casesIn(CASES);
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("cases")
    void parseAndBuild(final String caseName, final Path caseDir) throws IOException {
        check(caseDir);
    }
}
