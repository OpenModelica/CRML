package org.openmodelica.crml.language.dom.specification;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.testresources.TestSet;
import org.openmodelica.crml.testutil.ModelExpectation;

/**
 * The DOM version of {@code ctests.UnitsTests}: builds and links the models of
 * {@code testModels/libraries/Units_test} (user-defined types and units on
 * values) and the Units library itself ({@code testModels/libraries/Units.crml}),
 * and reports their DOM and the findings of validating it.
 */
public class UnitsDomTest extends DomSpecificationTest {

    static List<Arguments> fileNameSource() {
        List<Arguments> tests = TestSetArguments.parsable(TestSet.UNITS_TEST);
        tests.add(TestSetArguments.of(TestSet.LIBRARIES.model("Units.crml")));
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
