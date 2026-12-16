# Path access to object members (`a.b.c`)

This document is for contributors and maintainers of the `:model`,
`:language` and `:compiler` modules. It specifies how a CRML expression reaches
the members of objects through dotted paths, `sys.main.cav` or
`sys.pumps.nocav`. It covers the syntax, the meaning, the metamodel, building,
linking, inference and diagnostics, and the translation to Modelica
(section 11).

Status (2026-12-08): implemented in `:model` and `:language`; in `:compiler`,
paths to values are translated and paths that involve objects as values are
rejected as not implemented yet (section 11).

Related documents: [SCOPING_SPEC.md](SCOPING_SPEC.md) (lookup and the linker),
[RELINKING.md](RELINKING.md) (rebuilding after changes),
[../compiler/LIFTING_SPEC.md](../compiler/LIFTING_SPEC.md) (`.element` and
lifting).

## 1. Summary

| Topic | Decision |
|---|---|
| What a path is | A name followed by one or more `.member` segments: `a.b`, `a.b.c`. Always starts with a name; no `(e).x`, `{o1, o2}.x` or `S.element.x`. Terms in section 1.1. |
| Representation | A path is a `VariableReference` (its first segment) followed by a chain of `MemberSegment`s in text order, linked by `next` (and `previous`, its opposite). A single name is a path with no segments. No new expression class (section 6). |
| First segment | A variable that `VariableReference` can denote today: a member of the enclosing class or model (inherited ones included), or a parameter of the enclosing operator or template. In the value of a constructor binding, the first segment resolves in the namespace where the constructor is written, not in the constructed class. |
| Member segments | Members of the class that is the **declared** type of the previous segment (static typing). |
| Set-valued first segment | `S.x`, with `S` a set of objects, is the multiset of the `x` of every element of `S`. |
| Set-valued member in the middle | Expanded and flattened: `S.b.c` with `b` a set member is one flat multiset of every `c` of every `b` of every element of `S`. |
| Set or multiset | **Multiset**: one entry per object reached, duplicates kept. This departs from the specification (section 5.4) and is open to revision. |
| Indexing (`a.b[1].c`) | **Not supported.** It is not in the specification and was never designed (section 3). The subscripts are removed from the grammar. |
| Paths on the left side (`o.a is v;`, `Boolean p.x is external;`) | Not supported. |
| A segment that fails | The first segment that fails to resolve is reported; the segments after it are not. |
| Combining two paths with the same first segment by lifting | `S.x.element and S.y.element` is cartesian like any other lifting (|S|² combinations). Whether it should pair the elements instead is **not decided** (section 12). |
| Class types in `ValueType` | Not part of this task: a separate design task. Paths get by on declarations until then (section 8). |

### 1.1 Terms

| Term | Meaning | In `sys.pumps.valves.open` |
|---|---|---|
| path | a name followed by zero or more `.member`; the value of one `VariableReference` | the whole expression |
| segment | one name of a path | `sys`, `pumps`, `valves`, `open` |
| first segment | the name a path starts with, held by the `VariableReference` itself (`variable`) | `sys` |
| member segment | every segment after the first: a `MemberSegment` (`member`) | `pumps`, `valves`, `open` |
| last segment | the name a path ends with | `open` |
| `next`, `previous` | the following and the preceding element of the chain; `previous` of the first member segment is the `VariableReference` | `previous` of `valves` is `pumps` |
| owner | of a member segment: the path up to the previous segment, i.e. the value whose member is taken (one object or a set of objects) | the owner of `open` is `sys.pumps.valves` |
| owner variable | of a member segment: the declaration of the previous segment (the `variable` of the reference, or the `member` of the previous segment) | the owner variable of `open` is `valves` |
| member | of a member segment: the class variable it denotes | `open` (a variable of `Valve`) |

"Root" and "target" are not used for paths: "target" already means the
declaration a link denotes (`ReferenceNames`, the linker).

## 2. Background

### 2.1 What the specification says

The CRML specification v1.2 (PDF in `documentation/crml_specification/`, the
markdown `syntax.md` and `semantics.md`) uses dotted paths for these:

| Use | Where | In scope |
|---|---|---|
| Value of an attribute of an object: `vi is o.ai` | syntax 4.20.2 "Get value", PDF pp. 112-113 | yes |
| Attributes of all elements of a set of objects: `Real {} R is S.x`, "The value of R is { 1, 2, 3 }"; `Requirement nocav is and pumps.nocav` | syntax 4.16.2 Example 3 (p. 101), 4.22 | yes |
| Namespace paths: `M'.ai'`, `CoolingSystemLib.Pump`, relative and absolute paths | semantics 3.20.2 (p. 64), syntax 4.3 (p. 81), 4.21.2, 4.22 | no |
| Setting an attribute: `o.ai is vi;` | syntax 4.20.2 "Set value" | no |

The specification has no indexing: no subscript, index, slice or "i-th
element" construct in the syntax or in any example, the libraries included. All
136 pages were checked. Every `[...]` in CRML code is an optional part of the
EBNF, the result type of an operator, a time period, a unit alias, or text in
a string. Elements of a set are reached by name only: "The value v_i of
element e_i in set S with name a_i is denoted S.a_i" (p. 64).

### 2.2 The corpus

None of the 481 `.crml` files in the repository uses a subscript. Paths are
used as follows:

- members of objects: `tankm.level >= 7.5`, `during env.plantIsOperating ensure ...`;
- set-valued first segments: `and all_served_systems.served_system_1`, where
  `all_served_systems` is `{ served_system1, served_system2, served_system3 }`;
