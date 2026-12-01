package org.openmodelica.crml.language.dom.builders;

import org.openmodelica.crml.language.dom.Recovery;

import org.eclipse.emf.ecore.EClass;

import crml.language.grammar.crmlParser.DurationContext;
import crml.language.grammar.crmlParser.ExpContext;
import crml.language.grammar.crmlParser.If_expContext;
import crml.language.grammar.crmlParser.IntegrateContext;
import crml.language.grammar.crmlParser.Period_opContext;
import crml.language.grammar.crmlParser.Set_defContext;

import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.BuiltinUnaryOperatorKind;
import org.openmodelica.crml.model.metamodel.DurationValue;
import org.openmodelica.crml.model.metamodel.IfValue;
import org.openmodelica.crml.model.metamodel.IntegrateValue;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.PeriodsValue;
import org.openmodelica.crml.model.metamodel.ProjectionValue;
import org.openmodelica.crml.model.metamodel.Sequence;
import org.openmodelica.crml.model.metamodel.SequenceKeyword;
import org.openmodelica.crml.model.metamodel.SequenceValue;
import org.openmodelica.crml.model.metamodel.Set;
import org.openmodelica.crml.model.metamodel.UnaryOperator;
import org.openmodelica.crml.model.metamodel.Value;
import org.openmodelica.crml.model.metamodel.VariableReference;

public class ExpressionBuilder {
    private final BuildContext builder;
    private final CRMLFactory factory;
    private final EClass varref;
    private final BinaryExpressionBuilder binary;
    private final UnaryExpressionBuilder unary;
    private final LiftBuilder lifter;
    private final ConstructorBuilder constructors;
    private final UnitBuilder units;

    
    public ExpressionBuilder(BuildContext builder) { 
        this.builder = builder; 
        this.factory = builder.factory();
        this.varref = builder.metamodel().getVariableReference();
        this.binary = new BinaryExpressionBuilder(builder);
        this.unary = new UnaryExpressionBuilder(builder);
        this.lifter = new LiftBuilder(builder);
        this.constructors = new ConstructorBuilder(builder);
        this.units = new UnitBuilder(builder);
    }

