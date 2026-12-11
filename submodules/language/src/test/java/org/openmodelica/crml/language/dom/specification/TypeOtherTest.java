package org.openmodelica.crml.language.dom.specification;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.testresources.SpecDocExamples;
import org.openmodelica.crml.testutil.ModelExpectation;

public class TypeOtherTest extends DomSpecificationTest {

    /** The examples of the types that have no test of their own, and of no type. */
    static List<Arguments> fileNameSource() {
        return TestSetArguments.parsable(SpecDocExamples.except(
            SpecDocExamples.BOOLEAN, SpecDocExamples.CLOCK, SpecDocExamples.EVENT,
            SpecDocExamples.INTEGER, SpecDocExamples.OPERATOR, SpecDocExamples.PERIOD,
            SpecDocExamples.PERIODS, SpecDocExamples.REAL, SpecDocExamples.STRING,
            SpecDocExamples.TEMPLATE));
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    void translateToDom(final Path fileName, final ModelExpectation expectation, final Boolean isDisabled) throws IOException {
        checkDom(fileName, expectation, isDisabled);
    }
}
