package org.openmodelica.crml.language.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.common.util.Diagnostic;
import org.junit.jupiter.api.Test;
import org.openmodelica.crml.language.validation.rules.types.AliasBrackets;
import org.openmodelica.crml.language.validation.rules.types.AliasResolution;
import org.openmodelica.crml.language.validation.rules.types.PartialTypeAlias;
import org.openmodelica.crml.language.validation.rules.types.RateNotZero;
import org.openmodelica.crml.language.validation.rules.types.RootTypeHasSIUnit;
import org.openmodelica.crml.language.validation.rules.types.TypeParameterBindings;
import org.openmodelica.crml.language.validation.rules.types.TypeParameterKinds;
import org.openmodelica.crml.language.validation.rules.types.TypeParameterNames;
import org.openmodelica.crml.language.validation.rules.types.TypeParent;
import org.openmodelica.crml.language.workspace.CrmlResource;
import org.openmodelica.crml.language.workspace.CrmlWorkspace;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic.Severity;
import java.util.stream.Collectors;
import org.openmodelica.crml.language.workspace.CrmlDiagnostic;

/** TEMPORARY: feature test for the type and unit validation rules (step 5); remove after review. */
class TypeValidationTest {

    private static final String PRESSURE = "    partial type Pressure is Quantity (SIUnit = \"Pa\");\n";

    @Test
    void aValidModelHasNoFindings() {
        assertEquals("[]", findings("model BasicUnit is {\n" + PRESSURE
            + "    type PressurePa is Pressure (userUnit = \"Pa\", rate = 1, offset = 0) alias [Pa];\n"
            + "    type PressureBar is Pressure(userUnit = \"bar\", rate = 1.e5, offset = 0) alias [bar];\n"
            + "    type Celsius is Quantity (SIUnit = \"K\", userUnit = \"degC\", rate = 1, offset = -273.15) alias [degC];\n"
            + "    type Hour is Quantity (SIUnit = \"s\", rate = 60 * 60, u = 3) alias [h];\n"
            + "    PressureBar P0 is 3;\n"
            + "    Pressure P1 is 10.e5 [Pa];\n"
            + "    Pressure P3 is (P1 + 3 [bar]) [bar];\n"
            + "    Pressure P8 is external [bar];\n"
            + "};").toString());
    }

    @Test
    void parameterNamesAreKnownAndGivenOnce() {
        List<String> found = findings("model M is {\n"
            + "    type T is Quantity (SIUnit = \"m\", unit = \"m\", rate = 1, rate = 2);\n"
            + "};");
        assertEquals(2, found.size(), found.toString());
        assertTrue(found.get(0).startsWith(TypeParameterNames.CODE + ": Type T has no parameter unit"), found.toString());
        assertTrue(found.get(1).startsWith(TypeParameterNames.CODE + ": Parameter rate of type T is given more"), found.toString());
    }

    @Test
    void parameterValuesHaveTheirKind() {
        List<String> found = findings("model M is {\n"
            + "    type T is Quantity (SIUnit = 3, rate = \"fast\");\n"
            + "};");
        assertEquals("[" + TypeParameterKinds.CODE + ": Parameter SIUnit is a String, not Integer., "
            + TypeParameterKinds.CODE + ": Parameter rate is a number, not String.]", found.toString());
    }

    @Test
    void parameterValuesUseOnlyConstantsAndBuiltInOperators() {
        List<String> found = findings("model M is {\n"
            + "    Real r is 2;\n"
            + "    type T is Quantity (SIUnit = \"m\", rate = 2 * r, offset = time);\n"
            + "};");
        assertEquals("[" + TypeParameterBindings.CODE + ": The value of parameter rate can only use constants and built-in operators, not a variable., "
            + TypeParameterBindings.CODE + ": The value of parameter offset can only use constants and built-in operators, not time.]",
            found.toString());
    }

