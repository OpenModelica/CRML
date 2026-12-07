package org.openmodelica.crml.model.base.typing;

import org.openmodelica.crml.model.base.PathSupport;
import org.openmodelica.crml.model.metamodel.BinaryOperator;
import org.openmodelica.crml.model.metamodel.ConstantValue;
import org.openmodelica.crml.model.metamodel.IfValue;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.UnaryOperator;
import org.openmodelica.crml.model.metamodel.UnitCast;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.model.metamodel.VariableReference;
import org.openmodelica.crml.model.metamodel.util.CRMLSwitch;

/**
 * Computes the derived feature {@code Value.inferredUnit} of {@code crml.xcore}.
 *
 * <p>A skeleton: only the units the model states directly are inferred, the
 * unit written after a value ({@code 3 [bar]}) and the declared type of a
 * variable ({@code PressureBar P0}). Everything else is
 * {@link Unit#UNKNOWN} for now; the cases below say what each should do.
 *
 * <p>Like {@link TypeInference}, it is pure: nothing is cached and nothing
 * is reported. Checking that units agree is the validator's job.
 */
public final class UnitInference extends CRMLSwitch<Unit> {

    private static final UnitInference INSTANCE = new UnitInference();

    private UnitInference() {
    }

    /** The unit of the given value; {@link Unit#UNKNOWN} for null. */
    public static Unit infer(Value value) {
        if (value == null) {
            return Unit.UNKNOWN;
        }
        Unit unit = INSTANCE.doSwitch(value);
        return unit == null ? Unit.UNKNOWN : unit;
    }

    /**
     * The unit a type reference names: its {@code Type} if it refers to
     * one, {@link Unit#UNKNOWN} otherwise.
     */
    public static Unit of(TypeReference reference) {
        if (reference instanceof UserTypereference
                && ((UserTypereference) reference).getDomain() instanceof org.openmodelica.crml.model.metamodel.Type) {
            return Unit.of((org.openmodelica.crml.model.metamodel.Type) ((UserTypereference) reference).getDomain());
        }
        return Unit.UNKNOWN;
    }

    /** {@code 3 [bar]}, {@code (P1 + P2) [bar]}: the type the alias names. */
    @Override
    public Unit caseUnitCast(UnitCast object) {
        return Unit.of(object.getUnit());
    }

    /** The declared type of the variable, or of the last member of a path. */
    @Override
    public Unit caseVariableReference(VariableReference object) {
        Variable variable = PathSupport.lastVariable(object);
        if (variable == null) {
            return Unit.UNKNOWN;
        }
        // TODO: an external variable with an alias (is external [bar]) is
        // given in the units of variable.getExternalUnit(); decide whether
        // its value has that unit or the declared one, converted.
        return of(variable.getDomain());
    }

    /** A literal without a unit written after it. */
    @Override
    public Unit caseConstantValue(ConstantValue object) {
        // TODO: no unit (dimensionless), not unknown, once Unit has a
        // value for that.
        return Unit.UNKNOWN;
    }

    @Override
    public Unit caseUnaryOperator(UnaryOperator object) {
        // TODO: '-', '+' and sub-expressions keep the unit of the operand;
        // other operators (cos, exp, ...) need a dimensionless operand and
        // give a dimensionless result.
        return Unit.UNKNOWN;
    }

    @Override
    public Unit caseBinaryOperator(BinaryOperator object) {
        // TODO: '+' and '-' need operands of the same SIUnit and give that
        // SIUnit (the old compiler converted both to SI units, see
        // performOperationOnUserTypes); comparisons need the same SIUnit and
        // give no unit; '*', '/' and '^' combine dimensions, which needs a
        // unit algebra the specification does not define yet.
        return Unit.UNKNOWN;
    }

    @Override
    public Unit caseIfValue(IfValue object) {
        // TODO: the unit of the branches, if they agree.
        return Unit.UNKNOWN;
    }
}