    public Value value(ExpContext context){
        if(context.sub_exp() != null) {
            UnaryOperator unop = factory.createUnaryOperator();
            unop.setOptype(BuiltinUnaryOperatorKind.SUBEXPRESSION);

            SingleBuildResult<?> buildres = builder.build(context.sub_exp().exp(), SingleBuildResult.class);
            unop.setValue(buildres.<Value>result());
            if (context.sub_exp().alias() == null) {
                return unop;
            }
            // (e) [bar]: the cast is recorded at the whole expression; the parentheses, at themselves.
            builder.position(unop, context.sub_exp());
            return units.withUnit(unop, context.sub_exp().alias());
        } else if(context.constant()!=null){
            SingleBuildResult<?> buildres = builder.build(context.constant(), SingleBuildResult.class);
            return buildres.<Value>result();
        } else if(context.constructor() != null) {
            // new T, or new T (x = e, ...)
            return constructors.get(context.constructor());
        } else if(context.head != null) {
            // new T e: a prefix operator, so e is a single operand
            return constructors.get(context.head, context.rhs);
        } else if(context.p1!= null && context.p2!= null) {
            ProjectionValue proj = factory.createProjectionValue();

            SingleBuildResult<?> p1 = builder.build(context.p1, SingleBuildResult.class);
            proj.setP1(p1.<Value>result());
            SingleBuildResult<?> p2 = builder.build(context.p2, SingleBuildResult.class);
            proj.setP2(p2.<Value>result());
            if(context.opt!=null){
                SingleBuildResult<?> opt = builder.build(context.opt, SingleBuildResult.class);
                proj.setOpt(opt.<Value>result());
            }
            return proj;
        } else if(context.period_op() != null) {
            Period_opContext percontext = context.period_op();
            PeriodsValue periods = factory.createPeriodsValue();

            periods.setIsStartInclusive(percontext.lb.getText().equals("["));

            SingleBuildResult<?> start = builder.build(percontext.exp(0), SingleBuildResult.class);
            periods.setStartValue(start.<Value>result());

            SingleBuildResult<?> end = builder.build(percontext.exp(1), SingleBuildResult.class);
            periods.setEndValue(end.<Value>result());

            periods.setIsEndInclusive(percontext.rb.getText().equals("]"));
            return periods;
        } else if (unary.test(context)) {
            return unary.get(context);
        } else if(context.collection!=null) {
            return lifter.get(context);
        } else if (binary.test(context)) {
            return binary.get(context);
        } else if (context.keyword!=null && (context.lhs!=null || context.rhs!=null)) {
            Sequence head = null;

            if(context.lhs!=null){
                SingleBuildResult<?> lhsr = builder.build(context.lhs, SingleBuildResult.class);
                Object obj = lhsr.result;
                if(obj instanceof Sequence){
                    head = (Sequence) obj;
                } else {
                    SequenceValue val = factory.createSequenceValue();
                    val.setValue((Value) obj);
                    head = val;
                }
            }

            SequenceKeyword kw = factory.createSequenceKeyword();
            kw.setKeyword(context.keyword.USER_KEYWORD().getText());
            
            if(head==null){
                head = kw;
            } else {
                head.tail().setNext2(kw);
            }

            if(context.rhs!=null){
                SingleBuildResult<?> rhsr = builder.build(context.rhs, SingleBuildResult.class);
                Object obj = rhsr.result;
                if(obj instanceof Sequence){
                    kw.setNext((Sequence) obj);
                } else {
                    SequenceValue val = factory.createSequenceValue();
                    val.setValue((Value) obj);
                    kw.setNext(val);
                }
            }
            return head;

        } else if(context.id() != null) {
            VariableReference ref = factory.createVariableReference();
            builder.link(ref, varref.getEStructuralFeature("variable"), Recovery.required(context.id(), "name"));
            return ref;
        } else if(context.integrate() != null) {
            IntegrateContext intcontext = context.integrate();
            IntegrateValue integrate = factory.createIntegrateValue();

            SingleBuildResult<?> inedgrand = builder.build(intcontext.exp(0), SingleBuildResult.class);
            integrate.setIntegrand(inedgrand.<Value>result());

            SingleBuildResult<?> interval = builder.build(intcontext.exp(1), SingleBuildResult.class);
            integrate.setInterval(interval.<Value>result());

            return integrate;
        } else if(context.if_exp() != null) {
            If_expContext ifexp = context.if_exp();
            IfValue ifvalue = factory.createIfValue();

            SingleBuildResult<?> condexp = builder.build(ifexp.if_e, SingleBuildResult.class);
            ifvalue.setCondition(condexp.<Value>result());

            SingleBuildResult<?> thenexp = builder.build(ifexp.then_e, SingleBuildResult.class);
            ifvalue.setThen(thenexp.<Value>result());
            if(ifexp.else_e!=null){
                SingleBuildResult<?> elseexp = builder.build(ifexp.else_e, SingleBuildResult.class);
                ifvalue.setOthervise(elseexp.<Value>result());
            }
            return ifvalue;
        } else if(context.set_def() != null) {
            Set_defContext setcontext = context.set_def();
            Set<Value> set = factory.<Value>createSet();
            for(ExpContext exp : setcontext.exp()) {
                SingleBuildResult<?> val = builder.build(exp, SingleBuildResult.class);
                set.getElements().add(val.<Value>result());
            }
            
            return set;
        } else if(context.duration() != null) {
            DurationContext durcontext = context.duration();
            DurationValue duration = factory.createDurationValue();

            SingleBuildResult<?> exp1 = builder.build(durcontext.exp(0), SingleBuildResult.class);
            duration.setExp1(exp1.<Value>result());

            SingleBuildResult<?> exp2 = builder.build(durcontext.exp(1), SingleBuildResult.class);
            duration.setExp2(exp2.<Value>result());

            return duration;
        } else {
            builder.reportError(context, "Unable to process value: "+context.getText());
            return null;
        }
    }

    

    
}
