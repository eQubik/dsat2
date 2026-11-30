# DSAT – Proposal: Core + Plug-ins ("constructable" framework)

**Date:** November 29, 2026
**Decisions recorded:** December 1, 2026 (see section 8 for what is decided and what is open)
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
├── dsat-api                  SPI interfaces + canonical models. No third-party test tech.
├── dsat-core                 Engine + built-in JSON input, CSV elements, JSON report.
│                             Depends on dsat-api (+ Jackson, commons-csv).
├── dsat-cli                  Launcher. Depends on core; plug-ins are added as dependencies.
└── plugins/
    ├── dsat-executor-selenium      executor + UI actions
    ├── dsat-executor-restassured   executor + API actions
    ├── dsat-elements-sqlite
    ├── dsat-input-yaml / -feature / -csv      (later)
    └── dsat-report-html / -allure             (later)
```

Plug-ins depend on `dsat-api` only, never on `dsat-core`. An executor and its actions ship
in the same module for now (actions need the executor's session type); they can be split
later if a third party wants to add actions to an existing executor – the SPI below already
allows that.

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

`java.util.ServiceLoader` over one entry interface:

```java
public interface DsatPlugin {
    String id();                         // "selenium"
    void register(PluginRegistry registry);
}

public interface PluginRegistry {
    void executor(ExecutorPlugin executor);
    void actions(ActionProvider provider);
    void elementSource(ElementSourcePlugin source);
    void scenarioSource(ScenarioSourcePlugin source);
    void reporter(ReporterPlugin reporter);
}
```

One plug-in jar can contribute several kinds (Selenium registers an executor and its
actions). Duplicate ids fail at start-up with both jar names in the message.

Phase A: plug-ins on the classpath (Maven dependencies of `dsat-cli`).
Phase B: optional `plugins/` directory loaded with a `URLClassLoader`.

⚠️ The fat jar is built with `maven-assembly-plugin`. Each plug-in will carry a
`META-INF/services/…DsatPlugin` file with the same name, and these must be **merged**, not
overwritten. Verify this on the first two-plug-in build; `maven-shade-plugin` with
`ServicesResourceTransformer` is the reliable option if it is not.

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
  (`"executor": {"name": "chrome-grid"}`). Legacy fallback: if no key matches, resolve by
  `type` + `remote` as today. This removes the three fixed keys and allows several
  executors of one type.
- **C6** – core calls `session.close()` in a `finally`; `quit_driver` is evaluated inside the
  Selenium plug-in. This also fixes B3's "browser left open".
- **B7** disappears: highlight/sleep are read from the config the session was opened with.

### 4.2 Actions

```java
public interface Action {
    ActionResult execute(ActionContext context);
}

public interface ActionContext {
    Element element();                       // already substituted copy
    <S extends ExecutorSession> S session(Class<S> type);
    ScenarioContext scenario();              // shared data, see 4.3
    Map<String, String> variables();
}

