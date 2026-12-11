# User-defined types and units: tracker

Status of user-defined types (`type T is P (...) alias [a];`) and units on
values (`3 [bar]`) in the DOM pipeline, and what is still missing.
The old compiler (`compiler/.../translation/crmlVisitorImpl.java`) implemented
them on the parse tree; its parts are tagged `DOM-UNITS:` with where each went
(`grep -n DOM-UNITS`).

```crml
model BasicUnit is {
    partial type Pressure is Quantity (SIUnit = "Pa");
    type PressureBar is Pressure (userUnit = "bar", rate = 1.e5, offset = 0) alias [bar];
    PressureBar P0 is 3;                // 3 bar
    Pressure P2 is 3 [bar];             // a value with a unit
    Pressure P3 is (P1 + P2) [bar];     // an expression with a unit
    Pressure P8 is external [bar];      // an external value with a unit
};
```

## Done

| Part | Where |
|---|---|
| Grammar: `type_def`, `type_param : name=id '=' value=exp`, `type_alias`, `alias : '['? id ']'?` after numbers, sub-expressions and `is external` | `src/main/antlr/crml/language/grammar/crml.g4` |
| Model: `Type` (partial, parent, alias, parameters), `TypeParameter`, `UnitCast`, `Variable.externalAlias`/`externalUnit`, `Library.types` | `model/src/main/model/crml.xcore`, `model/.../base/TypeSupport.java` |
| Types are members of libraries and models (not of classes), of kind `TYPE`; name lookup and `NameConflicts` see them | `model/.../base/NamespaceSupport.java`, `MemberKind.java` |
| A `Type` is a `Real` for type inference; a `UnitCast` of a number is a `Real` | `model/.../base/typing/TypeInference.java` |
| `Value.getInferredUnit()` skeleton: `UnitCast` and references to variables of a `Type`; everything else unknown | `model/.../base/typing/Unit.java`, `UnitInference.java` |
| DOM: types, parameters, unit casts, external aliases; aliases resolved after linking (stage 1) | `dom/builders/TypeBuilder.java`, `UnitBuilder.java`, `DOMVisitor.java`, `workspace/CrmlWorkspace.java` |
| Validation (codes 5 to 13) | `validation/rules/types/` |

Validation rules:

| Code | Rule | Reports |
|---|---|---|
| 5 | `TypeParameterNames` | a name other than `SIUnit`, `userUnit`, `rate`, `offset`, `u`; a parameter given twice |
| 6 | `TypeParameterKinds` | `SIUnit`/`userUnit` not a String; `rate`/`offset`/`u` not a number |
| 7 | `TypeParameterBindings` | a value that is not made of constants and built-in operators |
| 8 | `TypeParent` | a type based on a class, or on itself |
| 9 | `RootTypeHasSIUnit` | no `SIUnit` on the type or its parents |
| 10 | `RateNotZero` | a literal zero `rate` |
| 11 | `PartialTypeAlias` | a partial type with an alias |
| 12 | `AliasBrackets` | a missing `[` or `]` |
| 13 | `AliasResolution` | an alias that names no type, or more than one; an alias declared twice |

A missing `alias` keyword (`... [Pa];`) or a missing alias after it is
reported by `TypeBuilder` as a build error: the model has no place to keep it.

## Missing

### Language
- [ ] **`Quantity`** is implicit: `is Quantity` leaves the parent unset
  (`TypeBuilder.QUANTITY`). The specification declares it as
  `partial type Quantity is (Real q is rate*u + offset) { ... }`, which the
  grammar does not parse. A user type named `Quantity` is not reachable.
- [ ] **Instantiating a partial type** without a unit (`Pressure P6 is 3;`)
  is not reported. The old compiler did ("Cannot instantiate partial type").
- [ ] **A value's unit against the declared type**: `Pressure P7 is 3 [K];`
  (K is not a Pressure) and `Real x is 3 [bar]` (built-in type with an alias)
  are not reported. Needs `getInferredUnit()` and the type hierarchy.