- parameters of operators (in the 2021 test files): `Operator [ Requirement ]
  req_on_temp Component c = during c.isOperating ensure c.temp <= c.tempMax;`;
- outside the scope of this task: a path through the name of the enclosing
  model (`Cooling_system_flattened_simple.env`), and dotted declarations
  (`Boolean pump.isStarted is external;`), which the grammar rejects.

### 2.3 What exists today

| Layer | State |
|---|---|
| Grammar | `crml_component_reference : '.'? id array_subscripts? ( '.' id array_subscripts? )* ;` parses `a.b`, `a.b.c`, and also `a.b[1].c`, `S[1]` and `.a.b`. |
| DOM builder | `ExpressionBuilder.value` has no branch for it. A path ends in "Unable to process value". |
| Metamodel | `VariableReference` refers to one `Variable`. Nothing for paths. The metamodel already has a `next` chain (`Sequence`) and opposite references (`Liftable.lifts` / `ScatteredValue.method`). |
| Scoping | Member access is listed as not covered in the introduction of SCOPING_SPEC.md. The planned design is a `ScopeStrategy` of its own; `ConstructorBindingScopeStrategy` already looks up the members of a class. |
| Typing | `TypeInference.toType` gives `UNKNOWN` for a class. `Multiplicity` is `SINGLE` or `SET`, so there is no set of sets. |
| Readers of `VariableReference.getVariable()` | `:model`: `TypeInference`, `SizeInference`, `UnitInference`. `:compiler`: `ValueTransformer`, `ScatteredValueTransformer.collect`. Nothing in `:language` besides the builder. |
| v1 translator | `crmlVisitorImpl` looks the text of the path up in its variable table. |

## 3. Indexing is dropped

### 3.1 History of the subscripts in the grammar

| Date | Commit | Change |
|---|---|---|
| 2021-03-11 | `5630b5d` | First grammar: `crml.g4` does `import modelica;`, a full Modelica grammar of 462 lines with `component_reference` and `array_subscripts`. |
| 2021-03-26 | `52ef630` | `crml_component_reference` is added as a copy of Modelica's `component_reference`, with `IDENT` renamed to `id`. No test of that time uses a subscript. |
| 2025-07-18 | `3915a09` | `modelica.g4` is deleted. `array_subscripts` and `subscript` are copied into `crml.g4`, only so that `crml_component_reference` still compiles. |
| 2026-07-02 | `b39e8cf` | The rule is marked `//TODO ???`. |

The subscripts came in with the Modelica grammar and were never designed for
CRML.

### 3.2 Why no meaning can be given to an index

- **Typed sets are unordered.** Two sets "are equal if they have the same
  elements, even if their elements are listed in different orders" (p. 63).
  With an index, `{a, b} == {b, a}` but `{a, b}[1] != {b, a}[1]`. Multisets are
  unordered as well; an index needs lists.
- **Only clocks, events and Periods are ordered**, by time (pp. 24, 31, 38).
  The language exposes positions there through operators (`tick`, `filter` on
  a clock by rank, `c + d`), not subscripts. An index into them would change
  over time and be undefined before the first tick. They are not classes, so
  they could only end a path.
- **The order the implementation has is not meaningful**: the order of a
  literal, of an external binding, or the row-major order of lifting. An index
  would make it part of the language.
- **Slot k of a masked result** (`filter`, lifting) is not the k-th element.

### 3.3 Grammar change

```antlr
// before
crml_component_reference : '.'? id array_subscripts? ( '.' id array_subscripts? )* ; //TODO ???
array_subscripts : '[' subscript ( ',' subscript )* ']' ;
subscript : ':' | exp ;

// after
crml_component_reference : id ( '.' id )+ ;
```

- `array_subscripts` and `subscript` are deleted. They are used by no other
  rule.
- The leading `'.'` goes as well (proposed): it is the same Modelica residue,
  the specification says that an absolute path is not possible (p. 81), and no
  file uses it.
- `+` instead of `*`: a single name is the `id` alternative of `exp`, which
  comes first; with `+` the two alternatives no longer overlap. Both build a
  `VariableReference` (section 7.2).
- `a.b.element` still parses: `element` is a keyword token, not an `id`, so the
  path is `a.b` and `.element` is the postfix alternative of `exp`.

### 3.4 Regressions

None expected:

- no `.crml` file in the repository uses a subscript or a leading `.`;
- no Java code refers to `Array_subscriptsContext`, `SubscriptContext` or
  their visit methods; the v1 translator only calls
  `crml_component_reference().getText()`;
- the `*.syntax-error.crml` fixtures only check that the parser rejects the
  file, not the message;
- every input that changes behaviour (`a.b[1]`, `S[1]`, `x [bar]`, `.a.b`) is
  rejected today already, by the DOM builder ("Unable to process value"). It
  becomes a syntax error. Both make the file `BROKEN` for its dependents
  (SCOPING_SPEC.md 6.4).

One loss: `x [bar]` (a unit written after a variable without parentheses) gets
a generic syntax error instead of a message pointing at `(x) [bar]`. A hint in
the error listener can be added later if it matters.

## 4. Syntax

```antlr
exp : ...
    | id                          // a name: a VariableReference without segments
    | crml_component_reference    // a path: id ('.' id)+
    | collection=exp '.' 'element'
    ...
```

Examples, with this model (it parses with the current grammar):

