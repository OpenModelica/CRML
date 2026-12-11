package org.openmodelica.crml.compiler.crmlcv2.specification;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.TestSet;

/**
 * The ETL library's test models. These are the first corpus that exercises
 * user-defined operators and their call sites, so they only produce meaningful
 * Modelica once operators are translated.
 */
public class LibraryETL extends OMCv2SpecificationTest {
    static List<Path> fileNameSource() {
        return TestSet.ETL_TEST.paths();
    }

    /** The models may use the test libraries ({@code is ETL union ...}). */
    @Override
    protected List<Path> libraryPath() {
        return TestSet.ETL_TEST.libraryPath();
    }
}
