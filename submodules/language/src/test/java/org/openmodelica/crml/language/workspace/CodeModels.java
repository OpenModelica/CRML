package org.openmodelica.crml.language.workspace;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceImpl;
import org.openmodelica.crml.model.metamodel.CRMLFactory;
import org.openmodelica.crml.model.metamodel.Model;

/** Models built in code, as a tool would: in a resource of their own, next to the text files. */
final class CodeModels {

    private static int count;

    private CodeModels() { }

    /** A new, empty model in a new resource of {@code resourceSet}. */
    static Model modelInResourceSet(ResourceSet resourceSet) {
        Resource resource = new ResourceImpl(URI.createURI("code:/model" + (++count)));
        resourceSet.getResources().add(resource);
        Model model = CRMLFactory.eINSTANCE.createModel();
        model.setName("InCode");
        resource.getContents().add(model);
        return model;
    }
}