```crml
model Plant is {
    class Valve is {
        Boolean open is external;
    };
    class Pump is {
        Boolean cav is external;
        Real temp is external;
        Valve {} valves;
        Boolean nocav is not cav;
    };
    class CoolingSystem is {
        Pump main;
        Pump {} pumps;
        Boolean mainOk is main.nocav;               // first segment: a member of the class
        Boolean allOk is and pumps.nocav;           // set-valued first segment, aggregated
        Boolean {} allOpen is pumps.valves.open;    // set member in the middle: flat
    };
    Operator [ Boolean ] 'hot' Pump p = p.temp > 80; // first segment: an operator parameter
    Pump p1 is new Pump (cav is false);
    CoolingSystem sys is new CoolingSystem (main is p1);
    Boolean r1 is sys.main.cav;                     // two member segments
    Boolean r2 is and sys.pumps.nocav;
    Boolean r3 is 'hot' sys.main;                   // a path as an operand
};
```

| Written | Accepted | Note |
|---|---|---|
| `a.b`, `a.b.c` | yes | |
| `S.x.element` | yes | `.element` of the set `S.x` (section 9.1) |
| `a.b 'kw' c` | yes | a path is one operand of an operator call |
| `a.b[1].c`, `S[1]`, `S[:]` | no | syntax error (section 3) |
| `.a.b` | no | syntax error |
| `S.element.x`, `{o1, o2}.x`, `(e).x` | no | syntax error: a path starts with a name |
| `o.a is v;`, `Boolean p.x;` | no | syntax error: a path is not a declaration and cannot be assigned to |

## 5. Meaning

### 5.1 Definition

Let ⟦e⟧ be the value of an expression. A path is evaluated from its first
segment, in text order:

- ⟦r⟧, for the variable `r` of the first segment: its value as today. For an
  object variable, an object, or a multiset of objects if `r` is declared as a
  set (`C {} r`).
- ⟦p.m⟧, for the path `p` followed by the member segment `m`:
  - if ⟦p⟧ is one object `o`: `o.m`, which is a value, or a multiset if `m` is
    declared as a set;
  - if ⟦p⟧ is a multiset `M`: the multiset sum ⊎ over `o ∈ M` of `[o.m]` if
    `m` is a single value, or of `o.m` itself if `m` is a set. The result is
    flat.

A `VariableReference` denotes the value of its whole path. Without segments,
that is the value of its variable, as today.

The value of a path is a set (a multiset) exactly when at least one of its
segments, the first one included, is declared as a set. The value of `o.m` is
the value bound to `m` for the object `o`: the binding of its constructor if it
has one, otherwise the definition in the class, otherwise external. The model
and the language only link `m` to the declaration in the class; which value
applies is the translator's business.

### 5.2 Static typing

Each member segment is looked up in the class that is the **declared** type of
its owner variable. With `Pump p is new CentrifugalPump (...)`, only the
members of `Pump` can follow `p.`, even though the object is a
`CentrifugalPump`.

| Owner, as declared | Member, as declared | The path up to the member is |
|---|---|---|
| object of class `C` | `T m` | a `T` |
| object of class `C` | `T {} m` | a set of `T` |
| set of `C` | `T m` | a set of `T` |
| set of `C` | `T {} m` | a set of `T` (flat, section 5.3) |
| not an object (`Real`, `Boolean`, a user `type`, ...) | — | an error at the member (section 10) |

`T` may itself be a class, which lets the path continue.

### 5.3 Flat expansion

`pumps.valves.open` in `CoolingSystem` above, with two pumps:

```mermaid
flowchart LR
    subgraph S["pumps (Pump {})"]
        p1["pump 1"]
        p2["pump 2"]
    end
    subgraph V["pumps.valves (Valve {}, flat)"]
        v1["valve a<br/>of pump 1"]
        v2["valve b<br/>of pump 1"]
        v3["valve c<br/>of pump 2"]
    end
    subgraph O["pumps.valves.open (Boolean {}, flat)"]
        o1["a.open"]
        o2["b.open"]
        o3["c.open"]
    end
    p1 --> v1
    p1 --> v2
    p2 --> v3
    v1 --> o1
    v2 --> o2
    v3 --> o3
```

There is no set of sets: every expansion is flattened into the multiset of the
whole path. The number of elements is the sum over the objects reached,
Σ |o.valves|, not a product: each object has its own `valves`, so this is a
flat map, not the cartesian product of independent axes that lifting uses. The
order in which the implementation lists the elements (earlier segment first,
like row-major lifting) is not part of the meaning (section 3.2).

### 5.4 Multiset: a departure from the specification

The specification says "There are no duplicates in a set" (p. 63). Its own
example 4.16.2 Example 3 would then give `S.y = { 1 }` for three objects whose
`y` are all `1`. This implementation keeps one entry per object reached
(`{ 1, 1, 1 }`), so `card S.y` is the number of objects.

The choice is open to revision. It must be flagged where it is implemented: in
the javadoc of `MemberSegment` and of `PathSupport` (sections 6 and 8), and in
the user-facing documentation of paths, with a reference to this section.

## 6. Metamodel

In [crml.xcore](../model/src/main/model/crml.xcore): one abstract class, one
class, and `VariableReference` gains a supertype. The `VariableReference` is
the expression and holds the first segment; the member segments follow it as a
chain in text order.