    @Test
    void aTypeIsBasedOnQuantityOrAType() {
        List<String> found = findings("model M is {\n"
            + "    class C is { Real x; };\n"
            + "    type T is C (SIUnit = \"m\");\n"
            + "    type A is B (SIUnit = \"m\");\n"
            + "    type B is A;\n"
            + "};");
        assertEquals("[" + TypeParent.CODE + ": Type T can only be based on Quantity or on another type, not on class C., "
            + TypeParent.CODE + ": Type A is based on itself., "
            + TypeParent.CODE + ": Type B is based on itself.]", found.toString());
    }

    @Test
    void aRootTypeHasAnSIUnit() {
        assertEquals("[" + RootTypeHasSIUnit.CODE + ": Type T has no SIUnit: neither it nor a type it is based on gives one.]",
            findings("model M is {\n    type T is Quantity (userUnit = \"m\");\n};").toString());
    }

    @Test
    void theRateIsNotZero() {
        assertEquals("[" + RateNotZero.CODE + ": The rate of a type cannot be zero.]",
            findings("model M is {\n    type T is Quantity (SIUnit = \"m\", rate = 0.0);\n};").toString());
    }

    @Test
    void aPartialTypeHasNoAlias() {
        assertEquals("[" + PartialTypeAlias.CODE + ": Type T is partial and cannot have an alias.]",
            findings("model M is {\n    partial type T is Quantity (SIUnit = \"m\") alias [m];\n};").toString());
    }

    @Test
    void aliasesAreInSquareBrackets() {
        List<String> found = findings("model M is {\n" + PRESSURE
            + "    type PressureBar is Pressure (userUnit = \"bar\", rate = 1.e5) alias bar;\n"
            + "    Pressure P2 is 3 [bar;\n"
            + "    Pressure P3 is external bar];\n"
            + "};");
        assertEquals("[" + AliasBrackets.CODE + ": The alias bar must be written in square brackets: '[' and ']' are missing., "
            + AliasBrackets.CODE + ": The alias [bar must be written in square brackets: ']' is missing., "
            + AliasBrackets.CODE + ": The alias bar] must be written in square brackets: '[' is missing.]", found.toString());
    }

    @Test
    void anAliasNamesExactlyOneType() {
        List<String> found = findings("model M is {\n" + PRESSURE
            + "    type PressureBar is Pressure (userUnit = \"bar\", rate = 1.e5) alias [bar];\n"
            + "    type Bar2 is Pressure (userUnit = \"bar\", rate = 1.e5) alias [bar];\n"
            + "    Pressure P2 is 3 [bar];\n"
            + "    Pressure P7 is 3 [K];\n"
            + "};");
        assertEquals("[" + AliasResolution.CODE + ": The alias bar of type PressureBar is also the alias of Bar2., "
            + AliasResolution.CODE + ": The alias bar of type Bar2 is also the alias of PressureBar., "
            + AliasResolution.CODE + ": The alias bar is ambiguous: it is the alias of PressureBar, Bar2., "
            + AliasResolution.CODE + ": No type has the alias K.]", found.toString());
    }

    /** "code: message" of each finding of the type and unit rules, in the order reported. */
    private static List<String> findings(String text) {
        CrmlWorkspace ws = new CrmlWorkspace();
        CrmlResource r = ws.load(text);
        ws.resolve();
        // resolve() validated it too: only what the rules found is expected.
        List<CrmlDiagnostic> loading = r.getDiagnostics(Severity.ERROR).stream()
            .filter(d -> d.getKind() != CrmlDiagnostic.Kind.VALIDATION).collect(Collectors.toList());
        assertTrue(loading.isEmpty(), () -> "errors other than the rules': " + loading);
        List<String> found = new ArrayList<>();
        collect(ws.validate(r), found);
        return found;
    }

    private static void collect(Diagnostic diagnostic, List<String> found) {
        if (CRMLValidator.DIAGNOSTIC_SOURCE.equals(diagnostic.getSource())
                && diagnostic.getCode() >= TypeParameterNames.CODE && diagnostic.getCode() <= AliasResolution.CODE) {
            found.add(diagnostic.getCode() + ": " + diagnostic.getMessage());
        }
        for (Diagnostic child : diagnostic.getChildren()) {
            collect(child, found);
        }
    }
}
