# Verification tests

End-to-end tests of the crmlcv2 compiler. Each CRML test model is translated to Modelica,
then checked and simulated with OpenModelica (omc). If it has a reference result, its outputs
are compared with it.

This document is for developers who run these tests, add test models, or maintain the engine.
The first half explains how to run the tests and read their results. The second half explains
how the engine is built and how to extend it.

- [Running the tests](#running-the-tests)
- [How a case is run](#how-a-case-is-run)
- [Fixtures](#fixtures)
- [When a case passes](#when-a-case-passes)
- [Reading the results](#reading-the-results)
- [How outputs are compared](#how-outputs-are-compared)
- [Alias files](#alias-files)
- [The engine](#the-engine)
- [Extending it](#extending-it)
- [Design decisions](#design-decisions)

## Running the tests

From the repository root:

```
make test-verification              # every suite: org.openmodelica.crml.compiler.crmlcv2.verification.Verification*
make test-verification SUITE=ETL    # one suite: VerificationETL
./gradlew :compiler:verificationTest --tests "*LiftCheckModelTest"
```

`omc` must be on the `PATH`, or `OPENMODELICAHOME` must be set. Without it, every case that
goes beyond translation is skipped. These tests are tagged `omc`, so the normal `test` task
leaves them out. They run only from `verificationTest`.

The Makefile target runs `./gradlew :compiler:verificationTest` with a `--tests` filter on
`Verification<SUITE>*`, so a new suite named `Verification<Suite>` is picked up without
changing the Makefile.

## How a case is run

A *case* is one CRML model. It is taken through up to four *levels*, in order. Each level
includes the ones before it, and each needs more fixtures:

*Figure 1. The levels, and what each one needs beyond the previous one.*

```mermaid
flowchart LR
    T["<b>translate</b><br/>CRML → Modelica,<br/>nothing dropped"]
    C["<b>check</b><br/>omc loads the package,<br/>checkModel passes"]
    S["<b>simulate</b><br/>the simulated class<br/>simulates"]
    V["<b>verify</b><br/>outputs match<br/>the reference"]
    T -->|"needs omc"| C
    C -->|"needs a harness,<br/>if the model has externals"| S
    S -->|"needs a reference"| V
```

A case stops at the first of:

- the level its **suite requires** (`level()` in the test class);
- the highest level its **fixtures allow** (`TestCase.maxLevel()`);
- the first stage that **fails**.

| Suite | Test models | Required level |
|---|---|---|
| `VerificationETL` | `libraries/ETL_test` | `verify` |
| `VerificationFORML` | `libraries/FORML_test` | `verify` |
| `VerificationSpecDoc` | `spec-doc-examples` | none: as far as each case's fixtures allow |
| `LiftCheckModelTest` | `lifting` | `simulate` (there are no references) |

To run a suite to a different level, change its `level()`. If a case's fixtures stop short of
the required level, the case runs as far as they allow and is then *skipped*, not failed.

## Fixtures

All fixtures are in `submodules/test-resources/src/main/resources/`. A case is found from its
model file. Its other fixtures are looked up from the model's name:

*Figure 2. The fixtures of one case. Only the model is required.*

```mermaid
flowchart LR
    M["testModels/#lt;suite#gt;/<br/><b>#lt;Name#gt;.crml</b>"]
    H["verificationModels/#lt;suite#gt;/#lt;Name#gt;/<br/><b>harness</b>: #lt;Name#gt;_verif.mo, ..."]
    R["refResults/#lt;suite#gt;/<br/><b>#lt;Name#gt;_verif_ref.mat</b>"]
    A["refResults/#lt;suite#gt;/<br/><b>#lt;Name#gt;_verif_ref.aliases</b>"]
    L["testModels/libraries/<br/>ETL.crml, FORM-L.crml, Units.crml"]

    M -->|"binds its externals"| H
    M -->|"compared with"| R
    R -.->|"optional: names the<br/>reference doesn't share"| A
    M -.->|"is ETL union ...<br/>(ETL and FORML suites)"| L
```

| Model | Harness | Reference | Simulated class |
|---|---|---|---|
| `<Name>.crml` (has externals) | `verificationModels/<suite>/<Name>/` | `refResults/<suite>/<Name>_verif_ref.mat` | `<Name>_verif`, which extends the model and binds its externals |
| `<Name>_no_ext.crml` | none needed | `refResults/<suite>/<Name>_no_ext_ref.mat` | `<Name>` itself |

- **Externals.** A model with externals can't be simulated without its harness. Without the
  harness it still goes as far as `check`, which checks the generated model on its own. The
  `_no_ext` suffix is how a model declares that it has no externals.
- **Libraries.** Models that use a library (`model M is ETL union { ... }`) need the library
  path when they are translated. The ETL and FORML suites pass `CaseDiscovery.LIBRARIES`.
  A library is in scope only for a model that names it with `union`.
- **References.** The references are Dymola simulations of hand-written Modelica models in
  `libraries/modelica/CRML_test`, built on the `CRML` library. No compiler produced them. When
  a result doesn't match, either the compiler or the reference is wrong. **Never regenerate a
  reference from compiler output.**
- **Simulation interval.** A case with a reference is simulated over the reference's interval.
  A case without one uses its own `experiment` annotation, or else omc's default of 0 to 1 s.

## When a case passes

The rules are ordinary JUnit assertions in `MonitorTest`, the base class of the suites. The
engine calls `MonitorTest` back after each stage, and each callback does three things: it
writes what the stage produced to the report, asserts on it, and says whether to go on.

*Figure 3. One case, as JUnit sees it.*

```mermaid
sequenceDiagram
    autonumber
    participant J as JUnit
    participant T as MonitorTest
    participant E as Evaluator
    participant R as report

    J->>T: verify(case)
    T->>T: target = min(required level, fixtures' level)
    T->>E: run(case, this)
    loop each stage that runs
        E->>T: translated / checked / simulated / verified
        T->>R: emit Modelica, scripts, omc logs, outputs
        T->>T: assert on the result
        alt assertion fails
            T--xJ: AssertionFailedError, the run ends
        end
        T-->>E: go on? (target not reached yet)
    end
    E-->>T: return
    T->>J: fail on deferred defects, then skip if fixtures fell short
```

- An error at any stage fails the case and ends it there.
- A translation that dropped elements fails the case, but only at the end, so that the later
  stages still run and show their results.
- An output that differs from the reference, or that the result doesn't have, fails the case.
  A verification that compared nothing also fails. Outputs that the reference doesn't record
  are only listed.
- A case whose fixtures can't reach the required level is skipped, unless it already failed.

## Reading the results

- **`build/verification_report.html`** has one entry per case: the model, its fixtures, the
  levels, the generated Modelica and its diagnostics, every omc script with what omc printed,
  and the Outputs table. Long blocks start collapsed.
- **`build/testSuiteGenerated/verification/<suite>/<Name>/`** is the case's working directory.
  Everything omc reads is copied there, because the fixtures may be inside the test-resources
  jar, where omc can't read them:

  ```
  src/<Name>/package.mo, <Name>.mo   the generated package; load it in OMEdit to debug
  src/<Name>/*.mo                    the harness, if there is one
  CRML/                              the CRML library, if there is a harness
  *_ref.mat, *_res.mat               the reference and the simulation result
  CRMLVerification.mo                the comparison functions verify.mos uses
  check.mos, simulate.mos, reference.mos, verify.mos
                                     every script omc ran, each with its .log
  summary.txt                        every output, how it was compared, its status
  ```

Each output gets one status:

| Status | Meaning | Fails the case |
|---|---|---|
| `MATCH` | Equal to the reference. | no |
| `DIFFERS` | Not equal. The detail column shows the first difference. | yes |
| `MISSING` | The reference records it, but the simulation result doesn't have the signal. This is a compiler or library error. | yes |
| `DROPPED` | The translation produced no component for this variable or class member, or for the instance that contains it. | yes |
| `NOT_IN_REFERENCE` | The reference doesn't record it: neither under the name its alias gives, nor under the same name. The detail says what was looked for. | no |
| `NO_RULE` | Its type has no comparison defined, such as Periods. | no |
| `INPUT` | An external, bound by the harness. | no |

Boolean values appear as `Boolean4` ordinals: 1 = undefined, 2 = undecided, 3 = false,
4 = true. To repeat the comparison, run `omc verify.mos` in the case directory: it prints
one `@@CHECK` line per compared signal. To compare one signal by hand, or to read one value
at a given time, put this in a `.mos` file in the case directory and run `omc probe.mos` there:

```
loadFile("CRMLVerification.mo");
actual := readSimulationResult("<Name>_res.mat", {time, b1});
expected := readSimulationResult("<Name>_ref.mat", {time, b1});
print(CRMLVerification.steps(actual, expected, 1e-3) + "\n");
print(String(val(b1, 0.5, "<Name>_res.mat")) + " vs " + String(val(b1, 0.5, "<Name>_ref.mat")) + "\n");
```

## How outputs are compared

The compiled model and the reference are built on different Modelica libraries. The compiler
uses `CRMLtoModelica.mo`. The reference models use the `CRML` library. Both libraries
represent the same CRML value with different records and signal names, so outputs are
compared by what they mean, not by name. Comparing one output takes five steps:

*Figure 4. From a CRML variable to a status.*

```mermaid
flowchart LR
    O["<b>Outputs</b><br/>the model's<br/>CRML variables"]
    G["<b>Contract</b><br/>the signals the<br/>compiler generates"]
    F["<b>Aliases</b><br/>their counterparts<br/>in the reference"]
    D["<b>Encoding</b><br/>convert either<br/>if it needs it"]
    C["<b>CRMLVerification</b><br/>compare as steps<br/>or as a trajectory"]
    S(["status"])
    O --> G --> F --> D --> C --> S
```

### 1. What is compared: `Outputs`

The outputs are the model's own CRML variables. They are found through the translation trace,
and named as in the generated Modelica:

- a scalar variable is `x`;
- a class instance is each of its members, inherited ones included, as `p.member`. A member
  that is itself a class instance is expanded the same way (`p.v.open`);
- a set is each element, `R[1]` to `R[n]`.

Externals are listed as `INPUT` and not compared. Internal names, such as block instances
and hoisted helpers, are ignored.

### 2. What the compiler generates: `Contract`

The compiled model is **never searched**. The signals the compiler generates for each type
are fixed, so a listed signal that the result doesn't have is `MISSING`:

| Type | Generated signal | Encoding |
|---|---|---|
| Real | `x` | `REAL` |
| Boolean, Requirement | `x` (a Boolean4) | `VALUE` |
| Integer, String | `x` | `VALUE` |
| Clock | `c.out` | `PULSES` |
| Period | `P.is_open`; `P.isLeft/RightBoundaryIncluded` if the reference has them | `VALUE` |
| Event | `e.t` | `VALUE` |

Everything else in those records is implementation detail and is not compared: a clock's
counter and tick buffer, a period's start and close events, and a time locator's slots and
index. Periods (plural) have no comparison rule yet (`NO_RULE`).

### 3. Where the reference has it: `Aliases`

The reference is a hand-written model, so its names vary. The counterpart of a generated
signal is the one its alias gives, if the reference's alias file has an entry for it, and
otherwise the signal of the same name, with the same encoding. Java never opens a result
file: the comparison script checks that the reference records the counterpart.

*Figure 5. Finding the reference's counterpart of one generated signal.*

```mermaid
flowchart TD
    G["generated signal,<br/>e.g. c1.out (PULSES)"] --> A{"alias file<br/>has an entry?"}
    A -->|yes| AU["the alias's signal<br/>and encoding"]
    A -->|no| NU["the same name,<br/>same encoding"]
    AU --> R{"reference<br/>records it?"}
    NU --> R
    R -->|yes| C["compare"]
    R -->|"no, alias"| T["throws: a wrong alias<br/>is never a fallback"]
    R -->|"no, same name"| X["NOT_IN_REFERENCE<br/>(or skipped, for an optional<br/>Period boundary flag)"]
```

Every other name needs an alias, with the reason written down. The usual ones are a Boolean
`x` that the reference gives by a `BooleanTable` or `BooleanConstant` block named `x` (`x.y`,
`BOOLEAN`), a Period `P` given as a time locator (`P.timePeriod`, `VALUE`), and a clock kept
as a synchronous Modelica `Clock`, whose ticks are recorded only in the `activationCount` of
a partition named `_Clocks.BaseClock_<n>` (see [Alias files](#alias-files)).

`summary.txt` shows how each reference signal was found, e.g.
`c1.out ~ _Clocks.BaseClock_0.SubClock_1.activationCount (COUNTER, alias)`. A signal found
under its own name is shown by that name alone.

### 4. Converting: `Encoding`

An encoding says how a signal represents its value. Two signals can be compared only if their
encodings have the same form. The comparison is `steps` or `trajectory`, and a signal that
represents its value differently is converted first. For example, a clock recorded as pulses
is converted to a count and compared with a clock recorded as a counter:

*Figure 6. Encodings, the conversions they need, and the comparison of their form.*

```mermaid
flowchart LR
    VALUE["VALUE<br/>a discrete value as it is:<br/>Integer, Boolean4, flag, time"] --> STEPS
    BOOLEAN["BOOLEAN<br/>0/1"] -->|Compat.booleanToBoolean4| STEPS
    PULSES["PULSES<br/>true4 for an instant per tick"] -->|Compat.pulsesToCount| STEPS
    COUNTER["COUNTER<br/>ticks so far"] --> STEPS
    REAL["REAL<br/>a continuous signal"] --> TRAJ

    STEPS(["<b>steps</b><br/>values, and when they change"])
    TRAJ(["<b>trajectory</b><br/>values over time"])
```

Pulses and counters are both ticks, so they compare with each other but not with a value.
`Comparison.call` writes the comparison and the conversions of each check into `verify.mos`:

```
print("@@CHECK 3 " + CRMLVerification.steps(
  CRMLVerification.Compat.pulsesToCount(readSimulationResult("Case_res.mat", {time, b_ticks})),
  readSimulationResult("Case_ref.mat", {time, b_ticks}), 0.0014) + "\n");
```

The statements of a check read no script variable: file names and tolerance are literals and
the verdict is printed at once. In omc 1.28 each read of a script variable costs a few
milliseconds (it tries to load a library of that name and copies the whole value), which made
`verify.mos` about twice as slow as with 1.27.2 when each check stored its signals and
verdict in variables.

### 5. Comparing: `CRMLVerification`

One omc script, `verify.mos`, compares every pair with the functions of `CRMLVerification.mo`
(in `src/test/resources`, next to the Java package, and copied into each case directory). For
each pair it checks that the reference and the result record their signals, reads both
(`readSimulationResult`), converts either if it needs it, and compares them. The comparison
gives `MATCH`, or `DIFFERS` with the first difference:

- **Steps** must take the same values, changing at the same instants within
  1e-4 × max(1, stop time). Changes closer together than that count as one change, so
  zero-width pulses and the before/after samples at an event don't matter.
- A **trajectory** is compared at each of the reference's time points, with the result
  interpolated. The values must agree within 1e-3 of the reference's range. Points at a
  discontinuity are skipped.

`CRMLVerification.mo` is laid out by what each part is for:

| Part | Holds |
|---|---|
| top level | the comparisons `steps` and `trajectory`, and `contains`, which the script uses to check a name |
| `Compat` | conversions of a signal recorded in another representation: `booleanToBoolean4`, `pulsesToCount` |
| `Log` | text: the verdict, and steps and numbers as the messages show them |
| `protected` | how the comparisons work: normalising steps, interpolating, finding discontinuities. omc does not enforce `protected` in scripts, so it marks what is internal rather than hiding it |

*Figure 7. How one output gets its status (`Verifier.result`, from the verdicts of `verify.mos`).*

```mermaid
flowchart TD
    O["output"] --> I{"external?"}
    I -->|yes| INPUT
    I -->|no| NR{"type has a rule?"}
    NR -->|no| NO_RULE
    NR -->|yes| F{"every required generated<br/>signal found in the reference?"}
    F -->|no| NOT_IN_REFERENCE
    F -->|yes| DR{"dropped by<br/>the translation?"}
    DR -->|yes| DROPPED
    DR -->|no| M{"result has every<br/>generated signal?"}
    M -->|no| MISSING
    M -->|yes| C{"equal, as steps or<br/>as a trajectory?"}
    C -->|yes| MATCH
    C -->|no| DIFFERS
```

## Alias files

An alias file covers what no name ties together. One example is a synchronous clock that
Dymola records only as `_Clocks.BaseClock_<n>`. Another is a value that the reference builds
from a block which has the variable's name but not its value. There is one file per
reference, next to it: `X_ref.mat` has `X_ref.aliases`. It has one line per generated signal,
and `#` starts a comment:

```
# generated signal   reference signal                                  encoding
c1.out               _Clocks.BaseClock_0.SubClock_1.activationCount    COUNTER
phi1                 and4_1.y                                          VALUE
```

- Write the generated signal as it appears in the "compared as" column of `summary.txt`.
- The encoding must have the same form as the generated signal's (Figure 6).
- **Write down why the alias is right**, in a comment. Derive it from the reference model's
  connections, not from the compiler's output. An alias that is written to make a test pass
  hides the very bugs these tests exist to find.
- A wrong alias is never a fallback. The test throws an `IllegalArgumentException` that names
  the file and line. That happens for a line that doesn't parse, an unknown encoding, a second
  alias for the same signal, a reference signal that the reference doesn't record, an encoding
  that can't be compared, and an alias for a signal that the compiled model doesn't generate.
- A name that differs only by a member (`x.y` for `x`) still needs an alias. There are no
  rules that guess one.

**Finding a clock's partition.** Use what the result file records about each partition:

- Each `ClockEvent` makes a base clock.
- A partition that holds a block's variables, such as `_Clocks.BaseClock_1.SubClock_1.show_c1.y`,
  is that block's clock. A `show_c` or `showEvent_c` block does **not** identify `c`: it builds
  a second clock from the same input event, in a partition of its own.
- A partition with no named variable is a clock that is only passed on, typically the output.
- Where the structure leaves a choice, the tick times that the `.crml` specifies decide it. If
  neither settles it, say so in the alias file. `BecomesTrue_no_ext_ref.aliases` is a worked
  example.
- The `BaseClock` numbers belong to one result file. If a reference is generated again,
  derive its clock aliases again.

## The engine

### Principle

The engine runs the stages and hands each stage's result to the test through a callback. **It
makes no judgements.** The test reports the result, decides whether it is acceptable, and says
whether to go on. Pass/fail rules therefore live in one place, `MonitorTest`, as plain JUnit.

*Figure 8. The engine and its callbacks.*

```mermaid
flowchart LR
    D["<b>I. Discovery</b><br/>CaseDiscovery"] -->|"TestCase"| T

    subgraph engine["Evaluator.run(case, monitor)"]
        T["translate"] --> C["check"] --> S["simulate"] --> V["<b>III.</b> verify"]
    end

    T -.->|"translated(Translation)"| M
    C -.->|"checked(OmcRun)"| M
    S -.->|"simulated(Simulation)"| M
    V -.->|"verified(VerificationResult)"| M
    M["<b>MonitorTest</b> implements Monitor<br/>emit · assert · go on?"] -.->|"true / false"| engine
```

The `Monitor` contract:

- **Every stage that runs is reported**, whether it succeeded or failed, so the test can
  report failures too.
- **The run goes on only if the monitor returns `true`, the stage succeeded, and the fixtures
  allow the next stage.** These are facts about the inputs, not judgements: after a failed
  stage, or where the fixtures end, the next stage would have nothing to work with.
- **The monitor may throw.** A JUnit assertion or assumption thrown from a callback ends the
  run and propagates out of `Evaluator.run`. The engine never catches `Throwable`.

All of `Evaluator.run` is about fifteen lines, so read it first.

### Stage I: Discovery

`CaseDiscovery.discover(suite[, libraryPath])` lists `testModels/<suite>/*.crml` and makes a
`TestCase` for each model, with the expected locations of its fixtures (Figure 2). It looks
only at the file system and never runs anything. Models with externals come first.
`TestCase.maxLevel()` gives the highest level the fixtures allow, `allows(level)` checks
against it, and `missingFor(level)` says what is missing.

`Level` is an enum declared in verification order. `isAtLeast` and `min` compare levels
through the enum's ordinal.

### Stage II: Evaluation

*Figure 9. Translate, check and simulate.*

```mermaid
sequenceDiagram
    autonumber
    participant T as MonitorTest
    participant E as Evaluator
    participant TR as Translator
    participant FE as CrmlFrontEnd
    participant W as Workspace
    participant O as Omc
    participant X as omc

    T->>E: run(case, this)
    E->>TR: translate(case)
    TR->>FE: run(workspace with library path, source)
    FE-->>TR: model, trace, Modelica, diagnostics
    TR-->>E: Translation
    E->>T: translated(translation)
    T-->>E: go on?
    E->>W: create(case, translation)
    Note over W: working directory: package,<br/>harness and CRML/, reference
    E->>O: check(workspace)
    O->>X: check.mos: load libraries, checkModel
    X-->>O: log
    O-->>E: OmcRun
    E->>T: checked(run)
    T-->>E: go on?
    E->>O: simulate(workspace)
    O->>X: reference.mos: reference end time
    O->>X: simulate.mos: load libraries, simulate
    X-->>O: log, result file
    O-->>E: Simulation
    E->>T: simulated(simulation)
    T-->>E: go on?
    Note over E,T: Stage III
```

- **Translate.** `Translator` loads the case's library path into a fresh `CrmlWorkspace`, then
  runs the translation pipeline (parse, DOM, link, OMCv2) through `CrmlFrontEnd`. A library
  that the model uses but that is missing or doesn't load is reported as a diagnostic of the
  model. The `Translation` is `ok()` if Modelica was produced. Its `dropped` list holds what
  the translation dropped, and the test decides what that means.
- **Check.** `Workspace.create` makes a fresh working directory. `Omc.check` loads, in order,
  the MSL and the `CRML` library (only with a harness, which is built on them),
  `CRMLtoModelica.mo`, and the generated package. It then runs `checkModel` on the simulated
  class.
- **Simulate.** `Omc.simulate` loads everything again, reads the reference's end time if
  there is a reference, and simulates.

### Stage III: Verification

`Verifier.verify(case, translation, simulation)` implements Figure 4 with one omc call:

*Figure 10. Verification.*

```mermaid
sequenceDiagram
    autonumber
    participant E as Evaluator
    participant V as Verifier
    participant AL as Aliases
    participant OB as Observation
    participant CO as Comparison
    participant X as omc

    E->>V: verify(case, translation, simulation)
    V->>AL: load(alias file)
    loop each output (Outputs.of)
        V->>OB: of(output, aliases)
        OB->>OB: Contract.of(output), then aliases.locate per signal
        OB-->>V: checks
    end
    V->>AL: checkAllUsed()
    V->>CO: run(result, reference, tolerance, checks)
    CO->>X: verify.mos: per check, names recorded?<br/>readSimulationResult × 2, CRMLVerification.compare
    X-->>CO: one @@CHECK verdict per check
    loop each output
        V->>V: result(output, its verdicts)
    end
    V-->>E: VerificationResult
```

`Observation` pairs each generated signal (`Binding`: a signal with its encoding) with its
counterpart in the reference. `VerificationResult` holds one `OutputResult` per output, plus
the omc run, for the report.

### Packages

*Figure 11. Packages, and who uses whom. Each stage uses only the stages before it.*

```mermaid
flowchart TB
    subgraph tests["verification — the JUnit tests"]
        MT["MonitorTest"]
        SU["VerificationETL · VerificationFORML ·<br/>VerificationSpecDoc · LiftCheckModelTest"]
        SU -->|extends| MT
    end

    subgraph eng["engine"]
        EV["Evaluator · Monitor"]
    end

    subgraph i["engine.discovery — I"]
        DI["CaseDiscovery · TestCase · Level"]
    end

    subgraph ii["engine.evaluation — II"]
        EVA["Translator · Translation<br/>Workspace · Omc · OmcRun · Simulation"]
    end

    subgraph iii["engine.verification — III"]
        VE["Verifier · Outputs · Observation<br/>Contract · Comparison<br/>OutputResult · VerificationResult"]
        subgraph ref["reference"]
            RE["Aliases"]
        end
        subgraph sig["signal"]
            SI["Encoding · Binding"]
        end
        VE --> RE --> SI
        VE --> SI
    end

    FE["CrmlFrontEnd<br/>(compiler under test)"]
    OMC[["omc"]]
    FS[("test-resources<br/>testModels · verificationModels · refResults")]

    MT --> EV
    SU --> DI --> FS
    EV --> ii --> FE
    ii --> OMC
    EV --> iii --> ii
    iii --> i
    ii --> i
```

All packages are under `org.openmodelica.crml.compiler.crmlcv2.verification`, in
`submodules/compiler/src/test/java`. The report wrappers, including `OutputsWrapper`, and
`CrmlFrontEnd` are in `org.openmodelica.crml.compiler.util`. Tests of the engine itself are
`DiscoveryTest` and `ComparisonTest`, which needs omc and so runs with `verificationTest`.

## Extending it

| To... | Do this |
|---|---|
| **Add a test model** | Put `<Name>.crml` (or `<Name>_no_ext.crml`) in the suite's `testModels` folder. Add a harness and a reference to take it further (Figure 2). |
| **Add a suite** | Subclass `MonitorTest` as `Verification<Suite>`. Implement `level()` (null means as far as the fixtures allow) and a static `cases()` that returns `CaseDiscovery.discover("<suite>")`. If its models use libraries, use `discover(suite, Collections.singletonList(CaseDiscovery.LIBRARIES))`. See `VerificationETL`. |
| **Change when a case passes** | Override a callback of `MonitorTest` in the suite. |
| **Map a reference name** | Add an alias to the reference's alias file (see [Alias files](#alias-files)). |
| **Support a new representation** | Add an `Encoding` of an existing form, a conversion function to `CRMLVerification.Compat`, and its case to `Comparison.converted`. That is one new conversion, not one new comparison for each pair of representations. |
| **Follow a change to the compiler's generated names or records** | Update `Contract`. Until you do, the verification suites will report `MISSING`, and that is on purpose. |
| **Compare Periods (plural)** | Give the type a kind in `Outputs`, an entry in `Contract`, and aliases for the references. |

## Design decisions

- **The engine makes no judgements.** There are no strictness modes, plans, or verdict enums.
  The only reasons the engine stops on its own are facts about the inputs. A different policy
  is an override in the test.
- **Results are immutable and complete.** Each stage's result carries everything the report
  needs: the generated Modelica, the diagnostics, and every omc script and log. Nothing is
  collected afterwards.
- **One test instance per case.** JUnit's default `PER_METHOD` lifecycle also applies to each
  invocation of a parameterized test, so the state of one case lives in plain fields of
  `MonitorTest`.
- **Separate omc processes for check and simulate**, so that a suite can stop after check.
  This costs one more library load for each simulated case: about 0.1 s without the MSL and
  2.3 s with it, which only harness cases load. That adds up to about a minute on a full run.
  If it ever matters, the engine can run check and simulate as one script without changing
  the callbacks.
- **Comparison happens in omc, not Java.** The signals stay in omc: printing every point
  for Java to compare was the slowest part of a case. The script runs on its own in the case
  directory, so a comparison can be repeated and inspected there, next to the result files.
  Java only names the signals and reads one verdict per signal.
- **Nothing is searched.** A generated name that doesn't match `Contract` is a compiler
  error, not something to look for under another name. The reference's counterpart is the
  name its alias gives, or the same name (Figure 5); no rule guesses one, so every mapping
  is written down with its reason.
- **A case with a reference is always simulated over the reference's interval**, even when
  the suite stops at `simulate`.
