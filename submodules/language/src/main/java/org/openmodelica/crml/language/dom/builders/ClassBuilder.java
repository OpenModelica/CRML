package org.openmodelica.crml.language.dom.builders;

import org.openmodelica.crml.language.dom.Recovery;


import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;

import crml.language.grammar.crmlParser.Class_defContext;
import crml.language.grammar.crmlParser.Class_var_defContext;
import crml.language.grammar.crmlParser.Extension_instanceContext;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Variable;

public class ClassBuilder {
    private final BuildContext builder;
    private final CRMLFactory factory;
    private final EClass crmlclass;

    public ClassBuilder(BuildContext builder) { 
        this.builder = builder; 
        this.factory = builder.factory();
        this.crmlclass = builder.metamodel().getClass_();
    }

    public Class buildClass(Class_defContext context){
        Class cls = factory.createClass();
        cls.setName(Recovery.required(context.id(), "class name"));

        cls.setPartial(context.partial!=null);

        if(context.extension()!=null){
            for(Extension_instanceContext extension : context.extension().extensions){
                if(Recovery.isMissing(extension.type())) {
                    continue;
                }
                builder.link(
                    cls,
                    crmlclass.getEStructuralFeature("superClasses"),
                    extension.type().getText()
                );
            }
        }
        
        for(Class_var_defContext elemets : context.class_var_def()){
            SingleBuildResult<?> buildres = builder.buildPart(elemets, SingleBuildResult.class);
            if(buildres == null || (buildres.result() == null && Recovery.hasSyntaxError(elemets))) {
                // Given up, or nothing was written: the syntax error says why.
                continue;
            }
                

            EObject res = buildres.result();
            if(res instanceof Variable){
                cls.getVariables().add((Variable) res);
//            } else if(res instanceof org.openmodelica.crml.model.metamodel.Class) {
//                model.getClasses().add((Class) res);
            } else {
                builder.reportError(elemets, "Element type was not recognized:: "+ elemets.getClass().getSimpleName());
            }
        }

        return cls;
    }
}
