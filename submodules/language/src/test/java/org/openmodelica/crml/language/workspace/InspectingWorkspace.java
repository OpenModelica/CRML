package org.openmodelica.crml.language.workspace;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

import org.openmodelica.crml.language.workspace.InspectingPipeline.Stage;
import org.openmodelica.crml.language.workspace.InspectingPipeline.Trace;

/**
 * A {@link CrmlWorkspace} for tests that runs the stages with an
 * {@link InspectingPipeline}: it records what each stage of
 * {@link #resolve()} did per resource, can stop after a given stage, and can
 * run a callback between stages.
 *
 * <pre>{@code
 * InspectingWorkspace ws = InspectingWorkspace.upTo(Stage.LINK);
 * CrmlResource r = ws.load(file);
 * ws.resolve();
 * ws.trace(r).link.unresolved();   // still a Sequence: operator calls were not resolved
 * }</pre>
 *
 * <p>Only the pipeline is replaced: the workspace itself is the one clients
 * use.
 */
public class InspectingWorkspace extends CrmlWorkspace {

    private final InspectingPipeline pipeline;

    /** A workspace that runs the stages with {@code pipeline}. */
    public InspectingWorkspace(List<Path> libraryPath, InspectingPipeline pipeline) {
        super(libraryPath, pipeline);
        this.pipeline = pipeline;
    }

    /**
     * @param libraryPath see {@link CrmlWorkspace#CrmlWorkspace(List)}
     * @param last the last stage to run
     * @param afterStage called after each stage that ran, with the stage and the trace so far
     */
    public InspectingWorkspace(List<Path> libraryPath, Stage last, BiConsumer<Stage, Trace> afterStage) {
        this(libraryPath, new InspectingPipeline(last, afterStage));
    }

    /** Runs all stages, recording them. */
    public InspectingWorkspace() {
        this(Collections.<Path>emptyList(), new InspectingPipeline());
    }

    /** Runs the stages up to and including {@code last}, recording them. */
    public static InspectingWorkspace upTo(Stage last) {
        return new InspectingWorkspace(Collections.<Path>emptyList(), last, (stage, trace) -> { });
    }

    /** The pipeline the stages run with. */
    public InspectingPipeline pipeline() { return pipeline; }

    /** The trace of {@code resource}; empty if it was never resolved. */
    public Trace trace(CrmlResource resource) {
        return pipeline.trace(resource);
    }
}
