package org.openmodelica.crml.language.ctests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.CRMLSyntaxResultsWrapper;
import org.openmodelica.crml.language.util.Parser;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.testresources.TestSet;
import org.openmodelica.crml.testutil.ModelExpectation;
import org.openmodelica.crml.testutil.ReportedTest;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;


public class FORMLTests extends ReportedTest {

    static List<Arguments> fileNameSource() {
        List<Arguments> tests = TestSetArguments.of(TestSet.FORML_TEST);
        tests.add(TestSetArguments.of(TestSet.LIBRARIES.model("FORM-L.crml")));
        return tests;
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