```mermaid
classDiagram
    class Value {
        <<abstract>>
        inferredType : ValueType
        inferredSize : Integer
        inferredUnit : Unit
    }
    class PathElement {
        <<abstract>>
    }
    class VariableReference {
        segments : MemberSegment[] (derived)
    }
    class MemberSegment {
        ownerVariable : Variable (derived)
    }
    class Variable {
        collection : Boolean
    }
    class UserTypereference
    class Class
    Value <|-- VariableReference
    PathElement <|-- VariableReference
    PathElement <|-- MemberSegment
    PathElement *-- "0..1" MemberSegment : next
    MemberSegment --> "1" PathElement : previous (container, opposite of next)
    VariableReference --> "0..1" Variable : variable
    MemberSegment --> "0..1" Variable : member
    Variable *-- "1" UserTypereference : domain (when a class)
    UserTypereference --> "0..1" Class : domain
    Class *-- "*" Variable : variables
```

```
/*
 * Element of a path: its first segment (a {@link VariableReference}) or a
 * member segment. Holds the rest of the path.
 */
abstract class PathElement {
    /*
     * The next segment of the path, or null for the last one.
     */
    contains MemberSegment next opposite previous
}

/*
 * Reference to a {@link Variable} by its name, followed by the members of a
 * path if any ({@code sys.pumps.nocav}). Its value is the value of the whole
 * path (PATH_ACCESS_SPEC.md 5.1); without segments, the variable's.
 */
class VariableReference extends Value, PathElement {
    /*
     * The referenced variable: the first segment of the path.
     */
    refers Variable variable
    /*
     * The member segments, in text order: {@code next}, its {@code next}, ...
     * Empty for a single name. Derived from {@code next}.
     */
    refers derived MemberSegment[] segments get {
        PathSupport.segments(this)
    }
}

/*
 * A member of the object, or of each object, that the path before it denotes
 * ({@code .nocav} in {@code sys.pumps.nocav}). If that path is a set of
 * objects, the path up to here is the multiset of this member of every
 * element, flattened if the member is a set too (MULTISET: departs from the
 * specification, see PATH_ACCESS_SPEC.md 5.4). Not a {@link Value}: only the
 * {@link VariableReference} of a path is an expression.
 */
class MemberSegment extends PathElement {
    /*
     * The member, a Variable of the class the owner variable is declared to
     * be. Null until linked, and if the name does not resolve.
     */
    refers Variable member
    /*
     * The previous element: the VariableReference or the previous segment.
     * Transient, as a container reference is: next records the structure.
     */
    container transient PathElement previous opposite next
    /*
     * The declaration of the previous segment: the variable of the
     * VariableReference, or the member of the previous segment; null if that
     * is not linked. Derived from {@code previous}.
     */
    refers derived Variable ownerVariable get {
        PathSupport.ownerVariable(this)
    }
}
```

- `previous` is the container of a segment; setting `next` sets it, and EMF
  notifies both ends. Navigation works both ways without any state outside the
  model.
- Members are references only, with no name attribute: the names as written
  live in the source map, as for every other link (RELINKING.md).
- `segments` and `ownerVariable` are derived features as `crml.xcore` requires
  them: computed on every read from stored features, no cache; `segments`
  returns an `EcoreEList.UnmodifiableEList` with its owner and feature.
- Segments are not `Value`s, so nothing can take one for an expression.
- `sys.pumps.valves.open` is the object structure below. Solid arrows are
  containment (`next`), dotted arrows its opposite (`previous`), dashed arrows
  links to declarations:

```mermaid
flowchart LR
    R["VariableReference<br/>(the expression)"] -->|next| S1["MemberSegment"]
    S1 -->|next| S2["MemberSegment"]
    S2 -->|next| S3["MemberSegment<br/>(last)"]
    S1 -. previous .-> R
    S2 -. previous .-> S1
    S3 -. previous .-> S2
    R -.->|variable| dsys["Variable sys<br/>(CoolingSystem)"]
    S1 -.->|member| dpumps["Variable pumps<br/>(Pump {}) of CoolingSystem"]
    S2 -.->|member| dvalves["Variable valves<br/>(Valve {}) of Pump"]
    S3 -.->|member| dopen["Variable open<br/>(Boolean) of Valve"]
```

### 6.1 What changes for readers of `VariableReference`

A `VariableReference` now denotes its whole path: `getVariable()` alone tells
what it denotes only when `getNext()` is null. Every reader must handle the
segments or reject them:

| Reader | Module | In this task |
|---|---|---|
| `TypeInference.caseVariableReference`, `SizeInference.caseVariableReference`, `UnitInference.caseVariableReference` | `:model` | follow the segments (section 8.2) |
| `ValueTransformer` (the `VariableReference` branch), `ScatteredValueTransformer.collect` | `:compiler` | reject a reference with segments with a "not yet implemented" diagnostic (section 11); translating it is the compiler task |
| hovers and go-to-definition | external crml-lsp | a follow-up there |

The name `VariableReference` now covers paths. It can be renamed later; not in
this task.

## 7. Building and linking

### 7.1 Where it fits

```mermaid
flowchart LR
    parse["parse<br/>id or crml_component_reference"] --> build["BUILD<br/>VariableReference + MemberSegment chain,<br/>one link per object"]
    build --> link["LINK<br/>variable: DEFAULT<br/>members: MEMBER_ACCESS<br/>retried until no progress"]
    link --> ops["OPERATOR_CALLS<br/>a path is one operand"]
    ops --> lift["LIFT<br/>S.x.element"]
    lift --> check["CHECK<br/>ReferenceNames,<br/>MemberSegmentOwner"]
```

### 7.2 Building

`ExpressionBuilder.value` handles both alternatives in one place, a small
`PathBuilder` (like `LiftBuilder`):

