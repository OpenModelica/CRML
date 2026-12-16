package org.openmodelica.crml.compiler.crmlcv2.specification;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.SpecDocExamples;

public class TypeClock extends OMCv2SpecificationTest {
    static List<Path> fileNameSource() {
        return SpecDocExamples.CLOCK.paths();
    }
}
