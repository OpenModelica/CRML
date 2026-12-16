package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification;

import java.util.ArrayList;
import java.util.List;

import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.reference.Aliases;
import org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal.Binding;

/**
 * Which signals carry an output's meaning in each result: the generated ones
 * ({@link Contract}), each paired with its counterpart in the reference
 * ({@link Aliases}). The two may encode the value differently - a
 * clock's ticks as pulses in one, as a counter in the other - so each pair is
 * compared after converting whichever needs it (see {@link Comparison}).
 *
 * <p>Everything else in the records that implement a type - a clock's counter
 * and tick buffer, the start and close events of a period - is implementation,
 * and is not compared.
 */
final class Observation {

    /** One generated signal and its counterpart in the reference. */
    static final class Check {
        final Binding actual;
        final Binding expected;

        Check(Binding actual, Binding expected) {
            this.actual = actual;
            this.expected = expected;
        }

        /** The signals compared, compiled model first, and how the reference's was found if not by name. */
        String describe() {
            if (actual.signal().equals(expected.signal()) && actual.encoding() == expected.encoding()) {
                return actual.signal();
            }
            return actual.signal() + " ~ " + expected.signal() + " (" + expected.encoding() + ", "
                + expected.origin() + ")";
        }
    }

    private Observation() {
    }

    /** The checks of {@code output}, of kind SCALAR, CLOCK, PERIOD or EVENT, in the order of its contract. */
    static List<Check> of(Outputs.Output output, Aliases aliases) {
        List<Check> checks = new ArrayList<>();
        for (Binding generated : Contract.of(output)) {
            checks.add(new Check(generated, aliases.locate(generated)));
        }
        return checks;
    }
}
