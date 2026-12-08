package org.openmodelica.crml.language.specification;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.testresources.SpecDocExamples;
import org.openmodelica.crml.language.util.CRMLSyntaxResultsWrapper;
import org.openmodelica.crml.language.util.Parser;
import org.openmodelica.crml.testutil.ModelExpectation;
import org.openmodelica.crml.testutil.ReportedTest;
import org.junit.jupiter.api.Assumptions;

public class TypeOtherTest extends ReportedTest {
    /** The examples of the types that have no test of their own, and of no type. */
    static List<Arguments> fileNameSource() {
        return TestSetArguments.of(SpecDocExamples.except(
            SpecDocExamples.BOOLEAN, SpecDocExamples.CLOCK, SpecDocExamples.EVENT,
            SpecDocExamples.INTEGER, SpecDocExamples.OPERATOR, SpecDocExamples.PERIOD,
            SpecDocExamples.PERIODS, SpecDocExamples.REAL, SpecDocExamples.STRING,
            SpecDocExamples.TEMPLATE));
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    void simulateTestFile(final Path fileName, final ModelExpectation expectation, final Boolean isDisabled) throws IOException {
        emit(fileName, "CRML model");
        Assumptions.assumeFalse(isDisabled);
        Parser.ParserResult parsed = new Parser().parse(fileName);

        emit(CRMLSyntaxResultsWrapper.of(parsed.syntax()), "Syntax Errors");
        emit(parsed.toPrettyTree(), "AST");
        assertEquals(expectation.parses(), !parsed.syntax().hasErrors());
    }
}
