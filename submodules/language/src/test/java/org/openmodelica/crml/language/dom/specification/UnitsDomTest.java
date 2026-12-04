package org.openmodelica.crml.language.dom.specification;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.testresources.TestResourcesRoot;
import org.openmodelica.crml.testutil.ModelExpectation;
import org.openmodelica.crml.testutil.ReportedTest;

/**
 * The DOM version of {@code ctests.UnitsTests}: builds and links the models of
 * {@code testModels/libraries/Units_test} (user-defined types and units on
 * values) and the Units library itself ({@code testModels/libraries/Units.crml}),
 * and reports their DOM and the findings of validating it.
 */
public class UnitsDomTest extends DomSpecificationTest {

    static List<Arguments> fileNameSource() {
        Path libraries = TestResourcesRoot.RESOURCES.resolve("testModels").resolve("libraries");
        List<Arguments> tests = new ArrayList<>();
        tests.addAll(ReportedTest.fileNameSourceHelperDom(libraries.resolve("Units_test")));
        tests.add(Arguments.of(libraries.resolve("Units.crml"), ModelExpectation.CORRECT, false));
        return tests;
    }

    @Override
    protected boolean reportsValidation() {
        return true;
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    void translateToDom(final Path fileName, final ModelExpectation expectation, final Boolean isDisabled) throws IOException {
        checkDom(fileName, expectation, isDisabled);
    }
}
