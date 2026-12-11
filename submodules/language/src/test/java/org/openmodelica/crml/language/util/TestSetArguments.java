package org.openmodelica.crml.language.util;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.provider.Arguments;
import org.openmodelica.crml.testresources.TestModel;
import org.openmodelica.crml.testresources.TestSet;
import org.openmodelica.crml.testutil.ModelArguments;

/**
 * The models of {@link TestSet}s as the arguments of a parameterized test,
 * {@code (Path file, ModelExpectation expectation, Boolean isDisabled)}: the
 * sets of {@code :test-resources} composed with {@link ModelArguments} of
 * {@code :util-test}, which do not know each other.
 */
public final class TestSetArguments {

    private TestSetArguments() {
    }

    /** Every model of the sets, disabled ones included, set by set. */
    public static List<Arguments> of(TestSet... sets) {
        List<Arguments> arguments = new ArrayList<>();
        for (TestSet set : sets) {
            arguments.addAll(of(set.models()));
        }
        return arguments;
    }

    /** The models of the sets expected to parse: a model with a syntax error never reaches the DOM. */
    public static List<Arguments> parsable(TestSet... sets) {
        return ModelArguments.parsable(of(sets));
    }

    /**
     * Every model of the lists, in order, such as the models of a set
     * followed by some {@link org.openmodelica.crml.testresources.SpecDocExamples}.
     */
    @SafeVarargs
    public static List<Arguments> of(List<TestModel>... models) {
        List<Arguments> arguments = new ArrayList<>();
        for (List<TestModel> list : models) {
            for (TestModel model : list) {
                arguments.add(of(model));
            }
        }
        return arguments;
    }

    /** The models of the lists expected to parse. */
    @SafeVarargs
    public static List<Arguments> parsable(List<TestModel>... models) {
        return ModelArguments.parsable(of(models));
    }

    /** One model. */
    public static Arguments of(TestModel model) {
        return ModelArguments.of(model.path(), model.disabled());
    }
}
