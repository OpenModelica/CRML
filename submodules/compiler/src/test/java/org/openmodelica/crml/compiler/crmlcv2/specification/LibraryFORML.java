package org.openmodelica.crml.compiler.crmlcv2.specification;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.TestSet;

/** The FORM-L library's test models. */
public class LibraryFORML extends OMCv2SpecificationTest {
    static List<Path> fileNameSource() {
        return TestSet.FORML_TEST.paths();
    }

    /** The models may use the test libraries ({@code is ETL union ...}). */
    @Override
    protected List<Path> libraryPath() {
        return TestSet.FORML_TEST.libraryPath();
    }
}
