package org.openmodelica.crml.language.dom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Collectors;

import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;
import org.openmodelica.crml.model.metamodel.BuiltinUnaryOperatorKind;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.Class;
import org.openmodelica.crml.model.metamodel.Model;
import org.openmodelica.crml.model.metamodel.RealConstant;
import org.openmodelica.crml.model.metamodel.StringConstant;
import org.openmodelica.crml.model.metamodel.Type;
import org.openmodelica.crml.model.metamodel.UnaryOperator;
import org.openmodelica.crml.model.metamodel.UnitCast;
import org.openmodelica.crml.model.metamodel.UserTypereference;
import org.openmodelica.crml.model.metamodel.Variable;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Severity;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic;

/** TEMPORARY: feature test for building types and units (step 4); remove after review. */
class TypeBuilderTest {

    private static final CRMLPackage P = CRMLPackage.eINSTANCE;

    private static final String BASIC_UNIT = "model BasicUnit is {\n"
        + "    partial type Pressure is Quantity (SIUnit = \"Pa\");\n"
        + "    type PressurePa is Pressure (userUnit = \"Pa\", rate = 1, offset = 0) alias [Pa];\n"
        + "    type PressureBar is Pressure(userUnit = \"bar\", rate = 1.e5, offset = 0) alias [bar];\n"
        + "    PressureBar P0 is 3;\n"
        + "    Pressure P1 is 10.e5 [Pa];\n"
        + "    Pressure P2 is 3 [bar];\n"
        + "    Pressure P3 is (P1 + P2) [bar];\n"
        + "    Pressure P8 is external [bar];\n"
        + "};";

    @Test
    void buildsTheTypesOfAModel() {
        CrmlResource r = resolved(BASIC_UNIT);
        assertEquals("[]", errors(r));

        Model model = (Model) r.getRoot();
        assertEquals("[Pressure, PressurePa, PressureBar]",
            model.getTypes().stream().map(Type::getName).collect(Collectors.toList()).toString());

        Type pressure = type(r, "Pressure");
        assertTrue(pressure.getPartial());
        assertNull(pressure.getParent(), "based on the built-in Quantity");
        assertNull(pressure.getAlias());
        assertEquals("Pa", ((StringConstant) pressure.getParameter("SIUnit").getValue()).getRawString());

        Type bar = type(r, "PressureBar");
        assertFalse(bar.getPartial());
        assertSame(pressure, bar.getParent());
        assertEquals("[bar]", bar.getAlias());
        assertEquals("[userUnit, rate, offset]",
            bar.getParameters().stream().map(p -> p.getName()).collect(Collectors.toList()).toString());
        assertEquals(1.e5, ((RealConstant) bar.getParameter("rate").getValue()).getValue());
        assertSame(pressure.getParameter("SIUnit"), bar.findParameter("SIUnit"));

        assertSame(bar, ((UserTypereference) variable(r, "P0").getDomain()).getDomain());
    }

    @Test
    void unitsAfterValuesResolveToTheirTypes() {
        CrmlResource r = resolved(BASIC_UNIT);
        Type pa = type(r, "PressurePa");
        Type bar = type(r, "PressureBar");

        UnitCast p1 = (UnitCast) variable(r, "P1").getDefinition();
        assertEquals("[Pa]", p1.getAlias());
        assertSame(pa, p1.getUnit());
        assertInstanceOf(RealConstant.class, p1.getValue());

        UnitCast p3 = (UnitCast) variable(r, "P3").getDefinition();
        assertSame(bar, p3.getUnit());
        assertEquals(BuiltinUnaryOperatorKind.SUBEXPRESSION, ((UnaryOperator) p3.getValue()).getOptype());
        assertSame(bar, p3.getInferredUnit().getType());

        Variable p8 = variable(r, "P8");
        assertTrue(p8.getExternal());
        assertEquals("[bar]", p8.getExternalAlias());
        assertSame(bar, p8.getExternalUnit());
    }

    @Test
    void aliasesOfADependencyResolveAndUnknownOnesStayUnset() {
        CrmlWorkspace ws = new CrmlWorkspace();
        ws.load("library Units is {\n"
            + "    partial type Pressure is Quantity (SIUnit = \"Pa\");\n"
            + "    type PressureBar is Pressure (userUnit = \"bar\", rate = 1.e5) alias [bar];\n"
            + "};");
        CrmlResource r = ws.load("model M is Units union {\n"
            + "    Pressure P2 is 3 [bar];\n"
            + "    Pressure P7 is 3 [K];\n"
            + "    Real x is 4 bar;\n"
            + "};");
        ws.resolve();
        assertEquals("[]", errors(r));

        UnitCast p2 = (UnitCast) variable(r, "P2").getDefinition();
        assertEquals("PressureBar", p2.getUnit().getName());
        assertNull(((UnitCast) variable(r, "P7").getDefinition()).getUnit(), "the validator reports it");
        UnitCast x = (UnitCast) variable(r, "x").getDefinition();
        assertEquals("bar", x.getAlias(), "brackets missing; the validator reports it");
        assertEquals("PressureBar", x.getUnit().getName());
    }

    @Test
    void aParentThatIsAClassResolvesForTheValidatorToReport() {
        CrmlResource r = resolved("model M is {\n"
            + "    class C is { Real x; };\n"
            + "    type T is C (SIUnit = \"m\");\n"
            + "    type U is Missing;\n"
            + "};");
        assertInstanceOf(Class.class, type(r, "T").getParent());
        assertTrue(errors(r).contains("Missing"), errors(r));
    }

    @Test
    void aMalformedAliasIsReported() {
        CrmlResource r = resolved("model M is {\n"
            + "    type T is Quantity (SIUnit = \"m\") [m];\n"
            + "    type U is Quantity (SIUnit = \"s\") alias;\n"
            + "};");
        assertTrue(errors(r).contains("The keyword 'alias' is missing"), errors(r));
        assertTrue(errors(r).contains("The alias is missing after 'alias'"), errors(r));
        assertEquals("[m]", type(r, "T").getAlias());
        assertNull(type(r, "U").getAlias());
    }

    private static CrmlResource resolved(String text) {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource r = ws.load(text);
        ws.resolve();
        return r;
    }

    /** The errors, without the findings of the CRML rules (their tests are elsewhere). */
    private static String errors(CrmlResource r) {
        return r.getDiagnostics(Severity.ERROR).stream().filter(d -> d.getKind() != CrmlDiagnostic.Kind.VALIDATION)
            .map(Object::toString).collect(Collectors.toList()).toString();
    }

    private static Type type(CrmlResource r, String name) {
        return (Type) find(r, Type.class, name);
    }

    private static Variable variable(CrmlResource r, String name) {
        return (Variable) find(r, Variable.class, name);
    }

    private static EObject find(CrmlResource r, java.lang.Class<?> type, String name) {
        TreeIterator<EObject> all = r.getAllContents();
        while (all.hasNext()) {
            EObject object = all.next();
            if (type.isInstance(object) && name.equals(object.eGet(P.getNamedEntity_Name()))) {
                return object;
            }
        }
        throw new AssertionError("no " + type.getSimpleName() + " " + name);
    }
}
