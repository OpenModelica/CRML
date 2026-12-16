package org.openmodelica.crml.compiler.crmlcv2.templates;

import org.openmodelica.crml.compiler.crmlcv2.TransformationContext;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.BinaryOperatorTransformer;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.ConstructorTransformer;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.IntegrateTransformer;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.PeriodsTransformer;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.RecordBuild;
import org.openmodelica.crml.compiler.crmlcv2.templates.value.UnaryOperatorTransformer;
import org.openmodelica.crml.compiler.crmlcv2.util.ModelicaTypes;
import org.openmodelica.crml.model.metamodel.Model;

/**
 * One instance of every template, wired to each other through this object.
 *
 * <p>The templates hold no translation state - that lives on the
 * {@link TransformationContext} - so one {@code Transformer} can translate any
 * number of models.
 */
public final class Transformer {

    private final ModelicaTypes types = new ModelicaTypes();
    private final BlockInstantiation blocks = new BlockInstantiation();
    private final RecordBuild records = new RecordBuild();
    private final ModelTransformer models = new ModelTransformer(this);
    private final ClassTransformer classes = new ClassTransformer(this);
    // TODO(units): a TypeTransformer for user-defined types, with a types() accessor
    // like classes(), used by ModelTransformer and ModelicaTypes (ClassTransformer.shell
    // shows how a class definition is built).
    private final VariableTransformer variables = new VariableTransformer(this);
    private final OperatorTransformer operators = new OperatorTransformer(this);
    private final SetTransformer sets = new SetTransformer(this);
    private final ValueTransformer values = new ValueTransformer(this);
    private final PathTransformer paths = new PathTransformer();
    private final BinaryOperatorTransformer binaryOperators = new BinaryOperatorTransformer(this);
    private final UnaryOperatorTransformer unaryOperators = new UnaryOperatorTransformer(this);
    private final ConstructorTransformer constructors = new ConstructorTransformer(this);
    private final IntegrateTransformer integrals = new IntegrateTransformer(this);
    private final PeriodsTransformer periods = new PeriodsTransformer(this);
    private final ScatteredValueTransformer scatteredValues = new ScatteredValueTransformer(this);
    private final LiftableTransformer liftables = new LiftableTransformer(this);

    /** Translates one CRML model; see {@link ModelTransformer#transform}. */
    public TransformationContext transform(Model model) {
        return models.transform(model);
    }

    public ModelicaTypes types() {
        return types;
    }

    public BlockInstantiation blocks() {
        return blocks;
    }

    public RecordBuild records() {
        return records;
    }

    public ModelTransformer models() {
        return models;
    }

    public ClassTransformer classes() {
        return classes;
    }

    public VariableTransformer variables() {
        return variables;
    }

    public OperatorTransformer operators() {
        return operators;
    }

    public SetTransformer sets() {
        return sets;
    }

    public PathTransformer paths() {
        return paths;
    }

    public ValueTransformer values() {
        return values;
    }

    public BinaryOperatorTransformer binaryOperators() {
        return binaryOperators;
    }

    public UnaryOperatorTransformer unaryOperators() {
        return unaryOperators;
    }

    public ConstructorTransformer constructors() {
        return constructors;
    }

    public IntegrateTransformer integrals() {
        return integrals;
    }

    public PeriodsTransformer periods() {
        return periods;
    }

    public ScatteredValueTransformer scatteredValues() {
        return scatteredValues;
    }

    public LiftableTransformer liftables() {
        return liftables;
    }
}
