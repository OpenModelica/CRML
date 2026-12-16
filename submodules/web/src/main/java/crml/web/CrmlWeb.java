package crml.web;

import org.eclipse.emf.ecore.EObject;
import org.teavm.jso.JSExport;

import org.openmodelica.crml.compiler.crmlcv2.OMCv2;
import org.openmodelica.crml.compiler.externals.ExternalsExtractor;
import org.openmodelica.crml.compiler.externals.ExternalsJson;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;
import org.openmodelica.crml.model.metamodel.Library;
import org.openmodelica.crml.model.metamodel.Model;

/** Translates CRML text to Modelica in the browser with the omcv2 pipeline. */
public class CrmlWeb {
  public static void main(String[] args) { }

  /**
   * Returns the Modelica text, or a text starting with "ERROR " when the
   * translation fails.
   */
  @JSExport
  public static String translate(String crml, String within) {
    try {
      Object dom = load(crml);
      if (dom instanceof String) {
        return (String) dom;
      }
      if (!(dom instanceof Model)) {
        return "ERROR unable to build the object model";
      }
      return "within " + within + ";\n" + new OMCv2().translate((Model) dom) + "\n";
    } catch (Exception e) {
      return "ERROR " + e;
    }
  }

  /**
   * Returns the externals file of the model, the text the JVM compiler writes
   * to {@code <model>_externals.json} with {@code --externals-json} (schema
   * crml-externals/0.1), or a text starting with "ERROR ". Called by the
   * bindings editor of OMEdit in the browser.
   *
   * @param sourceFile the name of the CRML file, for the "source" key
   */
  @JSExport
  public static String externals(String crml, String sourceFile) {
    try {
      Object dom = load(crml);
      if (dom instanceof String) {
        return (String) dom;
      }
      if (!(dom instanceof Library)) {
        return "ERROR unable to build the object model";
      }
      return ExternalsJson.write(ExternalsExtractor.extract((Library) dom, sourceFile == null ? "" : sourceFile));
    } catch (Exception e) {
      return "ERROR " + e;
    }
  }

  /**
   * The linked object model of {@code crml}, its root; or the "ERROR ..."
   * text of the first problem, as a String.
   */
  private static Object load(String crml) {
    CrmlWorkspace workspace = new CrmlWorkspace();
    CrmlResource resource = workspace.load(crml);
    if (resource.getParsed().syntax().hasErrors()) {
      return "ERROR unable to parse";
    }
    // Resolving also validates: unresolved references and the CRML rules are among the errors.
    workspace.resolve();
    for (CrmlDiagnostic error : resource.getDiagnostics(CrmlDiagnostic.Severity.ERROR)) {
      // The text is translated alone, without the files it depends on, so
      // the problems of its dependencies are not errors, as on the JVM
      // without a library path.
      if (!error.getKind().isDependencyProblem()) {
        // One text per call: the location would only be its inline URI.
        return "ERROR " + error.format(CrmlDiagnostic.LocationStyle.NONE);
      }
    }
    EObject dom = resource.getRoot();
    return dom;
  }
}
