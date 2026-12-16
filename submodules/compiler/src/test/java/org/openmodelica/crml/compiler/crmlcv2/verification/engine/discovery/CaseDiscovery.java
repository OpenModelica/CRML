package org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.openmodelica.crml.testresources.TestSet;
import org.openmodelica.crml.testresources.VerificationCase;

/**
 * Stage I: the cases of a suite, a {@link TestSet} of {@code :test-resources},
 * each paired with its fixtures as {@link VerificationCase} finds them. Only
 * looks at the file system. Every case loads the set's library path before
 * translation, so a suite whose models use libraries ({@code model M is ETL union ...})
 * gets them from its set.
 */
public final class CaseDiscovery {

    private CaseDiscovery() {
    }

    /**
     * Every enabled model of {@code set}: those with externals first, then the
     * {@code *_no_ext} ones, each in the order of the set.
     */
    public static List<TestCase> discover(TestSet set) {
        List<TestCase> withExternals = new ArrayList<>();
        List<TestCase> noExternals = new ArrayList<>();
        for (VerificationCase fixtures : VerificationCase.of(set)) {
            TestCase testCase = new TestCase(fixtures);
            (testCase.needsHarness() ? withExternals : noExternals).add(testCase);
        }
        withExternals.addAll(noExternals);
        return withExternals;
    }

    static TestCase of(String suite, Path source) {
        return of(suite, source, Collections.<Path>emptyList());
    }

    static TestCase of(String suite, Path source, List<Path> libraryPath) {
        return new TestCase(VerificationCase.of(suite, source, libraryPath));
    }
}