1. `ids` = the single `id()`, or `crml_component_reference().id()`;
2. a `VariableReference`, linked as today:
   `link(ref, variable, ids[0], DEFAULT)`;
3. for each following `id`, in order: a `MemberSegment`, set as `next` of the
   last element, linked with `link(segment, member, id, MEMBER_ACCESS)`;
4. the `VariableReference` is the value of the expression.

Source positions: the `VariableReference` is recorded at the whole path (it is
the expression); each `MemberSegment` at its own name. Each link is positioned
at its name token, as today, so a diagnostic on a member points at that
member's name. A name missing after parser recovery ends the chain at the last
complete segment, as `Recovery.required` does for a single name.

### 7.3 The first segment

The first segment is linked exactly like a single name today:
`VariableReference.variable` with the default upward strategy
(SCOPING_SPEC.md 3.3). That gives:

| Where the path is written | Possible first segments |
|---|---|
| definition of a member of a class | members of the class, inherited ones included |
| definition of a variable of a model | variables, objects and sets of the model and of the models it depends on |
| body of an operator or a template | its parameters, then what the namespaces around it give |
| value of a constructor binding, `new C (a is o.x)` | as for the declaration the constructor is in; `o` is never looked up in `C` |

Of the variables of the namespaces around the first one, only constants are
visible (SCOPING_SPEC.md 3.3). A constant is a `Boolean`, `Integer` or `Real`,
never an object, so it can only be used alone; `MemberSegmentOwner` reports a
path that continues after it.

### 7.4 The members: `MemberAccessScopeStrategy`

A new strategy, `ResolutionStrategy.MEMBER_ACCESS`, selected in
`ScopeResolver.strategy(options)` next to `CONSTRUCTOR_BINDING`:

- `entries(context)`: `context` is the `MemberSegment`. Let
  `cls = ownerClass(context)`, which is
  `PathSupport.classOf(segment.getOwnerVariable())`; `ReferenceNames` uses
  the same function. If `cls` is null,
  no entries; otherwise `ScopeEntry.of(member, cls)` for each of
  `cls.getMembers()` (own, then inherited, hiding applied by `:model`).
- `declaration(context)`: null. A member is never the declaration it is
  written in, so there is no self-reference.
- No upward walk.

The result does not depend on whether the owner is a set: the members of a
set of `C` are the members of `C`.

### 7.5 Order of linking

`DOMVisitor` queues the tasks in a list, in the order the builders create
them: declaration by declaration, and within a path in text order (`sys`,
`pumps`, `nocav`). Each pass (`removeIf(LinkerTask::apply)`) applies the tasks
in that order, and a task that resolves sets its link at once, before the next
task is tried. So when everything a path needs is linked before it, the whole
path resolves in one pass, from its first segment to its last.

A member segment needs two links before it: the link of its owner variable
(the previous segment) and the type link of that variable's declaration
(`classOf` reads `UserTypereference.domain`). The first is always queued
earlier, by the same path. The second is queued when the declaration is
built, which may be later in the file: CRML does not require declaration
before use. The segment then finds no entries, resolves to `NOT_FOUND`, and is
tried again in the next pass (SCOPING_SPEC.md section 4).

Example: `Boolean r2 is and sys.pumps.nocav;` written above
`CoolingSystem sys is ...;` (with class `CoolingSystem` declared before both):

```mermaid
sequenceDiagram
    participant L as DOMVisitor.link()
    participant R as VariableReference sys
    participant M1 as segment pumps
    participant M2 as segment nocav
    participant T as type of sys (CoolingSystem)
    Note over L: pass 1, in queue order
    L->>R: resolve "sys" (DEFAULT)
    R-->>L: FOUND, Variable sys
    L->>M1: resolve "pumps"
    M1-->>L: NOT_FOUND (type of sys not linked yet)
    L->>M2: resolve "nocav"
    M2-->>L: NOT_FOUND (owner variable pumps not linked)
    L->>T: resolve "CoolingSystem" (queued with the declaration of sys)
    T-->>L: FOUND, Class CoolingSystem
    Note over L: pass 2 (pass 1 made progress)
    L->>M1: resolve "pumps" in CoolingSystem
    M1-->>L: FOUND, Variable pumps
    L->>M2: resolve "nocav" in Pump
    M2-->>L: FOUND, Variable nocav
    Note over L: pass 3: nothing left, stop
```

The type of `pumps` (`Pump {}`) was linked in pass 1 already, with the class
`CoolingSystem` that declares it, so `nocav` resolves in the same pass as
`pumps`. Members of classes in other files are always ready: libraries are
linked before the files that use them (SCOPING_SPEC.md 6.3).

A segment that can never be linked stays in the queue until no pass makes
progress, as an unresolved name does today. Each pass costs one lookup per
remaining task; nothing new.

## 8. Inference

### 8.1 `PathSupport`

Until classes get a `BaseType` of their own (a separate design task), what a
path needs to know about classes comes from the declarations. A hand-written
class in `org.openmodelica.crml.model.base`, next to `NamespaceSupport`, pure
and without state, so that what is computed from it can stay derived features:

| Function | Result |
|---|---|
| `segments(VariableReference r)` | `r.next`, its `next`, ... in text order, as an unmodifiable list of `r.segments` |
| `ownerVariable(MemberSegment s)` | `variable` of `s.previous` if it is a `VariableReference`, `member` of `s.previous` if it is a `MemberSegment`; null if that link is unset |
| `classOf(Variable v)` | the `Class` of `v.domain` if it is a `UserTypereference` to a `Class`; otherwise null (also for null) |
| `variableOf(PathElement e)` | `variable` of a `VariableReference`, `member` of a `MemberSegment`; null if unset |
| `lastVariable(VariableReference r)` | the `member` of the last segment, or `variable` without segments; null if any link on the way is unset |
| `setValued(VariableReference r)` | true if `variable.collection` or the `collection` of any segment's `member` is true |
| `hasSetValuedMember(VariableReference r)` | true if the `collection` of any segment's `member` is true (for the size) |
| `reference(PathElement e)` | the `VariableReference` at the start of the path of `e` (for messages) |

When class types are added to `ValueType`, `classOf` gives way to the class
base type; the rest stays.

### 8.2 Type, size and unit

The three `caseVariableReference` cases follow the segments. Without segments,
each gives exactly what it gives today.

| Inference | `VariableReference` `r` with segments |
|---|---|
| type | `v = lastVariable(r)`. `UNKNOWN` if `v` is null. Otherwise `d = toType(v.domain)`; `UNKNOWN` if `d` is unknown (e.g. `v` is an object); else `set(d)` if `setValued(r)`, otherwise `d`. |
| size | If no segment's `member` is a set: the size of the first segment as today (`size(variable.definition)`, which is 1 for one object, or the number of elements of a set of objects). If a member is a set: null (unknown) in the first version; it may later be the sum over the objects reached of the size of their value of that member, when every one is known. Null is always allowed. |
| unit | the unit of `lastVariable(r)`'s domain, as today for a single variable; `UNKNOWN` if it is null |

A path that ends in an object, `sys.main`, has type `UNKNOWN`, as a
`VariableReference` to an object has today.

## 9. Interactions

### 9.1 Sets, `.element`, aggregators and operators

A set-valued path is an ordinary value that produces a set, like `{a, b, c}`
or a set variable. Nothing else in the model or the language treats it
specially:

- `and pumps.nocav`: an aggregator over the set;
- `card pumps.nocav`: the number of elements of the multiset;
- `pumps.nocav.element`: a `ScatteredValue` whose `data` is the
  `VariableReference`; the LIFT stage lifts the application around it, as for
  any other set;
- `'hot' sys.main`: a path is one operand of an operator call. The mixfix
  parser sees it as an atom.

### 9.2 Two paths with the same first segment, lifted together

`pumps.cav.element and pumps.nocav.element` combines two axes. Lifting is
cartesian, so this gives |pumps|² combinations, not one per pump. Whether
axes that come from the same first segment should be paired instead is not
decided (section 12).

### 9.3 Relinking

A path is part of a value, so it is rebuilt with that value from its parse
node, never relinked on its own (RELINKING.md). A member whose class is in
another file is covered by the existing rule that dependents of a changed file
are rebuilt. `ReferenceNames` checks a set member link against its current
name with `MEMBER_ACCESS`, as it checks any other link.

### 9.4 Printing and tools

- `PrettyPrint` dumps the DOM along containment, so it shows the chain of
  segments under the `VariableReference` without any change.
- Completion after `.` (crml-lsp): `Scopes.list(segment, VARIABLE,
  CONTENT_ASSIST, memberStrategy)`.

## 10. Diagnostics

Segments are checked in text order. The first segment that fails is reported;
the ones after it are not.

```mermaid
flowchart TD
    start["segment s of a path,<br/>in text order"] --> first{"s is the first segment?"}
    first -- yes --> rres{"variable linked?"}
    rres -- no --> rerr["ReferenceNames: unresolved,<br/>ambiguous, inaccessible<br/>(as today)"]
    rres -- yes --> next
    first -- no --> own{"ownerVariable linked?"}
    own -- no --> quiet["nothing: an earlier<br/>segment was reported"]
    own -- yes --> obj{"classOf(ownerVariable)<br/>is a class?"}
    obj -- "no: its type is a<br/>built-in or a user type" --> nobj["MemberSegmentOwner: 'm' cannot be<br/>accessed, 'a.b' is a Real, not an object"]
    obj -- "no: its class name<br/>is unresolved" --> quiet2["nothing: the type<br/>reference is reported"]
    obj -- yes --> mres{"member linked?"}
    mres -- no --> merr["ReferenceNames:<br/>class Pump has no member 'm'"]
    mres -- yes --> next["next segment"]
```

| Rule | Change |
|---|---|
| `ReferenceNames` | In `unset(...)`, for a link with `MEMBER_ACCESS`: if `PathSupport.classOf(segment.getOwnerVariable())` is null, report nothing (an earlier segment, the type reference or `MemberSegmentOwner` reports it). Otherwise the `NOT_FOUND` message names the class: `Class 'Pump' has no member 'nocv'`. |
| `MemberSegmentOwner` (new) | A `MemberSegment` whose owner variable is linked, but whose declared type is not a class (a built-in or a user `type`): an error at the member, `'cav' cannot be accessed: 'sys.main.temp' is a Real, not an object`. Registered in `CRMLValidator` before `ReferenceNames`, code 19; like the other CRML rules, it is a `VALIDATION` diagnostic. |
| Syntax errors | Subscripts, a leading `.`, and paths after an expression that is not a name (section 4). |

Examples, in class `CoolingSystem` above:

| Written | Reported | Not reported |
|---|---|---|
| `mian.nocav` | `Unresolved reference 'mian'` at `mian` | `nocav` |
| `main.nocv.x` | `Class 'Pump' has no member 'nocv'` at `nocv` | `x` |
| `main.temp.x.y` | `'x' cannot be accessed: 'main.temp' is a Real, not an object` at `x` | `y` |
| `pumps.valves.opn` | `Class 'Valve' has no member 'opn'` at `opn` | |