public interface ActionProvider {
    String executorType();                              // which sessions these actions need
    Map<String, Supplier<Action>> actions();            // "ClickElement" -> ClickElement::new
    default Element prepare(Element element, ActionContext context) { return element; }
}
```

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
(B5). One behaviour needs care: today codes 2/8/13/25 treat `value` as a variable *name*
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
`Element.actionType` becomes the raw string; add `Map<String, String> attributes` so a
source can carry plug-in-specific columns (e.g. `expected` status) without changing the model.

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
        ExecutorRef executor,              // name (+ legacy remote flag)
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
same scenario, step and name. Only `ElementRef` items are looked up. A scenario made only
of inline elements needs no element source at all, so the `adapter` section of env.json
becomes optional.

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
| 1 | **`api` package.** Add the interfaces from section 4 and `DsatPlugin`/`PluginRegistry` under `com.equbik.dsat.api` (decision 8.5). No behaviour change. | – | Compiles; nothing uses it yet |
| 2 | **Action registry + legacy bridge.** Two in-module providers (`SeleniumActions`, `RestActions`) wrapping existing classes (4.2). `ElementActionPerform` uses the registry. Adapters keep the raw `action_type`; delete `StaticVariables.action`; convert the sample data from numbers to names. | C1, C4, C11, B1 | No `Class.forName`/`instanceof` in `ElementActionPerform` |
| 3 | **Executor SPI.** `SeleniumBrowser`/`RestAssuredSetup` implement `ExecutorSession`; merge `Selenium`/`RestAssured` executors into `ExecutorPlugin`s; raw executor config; lookup by env key with legacy fallback; `close()` in `finally`. | C6, C7, C8, C9, B3 (cleanup), B7 | `Environment.Executor` has only `type` + raw node |
| 4 | **Context + generic substitution.** `ScenarioContext` replaces `StaticVariables` state; substitution on element copies; REST url/token logic moves to `RestActions.prepare`. Coordinate with the parallel-execution proposal – same work. | C2, C3, C5 | `StepActionPerform` contains no action codes; `StaticVariables` deleted or stateless |
| 5 | **Element source SPI.** CSV (built into core) and SQLite (plug-in) become `ElementSourcePlugin`s; single core indexer; fail on unmatched names. | C10, B4 | No `if csv / else if db` in core |
| 6 | **Canonical input + scenario source SPI.** Models from 5.2, JSON as the first `ScenarioSourcePlugin`, resolve/bind/validate pipeline, `Launcher` usage message. | C12, B5, B10, B11 | A second scenario format can be added without touching core (prove with a throw-away YAML or CSV source in tests) |
| 7 | **Reporter SPI.** `RunListener`, built-in JSON reporter, status roll-up, non-zero exit code. | C13 | Report written even when a scenario throws |
| 8 | **Maven split.** Parent pom, `dsat-api`, `dsat-core`, `dsat-cli`, three plug-in modules (Selenium, RestAssured, SQLite) under `com.equbik.dsat.*`; `ServiceLoader`; fat-jar service-file merge check. Add a build rule (ArchUnit test or Maven Enforcer banned dependencies) that core has no Selenium/RestAssured/SQLite. `com.equbik.experiments` is not migrated (decision 8.6). | – | Section 1 "test of success" passes |
| 9 | **External `plugins/` directory** (optional). | – | A jar dropped in the folder adds an action without rebuilding |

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
| Substitution semantics change subtly | Characterisation tests; keep `$NAME` syntax |
| SPI designed before a second implementation exists | Keep `dsat-api` at `0.x` and expect one breaking revision after the first new executor or input format |
| Over-splitting modules | Executor + its actions stay in one module until there is a real need |
| Service files lost in the fat jar | Explicit check in step 8 |

---

## 8. Decisions

Status as of December 1, 2026. Item numbers are kept from the original list.

### Decided

| # | Topic | Decision | What it changes in this document |
|---|---|---|---|
| 8.1 | What ships in core | **CSV element source is part of core**, together with JSON input and JSON report, so core is usable on its own (plus one executor plug-in). | No `dsat-elements-csv` module; commons-csv is a core dependency; SQLite stays a plug-in (3.1, 3.2, steps 5 and 8). |
| 8.2 | Action identity | **Names only.** Numeric codes and their ranges are history; no aliases. | `legacyCodes()` removed from the SPI; B1 disappears; existing CSV/SQLite rows need a one-time conversion to names (4.2, step 2, section 7). |
| 8.4 | Inline elements | **Allowed. Inline elements have priority over storage.** | Priority rule added to 5.2; the `adapter` section of env.json becomes optional. |
| 8.5 | Package naming | **`com.equbik.dsat.*`** for the new modules. | API package is `com.equbik.dsat.api` (step 1, step 8, 9.5). |
| 8.6 | `com.equbik.experiments` | **Skipped for now.** Not migrated, not reused, left where it is. | Out of scope for steps 0–9. The `dependsOn` field in 5.2 stays in the model but nothing acts on it until the parallel-execution proposal is taken up. The typed configs in `framework/environments` are not part of `experiments` and are still used in step 3. |

### Left to decide

| # | Topic | State | Blocks |
|---|---|---|---|
| 8.3 | **Executor selection** – by env.json key (with `type` + `remote` as fallback), or `type` + `remote` only as today. | Open; to be discussed again. Both variants are shown in 9.7. | Step 3 (executor lookup) and the `ExecutorRef` shape in 5.2. Steps 0–2 are not affected. |
| 9.1 | **How a user gets and assembles the framework** (Maven dependencies, `plugins/` folder, bundles). | TODO – the author has his own proposal. The current 9.1 text is a placeholder. | Steps 8 and 9. |
| 9.5 | **How a user adds own actions to an existing executor** (project set-up, registration, packaging). | TODO. The current 9.5 text is a draft, not agreed. | The public shape of `ActionProvider` / `DsatPlugin` registration; ties to 9.1 for packaging. |

Details that follow from the decisions above and still need a short confirmation:

- **8.2 – migration.** I read "numbers left in history" as *no numeric aliases at all*. If
  existing element tables should keep loading without conversion, that needs a different
  decision.
- **8.4 – scope of the priority rule.** Recorded as: an inline element replaces a stored
  element with the same scenario, step and name as a whole (no field-by-field merge). Not
  decided: whether an inline definition can also be referenced by name from other steps of
  the same scenario (a scenario-local dictionary that is searched before storage).

---

## 9. Real-world examples (target state)

How the framework would be used once sections 3–6 are implemented. **Nothing below exists
yet**: artifact names, the `reports` key and the YAML layout are illustrations of this
proposal. The examples follow the decisions recorded in section 8; 9.1 and 9.5 are still
open, and the one open design choice (8.3) is shown both ways in 9.7.

### 9.1 Getting the framework — TODO (decision pending)

> **TODO:** not agreed. The author has a separate proposal for how the framework is
> obtained and assembled. The text below is a placeholder and will be replaced.

A user picks the core and only the plug-ins needed. Two ways to assemble them:

**A. Maven project (available after step 8).** The user's `../pom.xml` is the "construction kit":

```xml
<dependencies>
    <dependency><groupId>com.equbik</groupId><artifactId>dsat-cli</artifactId><version>${dsat.version}</version></dependency>
    <!-- pick what you need -->
    <dependency><groupId>com.equbik</groupId><artifactId>dsat-executor-restassured</artifactId><version>${dsat.version}</version></dependency>
