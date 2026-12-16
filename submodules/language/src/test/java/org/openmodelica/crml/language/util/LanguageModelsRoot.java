package org.openmodelica.crml.language.util;

import java.nio.file.Path;

import org.openmodelica.crml.util.SafeResource;

/**
 * The models of the tests that are only about this project: error detection,
 * partial input and the like, which the rest of the toolchain is not expected
 * to accept. Models that the whole toolchain should handle are in
 * {@code :test-resources} instead.
 * <pre>
 * languageModels/incomplete/        models being written, with syntax errors
 * languageModels/library-loading/   library-loading cases with only error files
 * languageModels/path-access/       paths to members of objects, mostly wrong ones
 * </pre>
 */
public final class LanguageModelsRoot {
    public static final Path RESOURCES = SafeResource.get("languageModels/languageModelsRoot.txt").getParent();

    private LanguageModelsRoot() {
    }
}