- [ ] **Unit inference** beyond the two direct cases (`UnitInference`):
  constants (no unit vs unknown: `Unit` cannot tell them apart yet), `-`/`+`
  and sub-expressions keep the unit, `+`/`-` need the same SI unit (the old
  compiler only allowed these two, with an implicit-conversion warning),
  comparisons give no unit, `*`/`/`/`^` need a unit algebra, `if` branches
  must agree, external variables with an alias.
- [ ] **Constant folding** of parameter values: `RateNotZero` only finds a
  literal `0`; `rate = 1 - 1` passes. Also needed by code generation.
- [ ] **`u`** is accepted as a parameter but used nowhere (also not in the old compiler).
- [ ] **Cascading error**: a type whose parent name does not resolve gets an
  unresolved-reference error and also `RootTypeHasSIUnit`.
- [ ] **Types in classes** are not allowed (the grammar has no `type_def` in a
  class body). Decide whether the specification needs them.
- [ ] **Library constants** (`constant Real pi is ...;` in a library) are still
  rejected by `RootBuilder`, so parameter values cannot refer to named constants.

### Tests
- [ ] `specs/type/*.crml` (`TypeTypeTest`) are all skipped by the DOM tests:
  each starts with the specification's `Quantity` declaration, which does not
  parse. Rewrite them to `type T is Quantity (...)`, or support the declaration.
- [ ] `specs/integer/integer8`, `specs/real/real10`, `real11`, `real12`
  (`*.syntax-error.crml`, e.g. `-28 E+3`) parse now: `E` is read as an alias
  without brackets, and `AliasBrackets` reports it as a validation error.
  Decide their expectation (semantic error), or require brackets in the grammar.
- [ ] `testModels/libraries/Units_test/PressureUnits.crml` uses quoted units
  (`3 'bar'`, dependency `'Units'`), which the grammar does not parse. Decide
  whether that syntax is CRML.
- [ ] Permanent tests for the builders and rules (the feature tests are temporary).
  The DOM of the `Units_test` models is reported by `dom.specification.UnitsDomTest`
  (`build/test_report.html`), which checks only that it builds and links without errors.

### Code generation (crmlcv2), not started
Hints, from what the old compiler generated. Each place is tagged
`TODO(units):` in `compiler/.../crmlcv2` (`grep -rn "TODO(units)"`).

**How crmlcv2 builds Modelica.** Transformers do not print text: they build a
Modelica object model (`modelica/src/main/model/modelica.xcore`) that
`ModelicaPrinter` prints. Every transformer implements the builder interface
`modelica/.../build/Modelica.java`, whose default methods create the nodes:

| Need | Call | Example in crmlcv2 |
|---|---|---|
| A class | `model(name)`, `record(name)`, `classDefinition(kind, name)`; `definition.setPartial(...)` | `ClassTransformer.shell` |
| Register and emit a class | `ctx.reserveClassName(name)`, `ctx.registerClass(crml, def)`, `ctx.defineClass(def, crmlSource)` (nests it and records the trace link), `ctx.generatedClass(crml)` to find it again | `ModelTransformer`, the two loops over `getAllClasses()` |
| `extends` | `extendsClause(resolvedRef(superDefinition))` | `ClassTransformer.populate` |
| A type reference | `resolvedRef(def)` for a generated class, `builtinRef("Real")`, `libraryRef("CRMLtoModelica.Types.Boolean4")` | `ModelicaTypes.resolve`, `builtinReference` |
| A component | `component(type, name, binding)`, `parameter(...)`, `input(...)`; `declaration.setVariability(Variability.CONSTANT)` | `VariableTransformer.transform` |
| A modification `T x(m = e)` | `declaration.getModifications().add(mod("m", expr))` | `ConstructorTransformer` (bindings), `RecordBuild` |
| Literals | `real(literalText)`, `real(double)`, `integer(int)`, `string(s)`, `bool(b)` | `ValueTransformer.transform` |
| Arithmetic | `binary(BinaryOperatorKind.ADD / SUB / MUL / DIV, lhs, rhs)`, `unary(...)`, `parens(e)` | `BinaryOperatorTransformer.transformAdd` and the following methods |
| A sub-value | `transformer.values().transform(ctx, value)` | `BinaryOperatorTransformer.transform` (lhs, rhs) |
| Something not supported | `throw CRMLCompilerException.unsupported(Diagnostics.notYetImplemented(...))`: the declaration is dropped and a placeholder comment is printed | `ValueTransformer.transform`, `VariableTransformer.transform` |

