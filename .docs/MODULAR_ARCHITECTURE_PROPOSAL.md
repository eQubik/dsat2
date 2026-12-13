# DSAT – Proposal: Core + Plug-ins ("constructable" framework)

**Date:** November 29, 2026
**Decisions recorded:** December 1–2, 2026 (section 8: what is decided and what is open; section 10: discussion history)
**Based on:** `PROJECT_OVERVIEW.md` and the source at `4b27d48` (read, not built or executed)
**Related:** `PARALLEL_EXECUTION_PROPOSAL.md` (shares the context/state work in step 4)

---

## 1. Goal

A small **core** that knows how to run a scenario, and **plug-ins** that supply everything
technology- or format-specific:

| Plug-in kind | Examples | Today lives in |
|---|---|---|
| Executors | Selenium, RestAssured, later Playwright/Appium | `executors/`, `executions/` |
| Actions | UI actions, API actions, assertions | `behavior/selenium`, `behavior/restassured` |
| Element sources (adapters) | CSV, SQLite | `adapters/csv`, `adapters/sql` |
| Scenario inputs | JSON (today), YAML, CSV, feature files | `JSONParser` + `SuiteActionPerform` |
| Reports | JSON (today), HTML, Allure | `JSONParser.convertSuite` |

**Test of success:** `dsat-core` compiles with no Selenium, RestAssured or sqlite-jdbc on
its classpath, and adding a new action, executor, adapter or input format requires
**zero edits** to core. (CSV element loading is part of core – decision 8.1.)

---

## 2. Where the core is welded to plug-in code today

These are the exact places that must change. Everything else can be moved as-is.

| # | Location | Coupling |
|---|---|---|
| C1 | `ElementActionPerform.getActionClass / getActionInstance` | `instanceof SeleniumBrowser / RestAssuredSetup`, `Class.forName("…behavior.selenium." + name)`, two hard-coded constructor shapes, creates `AWebElement` |
| C2 | `ElementActionPerform.setHTTPMarkerOnDemand` | REST-specific "append related id to URL" logic inside the engine |
| C3 | `StepActionPerform.preConfigElements` | Substitution rules keyed by numeric action codes (2, 7, 19, 20 …) |
| C4 | `StaticVariables.action(int)` | Central code → class-name table that every new action must edit |
| C5 | `StaticVariables` (`ids`, `sharedData`, `tabs`, `isConfigured`, `driverContent`, `connectionContent`) | Global state plus imports of `WebDriver` and `ValidatableResponse` in a core service |
| C6 | `ScenarioActionPerform.postJobs` | `instanceof SeleniumBrowser` → `driver.quit()` |
| C7 | `ExecutionProvider`, `ExecutorProvider`, `StaticVariables.executors` | `instanceof Selenium / RestAssured`, `Class.forName("…executors." + name)` |
| C8 | `DSAT.provideExecutor`, `SuiteActionPerform.seleniumRemote/seleniumLocal/restassured` | Three fixed executor keys; "first of each kind" selection |
| C9 | `Environment.Executor` | One class holding the union of every executor's fields (`driver`, `chromium`, `base_url`, `highlight` …) |
| C10 | `AdapterConfigProvider`, `AdapterProvider` | `if csv … else if db …`, `instanceof MapCSVElements` |
| C11 | `MapCSVElements`, `MapSQLiteElements` | Call `StaticVariables.action(int)` – adapters know the action table |
| C12 | `SuiteActionPerform.scenarios`, `Launcher` | Input is always "a path to one JSON file = one scenario" |
| C13 | `DSAT.getSuiteResult` | Report format and destination fixed |

Note: `Executor` and `Execution` are both empty marker interfaces. That is why every consumer
has to downcast – the interfaces carry no behaviour. Giving them behaviour is most of the fix.

---

## 3. Target structure

### 3.1 Modules

```
dsat-parent (pom)
├── dsat-bom                  Version alignment for every artifact below (decision 9.1).
├── dsat-api                  SPI interfaces + canonical models. No executor technology.
│                             Its test-jar holds the action test helper (decision 9.5e).
├── dsat-core                 Engine, `Dsat` builder (3.4), built-in JSON input, CSV elements,
│                             JSON report. Depends on dsat-api (+ Jackson, commons-csv).
├── dsat-processor            Annotation processor: `@DsatAction` -> `META-INF/services/...Action` (8.7).
├── dsat-cli                  Thin main on top of the builder; `dsat plugin add|list|remove`.
├── dsat-dist                 Standard bundle: core + cli + Selenium + RestAssured + SQLite as one fat jar.
└── plugins/
    ├── dsat-executor-selenium      executor + UI actions
    ├── dsat-executor-restassured   executor + API actions
    ├── dsat-elements-sqlite
    ├── dsat-input-yaml / -feature / -csv      (later)
    └── dsat-report-html / -allure             (later)
```

