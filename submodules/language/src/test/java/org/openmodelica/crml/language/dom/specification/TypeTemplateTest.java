package org.openmodelica.crml.language.dom.specification;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openmodelica.crml.language.util.SpecsRoot;
import org.openmodelica.crml.language.util.TestSetArguments;
import org.openmodelica.crml.testresources.SpecDocExamples;
import org.openmodelica.crml.testutil.ModelExpectation;

public class TypeTemplateTest extends DomSpecificationTest {

    static List<Arguments> fileNameSource() {
        return TestSetArguments.parsable(SpecsRoot.set("template").models(), SpecDocExamples.TEMPLATE.models());
    }

    @ParameterizedTest
    @MethodSource("fileNameSource")
    void translateToDom(final Path fileName, final ModelExpectation expectation, final Boolean isDisabled) throws IOException {
        checkDom(fileName, expectation, isDisabled);
    }
}
