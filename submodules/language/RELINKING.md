# Relinking after changes

This document is for contributors and maintainers of the `:language` module.
It describes how the workspace keeps references between files correct when a
file is loaded again or a DOM is changed, and why it is designed this way.
Scoping itself is described in [SCOPING_SPEC.md](SCOPING_SPEC.md), operator
calls in [MIXFIX_PARSER.md](MIXFIX_PARSER.md).

## 1. Why references need care

A CRML file refers to the files it depends on (`model M is L union`) with
ordinary cross-resource EMF references. Two properties of the DOM make a
change of one file affect others.

**EMF proxies are positional.** When a resource is unloaded, EMF turns each of
its objects into a proxy whose URI names a *position* in the file, such as
`inline:/L.crml#//@operators.1`. A reference to the proxy resolves against
whatever is at that position in the new content. After inserting an operator
at the top of a library, a model's call `'pos' x` would silently resolve to
`'neg'`:

```mermaid
flowchart LR
    subgraph before["L.crml before"]
        n0["operators.0 = 'neg'"]
        p0["operators.1 = 'pos'"]
    end
    subgraph after["L.crml after the edit"]
        i1["operators.0 = 'id'"]
        n1["operators.1 = 'neg'"]
        p1["operators.2 = 'pos'"]
    end
    use["M: 'pos' x<br/>(ComputedValue.operator)"]
    use -- "linked" --> p0
    use -. "proxy #//@operators.1<br/>would resolve to" .-> n1
```

**Expressions depend on the files around them.** Operator-call resolution
replaces each `Sequence` with the `ComputedValue` it spells out, using the
operators in scope. The expressions of a file are therefore a function of its
text *and* of the files it depends on: relinking a reference is not enough,
they have to be built again when a dependency changes.

The workspace therefore never lets a reference into old content survive, not
even as a proxy, and rebuilds what depends on a changed file from its source.

## 2. Design decisions

