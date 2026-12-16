package org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery;

import java.nio.file.Path;
import java.util.List;

import org.openmodelica.crml.testresources.VerificationCase;

/**
 * One CRML model, its fixtures, and how far they let it be verified. Made by
 * {@link CaseDiscovery}. Where the fixtures are, and which exist, is the
 * {@link VerificationCase} of {@code :test-resources}; the {@link Level}s are
 * this engine's.
 */
public final class TestCase {

    private final VerificationCase fixtures;

    TestCase(VerificationCase fixtures) {
        this.fixtures = fixtures;
    }

    /** Where the fixtures are and which exist. */
    public VerificationCase fixtures() {
        return fixtures;
    }

    /** The path of the model's set under {@code testModels/}, e.g. {@code libraries/ETL_test}. */
    public String suite() {
        return fixtures.suite();
    }

    /** The model name, which is also the name of the generated class. */
    public String name() {
        return fixtures.name();
    }

    public Path source() {
        return fixtures.source();
    }

    /** Where the harness is expected, or null for a {@code *_no_ext} model. */
    public Path harness() {
        return fixtures.harness();
    }

    /** Where the reference is expected. */
    public Path reference() {
        return fixtures.reference();
    }

    /** Where the alias file of the reference is expected. */
    public Path aliasFile() {
        return fixtures.aliasFile();
    }

    /**
     * The folders whose libraries the model may use ({@code model M is ETL union ...}),
     * loaded before it is translated; empty if the suite gives none.
     */
    public List<Path> libraryPath() {
        return fixtures.libraryPath();
    }

    /** True for a model with externals; false for a {@code *_no_ext} model. */
    public boolean needsHarness() {
        return fixtures.needsHarness();
    }

    public boolean hasHarness() {
        return fixtures.hasHarness();
    }

    public boolean hasReference() {
        return fixtures.hasReference();
    }

    /** The class to check and simulate, unqualified: the harness's if there is one, else the model. */
    public String simulatedClass() {
        return fixtures.simulatedClass();
    }

    /** The highest level the fixtures allow. */
    public Level maxLevel() {
        return maxLevel(needsHarness(), hasHarness(), hasReference());
    }

    /**
     * The highest level fixtures allow. A model with externals cannot be
     * simulated without its harness, but its generated (partial) model still
     * checks on its own.
     */
    static Level maxLevel(boolean needsHarness, boolean hasHarness, boolean hasReference) {
        if (needsHarness && !hasHarness) {
            return Level.CHECK;
        }
        return hasReference ? Level.VERIFY : Level.SIMULATE;
    }

    public boolean allows(Level level) {
        return maxLevel().isAtLeast(level);
    }

    /** What the fixtures lack to reach {@code level}, or null if nothing. */
    public String missingFor(Level level) {
        if (needsHarness() && !hasHarness() && level.isAtLeast(Level.SIMULATE)) {
            return "no harness at " + harness() + " (a model without one must be named *"
                + VerificationCase.NO_EXTERNALS + ")";
        }
        if (level == Level.VERIFY && !hasReference()) {
            return "no reference result at " + reference();
        }
        return null;
    }

    /** The fixtures and whether they exist, for the report. */
    public String describeFixtures() {
        List<Path> libraryPath = libraryPath();
        return (needsHarness() ? "model with externals; harness " + (hasHarness() ? "present" : "missing")
            : "*" + VerificationCase.NO_EXTERNALS + " model") + "; reference " + (hasReference() ? "present" : "missing")
            + (libraryPath.isEmpty() ? "; no library path" : "; library path " + libraryPath);
    }

    @Override
    public String toString() {
        return fixtures.toString();
    }
}
