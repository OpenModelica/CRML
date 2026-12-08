package org.openmodelica.crml.testutil;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.params.provider.Arguments;

/**
 * The arguments of a parameterized test over model files:
 * {@code (Path file, ModelExpectation expectation, Boolean isDisabled)}, the
 * expectation read from the file name (see {@link ModelExpectation}).
 *
 * <p>Takes the file and whether it is disabled as plain values, so the list of
 * models can come from anywhere, e.g. the test sets of {@code :test-resources}.
 */
public final class ModelArguments {

    private ModelArguments() {
    }

    /** The arguments for one model file. */
    public static Arguments of(Path file, boolean disabled) {
        return Arguments.of(file, ModelExpectation.fromFileName(file.getFileName().toString()), disabled);
    }

    /** The expectation of arguments made by {@link #of}. */
    public static ModelExpectation expectation(Arguments arguments) {
        return (ModelExpectation) arguments.get()[1];
    }

    /** Only the arguments of models expected to parse: a model with a syntax error never reaches the DOM. */
    public static List<Arguments> parsable(List<Arguments> arguments) {
        return arguments.stream()
            .filter(args -> expectation(args).parses())
            .collect(Collectors.toList());
    }
}