## 11. Translation to Modelica (`:compiler`)

Status (2026-12-08): paths to values are translated; paths that involve
objects as values are rejected as not implemented yet.

### 11.1 What is translated

A CRML class is a Modelica `model` and an object is a component of it, named
after the CRML variable. A path is the Modelica component reference with one
part per segment, in the same order:

| CRML | Modelica |
|---|---|
| `Boolean r1 is sys.main.cav;` | `Boolean4 r1 = sys.main.cav;` |
| `Boolean mainOk is main.nocav;` (in class `CoolingSystem`) | `mainOk = main.nocav;` in model `CoolingSystem` |
| `Boolean bigOk is main.cav;` (`BigSystem extends CoolingSystem`) | `bigOk = main.cav;` |
| `Real t is p1.temp + sys.main.temp;` | `Real t = p1.temp + sys.main.temp;` |
| `Boolean {} r5 is p1.pair;` | `Boolean4 r5[:] = p1.pair;` |
| `Boolean r3 is and p1.flags;` | a fold over `p1.flags[i]` |
| `Boolean r8 is and (not p1.flags.element);` | a lifted region over `p1.flags[i]` |

A path to a set of values reached through single objects (`p1.flags`) is the
array member: `ScatteredValueTransformer.collect` gives it to the aggregators
and to lifting as `SetHandle.array(p1.flags)`, with the element type of the last
member.

### 11.2 Sets of values in classes

A set member of a class (`Boolean {} flags`) is an array, as a set variable of
a model is. This was missing: such members were emitted as scalars. Its size is
the size of its definition when that is known before the model runs, else `:`.
Modelica deduces a `:` dimension from a binding only, when the object is
instantiated: from the modification of the object (`Pump p1(flags = {...})`, a
constructor or a harness), or from the declaration's own binding. A definition
in a class is otherwise an equation, so an unsized member with a definition
gets it as a binding:

| CRML member of class `Pump` | Before | Now |
|---|---|---|
| `Boolean {} flags;` | `Boolean4 flags;` | `Boolean4 flags[:];` |
| `Boolean {} pair is { cav, not cav };` | `Boolean4 pair;` and `pair = {...}` | `Boolean4 pair[2];` and `pair = {...}` |
| `Boolean {} same is flags;` | `Boolean4 same;` and `same = flags` | `Boolean4 same[:] = flags;` |

A member with no value at all is an error in the model at instantiation
("Failed to deduce dimension"), as the warning of `ConstructorArguments`
announces. Sets of objects in classes are left as they were (section 11.3),
except external ones (section 11.2a).

### 11.2a External sets

Status (2026-12-16): an external set (`Pump {} pumps is external;`), in a
model or a class, is a size parameter and a component array of that size, as
PR #99 translated it for OMEdit's verification models
(`CoolingSystem_R req(pumps_n = 3)`):

```modelica
parameter Integer pumps_n(min = 0) = 0 "Number of elements of external set pumps";
Pump_R pumps[pumps_n];
```

The size parameter `<name>_n` is reserved in the scope of the set; a variable
of that name is reported as `ExternalSet.SizeParameter`. A path through one
such array, or through a set member of the model itself, is a projection of
the array: `pumps.R2` is `SetHandle.projected(pumps, [R2])`, whose element `k`
is `pumps[k].R2`, for the aggregators (`and pumps.R2` folds over
`pumps[i].R2`) and for lifting (`pumps.inOperation.element`). The last segment
must be a value. An empty set gives the aggregator's value for no elements
(`undefined` for `and`).

A model whose only declarations without a definition are externals, or
objects (`Station s is new Station`), is not `partial`.

### 11.3 What is rejected

Modelica has no object values: a model instance cannot be bound, passed or put
in an array. These are reported as "not yet implemented" and drop the
enclosing declaration:

| Construct | Diagnostic |
|---|---|
| A path through a set of objects other than an external set or a set member of the model (`sys.pumps.nocav` with `pumps` a non-external member of a class), through two sets (`pumps.valves.open`), or whose value is a set of objects (`p1.valves`) | `Path.SetOfObjects` |
| A path whose value is an object (`Pump b is sys.main;`, `'hot' sys.main`) | `Path.ObjectValue` |
| An operator with an object parameter (`Operator [ Boolean ] 'hot' Pump p = p.temp > 80;`), and its calls | `CustomOperator.ObjectParameter` |

Single names that denote objects are not checked: `Boolean r is p1;` is a
type error, for a type check in validation, not a missing feature.

### 11.4 Prepared for object parameters

All references, single names and paths, go through `PathTransformer`, which
asks the context's mapping (`PathTransformer.Mapping`, an interface nested in
it) for the Modelica reference of a first variable and its members. The
default, `PathTransformer.Mapping.DIRECT`, names components
after CRML variables. The lifted mode of a context keeps its mapping;
`nested` and `root` start again from the default.

- `PathTransformer.reference(ctx, path)`: the reference, whatever the value
  of the path; e.g. to pass an object's members to an operator.
- `PathTransformer.value(ctx, path)`: checks that the value is a value or a
  set of values (section 11.3), then gives the reference.

To support object parameters, `OperatorTransformer` installs a mapping on the
context of the operator's body (`TransformationContext.withPathMapping`) and
removes the `CustomOperator.ObjectParameter` check. The path translation does
not change:

- passing members: the mapping turns `p.temp` into an input `p_temp` and
  records it, so that the operator gets that input, and calls pass
  `reference(sys.main)` followed by `temp`;
- inlining: the mapping turns `p` into the reference of the argument
  (`sys.main`, or `pumps[i]` in a lifted region).

### 11.5 Not part of this task

- Sets of objects other than external sets (section 11.2a): literals of
  named objects (expanded member by member), flattening, `card`, paths
  through more than one set.
- Objects bound to objects (`new CoolingSystem (main is p1)` gives
  `sys(main = p1)`, which Modelica rejects), and constructors overriding a
  member the class defines (an equation and a modification).
- Lifting a set definition (`Boolean {} r is not s.element;`) is reported as
  `Lift.SetWhereValueExpected`, with or without a path.

## 12. Open questions

| Question | Status |
|---|---|
| Should axes that come from the same first segment be paired instead of combined, in `S.x.element op S.y.element` (section 9.2)? | Deferred. |
| Class types in `ValueType` (a `BaseType` for classes), which would replace `PathSupport.classOf` (section 8.1). | Separate design task. |
| Multiset or set (section 5.4). | Multiset for now, open to revision. |
| Size of a path with a set-valued member (section 8.2). | Unknown (null) in the first version. |
| Renaming `VariableReference`, now that it covers paths (section 6.1). | Later. |
| Namespace paths (`Lib.X`, `Model.x`, `CoolingSystemLib.Pump` as a type), paths on the left side, dotted declarations. | Out of scope. |
| Report to the authors of the specification: no indexing, the grammar residue, and the multiset choice. | To do. |

## 13. Implementation plan

| Step | Module | Files |
|---|---|---|
| 1. Grammar: drop the subscripts and the leading `.`, `( '.' id )+` | `:language` | `src/main/antlr/crml/language/grammar/crml.g4` |
| 2. `PathElement`, `MemberSegment` (with the multiset flag in its javadoc), `VariableReference extends Value, PathElement` with `segments`; regenerate | `:model` | `src/main/model/crml.xcore` |
| 3. `PathSupport` | `:model` | `base/PathSupport.java` (new) |
| 4. Inference cases follow the segments | `:model` | `base/typing/TypeInference.java`, `SizeInference.java`, `UnitInference.java` |
| 5. Building | `:language` | `dom/builders/ExpressionBuilder.java`, `dom/builders/PathBuilder.java` (new) |
| 6. Member lookup | `:language` | `dom/util/ScopeResolutionOptions.java` (`MEMBER_ACCESS`), `dom/util/ScopeResolver.java`, `scope/MemberAccessScopeStrategy.java` (new) |
| 7. Diagnostics | `:language` | `validation/rules/ReferenceNames.java`, `validation/rules/MemberSegmentOwner.java` (new), `validation/CRMLValidator.java` |
| 8. Printing | `:language` | none: `pretty/PrettyPrint.java` is generic |
| 9. Translation (section 11) | `:compiler` | `crmlcv2/TransformationContext.java`, `crmlcv2/templates/PathTransformer.java` (new), `Transformer.java`, `ValueTransformer.java`, `ScatteredValueTransformer.java`, `ClassTransformer.java`, `VariableTransformer.java`, `OperatorTransformer.java` |
| 10. Documentation | `:language` | this file; SCOPING_SPEC.md (a section on the strategy, remove "member access" from "Not covered") |

Tests: `PathAccessTest` (`:language`, package `dom`), a reported test (it
extends `ReportedTest`, so its results are in the HTML test report) on the
models of `languageModels/path-access` in the test resources of `:language`. Each model is resolved by a
workspace of its own and reported: the model, its syntax errors, its DOM, its
paths (`util/PathsWrapper`: each segment, what it is linked to, the inferred
type and size) and its diagnostics.

| Model | Checks |
|---|---|
| `path1.correct.crml` | no error; then, in detail: the chain, `previous`, `segments`, `ownerVariable`; each kind of first segment of section 7.3 (class member, inherited member, operator parameter, value of a constructor binding); a path written before its first segment is declared; types and sizes (a single value, a set of objects, a flat set, a path that ends in an object); a single name has no segments |
| `path2.semantic-error.crml` | `mian.nocav`: only `mian` is reported |
| `path3.semantic-error.crml` | `main.nocv.x`: `Class 'Pump' has no member 'nocv'`, nothing for `x` |
| `path4.semantic-error.crml` | `main.temp.x.y`: `'x' cannot be accessed: 'main.temp' is a Real, not an object`, nothing for `y` |
| `path5.semantic-error.crml` | static typing: `q.extra` with `Pump q is new CentrifugalPump` is not found |
| `path6.syntax-error.crml`, `path7.syntax-error.crml` | a subscript, a leading `.`: syntax errors |

The diagnostics of a model with a semantic error are asserted exactly, with
their positions, in `PathAccessTest.EXPECTED`.

The translation is tested by `PathAccess` (`:compiler`, package
`crmlcv2.specification`), a reported test like the other specification tests
of the compiler, on the models of `testModels/path-compilation`. Each model is
valid CRML and is reported with its object model, Modelica, trace and
diagnostics. As in the other specification tests, a model fails if its
translation is incomplete: an ERROR diagnostic, including one for a construct
that is not translated yet, fails it. `members.crml` and `value-sets.crml`
translate (sections 11.1 and 11.2), and their Modelica must contain the lines
of `PathAccess.EXPECTED_LINES`. `set-of-objects.crml`, `object-value.crml` and
`object-parameter.crml` fail until what section 11.3 rejects is translated.