**Gaps in the Modelica model.** `ClassKind` has no `type`, there is no short
class definition (`type T = Real(...)`), an `extends` clause has no
modifications, and a modification has no `final`. `TransformationContext.classKind`
also has no trace link kind for a CRML `Type` (it would be `UNSUPPORTED`).
So there are two ways to generate types:

- **(a) A Modelica type per CRML type** (what the old compiler did): add
  `TYPE` to `ClassKind` and its keyword to `ModelicaPrinter.keyword`, add
  modifications (and `final`) to `ExtendsClause` and print them in
  `ModelicaPrinter.printExtends`, and add a trace link kind in
  `modelica/src/main/model/trace.xcore`. Then generate
  `type T extends Real(final quantity = "Pa", final unit = "bar", displayUnit = "bar"); end T;`
  with `classDefinition(ClassKind.TYPE, name)` and
  `extendsClause(builtinRef("Real"))` plus the modifications.
- **(b) No Modelica type**: map a CRML `Type` to `builtinRef("Real")` in
  `ModelicaTypes.resolve`, and give each component of that type the unit as
  modifications in `VariableTransformer.transform`:
  `declaration.getModifications().add(mod("quantity", string(siUnit)))`, likewise
  `unit` and `displayUnit`. No metamodel change, but the type names are lost.

- [ ] **Types**: `crmlcv2/util/ModelicaTypes.java`, `resolve()`: add a `Type`
  branch next to the `Class` one: `resolvedRef(ctx.generatedType(type))` for
  (a), `builtinRef("Real")` for (b). The SI unit may come from a parent:
  `Type.findParameter("SIUnit")`, or `Unit.of(type).getSIUnit()`. Partial
  types generated nothing in the old compiler.
- [ ] **Where types are emitted**: `crmlcv2/templates/ModelTransformer.java`:
  for (a), a loop over `model.getAllTypes()` before the classes, like the
  class loops (`reserveClassName`, `defineClass`). `TransformationContext`
  would need `registerType` / `generatedType` like `registerClass` /
  `generatedClass`, and `Transformer` a `types()` transformer like `classes()`.
- [ ] **Unit casts**: `crmlcv2/templates/ValueTransformer.java`, `transform()`:
  a `UnitCast` converts its value from its unit's type to the declared type,
  through SI units: `si = rate * u + offset`, `u = (si - offset) / rate`
  (`UserType.userToSI` / `SIToUser` in the old compiler). With the builder:
  `binary(BinaryOperatorKind.ADD, binary(BinaryOperatorKind.MUL, real(rate), value), real(offset))`,
  where `value = transformer.values().transform(ctx, cast.getValue())`.
  The parameter values are CRML values: transform them the same way, or fold
  them to numbers first (see constant folding above).
- [ ] **External values with a unit**: `crmlcv2/templates/VariableTransformer.java`,
  `transform()`: an `is external [bar]` input is given in bar
  (`Variable.getExternalUnit()`); convert it like a unit cast.
- [ ] **Operations on units**: once `UnitInference` gives units to `+` and `-`,
  convert operands of different user units to SI units first, in
  `BinaryOperatorTransformer.transformAdd` / `transformSub`
  (`performOperationOnUserTypes` in the old compiler).