</dependencies>
```

**B. Download and drop-in (available after step 9).** No build tool needed:

```
dsat/
├── dsat.jar                      core + cli (JSON input, CSV elements, JSON report)
└── plugins/
    └── dsat-executor-restassured.jar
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
the first is available to the second through the suite context (4.3).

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

### 9.5 Case: adding own actions to Selenium — TODO (decision pending)

> **TODO:** not agreed. The steps below are a draft of one possible way and will be
> revisited together with 9.1.

The user needs an action the Selenium plug-in does not have – for example comparing an
element's text with an expected value.

1. Create a small Java project depending on `dsat-api` and `dsat-executor-selenium`
   (both `provided` scope).
2. Write the action:

   ```java
   public class VerifyText implements Action {
       @Override
       public ActionResult execute(ActionContext context) {
           SeleniumBrowser browser = context.session(SeleniumBrowser.class);
           Element element = context.element();
           String actual = browser.getWait()
                   .until(ExpectedConditions.visibilityOfElementLocated(By.xpath(element.getMarker())))
                   .getText();
           boolean matches = actual.equals(element.getValue());
           return new ActionResult().standard(
                   matches ? Status.Success : Status.Failed,
                   "expected '" + element.getValue() + "', actual '" + actual + "'");
       }
   }
   ```

3. Register it:

   ```java
   public class MyActionsPlugin implements DsatPlugin, ActionProvider {
       public String id() { return "my-selenium-actions"; }
       public void register(PluginRegistry registry) { registry.actions(this); }

       public String executorType() { return "selenium"; }
       public Map<String, Supplier<Action>> actions() {
           return Map.of("VerifyText", VerifyText::new);
       }
   }
   ```

4. Add one line to `src/main/resources/META-INF/services/com.equbik.dsat.api.DsatPlugin`:

   ```
   com.mycompany.dsat.MyActionsPlugin
   ```

5. Build the jar and add it next to the other plug-ins (9.1).
6. Use it like any built-in action:

   ```csv
   30,login_ui,main_page,greeting,"//h1[@id='hello']",VerifyText,,Welcome $USER,
   ```

`$USER` is substituted by core before the action runs; the action contains no substitution
code. Compare with today's three-step procedure in the overview ("Adding a Custom Action"),
which requires editing `StaticVariables` and `StepActionPerform` inside the framework.

If two plug-ins register the same action name for the same executor, start-up fails and
names both jars; the user then refers to them as `my-selenium-actions:VerifyText`-style
qualified names or removes one.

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

**Decision 8.3 (open) – how a scenario selects its executor.**
By env.json key (proposed) – several executors of one type are possible:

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

By type + remote (today, kept as fallback):

```json
"executor": { "name": "selenium", "remote": true }
```

This still works for existing scenarios, but cannot distinguish `staging-api` from
`prod-api`: the first `restassured` entry wins, as it does today. If the key-based option
is rejected, running the same scenarios against two APIs needs two env files.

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

The cost: element definitions can now live in two places, so "describe once in the table,
reuse everywhere" becomes a team convention rather than something the framework enforces.
To keep overrides visible, the run log should say when an inline element hides a stored one.

**Decisions 8.5 and 8.6 (decided)** are not visible in scenario or environment files. 8.5
fixes the package plug-in authors import and the service-file name in 9.5.