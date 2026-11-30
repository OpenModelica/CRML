package org.openmodelica.crml.compiler.crmlcv2.verification.engine.evaluation;

import java.io.IOException;

import org.openmodelica.crml.compiler.crmlcv2.verification.engine.discovery.TestCase;
import org.openmodelica.crml.compiler.util.CrmlFrontEnd;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;

/**
 * Runs the translation pipeline - parse, DOM, link, OMCv2 - on a case's model,
 * in a workspace of its own that first loads the case's library path. Models
 * that use a library ({@code is ETL union ...}) resolve its operators there;
 * a missing or broken library is reported as a diagnostic of the model.
 */
public final class Translator {

    private Translator() {
    }

    public static Translation translate(TestCase testCase) throws IOException {
        CrmlWorkspace workspace = new CrmlWorkspace(testCase.libraryPath());
        workspace.loadLibraryPath();
        return new Translation(CrmlFrontEnd.run(workspace, testCase.source()));
    }
}
