package org.openmodelica.crml.language.dom.builders;

import org.openmodelica.crml.language.dom.Recovery;

import static org.openmodelica.crml.language.dom.builders.util.DomUtils.name;


import org.eclipse.emf.ecore.EObject;

import crml.language.grammar.crmlParser.DefinitionContext;
import crml.language.grammar.crmlParser.DependencyContext;
import crml.language.grammar.crmlParser.DependencySetContext;
import crml.language.grammar.crmlParser.IdContext;
import crml.language.grammar.crmlParser.SingleDependencyContext;
import crml.language.grammar.crmlParser.Element_defContext;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.language.dom.BuildContext;
import org.openmodelica.crml.language.dom.util.BuildResult.SingleBuildResult;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.Variable;

public class RootBuilder {
    private final BuildContext builder;
    private final CRMLFactory factory;
    public RootBuilder(BuildContext builder) { 
        this.builder = builder; 
        this.factory = builder.factory();
    }
    
    public EObject root(DefinitionContext context){
        String type = context.definition_type().getText();
        switch (type) {
            case "model":
                return processModel(context);
            case "library":
                return processLibrary(context);
            case "package":
                builder.reportImplementationError(context.definition_type(), "Loading a package is not implemented yet");
                break;
            default:
                builder.reportError(context.definition_type(), "Unknown definition type: "+type);
        }
        return null;
    }

    private Model processModel(DefinitionContext context){
        Model model = factory.createModel();
        
        model.setName(name(context.id()));

        for(DependencyContext depcontext : context.dependency()){
            dependencies(model, depcontext);
        }

        for(Element_defContext elemets : context.element_def()){
            SingleBuildResult<?> buildres = builder.buildPart(elemets, SingleBuildResult.class);
            if(buildres == null || (buildres.result() == null && Recovery.hasSyntaxError(elemets))) {
                // Given up, or nothing was written: the syntax error says why.
                continue;
            }
                

            EObject res = buildres.result();
            if(res instanceof Variable){
                model.getVariables().add((Variable) res);
            } else if(res instanceof org.openmodelica.crml.model.metamodel.Class) {
                model.getClasses().add((Class) res);
            } else if (res instanceof Type) {
                model.getTypes().add((Type) res);
            } else if (res instanceof org.openmodelica.crml.model.metamodel.Object) {
                model.getObjects().add((org.openmodelica.crml.model.metamodel.Object)res);
            } else if (res instanceof org.openmodelica.crml.model.metamodel.Operator) {
                model.getOperators().add((org.openmodelica.crml.model.metamodel.Operator)res);
            } else if (res instanceof org.openmodelica.crml.model.metamodel.Category) {
                model.getCategories().add((org.openmodelica.crml.model.metamodel.Category)res);
            
            } else if (res instanceof org.openmodelica.crml.model.metamodel.CategoryAssociation) {
                model.getAssociations().add((org.openmodelica.crml.model.metamodel.CategoryAssociation)res);
            
            }else {
                builder.reportError(elemets, "Element type was not recognized:: "+ elemets.getClass().getSimpleName());
            }
        }
        return model;
    }

    private Library processLibrary(DefinitionContext context){
        Library library = factory.createLibrary();
        
        library.setName(name(context.id()));

        for(DependencyContext depcontext : context.dependency()){
            dependencies(library, depcontext);
        }

        for(Element_defContext elemets : context.element_def()){
            SingleBuildResult<?> buildres = builder.buildPart(elemets, SingleBuildResult.class);
            if(buildres == null || (buildres.result() == null && Recovery.hasSyntaxError(elemets))) {
                // Given up, or nothing was written: the syntax error says why.
                continue;
            }
                
            EObject res = buildres.result();
            if(res instanceof org.openmodelica.crml.model.metamodel.Class) {
                library.getClasses().add((Class) res);
            } else if (res instanceof Type) {
                library.getTypes().add((Type) res);
            } else if (res instanceof org.openmodelica.crml.model.metamodel.Operator) {
                library.getOperators().add((org.openmodelica.crml.model.metamodel.Operator)res);
            } else {
                // TODO: constants of a library. The CRML specification allows
                // them (constant Real pi is 3.141592;), but Library has no
                // variables in the metamodel, so they are rejected here. Once
                // they are kept, UpwardScopeStrategy already makes them
                // visible in the classes and operators around them.
                builder.reportError(elemets, "Element type was not recognized:: "+ elemets.getClass().getSimpleName());
            }
        }
        return library;
    }

    /**
     * Records the names of the dependencies written in one {@code ... union}
     * of the header as names of {@code root.superlibs}, in order:
     * {@code flatten { A, B }} gives A, then B. The list itself is left
     * empty; the workspace sets it to the roots of those names
     * ({@code CrmlWorkspace.bind}).
     */
    public void dependencies(Library root, DependencyContext context){
        if (context instanceof SingleDependencyContext) {
            dependency(root, ((SingleDependencyContext) context).id());
        } else if (context instanceof DependencySetContext) {
            for (IdContext id : ((DependencySetContext) context).id()) {
                dependency(root, id);
            }
        } else {
            builder.reportError(context, "Unknown dependency type: "+context.getClass().getSimpleName());
        }
    }

    private void dependency(Library root, IdContext id) {
        if (!Recovery.isMissing(id)) {
            builder.name(root, builder.metamodel().getLibrary_Superlibs(), Recovery.required(id, "dependency name"));
        }
    }
}