| Decision | Motivation |
|---|---|
| **Names live only in the source map.** A reference in the metamodel is set or unset; the name written in the source is recorded in the file's `SourceMap`, never in an attribute. | One source of truth: an attribute next to a reference can disagree with it. A DOM built in code has no text, so it should not have to maintain names that mean nothing to it. Diagnostics and tools read names from the map. |
| **Dependencies are plain references.** `Library.superlibs` refers to the libraries and models a root is a union with; there is no dependency object. | A dependency object would only carry a name and one reference, and the name is in the source map. |
| **Dependent text files are unlinked in place, then resolved again.** Unlinking undoes what resolving derived from other files: declarations keep their identity, expressions are built again from the source, references are queued to be linked again by name. A file that cannot be unlinked is rebuilt from its parse tree. | References to declarations, from other files or from models built in code, stay valid. Expressions must be rebuilt anyway (section 1), and nothing outside an expression refers into it. The name says what happens: the file goes back to its built state, nothing in it is fixed. |
| **References from outside are removed.** When objects of a text file go away, references to them held by anything else are removed, as `EcoreUtil.delete` does. Re-establishing them is the caller's responsibility. | A model built in code has no names to relink by. Its owner knows the text model changed and can decide what to refer to. |
| **Only CRML's own references are removed.** They are found by object identity, and no proxy is resolved. | Another tool's proxies into its own files are not CRML's to manage. |
| **Linking is eager, not derived.** References are set by the LINK stage, not computed on read by derived features or resolved lazily from proxies. | A scope walk on every read is too costly; a derived feature cannot express "ambiguous"; lazy proxies never return null and resolve inside getters. |
| **Every problem of a file is in one place, `CrmlResource.getDiagnostics()`.** Loading and the stages report there (and to EMF's `getErrors()`), validation records its findings there, each at its position in the text or at 0:0. | Readers (command line, web build, editor, tests) look in one list, and nothing is reported twice. |
| **References are checked by validation, not by the LINK stage.** The rule `ReferenceNames` reports unresolved, ambiguous, self- and inaccessible references, and references that no longer match their names. `resolve()` ends by running the CRML rules on what it resolved. | The DOM and the source map have everything needed: the name, where it is written and how it is looked up. One rule then covers both a reference that never resolved and one that a change in code made wrong, with the same lookup. Running it at the end of `resolve()` keeps a resolved file's diagnostics complete. |
| **Loading problems and stage failures stay where they are reported.** Syntax and build errors, operator-call errors and exceptions of a stage are reported when they happen. | They are about the text or about a failure of the tool, not about the DOM: a dropped construct or a crash leaves nothing in the DOM for a rule to find. |
| **Unit aliases are out of scope.** `UnitCast.alias` and `Variable.externalAlias` keep their own handling. | They are experimental. |

## 3. The source map

`SourceMap` is an adapter on a `CrmlResource`. It traces each DOM object to the
parse node it was built from, and each reference to the name it is written
with.

### 3.1 It traces only the DOM

- `forget(object)` removes an object and its contents (nodes and names);
  `replace(original, replacement)` gives the node to the replacement and
  forgets the original.
- `prune()` removes everything that is not in the resource. It runs after
  building and after the operator-call stage, which discard fragments and
  replace `Sequence`s.
- `objectAt(offset)` only answers objects of the resource.
- An object of another resource is rejected with `IllegalArgumentException`:
  its tokens would be those of another file. An object in no resource is
  accepted, because objects are traced while being built.
- The linker drops the link tasks of objects that are not in the DOM, such as
  fragments discarded while recovering from a syntax error, so they are not
  reported as unresolved references.

The point is that the map can be trusted for rebuilding: every traced object
is part of the DOM, and every node it gives is the source of that object.

### 3.2 Operator calls

```mermaid
flowchart TB
    subgraph text["Text: y is a 'x' b 'y' c"]
        chain["one chain node (outermost user-keyword exp)"]
    end
    subgraph built["After BUILD"]
        head["Sequence head<br/>traced to the chain node<br/>(Sequences: last record wins)"]
        atoms["operands a, b, c<br/>traced to their own nodes<br/>(first record wins)"]
    end
    subgraph resolved["After OPERATOR_CALLS"]
        outer["outer ComputedValue<br/>traced to the chain node (replace)"]
        inner["inner ComputedValue from grouping<br/>not traced"]
        moved["a, b, c moved into bindings<br/>still traced"]
        hollow["hollow Sequence<br/>forgotten, garbage"]
    end
    chain --> head
    head --> outer
    head --> hollow
    outer --> inner
    atoms --> moved
```

- A `Sequence` is traced to the outermost node of its chain; other objects to
  the innermost node they were built from.
- The boundaries of a chain and of its operands are fixed by the grammar; only
  the call tree inside a chain depends on scope. A chain inside an operand
  (parentheses, `if`, `new T e`, a prefix such as `not 'neg' y`) is a chain of
  its own, with its own node. So rebuilding from the outermost value never has
  to choose which call to rebuild from.
- What is left of a replaced `Sequence` is hollow (its operands moved into the
  call). It is not kept: nothing refers to it after the stage.
- A chain that matches no operator stays a `Sequence`. Only its operands
  (`SequenceValue.value`) are searched for calls, never its tail
  (`x 'foo' 'neg' y` must not turn `'neg' y` into a call): a tail is not an
  expression.

### 3.3 Names of references

`DOMVisitor.link(host, feature, name, options)` records the name and the
lookup options before queueing the link task, so the name stays whether the
reference resolves or not. `BuildContext.name(host, feature, name)` records a
name for a reference that is not linked by scope lookup: the dependencies,
which the workspace binds. A many-valued reference gets one name per entry,
in source order.

| Call | Gives |
|---|---|
| `map.links(host)` | every `SourceMap.Link` (feature, name, options) of `host`, in order |
| `map.name(host, feature)`, `map.names(host, feature)` | the name(s) of one reference |
| `SourceMap.nameOf(host, feature)` | the same, from the map of `host`'s resource; null for a DOM built in code |
| `map.linkHosts()` | the objects with names recorded |

## 4. Dependencies

```mermaid
flowchart LR
    M["Model M<br/>(model M is L union Missing union)"] -- "superlibs" --> L["Library L"]
    S["SourceMap of M.crml:<br/>M.superlibs written 'L', 'Missing'"] -.- M
```

- `RootBuilder.dependencies` records each name in the header, in order, as a
  name of the root's `superlibs`; the build leaves the list empty.
- The BIND stage sets `superlibs` to the roots of those names, in order. A name
  that no single file declares is left out: it stays in the source map, and
  validation reports it from the file header. A root named twice is added
  once. `BindResult` lists a `Binding` (name, lookup status, root) per name.
- A root built in code has no source map: its `superlibs` is set by the caller
  and left alone by BIND.
- Name resolution inherits from `superlibs`
  (`NamespaceSupport.baseNamespaces(Namespace)`).

## 5. Reloading a file

`CrmlWorkspace.reload(URI, String)` loads new content for a URI and returns an
`Invalidation`; `load(URI, String)` and `load(String)` go through it.
`load(Path)` of a new file invalidates the dependents of the name it declares.

```mermaid
sequenceDiagram
    participant C as Caller
    participant W as CrmlWorkspace
    participant L as L.crml (changed)
    participant D as Dependents (A, M)
    participant O as Other resources (code models, tools)
    C->>W: reload(L, text)
    W->>W: dependents of L's old name, transitively, from the headers
    W->>O: remove references into L and into the expressions of A, M (by identity, nothing resolved)
    W->>L: unload
    W->>D: unlink (or rebuild)
    W->>L: load text
    W->>W: same for dependents of L's new name, if it changed
    W-->>C: Invalidation(resource, unlinked, rebuilt, cleared)
    C->>W: resolve()
    W->>L: bind, link, operator calls, lift
    W->>D: bind, link, operator calls, lift (dependencies first)
```

What survives a reload of `L`:

```mermaid
flowchart RL
    L["L.crml<br/>reloaded: all objects new"]
    A["A.crml: library A is L union<br/>unlinked"]
    M["M.crml: model M is A union<br/>unlinked: declarations kept"]
    code["code model: VariableReference to M.x<br/>kept (x is the same object)"]
    code2["code model: reference to an object of L<br/>cleared, reported"]
    foreign["tool proxy: other:/o.xmi#//x<br/>left alone"]
    A -- depends on --> L
    M -- depends on --> A
    code -- refers to --> M
    code2 -- refers to --> L
    code -. holds .-> foreign
```

- **The affected set is closed.** References between files only follow
  dependency edges (SCOPING_SPEC section 3.3), so the transitive dependents
  are everything that can refer into the file.
- **Dependents are found from the headers**, so files with syntax errors and
  names that never bound (missing, ambiguous) count. Both the old and the new
  declared name of the file count.
- **Only linked files are invalidated** (resolved, or with a dependency bound),
  so loading a library path before the first `resolve()` costs nothing.
- **References are removed before anything is unloaded or replaced**, while
  their targets are still real objects, so no proxy is ever resolved.
- **`Invalidation`** reports the reloaded resource, the dependents that were
  `unlinked()` and `rebuilt()`, and the references from outside that were
  `cleared()`.

## 6. Unlinking a dependent

```mermaid
flowchart TD
    start["dependent of a reloaded file"] --> can{"canUnlink():<br/>every top-level value<br/>can be built again?"}
    can -- yes --> clearV["clear outside references<br/>into its expressions"]
    clearV --> relink["declarations: unset each reference<br/>recorded in the source map,<br/>queue it again by name"]
    relink --> rebuildV["each top-level value:<br/>DOMVisitor.rebuild, replace,<br/>forget the old one"]
    rebuildV --> drop["drop the diagnostics of the stages<br/>and of validation;<br/>keep SYNTAX, DOM_BUILD"]
    drop --> resolve["resolve(): bind, link,<br/>operator calls, lift, check"]
    can -- no --> clearAll["clear outside references<br/>into the whole file"]
    clearAll --> rebuildF["rebuild(): unload, build again<br/>from the kept parse tree"]
    rebuildF --> resolve
    rebuildV -. "throws" .-> clearAll
```

- **Top-level values** are the values inside no other value: variable
  definitions, operator and template bodies, type parameter values. Nothing
  outside a value refers into it (the only references into values,
  `Liftable.lifts` and `ScatteredValue.method`, stay within one expression),
  so replacing them breaks no reference inside the file.
- **`DOMVisitor.rebuild(value)`** builds a value again from its node. A
  variable in constructor form (`T o (x = e)`) has a value made from the type
  and the arguments, with no node of its own; it is rebuilt from the
  arguments of its `var_def`.
- **Unlinking only undoes.** The normal `resolve()` stages link, resolve
  operator calls, lift and check the unlinked file, with a `DOMVisitor` made
  for the existing root (`new DOMVisitor(map, root)`). Lifting and unit
  aliases are linked again over the whole root, which is idempotent. Reusing
  the stages means an unlinked file is resolved by the same code as a fresh
  one.
- **The dependencies are not relinked by unlinking**; BIND sets them again.

## 7. Checking references: `ReferenceNames`

The rule `validation/rules/ReferenceNames` (in
`CRMLValidator.defaultRules()`) checks every reference that has a name in the
source map, in a file that is linked (`CrmlResource.isLinked()`). It looks the
name up again where the reference is, with `ScopeResolver.resolve` (the
linker's lookup, without setting anything), and compares the result with what
the reference is set to.

- **An unset reference** is reported by what its name denotes: this is where
  unresolved references are reported, the linker only leaves them unset. Over
  the test corpus the rule gives exactly the diagnostics the linker gave
  (kind, position and message).
- **A set reference** is checked against its target. This matters after a DOM
  is changed in code: a declaration added, removed, moved or renamed. A file
  edited as text and resolved again is consistent by construction.

Each kind of finding has its own code, which the workspace maps to a
`CrmlDiagnostic.Kind`:

| Code | Kind | Finding |
|---|---|---|
| 14 | `STALE_REFERENCE` | the reference does not match its name any more |
| 15 | `UNRESOLVED_REFERENCE` | the name denotes nothing |
| 16 | `AMBIGUOUS_REFERENCE` | the name denotes several declarations |
| 17 | `SELF_REFERENCE` | the name only denotes the declaration it is written in |
| 18 | `INACCESSIBLE_REFERENCE` | the name only denotes declarations that cannot be used here |

```mermaid
flowchart TD
    start(["reference with a name<br/>in a linked file"]) --> set{"set?"}
    set -- "no" --> again{"what does<br/>the name denote?"}
    again -- "nothing, several,<br/>itself, unusable" --> unresolved["error 15 to 18:<br/>unresolved, ambiguous,<br/>self, inaccessible"]
    again -- "one declaration" --> stale["error 14: not linked,<br/>resolve the file again"]
    set -- "proxy / no resource" --> emf["nothing: EMF reports an<br/>unresolved proxy or a<br/>dangling reference"]
    set -- "yes" --> current{"does the target's<br/>current name denote<br/>the target here?"}
    current -- "no" --> capture["error 14: it denotes something<br/>else, several or nothing<br/>(hidden, ambiguous, moved,<br/>renamed into a clash)"]
    current -- "yes" --> renamed{"current name =<br/>name in the text?"}
    renamed -- "yes" --> ok["nothing"]
    renamed -- "no" --> policy["Renames policy:<br/>FOLLOW nothing (default),<br/>WARN, ERROR"]
```

**Why the current name.** A reference is an object reference, so it follows a
declaration renamed in code. What matters is whether the DOM, written out
again, would mean the same: whether the declaration's current name still
denotes it where the reference is. If it does not, that is always an error.

**Renames.** If the current name differs from the name in the text but still
denotes the target, only the text is out of date. Whether that matters depends
on who uses the DOM:

| `ReferenceNames.Renames` | Use |
|---|---|
| `FOLLOW` (default) | The DOM is the truth: it is translated or written out next. |
| `WARN` | Tell the user the text still has the old name. |
| `ERROR` | The DOM must match its text, e.g. in an editor. |

Set it per run with the validation context key `ReferenceNames.RENAMES`
(`CRMLValidator.validate(root, context)`), or per validator with
`new ReferenceNames(Renames.WARN)` in its rule list.

**Not checked:**
- dependencies (`superlibs`): bound from the file headers, with their own
  validation (`CrmlWorkspace.validate`);
- operator calls and unit aliases: no name in the source map;
- objects built in code: no names;
- a file that is not linked (built only, or unlinked): there is nothing to
  compare yet.

## 8. Where problems are reported

Every problem of a file ends up in `CrmlResource.getDiagnostics()`, as a
`CrmlDiagnostic` with a kind, a severity and a position (from the source map,
or 0:0 if the object has none). Each is reported once, by the part that can
see it:

| Problem | Reported by | Also in `getErrors()` |
|---|---|---|
| syntax errors (`SYNTAX`) | the parser, when the file is loaded | yes |
| build errors (`DOM_BUILD`) | the DOM builder, when the file is loaded | yes |
| operator calls that match no operator or are ambiguous (`OPERATOR_CALL`) | the OPERATOR_CALLS stage | yes |
| a stage that failed (`LINKING`, `OPERATOR_CALL`, `LIFTING` with an exception) | the stage | yes |
| references (`*_REFERENCE`) | validation: `ReferenceNames` | no |
| dependencies (`*_DEPENDENCY`, `DEPENDENCY_CYCLE`, `LIBRARY_DEPENDS_ON_MODEL`) | validation, from the file header | no |
| the other CRML rules and EMF's own constraints (`VALIDATION`) | validation | no |

`resolve()` ends with the validation of what it resolved, so after it the
list is complete. It runs the CRML rules with `RuleRunner`, which walks the
DOM itself: EMF's `Diagnostician` and EMF's own constraints read their
messages from resource bundles, which the web build (TeaVM) cannot load. An
explicit `CrmlWorkspace.validate(resource)` runs the full EMF validation, so
it adds EMF's constraints (multiplicities, unresolved proxies, dangling
references), and replaces the findings recorded before. Call it after
changing a DOM in code. Unlinking or reloading a file drops its findings
with the stage diagnostics.

Syntax and build errors, operator-call errors and stage failures stay with the
part that finds them: they are about the text, or about a failure of the
tool, and leave nothing in the DOM for a rule to check. Translation problems
belong to the compiler.

## 9. Limitations

- **The operator-call stage is not atomic.** Building a call moves its operands
  out of the chain before the call is applied. If anything throws in between,
  the chains of the calls built so far are left hollow. Unlinking or
  rebuilding the file restores them.
- **No reload from disk.** `load(Path)` loads a file once; to reload it, pass
  its content to `reload(URI, String)`.
- **`CrmlResource.unlink()` and `rebuild()` are package-private** and do not
  remove references from outside. Only `CrmlWorkspace` calls them, after
  removing those references.
- **No rename refactoring.** `SourceMap.Link` has the name of a reference but
  not its token, and the node of the host is not always the name (a class's
  superclass, a constructor binding). Producing the text edits of a rename
  needs the token, which `BuildContext.link` could record.
- **Operator calls are not checked by name.** A call is linked by the keywords
  of its chain; whether the operator still matches them after a change in
  code is not checked.
