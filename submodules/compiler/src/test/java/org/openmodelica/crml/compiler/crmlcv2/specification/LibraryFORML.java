package org.openmodelica.crml.compiler.crmlcv2.specification;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.TestSet;

/** The FORM-L library's test models. */
public class LibraryFORML extends OMCv2SpecificationTest {
    static List<Path> fileNameSource() {
        return TestSet.FORML_TEST.paths();
    }
}
