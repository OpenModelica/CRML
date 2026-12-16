package org.openmodelica.crml.compiler.crmlcv2.specification;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.TestSet;

/** The use-case models: the largest inputs in the corpus. */
public class UseCases extends OMCv2SpecificationTest {
    static List<Path> fileNameSource() {
        return TestSet.USE_CASES.paths();
    }
}
