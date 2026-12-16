package org.openmodelica.crml.compiler.crmlcv2;

import org.openmodelica.crml.compiler.crmlcv2.templates.Transformer;
import org.openmodelica.crml.model.metamodel.Model;

/**
 * Entry point of the CRML object model to Modelica translation.
 */
public class OMCv2 {

    private final Transformer transformer = new Transformer();

    /**
     * Translates {@code model}, also when it is incomplete: what cannot be
     * translated is dropped and diagnosed, and the rest is translated.
     *
     * <p>The diagnostics are only in the result, each anchored at the CRML
     * object that triggered it ({@link Diagnostic#crmlSource()}). The CRML
     * model and its resources are not changed: a library translated with
     * many models does not collect their errors.
     */
    public TranslationResult translateModel(Model model) {
        TransformationContext ctx = transformer.transform(model);
        return new TranslationResult(ctx.target(), ctx.trace(), ctx.diagnostics());
    }

    public String translate(Model model) {
        return translateModel(model).text();
    }
}