Plug-ins depend on `dsat-api` only, never on `dsat-core`. An executor and its built-in
actions ship in the same module for now (actions need the executor's session type). Third
parties and users do not need to wait for a split: a single action is an `Action` service
(decision 8.8) in their own project, built against `dsat-api` and the executor plug-in.

### 3.2 What stays in core ("most basic functions")

- Canonical models (scenario, step, element, results)
- Plug-in discovery and registries
- The pipeline: load inputs → resolve elements → validate → run → report
- Generic variable substitution
- Scenario/suite context (data shared between actions)
- Skip-after-failure semantics, status roll-up, exit code
- Built-ins: **JSON scenario input**, **CSV element source** and **JSON report**
  (decision 8.1: core alone must be usable; all three are registered through the same SPI
  as plug-ins, so they can be replaced like any other)

Everything else is a plug-in, including SQLite elements. Core alone still cannot execute an
action – at least one executor plug-in is always needed.

### 3.3 Discovery

`java.util.ServiceLoader` over two kinds of service:

- **`DsatPlugin`** – a bundle that can contribute several things (Selenium registers an
  executor and its actions);
- **`Action`** – a single action class annotated with `@DsatAction` (decisions 8.7, 8.8;
  details in 4.2 and 10.4).

```java
public interface DsatPlugin {
    String id();                         // "selenium"
    void register(PluginRegistry registry);
}

public interface PluginRegistry {
    void executor(ExecutorPlugin executor);
    void actions(ActionProvider provider);        // bundles with many actions (see 4.2)
    void elementSource(ElementSourcePlugin source);
    void scenarioSource(ScenarioSourcePlugin source);
    void reporter(ReporterPlugin reporter);
}
```

Duplicate plug-in ids fail at start-up with both jar names in the message; so does a
duplicate action `(executor, name)` from any two sources (decision 9.5a). Everything the
builder registers programmatically (3.4) goes through the same registries.

Delivery follows decision 9.1: plug-ins on the classpath as Maven dependencies (priority 1,
also inside the `dsat-dist` bundle, priority 2), and the `plugins/` directory (priority 3),
loaded by one shared parent-first `URLClassLoader`.

⚠️ The `dsat-dist` fat jar is built with `maven-shade-plugin` and a `ServicesResourceTransformer`.
Every plug-in carries `META-INF/services/…DsatPlugin` and/or `…Action` files with the same
names, and these must be **merged**, not overwritten. Verify this on the first two-plug-in
build (step 8).

### 3.4 Programmatic entry point: `Dsat.builder()` (decision 8.9)

The builder lives in core and is the single entry point: the CLI main is this builder fed
from command-line arguments, and tests and embedding use it directly.

Typical Maven project – plug-ins are on the classpath and found by `ServiceLoader`:

```java
RunResult result = Dsat.builder()
        .env("dsat/env.json")
        .scenarios("dsat/scenarios/")      // format chosen by extension / scenario source plug-in
        .run();
System.exit(result.exitCode());            // or assert on result in JUnit
```

Fully programmatic (isolation tests):

```java
Dsat dsat = Dsat.builder()
        .discovery(false)                  // ignore ServiceLoader, register everything explicitly
        .plugin(new SeleniumPlugin())      // a DsatPlugin bundle: executor + its actions
        .action(MyCustomClick.class)       // metadata read from @DsatAction
        .action("selenium", "Stub", ctx -> ActionResult.success())  // lambda needs explicit identity
        .env(Path.of("env.json"))
        .scenario(definition)              // canonical model from 5.2, no files needed
        .build();                          // discovers, resolves, validates; nothing opens yet
RunResult result = dsat.run();
```

Rules:

- **Discovery is on by default** (8.7). With it on, `.plugin(...)` is normally unnecessary.
  The same class arriving twice (discovered and registered) collapses silently; a different
  class with the same `(executor, name)` fails (9.5a).
- **`discovery(false)`** means nothing is found automatically. Every action must be
  registered explicitly: a plug-in brings its own actions (`.plugin(...)`), the user's own
  need `.action(Class)` each (or `.actions(A.class, B.class)`). An unregistered action fails
  at `build()` with the 9.5f message. For most tests it is simpler to leave discovery on and
  add only the action under test.
- **`action(Class)` or a supplier, not an instance.** `ServiceLoader` creates a fresh
  instance per use, so actions stay stateless and safe for parallel execution. A class
  without `@DsatAction` is an error; a lambda is registered with an explicit executor and
  name.
- **`run()` returns `RunResult`** (status, scenario results, exit code) and never calls
  `System.exit`; the CLI exits with `result.exitCode()`.
- **`build()` validates** (8.3 executor names, 9.5f unknown actions, 8.4 duplicate inline
  names); `build()` without `run()` is a dry run.
- **Other methods:** `.pluginDir(Path)` (the 9.1 folder, shared parent-first loader),
  `.listener(RunListener)` for reports in tests, `.classLoader(ClassLoader)` for embedding
  (the loader is passed to `ServiceLoader` explicitly, not through the thread context).

---

## 4. Bridging contracts

### 4.1 Executors (merges today's `Executor` + `Execution`)

```java
public interface ExecutorPlugin {
    String type();                                        // "selenium", "restassured"
    ExecutorSession open(ExecutorConfig config, ScenarioContext context);
}

public interface ExecutorSession extends AutoCloseable {
    String type();
    default Map<String, String> snapshot() { return Map.of(); }  // title/url, etc. for results
    @Override void close();                                // replaces postJobs()
}

public interface ExecutorConfig {
    String name();                 // key in env.json, e.g. "selenium" or "chrome-grid"
    String type();
    <T> T as(Class<T> configClass);   // plug-in binds the raw JSON to its own class
}
```

Effects:

- **C9** – core keeps each `executor` entry as raw JSON. The Selenium plug-in binds it to its
  own class; the unused typed classes in `framework/environments` (`SeleniumLocalConfig`,
  `SeleniumRemoteConfig`, `RestAssuredConfig`) are the right starting point and move into
  the plug-ins. Local vs remote becomes an internal decision of the Selenium plug-in.
- **C8** – a scenario selects an executor by its **env.json key**
  (`"executor": {"name": "chrome-grid"}`), and only that (decision 8.3). There is no
  fallback to `type` + `remote`. This removes the three fixed keys and allows several
  executors of one type. An unknown name fails validation with the list of defined keys.
- **C6** – core calls `session.close()` in a `finally`; `quit_driver` is evaluated inside the
  Selenium plug-in. This also fixes B3's "browser left open".
- **B7** disappears: highlight/sleep are read from the config the session was opened with.

### 4.2 Actions

```java
// Single action: a public class with a public no-arg constructor, annotated and registered
// as an `Action` service. Core reads the annotation without instantiating the class.
@Retention(RUNTIME) @Target(TYPE)
public @interface DsatAction {
    String executor();                       // executor TYPE, e.g. "selenium"
    String name();                           // e.g. "VerifyText"
}

public interface Action {
    ActionResult execute(ActionContext context);
}

public interface ActionContext {
    Element element();                       // already substituted copy, incl. attributes
    <S extends ExecutorSession> S session(Class<S> type);
    ScenarioContext scenario();              // shared data, see 4.3
    Map<String, String> variables();
    ExecutionInfo info();                    // scenario, step, element and executor names
    <T> Optional<T> service(Class<T> type);  // extension point: logger, clock, artifact store, ...
}

public interface ActionResult {
    static ActionResult success() { … }
    static ActionResult failed(String message) { … }
    Status status();
    String message();
    Map<String, String> details();           // e.g. exception, actual/expected values
    List<Attachment> attachments();          // reserved: screenshots, response bodies
}

// Bundles only (decision 8.8): an executor plug-in that registers many actions by name and
// needs the `prepare` hook. Registered through `PluginRegistry.actions(...)` (3.3).
public interface ActionProvider {
    String executorType();                              // which sessions these actions need
    Map<String, Supplier<Action>> actions();            // "ClickElement" -> ClickElement::new
    default Element prepare(Element element, ActionContext context) { return element; }
}
```

`Element` stays the existing model class with two changes: `actionType` is the raw name
string, and it gains `Map<String, String> attributes` with `Optional<String> attribute(String name)`
(decision 9.5c, see 4.4).

**Registration (decisions 8.7 and 8.8).** A single action is a class implementing `Action`
and annotated `@DsatAction(executor = "selenium", name = "VerifyText")`; it is discovered as
an `Action` service and needs no provider class. An annotated action has no `prepare` step.
`ActionProvider` remains only for executor bundles that register many actions and need
`prepare`; the built-in Selenium and REST actions use it in step 2. The builder registers
actions as a class or supplier (3.4), equivalent to a service entry.

**Contract for action authors (decisions 9.5a–9.5f).**

- **No override.** `(executor, name)` is unique across built-in, plug-in and user actions.
  A duplicate stops start-up and names both sources (9.5a).
- **Room to grow (9.5b).** `dsat-api` stays `0.x`. Interfaces gain capabilities through
  default methods and through `context.service(Type.class)`, so a future screenshot store,
  logger or metrics service does not change any signature an author already uses.
  `ActionResult.details()` and `attachments()` exist from the start so reports can show more
  later. `@DsatAction` may later get optional members (`description`, declared attributes
  for validation and documentation); core reads only `executor` and `name` at first.
- **Attributes (9.5c).** `Element.attribute("name")` returns `Optional<String>`. Values are
  strings, substituted like `value` and `marker` (4.3). Known fields (`marker`, `value`, `code`)
  stay first-class; attributes are for anything plug-in-specific.
- **Failures (9.5d).** Return `ActionResult.failed(message)` or throw: core turns an
  exception into the same Failed result and records it in `details()`.
- **Testing (9.5e).** An action is a plain class: a test creates an `ActionContext` with a
  fake session and an element and calls `execute`; the builder (3.4) runs it through core.
- **Errors (9.5f).** Resolution is checked before any executor opens; messages list known
  actions and point to another executor when the name exists there.

**Resolution rules.**

- **Identity.** Actions are identified by **name**, qualified by executor type when needed:
  `ClickElement` or `selenium:ClickElement`. The `action_type` column holds a name.
- **C4 / C11 / B1.** Numeric codes are dropped entirely (decision 8.2): no code table in
  core, no aliases in plug-ins. B1 disappears with them. A numeric `action_type` is a
  validation error naming the element id, so existing CSV/SQLite rows need a one-time
  conversion to names (the "Action Codes" table in `PROJECT_OVERVIEW.md` is the mapping).
  Adapters store the raw `action_type` string; core resolves it.
- **C1.** `ElementActionPerform` becomes: look up `(session.type(), actionName)` in the
  registry → `prepare` → `execute`. No reflection, no `instanceof`. An action that exists
  only for another executor type is reported as such at validation time, before any browser
  opens.
- **C2 / C3.** Special pre-configuration moves behind `prepare`. "Append the related id to
  the URL" lives in the REST plug-in; `AWebElement` lives in the Selenium plug-in.
- Codes 7 and 12 (`GetSimpleText` / `ClickElement` "with marker substitution") stop being
  separate actions once substitution is generic (4.3); rows using them are converted to
  `GetSimpleText` / `ClickElement`.

**Bridge so existing actions need no rewrite now.** Inside each plug-in, one adapter wraps
the current classes:

```java
// in dsat-executor-selenium – temporary
Supplier<Action> legacy(Class<? extends TakeAction> type) {
    return () -> ctx -> {
        SeleniumBrowser browser = ctx.session(SeleniumBrowser.class);
        return type.getDeclaredConstructor(Execution.class, Element.class, AWebElement.class)
                   .newInstance(browser, ctx.element(), new AWebElement(browser.config()))
                   .takeAction();
    };
}
```

The 19 Selenium and 5 REST classes move package and keep their code. Reflection survives
only inside this adapter and is removed action by action when you rework them.

### 4.3 Context and substitution (prerequisite for both of the above)

`StaticVariables` cannot move to any module as it stands: it is engine state that imports
Selenium and RestAssured types (**C5**).

```java
public interface ScenarioContext {
    void put(String key, Object value);          // replaces ids / sharedData / tabs
    <T> Optional<T> get(String key, Class<T> type);
    SuiteContext suite();                         // explicit cross-scenario sharing
}
```

- `ids`, `sharedData` → `context.put("element.<id>.id", …)`, `…​.value`
- `tabs` → Selenium session field
- `isConfigured` → gone (elements are copied, not mutated)
- `driverContent` / `connectionContent` → `ExecutorSession.snapshot()` / REST plug-in
- `uuidGeneration` → `UUID.randomUUID()` in core (B13)

**Generic substitution in core**, applied to `marker`, `value`, `code` and extra attributes
of a **copy** of the element before `prepare`:

| Syntax | Meaning |
|---|---|
| `$NAME` | Step variable (today's syntax, kept) |
| `${env:NAME}` | Environment variable (secrets) |
| `${ref:10.id}` | Output stored by element 10 |

A placeholder that cannot be resolved is a validation error naming scenario/step/element
(B5). (Done in `ScenarioPlanner`, see R7 in the progress file: `${env:}` that is not set and
`${ref:}` to an element that does not run earlier; the `<field>` of a `${ref:}` is only known at run time.) One behaviour needs care: today codes 2/8/13/25 treat `value` as a variable *name*
only if that variable exists, otherwise as a literal. Generic replacement gives the same
result for these cases, but the characterisation tests in step 0 should pin it.

### 4.4 Element sources (adapters)

```java
public interface ElementSourcePlugin {
    String type();                                   // "csv", "db"
    ElementSource open(SourceConfig config);         // raw "adapter" JSON, bound by plug-in
}

public interface ElementSource extends AutoCloseable {
    List<Element> load();                            // or a filtered variant later
}
```

The source only reads rows. Indexing by `(scenario, step, name)`, the unmatched-name error
(B4) and action resolution are done once in core, so `AdapterCSV`/`AdapterSQL`,
`CSVElementsPerStep`/`SQLElementsPerStep` and `AdapterMethods` collapse into one core class.
`Element.actionType` becomes the raw string; `Element.attributes` (`Map<String, String>`,
decision 9.5c) lets a source carry plug-in-specific values (e.g. `expected` status) without
changing the model. In CSV they come from an optional trailing `attributes` column
(`key=value;key2=value2`).

### 4.5 Reports

```java
public interface ReporterPlugin {
    String type();
    RunListener create(ReportConfig config);
}

public interface RunListener {                // all methods default no-op
    void suiteStarted(SuiteInfo suite);
    void scenarioFinished(ScenarioResult result);
    void actionFinished(ActionResult result, Element element);
    void suiteFinished(SuiteResult result);
}
```

Listener rather than "convert the final object" so that live output, screenshots on failure
and Allure fit later without another SPI change. The current JSON file is the built-in
`json` reporter.

---

## 5. Scenario input structure

### 5.1 Two questions that are mixed today

1. **Where do scenarios come from, and in what format?** (JSON file, YAML, CSV, feature file)
2. **Where do the element definitions come from?** (CSV/SQLite adapter)

Today (1) is fixed to JSON and always depends on (2). A feature file or YAML file may want
to describe the action inline with no element table at all. The canonical model must
allow both.

### 5.2 Canonical model (the only thing core executes)

```java
record SuiteDefinition(String name, List<ScenarioDefinition> scenarios) {}

record ScenarioDefinition(
        String name,
        String description,
        ExecutorRef executor,              // env.json key only (decision 8.3)
        List<InlineElement> elements,      // optional scenario-level definitions (decision 8.4)
        List<StepDefinition> steps,
        Map<String, String> variables,     // scenario-level defaults, optional
        List<String> dependsOn,            // see PARALLEL_EXECUTION_PROPOSAL
        Set<String> tags,
        SourceInfo origin) {}              // file + line, for error messages

record StepDefinition(String name, List<StepItem> items, Map<String, String> variables) {}

sealed interface StepItem permits ElementRef, InlineElement {}
record ElementRef(String name) implements StepItem {}            // today's "elements": ["x"]
record InlineElement(Element element) implements StepItem {}     // defined in the input itself
```

After resolution every `StepItem` is an `Element`, and core runs
`ExecutableScenario → ExecutableStep → List<Element>`. The engine never sees the input format.

**Inline has priority over storage (decision 8.4).** An `InlineElement` is used as written
and the element source is not consulted for it, even if the source holds an element with the
same scenario, step and name. A scenario made only of inline elements needs no element
source at all, so the `adapter` section of env.json becomes optional.

**Scenario-local dictionary (decision 8.4).** Every named inline element of a scenario –
whether written in a step or in the optional scenario-level `elements` list – is registered
in that scenario's dictionary and can be referenced by name from any step of the same
scenario. An `ElementRef` is resolved in this order: (1) the scenario's dictionary,
(2) storage, by scenario, step and name. Rules:

- A name defined inline twice in one scenario is a validation error (it would be ambiguous);
  definition order does not matter, because the whole scenario is resolved before it runs.
- A dictionary entry replaces a stored element as a whole, and for any step of the scenario
  that references the name, not only the step where it was written.
- The dictionary is local: another scenario cannot see it. Each use is a separate copy, so
  substitution (4.3) is done with the variables of the step that uses it; its output keys
  are overwritten by each later run of the same element.

### 5.3 SPI

```java
public interface ScenarioSourcePlugin {
    String type();                                   // "json", "yaml", "feature", "csv"
    boolean supports(InputRef input);                // by extension or explicit type
    List<ScenarioDefinition> load(InputRef input);   // one input may yield many scenarios
}

record InputRef(String type, String location, Map<String, String> options) {}
```

- One input → **many** scenarios (a feature file, a CSV of scenarios, a directory).
- Selection: explicit prefix wins (`yaml:suite.yml`), otherwise first plug-in whose
  `supports` accepts the extension; ambiguity is an error.
- CLI stays compatible: `dsat env.json sc1.json sc2.json` – `.json` is handled by the
  built-in JSON source. An optional `"inputs": [...]` section in env.json can come later.

### 5.4 Pipeline

```
InputRef[] ──load──▶ ScenarioDefinition[]        (ScenarioSourcePlugin, per format)
           ──resolve──▶ ElementRef → Element     (core, using ElementSource; inline untouched)
           ──bind──▶ action name/code → Action, executor name → ExecutorPlugin
           ──validate──▶ all errors collected and reported together, nothing started yet
           ──plan──▶ order / dependency groups   (hook for parallel execution)
           ──run──▶ results ──▶ RunListeners
```

Validation before execution is the main user-visible gain: unknown action, missing element,
unresolved variable, unknown executor and action/executor mismatch are all reported
up front with file and line, instead of aborting mid-suite (B3, B4, B5).

### 5.5 How formats map

| Format | Scenario | Step | Items |
|---|---|---|---|
| JSON (today) | file | `steps[]` | `ElementRef` per name |
| YAML | document or list entry | `steps[]` | `ElementRef` or inline map |
| CSV | rows grouped by `scenario` | grouped by `step` | inline (row = element) or ref |
| Feature | `Scenario:` | each Given/When/Then line, or one step per scenario | `ElementRef` by phrase → element-name mapping, `Examples` → variables |

The feature mapping is a plug-in design question to settle when that plug-in is built; the
canonical model above does not constrain it.

---

## 6. Nearest steps

Ordered so that each step compiles, runs today's scenarios unchanged, and can be merged on
its own. **Interfaces are introduced inside the current single module first; the Maven
split comes last** – it is mechanical once the imports are clean, and painful before.

| # | Step | Removes | Done when |
|---|---|---|---|
| 0 | **Safety net.** Commit a small example (env + scenario + elements) under a non-ignored path. Characterisation tests for CSV loading, element-per-step filtering and the current substitution rules. | – | `mvn test` runs something on a fresh clone |
| 1 | **`api` package.** Add the interfaces from section 4 (including the action contract in 4.2: `Action`, `@DsatAction`, `ActionContext`, `ActionResult`, `Element.attributes`) and `DsatPlugin`/`PluginRegistry` under `com.equbik.dsat.api` (decisions 8.5, 9.5). No behaviour change. | – | Compiles; nothing uses it yet |
| 2 | **Action registry + legacy bridge.** Two in-module providers (`SeleniumActions`, `RestActions`) wrapping existing classes (4.2). `ElementActionPerform` uses the registry. Adapters keep the raw `action_type`; delete `StaticVariables.action`; convert the sample data from numbers to names. | C1, C4, C11, B1 | No `Class.forName`/`instanceof` in `ElementActionPerform` |
| 3 | **Executor SPI.** `SeleniumBrowser`/`RestAssuredSetup` implement `ExecutorSession`; merge `Selenium`/`RestAssured` executors into `ExecutorPlugin`s; raw executor config; lookup by env key only (no `type` + `remote` fallback); `close()` in `finally`. | C6, C7, C8, C9, B3 (cleanup), B7 | `Environment.Executor` has only `type` + raw node |
| 4 | **Context + generic substitution.** `ScenarioContext` replaces `StaticVariables` state; substitution on element copies; REST url/token logic moves to `RestActions.prepare`. Coordinate with the parallel-execution proposal – same work. | C2, C3, C5 | `StepActionPerform` contains no action codes; `StaticVariables` deleted or stateless |
| 5 | **Element source SPI.** CSV (built into core, with the optional `attributes` column – decision 9.5c) and SQLite (plug-in) become `ElementSourcePlugin`s; single core indexer; fail on unmatched names. | C10, B4 | No `if csv / else if db` in core |
| 6 | **Canonical input + scenario source SPI.** Models from 5.2 (including the scenario-local element dictionary, decision 8.4), JSON as the first `ScenarioSourcePlugin`, resolve/bind/validate pipeline, `Launcher` usage message. Also the `Dsat` builder and `RunResult` (3.4, decision 8.9); the CLI becomes a thin main on top of it. | C12, B5, B10, B11 | A second scenario format can be added without touching core (prove with a throw-away YAML or CSV source in tests) |
| 7 | **Reporter SPI.** `RunListener`, built-in JSON reporter, status roll-up, non-zero exit code. | C13 | Report written even when a scenario throws |
| 8 | **Maven split and standard bundle** (decision 9.1, priorities 1 and 2). Parent pom, `dsat-bom`, `dsat-api`, `dsat-core`, `dsat-cli` (arguments, non-zero exit code), three plug-in modules (Selenium, RestAssured, SQLite) under `com.equbik.dsat.*`; `ServiceLoader`; `dsat-dist` fat jar (shade with services merge, check that all service files survive); release pipeline. Add a build rule (ArchUnit test or Maven Enforcer banned dependencies) that core has no Selenium/RestAssured/SQLite. `com.equbik.experiments` is not migrated (decision 8.6). | – | Section 1 "test of success" passes |
| 9 | **External `plugins/` directory** (decision 9.1, priority 3). Plug-in loader, parent-first shared classloader, API version check, duplicate-name error, start-up listing (details in 9.1). | – | A jar dropped in the folder adds an action without rebuilding |

Steps 2 and 3 deliver the action/executor bridging you asked for; step 6 delivers the input
structure. Steps 2–5 are independent enough to reorder, but 4 is easier after 2 and 3.

**Suggested first pull request:** steps 0–2. It is the smallest change that proves the
plug-in mechanism on real code and fixes B1 as a side effect.

### Relation to Phase 0 in the overview

Most Phase 0 items are absorbed rather than competing: B1 (step 2), B3/B7 (step 3), B5
(steps 4/6), B4 (step 5), B10/B11 (step 6), B13 (step 4). Still separate and worth doing in
the plug-ins when you rework actions: B2, B6, B8, B9, B12, B14 and assertion actions.

---

## 7. Risks

| Risk | Mitigation |
|---|---|
| Refactoring with no tests | Step 0 first; keep each step behaviour-preserving |
| Existing CSV/DB data uses numeric codes, which stop working (decision 8.2) | One-time conversion to names in step 2; a numeric `action_type` fails validation with the element id and the name to use |
| Existing scenarios use `executor.remote` and may rely on picking by type (decision 8.3) | Hard break by design. Scenarios use the env key; the Selenium plug-in's own config says local or remote. Validation names the unknown executor and lists the defined ones |
| Substitution semantics change subtly | Characterisation tests; keep `$NAME` syntax |
| SPI designed before a second implementation exists | Keep `dsat-api` at `0.x` and expect one breaking revision after the first new executor or input format |
| Over-splitting modules | Executor + its actions stay in one module until there is a real need |
| Service files lost in the fat jar | Explicit check in step 8 |

---

## 8. Decisions

Status as of December 2, 2026. Items 8.1–8.6 keep the numbers of the original list; 8.7–8.9
were added on December 2 (history in section 10). Item 9.1 and items 9.5a–9.5f keep their numbers from the
section 9 example they came from. **All items are decided; nothing is open.**

Backward compatibility is not a goal: the flow is being rewritten on the existing basic
principles, so old scenario and element formats are not supported where they conflict with
the new design (8.2, 8.3).

### Decided

| # | Topic | Decision | What it changes in this document |
|---|---|---|---|
| 8.1 | What ships in core | **CSV element source is part of core**, together with JSON input and JSON report, so core is usable on its own (plus one executor plug-in). | No `dsat-elements-csv` module; commons-csv is a core dependency; SQLite stays a plug-in (3.1, 3.2, steps 5 and 8). |
| 8.2 | Action identity | **Names only.** Numeric codes and their ranges are history; no aliases. | `legacyCodes()` removed from the SPI; B1 disappears; existing CSV/SQLite rows need a one-time conversion to names (4.2, step 2, section 7). |
| 8.3 | Executor selection | **By env.json key only.** A scenario names an executor entry (`"executor": {"name": "chrome-grid"}`). The old `type` + `remote` selection is **not supported** – no fallback, no compatibility shim. Whether an executor is local or remote is the Selenium plug-in's own config. | 4.1 (C8), `ExecutorRef` in 5.2 holds only the name, step 3 and section 7. B7 disappears; the fixed keys `selenium.local` / `selenium.remote` / `restassured` are removed. |
| 8.4 | Inline elements | **Allowed. Inline elements have priority over storage**, and an inline element is **reusable by name within its scenario** (scenario-local dictionary, searched before storage). | Priority and dictionary rules in 5.2; the `adapter` section of env.json becomes optional; example in 9.7. |
| 8.5 | Package naming | **`com.equbik.dsat.*`** for the new modules. | API package is `com.equbik.dsat.api` (step 1, step 8, 9.5). |
| 8.6 | `com.equbik.experiments` | **Skipped for now.** Not migrated, not reused, left where it is. | Out of scope for steps 0–9. The `dependsOn` field in 5.2 stays in the model but nothing acts on it until the parallel-execution proposal is taken up. The typed configs in `framework/environments` are not part of `experiments` and are still used in step 3. |
| 8.7 | Action registration mechanism | **`java.util.ServiceLoader` is the foundation contract and is fixed from the start.** Convenience layers sit on top and the user chooses per project: an annotation processor that generates the service file (planned, can ship after the first release), and programmatic registration `Dsat.builder().action(...)` (wanted early, for tests). Runtime classpath scanning is not planned. | 3.3 and 4.2 (single actions are registered as an `Action` service; bundles use `DsatPlugin`). Details and the META-INF rules are in 10.4. |
| 8.8 | Action annotation and service split | **Agreed (December 2).** `@DsatAction(executor, name)` is the metadata core reads from `ServiceLoader.Provider.type()` without instantiating the class. `Action` (a single action) stays a separate service from `DsatPlugin` (bundles: executors, reporters, element and scenario sources). | Step 1 defines `Action`, `@DsatAction` and `DsatPlugin` under `com.equbik.dsat.api`. `ActionProvider` stays only for executor bundles (see 4.2). 9.5 was rewritten on this basis. |
| 9.1 | How a user gets the framework | **Accepted (December 2), in priority order:** (1) **Maven artifacts** – core and plug-ins as separate artifacts under one `dsat-bom`; (2) **standard bundle** – a prebuilt fat jar (core + CLI + Selenium + RestAssured; SQLite was added in step 9); (3) **`plugins/` folder** – extra plug-in jars next to the bundle, loaded by core. **Later stages:** (4) installer CLI (`dsat plugin add …`), (5) Docker images. Repository: one multi-module repository first; split plug-ins out around 1.0. Plug-in jars are loaded by one shared parent-first classloader. | Step 8 delivers priorities 1 and 2; step 9 is no longer optional and delivers priority 3 (see steps 8 and 9 and 9.1). Options 4 and 5 build on 2 and 3 and are not scheduled. |
| 9.5a | User action vs built-in | **No override.** A user action can never replace a built-in one. | A duplicate `(executor, name)` from any two sources – built-in, plug-in or user jar – fails start-up and names both sources. Qualified names (`selenium:Name`) only separate different executors. |
| 9.5b | Foundation for future extensions | **Yes.** The action API is built to grow without breaking authors: new capabilities arrive as services (`context.service(...)`) and default methods, never as changed signatures; `ActionResult` reserves details and attachments; `@DsatAction` reserves optional members. | 4.2 "Contract for action authors"; step 1. |
| 9.5c | Free-form extra parameters | **Yes**, as `Element.attributes` (`Map<String, String>`), already planned in 4.4. Does not conflict with 8.1–8.8: element sources carry them, inline elements declare them, generic substitution applies to their values (4.3), and an inline element replaces a stored one as a whole including attributes (8.4). | 4.2, 4.4; in CSV an optional trailing `attributes` column with `key=value;key2=value2` (position fixed in step 5). |
| 9.5d | Failure semantics | **Both are allowed.** An action may return `ActionResult.failed(...)` or throw. Core converts any exception into the same Failed result, with the exception recorded in the result details. | 4.2; removes the repeated try/catch from actions. |
| 9.5e | Testability | **Yes.** An action must be testable without a browser or a full run: the builder (8.7) plus a fake `ExecutorSession`, and a small test helper that runs one action on one element, shipped as a test-jar of `dsat-api` (no extra module). | Step 1 (API) and step 8 (test-jar). |
| 9.5f | Error messages | **Yes.** Unknown or forgotten actions are reported at validation time, before any executor opens: `unknown action 'X' for executor 'web' (selenium). Known: …`, with a hint when the name exists for another executor. | 4.2 (C1), 10.3 gaps. |
| 8.9 | Builder contract | **Agreed (December 2).** `Dsat.builder()` is the single programmatic entry point (the CLI is built on it): discovery on by default with `discovery(false)` for isolation; `action(Class)` / supplier / explicit-identity lambda, no instances; `run()` returns `RunResult` and never exits the JVM; `build()` validates. | 3.4; step 6 (builder, `RunResult`) and step 8 (CLI on top of it). |

### Left to decide

Nothing. All questions raised so far are decided, and the author has no further proposal
(December 2). Remaining work is implementation (section 6); details of the API shapes are
finalised while writing the interfaces in step 1.

Details confirmed by the author on December 2:

- **8.3 – details.** (a) A scenario that still carries `executor.remote` is rejected by
  validation with a clear message, not silently ignored. (b) `executor` may be omitted when
  `env.json` defines exactly one executor; with several defined, omitting it is a validation
  error that lists the keys.
- **8.2 – migration.** Treated as confirmed by the statement that backward compatibility is
  not a goal: no numeric aliases, existing element tables get a one-time conversion.
- **Attributes in CSV (9.5c).** Called `attributes`: an optional trailing column
  `attributes` holding `key=value;key2=value2` (inline JSON elements use an `attributes`
  object). Values are strings; typing is the action's job. The column position is fixed in
  step 5.
- **Plug-in classloader (9.1).** One shared parent-first loader for all plug-in jars.
- **Test helper packaging (9.5e).** Part of `dsat-api` as a test-jar (no extra module).
- **8.4 – scenario-local dictionary.** An inline element is reusable by name within its
  scenario; details in 5.2 and 9.7.

---

## 9. Real-world examples (target state)

How the framework is used once sections 3–6 are implemented (steps 0–9 and the installer,
Docker image and annotation processor are built, see `IMPLEMENTATION_PROGRESS.md`; the artifact
names below are the real ones, groupId `com.equbik.dsat`). Still illustrations of this
proposal: the YAML / feature-file input and the HTML / Allure / TMS reporters. The examples follow the decisions recorded in section 8; nothing is left open there.

### 9.1 Getting the framework (decided – priorities)

A user picks the core and only the plug-ins needed. Delivery priorities (decision 9.1):

| Priority | Way | Available after | For whom |
|---|---|---|---|
| 1 | Maven artifacts (`dsat-bom` + core + plug-ins) | step 8 | Java teams; also the base for everything below |
| 2 | Standard bundle jar (core + CLI + Selenium + RestAssured; SQLite added in step 9) | step 8 | People who only edit CSV/JSON |
| 3 | Bundle + `plugins/` folder | step 9 | Adding own or third-party plug-ins without a build tool |
| later | Installer CLI (`dsat plugin add\|list\|remove`), Docker image | built after step 9 (see IMPLEMENTATION_PROGRESS 5.1 d) | Build on 2 and 3 |

What has to be built for each priority:

- **1 – Maven.** Separate artifacts, `dsat-bom` for aligned versions, publishing to a Maven
  repository (Maven Central or GitHub Packages – to be chosen in step 8).
- **2 – Bundle.** A `dsat-dist` module built with `maven-shade-plugin`
  (`ServicesResourceTransformer` to merge `META-INF/services`, signature files excluded,
  multi-release entries kept, `Main-Class` set); a CLI in core with arguments and a
  non-zero exit code on failed scenarios; Selenium Manager and a logging binding inside the
  bundle (not done: the bundle has neither, Selenium Manager is not used and logging is `java.util.logging`, see R11);
  CI that attaches the jar to a release for each tag.
- **3 – `plugins/` folder.** A plug-in loader in core (`plugins/*.jar` next to the bundle,
  or a path from `--plugins` / `Dsat.builder().pluginDir(...)`); one `URLClassLoader` for
  all plug-in jars, **parent-first** so API and Selenium types come from the bundle;
  `ServiceLoader.load(..., thatLoader)` with an explicit loader; plug-in jars are thin
  (`provided` scope for `dsat-api` and executor plug-ins); the `dsat-api` version the
  plug-in was built against is declared in its manifest and checked at start-up; a duplicate
  action name from two jars is an error naming both jars; start-up lists loaded plug-ins and
  their files. The plug-in loader is **one shared parent-first loader** for all plug-in jars
  (decided), not one loader per jar.

The two ways below are the forms of priorities 1 and 2–3.

**A. Maven project (available after step 8).** The user's `../pom.xml` is the "construction kit":

```xml
<dependencies>
    <dependency><groupId>com.equbik.dsat</groupId><artifactId>dsat-cli</artifactId><version>${dsat.version}</version></dependency>
    <!-- pick what you need -->
    <dependency><groupId>com.equbik.dsat</groupId><artifactId>dsat-executor-restassured</artifactId><version>${dsat.version}</version></dependency>
</dependencies>
```

**B. Download and drop-in (available after step 9).** No build tool needed. As built: the
standard bundle `dsat-dist-<version>.jar` already contains Selenium, RestAssured and SQLite, so
`plugins/` is for third-party jars, or for a lean host (core + cli only) that gets exactly the
plug-ins it needs. A jar in the folder must be self-contained and carry the `DSAT-API-Version`
manifest attribute; the build attaches such a `<artifactId>-<version>-plugin.jar` to every
built-in plug-in, and `dsat plugin add` (aliases `selenium`, `restassured`, `sqlite`) installs it:

```
dsat/
├── dsat.jar                      core + cli (JSON input, CSV elements, JSON report); the bundle adds the built-in plug-ins
└── plugins/                      next to the jar, or --plugins <dir>
    └── dsat-executor-restassured-<version>-plugin.jar
```

In both cases the run command stays what it is today:

```bash
java -jar dsat.jar env.json scenario1.json [scenario2.json ...]
```

At start-up the framework prints which plug-ins were found. If a file refers to something
that no installed plug-in provides, the run stops before executing anything, e.g.
`env.json: executor "web" has type "selenium", but no plug-in provides it. Installed: restassured`.

### 9.2 Case: API tests only

1. Install core and `dsat-executor-restassured` (9.1). CSV support is already in core.
   No Selenium, no browser driver on the machine.
2. Describe the environment:

   ```json
   {
     "executor": {
       "users-api": { "type": "restassured", "base_url": "http://localhost:8080" }
     },
     "adapter": { "adapter": "csv", "adapter_path": "elements.csv" }
   }
   ```

3. Describe the elements (`elements.csv`):

   ```csv
   id,scenario,step,name,marker,action_type,code,value,related_element
   1,users_crud,users,get_all,/api/v1/users,GETRequest,,,
   2,users_crud,users,create_user,/api/v1/users,POSTRequest,"{""name"": ""$NAME""}",,
   3,users_crud,users,get_created,/api/v1/users/${ref:2.id},GETRequest,,,
   4,users_crud,users,delete_created,/api/v1/users/${ref:2.id},DELETERequest,,,
   ```

4. Describe the scenario (`users_crud.json`):

   ```json
   {
     "name": "users_crud",
     "executor": { "name": "users-api" },
     "steps": [
       {
         "step_name": "users",
         "elements": ["get_all", "create_user", "get_created", "delete_created"],
         "variables": { "$NAME": "Emil" }
       }
     ]
   }
   ```

5. Run: `java -jar dsat.jar env.json users_crud.json` → `results/<suite>.json`, exit code
   non-zero if anything failed.

Existing data needs one change first: a row with `action_type` `119` is rejected at
validation with a message naming the element id; it has to be rewritten as `POSTRequest`
(decision 8.2).

### 9.3 Case: UI tests, then UI and API in one suite

1. Add `dsat-executor-selenium` (one more dependency, or one more jar in `plugins/`).
2. Add a second executor to the same `env.json`:

   ```json
   "executor": {
     "users-api": { "type": "restassured", "base_url": "http://localhost:8080" },
     "web":       { "type": "selenium", "resource_url": "https://example.org", "wait": "10",
                    "args": ["--headless=new"], "quit_driver": true }
   }
   ```

3. Add UI rows to the element table and a scenario with `"executor": { "name": "web" }`.
4. Run both: `java -jar dsat.jar env.json users_crud.json login_ui.json`.

Each scenario opens only the executor it names. The typical mixed flow – create test data
through the API, then check it in the UI – is two scenarios in one suite; the id created by
the first is available to the second through the suite context (4.3). (Not implemented: nothing writes to
`SuiteContext` automatically, context sharing is excluded, see 5.3 of the progress file.)

A user who never installs the Selenium plug-in never downloads Selenium.

### 9.4 Case: external reporting

**Using a ready-made report plug-in:**

1. Add the plug-in (e.g. `dsat-report-allure`).
2. Switch it on in `env.json`. Several reporters can run side by side:

   ```json
   "reports": [
     { "type": "json" },
     { "type": "allure", "output": "target/allure-results" }
   ]
   ```

   Without a `reports` section the built-in JSON report is written, as today.

**Sending results to an in-house system** (test management tool, chat, database) – a small
plug-in of the user's own:

```java
public class TmsReporter implements ReporterPlugin {
    public String type() { return "tms"; }

    public RunListener create(ReportConfig config) {
        TmsClient client = new TmsClient(config.get("url"), config.get("token"));
        return new RunListener() {
            @Override
            public void scenarioFinished(ScenarioResult result) {
                client.publish(result);
            }
        };
    }
}
```

Packaged as in 9.5 and enabled with `{ "type": "tms", "url": "...", "token": "${env:TMS_TOKEN}" }`.
No test, scenario or core code changes.

### 9.5 Case: adding own actions to Selenium (decided: 8.7, 8.8, 9.1, 9.5a–9.5f)

The user needs an action the Selenium plug-in does not have – for example comparing an
element's text with an expected value, optionally ignoring case.

1. **Project.** Two ways, matching the delivery priorities in 9.1:
   - *Maven project (priority 1):* the user's own project depends on `dsat-bom`, core and
     `dsat-executor-selenium` and has its own test or main to run scenarios.
   - *Bundle + `plugins/` (priority 3):* a small project with `dsat-api` and
     `dsat-executor-selenium` in `provided` scope (plus `dsat-processor`, 8.7) that builds a
     self-contained jar with the `DSAT-API-Version` manifest attribute for the folder.
2. **Write the action.** One class, no provider, no plug-in class:

   ```java
   @DsatAction(executor = "selenium", name = "VerifyText")
   public class VerifyText implements Action {
       @Override
       public ActionResult execute(ActionContext ctx) {
           var browser = ctx.session(SeleniumBrowser.class);
           Element element = ctx.element();
           String actual = browser.getDriver().findElement(By.xpath(element.getMarker())).getText();
           boolean ignoreCase = Boolean.parseBoolean(element.attribute("ignoreCase").orElse("false"));
           boolean matches = ignoreCase ? actual.equalsIgnoreCase(element.getValue())
                                        : actual.equals(element.getValue());
           return matches
                   ? ActionResult.success()
                   : ActionResult.failed("expected '" + element.getValue() + "', got '" + actual + "'");
       }
   }
   ```

   Throwing instead of returning `failed(...)` gives the same Failed result (9.5d).
3. **Register it** (8.7) – one of:
   - the annotation processor generates `META-INF/services/com.equbik.dsat.api.Action`
     (add `dsat-processor` with scope `provided`; javac on JDK 23+ needs `-proc:full`);
   - one line in that file by hand: `com.mycompany.dsat.VerifyText`;
   - `Dsat.builder().action(VerifyText.class)` in code (3.4), which suits tests.
4. **Use it** like any built-in action, with a free-form attribute (9.5c):

   ```json
   { "name": "greeting", "action": "VerifyText", "marker": "//h1[@id='hello']",
     "value": "welcome $USER", "attributes": { "ignoreCase": "true" } }
   ```

   In a CSV element row the same attribute goes into the optional `attributes` column
   (`ignoreCase=true`; position fixed in step 5). `$USER` is substituted by core before the
   action runs; the action contains no substitution code. Compare with today's three-step
   procedure in the overview ("Adding a Custom Action"), which requires editing
   `StaticVariables` and `StepActionPerform` inside the framework.
5. **Test it without a browser** (9.5e): create an `ActionContext` with a fake session and an
   element, call `execute`, assert the result.
6. **Package and run.** Maven project: run from the project (`Dsat.builder()…run()` or the
   CLI main). Bundle: build the jar, copy it to `plugins/`, run `java -jar dsat.jar …`;
   start-up lists the plug-in jar and the `VerifyText` action.

What the user sees when something is wrong (9.5a, 9.5f):

- Forgotten registration: `scenario login_ui, step main_page, element greeting: unknown
  action 'VerifyText' for executor 'web' (selenium). Known: ClickElement, GetSimpleText, …`
- Name used with the wrong executor: `…action 'VerifyText' exists for executor 'selenium'
  but element is run by 'staging-api' (restassured)`.
- A second jar defining `VerifyText` for Selenium, or a user action named like a built-in
  one: `duplicate action selenium:VerifyText: dsat-executor-selenium.jar and
  my-actions.jar`. Nothing runs until one is removed.

### 9.6 Case: another input format

The team prefers YAML, or wants a whole suite in one file.

1. Add `dsat-input-yaml`.
2. Pass the file as before: `java -jar dsat.jar env.json regression.yml`. The plug-in is
   chosen by extension; `yaml:regression.txt` forces it for an unusual file name.
3. One file may contain many scenarios:

   ```yaml
   scenarios:
     - name: users_crud
       executor: users-api
       steps:
         - name: users
           variables: { $NAME: Emil }
           elements: [get_all, create_user, get_created, delete_created]
     - name: login_ui
       executor: web
       depends_on: [users_crud]
       steps:
         - name: entry_page
           elements: [close_popup, login_button]
   ```

Formats can be mixed in one run (`env.json smoke.json regression.yml`), because every source
produces the same canonical model (5.2). Element tables, executors, actions and reports are
unaffected by the choice of input format.

### 9.7 How the decisions in section 8 show up in these cases

**Decision 8.1 (decided) – CSV in core.** A new API user installs 2 pieces: core and
`dsat-executor-restassured`. Core carries commons-csv even for users who keep elements in
SQLite or inline.

**Decision 8.2 (decided) – actions are named.**

| Row | Result |
|---|---|
| `1,users_crud,users,get_all,/api/v1/users,GETRequest,,,` | Runs |
| `…,restassured:GETRequest,,,` (qualified, only needed on a name clash) | Runs |
| `…,18,,,` or `…,118,,,` | Validation error naming element `1`; nothing is executed |

A custom action (9.5) has a name only.

**Decision 8.3 (decided) – a scenario selects its executor by env.json key.**

Several executors of one type are possible; `remote` is just a field of the Selenium
plug-in's own config:

```json
"executor": {
  "chrome-local": { "type": "selenium", "remote": false, "...": "..." },
  "chrome-grid":  { "type": "selenium", "remote": true,  "...": "..." },
  "staging-api":  { "type": "restassured", "base_url": "https://staging.example.org" },
  "prod-api":     { "type": "restassured", "base_url": "https://example.org" }
}
```
```json
"executor": { "name": "chrome-grid" }
```

The old form `"executor": { "name": "selenium", "remote": true }` is not supported. A name
that is not a key of `env.json` fails validation before anything runs (as does a leftover
`remote` field); `executor` can be left out when exactly one executor is defined. Example:
`scenario login_ui: executor 'selenium' not found; defined: chrome-local, chrome-grid, staging-api, prod-api`.
The same scenarios can be run against staging and prod with two env files, as before; several
executors of one type in one `env.json` are for runs where scenarios use different targets
(e.g. two browsers, or two API hosts).

**Decision 8.4 (decided) – inline elements, with priority over storage.**

A scenario can be self-contained:

```yaml
scenarios:
  - name: health_check
    executor: users-api
    steps:
      - name: ping
        elements:
          - { name: health, action: GETRequest, marker: /actuator/health }
          - get_all                       # a reference, looked up in storage
```

`health` is taken from the scenario file; if `elements.csv` also has a `health` row for
this scenario and step, that row is ignored. `get_all` is a reference and comes from
`elements.csv`. A scenario with inline elements only needs core + one executor and no
`adapter` section in env.json (the example above is YAML, which needs the YAML plug-in;
the built-in JSON input would accept the same structure).

**Reuse within a scenario.** A named inline element can be referenced from other steps of
the same scenario, so it is written once:

```yaml
scenarios:
  - name: health_check
    executor: users-api
    steps:
      - name: before
        elements:
          - { name: health, action: GETRequest, marker: /actuator/health }
      - name: after
        elements:
          - get_all
          - health                        # the inline definition above, not storage
```

`health` in step `after` resolves to the inline definition from step `before`, not to a
stored `health` row. Defining `health` inline twice in this scenario is a validation error.

The cost: element definitions can now live in two places, so "describe once in the table,
reuse everywhere" becomes a team convention rather than something the framework enforces.
To keep overrides visible, the run log should say when an inline element hides a stored one.

**Decisions 8.5 and 8.6 (decided)** are not visible in scenario or environment files. 8.5
fixes the package plug-in authors import and the service-file name in 9.5.

---

## 10. Discussion history (December 2, 2026)

A record of the discussion on how users obtain the framework and add their own actions.
Statuses are stated per item: **decided** items are in section 8; the rest is rationale
kept for later. The code shown is a sketch – the APIs do not exist yet.

### 10.1 Options for getting the framework (9.1)

Five options were compared. They are not mutually exclusive.

| # | Option | Strengths | Weaknesses |
|---|---|---|---|
| 1 | Single bundle jar (today's model) | Simplest for users | Not constructable; everyone downloads Selenium |
| 2 | Maven/Gradle dependencies: core + chosen plug-ins | Natural for Java teams; versioning for free; foundation for the other options | Forces a build tool on people who only edit CSV/JSON |
| 3 | Core jar + `plugins/` folder | No build tool; suits non-developers | Manual version management; every plug-in must ship as its own fat jar |
| 4 | CLI that installs plug-ins (`dsat plugin add selenium`) | Best experience; can check compatibility | Needs a registry or Maven Central resolution; most work |
| 5 | Docker images (per executor, or plug-ins mounted as a volume) | Good for CI; solves browser/driver set-up | Complements the others, does not replace local use |

**Decided (9.1, December 2):** publish the modules as Maven artifacts (option 2) because
every other option is built from them (priority 1); a prebuilt standard bundle (option 1,
priority 2); the `plugins/` folder (option 3, priority 3). Options 4 and 5 are left for
later stages.

Follow-up question: does option 4 come from option 2? Answer: it needs the bundle's CLI
(from the bundle) as host and the `plugins/` folder (priority 3) as the place to put jars;
the extra work is a plug-in source (Maven Central coordinates or an index file), version
resolution against the API version check, and handling a plug-in's own dependencies. It adds
little on top of priorities 2 and 3, so it can wait. Docker (option 5) needs only the bundle,
plus the `plugins/` folder if it should be mounted as a volume.

### 10.2 Separate Maven artifacts vs separate projects

Question raised: with option 2, should each plug-in be a separate Maven project maintained
separately?

- Option 2 needs separate **artifacts**, not separate **projects**. A user's `pom.xml` only
  sees coordinates (`com.equbik.dsat:dsat-executor-selenium:<version>`).
- **One repository, multi-module build:** one parent pom, each module published as its own
  artifact, usually one shared version. An API change and the plug-in fixes it needs land in
  one commit; one CI, one release.
- **Separate project per plug-in:** independent release cycles and the same workflow for
  third parties, but every API change becomes a multi-step process and a
  plug-in/core compatibility matrix is needed.

**Accepted together with 9.1:** start with one multi-module repository, because the API will
still change while the first plug-ins are extracted; split a plug-in out around 1.0 or when
someone outside the project maintains it – cheap later because the module boundaries already
exist. Third-party plug-ins are separate projects from day one and depend on the published
`dsat-api`. A `dsat-bom` is advisable so that all `com.equbik.dsat` artifacts share a version.

### 10.3 Minimum set-up for a user who adds an own action (option 2)

With option 2 the user's project *is* the plug-in: the action lives in the same project and
is found on the classpath; no separate plug-in jar is needed.

```
my-tests/
├── pom.xml                              dsat-core, dsat-executor-selenium, dsat-cli
├── src/main/java/com/acme/tests/VerifyText.java
├── src/main/resources/META-INF/services/…   only if registering by hand (10.4, option A)
└── dsat/
    ├── env.json                         one executor, e.g. "web": { "type": "selenium", ... }
    └── hello.json                       scenario with an inline element (decision 8.4)
```

```java
@DsatAction(executor = "selenium", name = "VerifyText")
public class VerifyText implements Action {
    public ActionResult execute(ActionContext ctx) {
        var browser = ctx.session(SeleniumBrowser.class);
        String actual = browser.getDriver().findElement(By.xpath(ctx.element().getMarker())).getText();
        return actual.equals(ctx.element().getValue())
                ? ActionResult.success()
                : ActionResult.failed("expected '" + ctx.element().getValue() + "', got '" + actual + "'");
    }
}
```

An inline element in the scenario then refers to it by name:
`{ "name": "greeting", "action": "VerifyText", "marker": "//h1", "value": "Example Domain" }`.

Run: `mvn compile exec:java -Dexec.mainClass=com.equbik.dsat.cli.Launcher -Dexec.args="dsat/env.json dsat/hello.json"`,
or a shaded jar (`mvn package`, `java -jar`), or from a JUnit test through `Dsat.builder()…run()`
(3.4) asserting `RunResult.exitCode()`. At start-up the framework prints the plug-ins and actions it found.

**Gaps this walk-through exposed** (written before the build; status now in brackets):

- `ActionResult.success()` / `failed(...)` – today's `ActionResult` only has `standard(...)`
  and `additional(...)`. The helper set is part of the plug-in API and should be designed.
  [Done: `ActionResult.success()`, `failed(...)`, `of(...)` in `dsat-api`.]
- `SeleniumSession` (with `find(...)`) – today's `SeleniumBrowser` is half-internal; the
  session must be a stable public type of the Selenium plug-in.
  [The session type is `SeleniumBrowser` (`getDriver()`, `getWait()`); there is no `SeleniumSession` and no
  `find(...)`, the snippet above uses the real API.]
- Core should convert an exception thrown inside `execute` into a `Failed` result, so action
  authors do not repeat the try/catch of the current actions. [Done, 9.5d.]
- The example runs without driver paths only if Selenium Manager is adopted (Phase 1 in
  `PROJECT_OVERVIEW.md`). [Not adopted: `driver` and `chromium` stay mandatory for a local browser.]
- A forgotten registration must produce `unknown action VerifyText for executor selenium.
  Known: …`, not a silent no-op. [Done, 9.5f.]

### 10.4 Registration: is editing META-INF required?

With plain `ServiceLoader`, yes: a file `META-INF/services/<interface name>` listing
implementation class names. It can be avoided.

| Option | What the user does | Notes |
|---|---|---|
| A. Manual services file | Create `src/main/resources/META-INF/services/com.equbik.dsat.api.Action`, one fully-qualified class name per line | No extra dependency. The file name must equal the interface name and the class needs a public no-arg constructor. A typo gives a `ServiceConfigurationError` or a silently missing action. |
| B. Annotation processor | Add `dsat-processor` (provided/processor scope) and annotate the class | Generates the file at compile time (AutoService-style); the user never touches META-INF. |
| C. Programmatic | `Dsat.builder().action(VerifyText.class)…run()` in the user's own `main` or test (final form in 3.4) | No META-INF at all; also makes core testable without service files. |
| D. Runtime classpath scanning | – | Slow and fragile; not planned. |

Points worth remembering:

- `ServiceLoader.stream()` exposes `Provider.type()`, so core can read `@DsatAction`
  without instantiating the class. Actions can therefore be registered directly as `Action`
  services; a `DsatPlugin` class is needed only for bundles (executors, reporters, sources).
- **Fat jars:** service files with the same name from different jars must be merged
  (`maven-shade-plugin` + `ServicesResourceTransformer`, or the equivalent for
  `maven-assembly-plugin`). Verify this, or actions vanish from the packaged jar. Plain
  classpath runs (`mvn exec:java`, JUnit) are not affected.
- Start-up should print the plug-ins and actions found, and "unknown action" errors should
  list what is registered.

### 10.5 What is fixed now and what can come later

Question raised: will all options be available, with the user choosing one – or must this
be decided from the start?

**Answer, recorded as decision 8.7:** the options are layers over one mechanism.

- **Fixed from the start:** option A, the `ServiceLoader` contract – interface names, the
  service file name, metadata read from the annotation. It becomes the public API that
  third-party plug-ins depend on; changing it later breaks them. Core uses it for its own
  built-ins as well.
- **Can be added later at low cost:** B (it only generates the file A expects) and C (a thin
  builder over the same registry). C is wanted early because it makes tests easy.
- **Not planned:** D.

Agreed afterwards as decision 8.8: the annotation is `@DsatAction(executor, name)` and
`Action` stays a separate service from `DsatPlugin`.

### 10.6 Executor selection (8.3)

**Background.** Today the keys of `env.json`'s `executor` map are ignored: core picks the
first entry by `type` and `remote` and builds fixed composite keys (`selenium.local`,
`selenium.remote`, `restassured`). That is coupling C8 and it puts a Selenium-only flag
(`remote`) into the core scenario model.

| Option | Selection | Verdict |
|---|---|---|
| A | `type` + `remote` (today) | One executor per kind; core must know every executor's flags (Playwright, Appium would add more). Contradicts the goal of a plug-in-agnostic core. |
| B | By env.json key | Core only matches a name to a config; the plug-in interprets its own config. Several executors of one type; fits the executor SPI in 4.1; B7 disappears. **Chosen.** |
| C | Key first, fallback to type (+`remote`) | Two code paths and a precedence rule (`"selenium"` can be both a key and a type); keeps `remote` in the model or needs a loader-only shim. Not chosen. |
| D | `executor` optional when exactly one is defined | Independent convenience, useful with inline-only scenarios. **Accepted** on top of B. |

**What B changes for existing files.** Scenarios keep working only if `executor.name`
matches an `env.json` key (today only `AWebElement` reads a key, the literal `selenium`).
What breaks is `executor.remote` in scenarios and `env.json` files with two Selenium
entries that relied on the flag to choose. The breakage was accepted: the flow is being rewritten on the existing principles
and backward compatibility is not a goal, so no shim is built. A leftover `remote` field in
a scenario is a validation error, and `executor` can be omitted when exactly one executor
is defined (both confirmed on December 2).

### 10.7 Action contract (9.5)

Break-down of "how a user adds an own action" produced six points; the author's answers:

| # | Question | Answer | Recorded as |
|---|---|---|---|
| 1 | Can a user action override a built-in one? | No | 9.5a |
| 2 | Lay a foundation for future extensions, beyond the listed guarantees? | Yes | 9.5b |
| 3 | Free-form extra parameters, if this does not break earlier decisions? | Yes – checked against 8.1–8.8 (no conflict; attributes were already planned in 4.4) | 9.5c |
| 4 | Failure by returned result or by exception? | Both | 9.5d |
| 5 | Testing an action without a browser? | Yes | 9.5e |
| 6 | Good "unknown action" errors? | Yes | 9.5f |

The gaps found in 10.3 (`ActionResult` helpers, public `SeleniumSession`, exception
conversion, unknown-action message) are covered by 4.2 and 9.5; Selenium Manager remains a
Phase 1 item of the overview. The author's own proposal for the layer above getting the
framework turned out to be the builder discussed in 10.9.

### 10.8 Remaining details closed (December 2)

| Question | Answer | Recorded in |
|---|---|---|
| Name for free-form parameters and their CSV form | `attributes`; optional trailing `attributes` column, `key=value;key2=value2` | 9.5c, section 8 |
| Plug-in classloader | One shared parent-first loader | 9.1, step 9 |
| Test helper packaging | Test-jar of `dsat-api` | 9.5e |
| Can an inline element be reused by name in its scenario? | Yes – scenario-local dictionary, searched before storage | 8.4, 5.2, 9.7 |

With these, the only item left open in section 8 was the author's own proposal (see 10.9).

### 10.9 Builder (author's proposal, December 2)

The author's proposal concerned the layer after the user has the framework: how the
framework is instantiated in code. Starting point was this sketch:

```java
Dsat.builder().plugin(new SeleniumPlugin()).action(new MyCustomClick())
    .env("env.json").scenarios("scenarios/").run();
```

Checked against the decisions, the realistic form changed in four places: discovery stays on
by default (8.7), so `.plugin(...)` is usually redundant and a class registered twice
collapses (9.5a); actions are registered as a class or supplier, not an instance (stateless,
parallel-safe, metadata from `@DsatAction`, 8.8); `run()` returns a `RunResult` instead of
exiting; `build()` validates. Follow-up: with `discovery(false)` every action is registered
explicitly (through its plug-in or `.action(...)`). The author agreed; recorded as decision
8.9 and described in 3.4. With it, nothing is left open in section 8.