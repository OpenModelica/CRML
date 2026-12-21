package org.openmodelica.crml.language.dom.builders;

import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.Recovery;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Keyword;
import org.openmodelica.crml.model.metamodel.TypeReference;
import org.openmodelica.crml.model.metamodel.UserOperator;

public class CategoryAssociationBuilder {
   private final BuildContext builder;
    private final CRMLFactory factory;

    public CategoryAssociationBuilder(BuildContext builder) {
        this.builder = builder;
        this.factory = builder.factory();
    }

    // builder.associate...
    
    // get association and function and link
   /* 
    public UserOperator get(OperatorContext context){
        UserOperator operator = factory.createUserOperator();

        TypeReference typeref = (TypeReference) builder.build(context.domain, SingleBuildResult.class).<TypeReference>result();
        operator.setDomain(typeref);

        if (context.name != null) {
            operator.setName(context.name.getText());
        }
        if(context.operator_def() instanceof NaturalOperatorDefContext){
            NaturalOperatorDefContext naturalContext = (NaturalOperatorDefContext) context.operator_def(); 
            for(Operator_parameterContext p : naturalContext.args){
                if(p instanceof OperatorParameterContext){
                    OperatorParameterContext param = (OperatorParameterContext) p;

                    Variable v =  factory.createVariable();

                    TypeReference paramtyperef = (TypeReference) builder.build(param.domain, SingleBuildResult.class).<TypeReference>result();
                    v.setDomain(paramtyperef);
                    v.setCollection(param.domain != null && param.domain.isset != null);
                    v.setName(Recovery.required(param.name, "parameter name"));
                    operator.getHeader().add(v);
                } else if(p instanceof OperatorKeywordContext){
                    OperatorKeywordContext kwc = (OperatorKeywordContext) p;

                    Keyword kw = factory.createKeyword();
                    kw.setKeyword(kwc.getText());
                    operator.getHeader().add(kw);
                }
            }

            definition(operator, naturalContext.value);
        } else {
            ProgramOperatorDefContext programContext = (ProgramOperatorDefContext) context.operator_def(); 
            for(Operator_parameter_programContext param : programContext.args){
                Variable v =  factory.createVariable();

                TypeReference paramtyperef = (TypeReference) builder.build(param.domain, SingleBuildResult.class).<TypeReference>result();
                v.setDomain(paramtyperef);
                v.setCollection(param.domain != null && param.domain.isset != null);
                v.setName(Recovery.required(param.name, "parameter name"));
                operator.getHeader().add(v);
            }

            definition(operator, programContext.value);
        }

        return operator;
    }

    /** Left out if it cannot be built: the operator can still be called. *//**
    private void definition(UserOperator operator, ExpContext value) {
        SingleBuildResult<?> definition = builder.buildPart(value, SingleBuildResult.class);
        if (definition != null) {
            operator.setDefinition(definition.<Value>result());
        }
    } 

    */
}
