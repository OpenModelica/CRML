package org.openmodelica.crml.language.workspace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What one resolution or validation of one file found. The workspace
 * installs a new one in the file each time ({@link CrmlResource#getAnalysis()})
 * and never changes one: its diagnostics are replaced whole.
 *
 * <p>A file that has an analysis is resolved. Loading or rebuilding the file
 * drops it, and the file then needs resolving again.
 */
public final class Analysis {

    private final CrmlResource resource;
    private final List<StageResult> stages;
    private final List<CrmlDiagnostic> reported;
    private final List<CrmlDiagnostic> findings;
    private final List<CrmlDiagnostic> diagnostics;

    /**
     * @param stages what each stage did, in order
     * @param reported what the stages reported: operator calls that match no
     *        operator or several, and stages that failed
     * @param findings the problems of the dependencies and what the rules
     *        found
     */
    Analysis(CrmlResource resource, List<StageResult> stages, List<CrmlDiagnostic> reported,
            List<CrmlDiagnostic> findings) {
        this.resource = resource;
        this.stages = Collections.unmodifiableList(new ArrayList<>(stages));
        this.reported = Collections.unmodifiableList(new ArrayList<>(reported));
        this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
        List<CrmlDiagnostic> all = new ArrayList<>(reported);
        all.addAll(findings);
        this.diagnostics = Collections.unmodifiableList(all);
    }

    /** The file this is the analysis of. */
    public CrmlResource resource() { return resource; }

    /**
     * Every problem the analysis found, each at its position in the text (0:0
     * if it has none): those the stages reported, then the problems of the
     * dependencies and what the rules found. The problems of loading are not
     * included; {@link CrmlResource#getDiagnostics()} has both.
     */
    public List<CrmlDiagnostic> diagnostics() { return diagnostics; }

    /** What each stage did, in order; for tests. */
    List<StageResult> stages() { return stages; }

    /** What the stages reported: these are also among the errors and warnings of the resource. */
    List<CrmlDiagnostic> reported() { return reported; }

    /** The problems of the dependencies and what the rules found. */
    List<CrmlDiagnostic> findings() { return findings; }

    /** The same resolution, with {@code found} as its findings: what a validation installs. */
    Analysis withFindings(List<CrmlDiagnostic> found) {
        return new Analysis(resource, stages, reported, found);
    }
}
