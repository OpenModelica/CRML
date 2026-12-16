package org.openmodelica.crml.compiler.crmlcv2.verification.engine.verification.signal;

/**
 * How a signal in a result file represents a value.
 *
 * <p>Two results may represent the same value differently: a clock as a pulse of
 * {@code true4} at each tick in one, as a counter that steps up at each tick in
 * the other. Each encoding belongs to a {@link Form}, and two signals are
 * comparable if their forms are the same. A signal that does not already have
 * its form's canonical representation is converted before the comparison (see
 * {@code Comparison}).
 */
public enum Encoding {

    /** A discrete value as it is: Integer, Boolean4 (1 to 4), a period's open flag, an event's time. */
    VALUE(Form.STEPS),
    /** A plain Boolean, as 0 and 1: false becomes {@code false4} and true {@code true4}. */
    BOOLEAN(Form.STEPS),
    /** A continuous signal. */
    REAL(Form.TRAJECTORY),
    /** {@code true4} for an instant at each tick, such as {@code CRMLClock.out}: converted to a count. */
    PULSES(Form.TICKS),
    /** The number of ticks so far, such as a synchronous clock's activation count. */
    COUNTER(Form.TICKS);

    /** What an encoding represents; two signals are comparable if they have the same form. */
    public enum Form {
        /** The sequence of values taken and the instants they are taken. */
        STEPS,
        /** The number of ticks over time. */
        TICKS,
        /** Values over time, compared at the reference's time points. */
        TRAJECTORY
    }

    private final Form form;

    Encoding(Form form) {
        this.form = form;
    }

    public Form form() {
        return form;
    }
}
