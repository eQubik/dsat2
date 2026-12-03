# DSAT – Implementation progress (steps 0–7 of the modular architecture)

Status date: December 4, 2026. Spec: `MODULAR_ARCHITECTURE_PROPOSAL.md` (section 8 decisions win
over code sketches; section 6 is the step list). Current-code facts: `PROJECT_OVERVIEW.md`.

## 1. Done

| Step | Commit | Result |
|---|---|---|
| 0 Safety net | `9f4abf1` | Example in `src/test/resources/example/` (`env.json`, `scenario_ui.json`, `scenario_api.json`, `elements.csv`); JUnit 5.10.2 + surefire 3.2.5 in `pom.xml`; characterisation tests for CSV loading, element-per-step filtering, substitution rules, and a REST scenario against a local JDK `HttpServer` |
| 1 `api` package | `b4891be` | `com.equbik.dsat.api`: `Action`, `@DsatAction`, `ActionContext`, `ActionResult` (`success()`, `failed(msg)`, `of(...)`), `SimpleActionResult`, `Attachment`, `ExecutionInfo`, `ScenarioContext`, `SuiteContext`, `ExecutorSession`, `ExecutorPlugin`, `ExecutorConfig`, `ActionProvider`, `DsatPlugin`, `PluginRegistry`; `Element.attributes` + `attribute(name)` |
| 2 Action registry | `4a0a8b5` | `framework/actions/ActionRegistry` (lookup by executor + name only); `framework/behavior/LegacyBridge`; providers `behavior/selenium/SeleniumActions` (19 actions, executor `selenium`) and `behavior/restassured/RestActions` (5 actions, executor `restassured`); `ElementActionPerform` has no `Class.forName`/`instanceof`; `StaticVariables.action` deleted; `Element.actionType` is a raw `String`; sample data uses names; duplicate (executor, name) throws `IllegalStateException`; unknown name gives the 9.5f message |
| 3 Executor SPI | `c4c2fcb` | `framework/executors/Selenium` and `RestAssured` are `ExecutorPlugin`s (types `selenium`, `restassured`); `ExecutorRegistry` (`builtIn()`, `register`, `open(environment, name, context)`) looks up by env key only, then by the entry's `type`; `EnvironmentExecutorConfig` implements `ExecutorConfig` (`as()` binds the raw node); `Environment.Executor` = `type` + raw `JsonNode`; typed configs `SeleniumLocalConfig`/`SeleniumRemoteConfig`/`RestAssuredConfig` live in `framework/environments` and are bound strictly (unknown properties fail); `ScenarioActionPerform(session, adapter, scenario)` closes the session in `finally` (`postJobs` gone; a failing `close()` is logged and does not hide the scenario outcome); `DSAT` opens a session per scenario via the registry; `Executor`, `ExecutorProvider`, `ExecutionProvider`, `Executions`, `StaticVariables.executors()` deleted |
| 4 Context + generic substitution | `7461954` (details: section 1a) | `framework/context`: `DefaultScenarioContext`/`DefaultSuiteContext` (ConcurrentHashMap, typed `get`, `put(k, null)` removes), `ElementData` (keys `element.<id>.id` / `element.<id>.value`), `Substitution` (works on `Element.copy()`); `StaticVariables` deleted; REST url/token logic in `RestActions.prepare`; `DSAT.performSuite` creates a suite context per run and a scenario context per scenario |
| 5 Element source SPI | `eae8cfb` (details: section 1b) | `api`: `ElementSourcePlugin`, `ElementSource`, `SourceConfig`, `PluginRegistry.elementSource(...)`; core `framework/adapters`: `ElementSourceRegistry` (`builtIn()`, `register`, `open(environment)`), `EnvironmentSourceConfig`, `ElementIndex` (the single indexer, fails on unmatched names); `csv/CsvElementSource(+Plugin, Config)` with the optional trailing `attributes` column; `sql/SqliteElementSource(+Plugin, Config)`; `Environment.Adapter` = `type` + raw node; `AdapterConfig`, `AdapterConfigProvider`, `AdapterProvider`, `AdapterMethods`, `ElementsPerStep`, `AdapterCSV/SQL`, `CSV/SQLElementsPerStep`, `Map*Elements`, `Adapters` enum deleted |

| 6 Canonical input + scenario source SPI + `Dsat` builder | `a922945` (details: section 1c) | `api`: `ScenarioDefinition`, `StepDefinition`, `StepItem` (`ElementRef`, `InlineElement`), `ExecutorRef`, `SuiteDefinition`, `SourceInfo`, `InputRef`, `ScenarioSourcePlugin`, `PluginRegistry.scenarioSource(...)`; `framework/input`: `ScenarioSourceRegistry`, `json/JsonScenarioSourcePlugin`; `framework/pipeline`: `ScenarioPlanner` (resolve + bind + validate), `ExecutableScenario`, `ExecutableStep`; `framework/plugins`: `SeleniumPlugin`, `RestAssuredPlugin`, `SqlitePlugin`, `CorePluginRegistry` + `META-INF/services/com.equbik.dsat.api.DsatPlugin`; `com.equbik.dsat`: `Dsat` (builder), `RunResult`, `DsatException`, `ValidationException`; `Launcher` is a thin main; `DSAT`, `SuiteActionPerform`, `Scenario`, `Step`, `Adapter` deleted |

| 7 Reporter SPI | `cb34883` (details: section 1d) | `api`: `ReporterPlugin`, `RunListener`, `ReportConfig`, `SuiteInfo`, `PluginRegistry.reporter`; `framework/reports`: `ReporterRegistry`, `EnvironmentReportConfig`, `CompositeRunListener`, built-in `json` reporter (`JsonReporterPlugin`/`JsonRunListener`); `Environment.reports` (absent = JSON as before); `Dsat.builder().listener(..)`; `StatusRollUp` on step/scenario/suite results (also in the JSON); `ScenarioFailure`: a throwing scenario becomes a Failed scenario, the report is written and the exit code is 1; `JSONParser.convertSuite` deleted |

`mvn test`: 185 tests, all green. Maven is not on PATH here:
`C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd` (3.8.1).
JDK 17; the pom targets 17 although the docs say Java 21.

## 2. Remaining (steps 8–9 of section 6, not started)

8 Maven split + standard bundle · 9 External `plugins/` directory.
Details and "done when" criteria: section 6 of the proposal.

State handed to step 8: `Dsat.builder()...build().run()` is the one entry point; `run()` reports to listeners
(section 1d) and returns a `RunResult` (`suite()`, `scenarioResults()`, `status()` = suite roll-up, `exitCode()`);
`Launcher` is a thin main that only maps the result to the exit code. `PluginRegistry` has `executor`,
`elementSource`, `scenarioSource`, `reporter` and `actions`. No `pluginDir` on the builder yet (step 9).
`ScenarioContext` flows `Dsat.run` -> `ExecutorRegistry.open` and `ScenarioActionPerform` ->
`StepActionPerform` -> `ElementActionPerform` -> `LegacyActionContext.scenario()`.
`LegacyActionContext.service()` still returns `Optional.empty()` (no services until a later step).
Nothing writes to `SuiteContext` automatically; it is the explicit cross-scenario channel (section 1a).

Facts for the module split (step 8): the api still imports core packages: `Element`
(`framework.models.element_model`; `ElementSource`, `ActionProvider`, `ActionContext`, `InlineElement`,
`RunListener`), `Status` (`framework.services.dictionaries`; `ActionResult`, `SimpleActionResult`) and
`ScenarioResult`/`SuiteResult` (`framework.models.output_models`; `RunListener`). They have to move into
`dsat-api` (they are Lombok classes, so api needs Lombok or they are rewritten; `ScenarioResult`/`SuiteResult`/`StepResult`
also carry Jackson annotations). The in-module plug-ins are `framework/plugins/{Selenium,RestAssured,Sqlite}Plugin`;
the Selenium/REST code is spread over `framework/behavior`, `framework/executions`, `framework/executors`,
`framework/environments` (typed configs) and `framework/adapters/sql`. `DsatPlugin` services are listed in
`src/main/resources/META-INF/services/com.equbik.dsat.api.DsatPlugin` (no `Action` service file exists yet).
The pom is one module (`dsat` 0.2.0, Java 17, assembly plug-in, `Launcher` is `com.equbik.Launcher`).
`src/main/resources/scenarios` holds gitignored local data and `Scheme.png`; `com.equbik.experiments` stays put (8.6).

## 1d. Step 7 details (commit: see `git log`)

- `api`: `ReporterPlugin` (`type()`, `create(ReportConfig)`), `RunListener` (4 default no-op methods as in 4.5 plus
  `RunListener.none()`), `ReportConfig` (`type()`, `get(name)` -> String or null, `as(Class)`), `SuiteInfo(name,
  scenarios)`; `PluginRegistry.reporter(...)`. `ScenarioResult`/`SuiteResult` in the signatures are the existing
  `framework.models.output_models` classes (as `Element` already is); `actionFinished` gets the api `ActionResult`.
- Core `framework/reports`: `ReporterRegistry` (`builtIn()`, `register`, `create(environment)`), `EnvironmentReportConfig`
  (raw entry; `${env:NAME}` in text values resolved once, a missing variable is a `DsatException` naming the report),
  `CompositeRunListener` (a listener that throws is logged and does not stop the others or the run),
  `JsonReporterPlugin` / `JsonRunListener` / `JsonReportConfig` (the built-in `json` reporter: `results/<suite>.json`,
  optional `output` directory; unknown properties fail). `JSONParser.convertSuite` is deleted, `Launcher` no longer writes.
- `Environment.reports`: list of `{type, ...}`. **No section: the JSON report as before. Empty list: no reports.**
  Unknown/missing type is a `DsatException` at `build()` listing the known types. `create()` of each reporter runs in
  `build()` (so a bad config fails before anything runs); the files are written by the listener's events only, so
  `build()` stays a dry run. `Dsat.builder().listener(RunListener)` adds listeners next to the configured reports.
- Events: `suiteStarted` (before the first scenario), `actionFinished(result, element)` after each element (executed,
  Skipped after an earlier failure, or thrown), `scenarioFinished`, `suiteFinished` in a `finally`.
- Status roll-up: `StatusRollUp` (Failed > Success > Skipped > Null) behind `getStatus()` of `StepResult`,
  `ScenarioResult`, `SuiteResult`; it is also in the JSON report (new `status` field on step/scenario/suite).
  `RunResult.status()` is the suite roll-up, `exitCode()` is 1 only for Failed.
- "Report written even when a scenario throws": `Dsat.run` catches a `RuntimeException` per scenario (also from opening
  the executor) and `ScenarioFailure.record` adds a Failed action (`actionInfo` = message, `exception` = class name)
  to the step that was running, or to a step named `scenario setup` when no step started. `ScenarioActionPerform`/
  `StepActionPerform` now keep their partial results visible (`getScenarioResult()` after an exception);
  `startScenario()` still throws (`ScenarioCloseTest`). The session is still closed in `finally`.
- Tests: `RunReportingTest` (event order, skipped, template element, throwing scenario + JSON written, executor that
  does not open, throwing listener, plug-in reporter + config, unknown type, build writes nothing), `ReporterRegistryTest`
  (default / empty / several / errors / `${env}` / JSON file with status / roll-up). Test envs that run use `"reports": []`.

### Judgment calls in step 7 (the doc is silent; check them)

- A throwing scenario no longer aborts the suite: the following scenarios run (before: the exception escaped, no
  report). Only `RuntimeException` is caught; an `Error` still escapes, but `suiteFinished` is called first.
- The element passed to `actionFinished` is a copy of the unsubstituted template (no secrets in reports).
- A throwing action is still converted to `ElementActionException` (9.5d "any exception into a Failed result" is not
  done at the element level; the scenario ends at that element, as before). Not in the step 7 list.
- Report files that can't be written are logged, not an error (as before).
- Not implemented: duration per step/scenario/suite; per-step events; a `reports` entry other than `json` ships none.

## 1c. Step 6 details (commit: see `git log`)

- Pipeline: `ScenarioSourceRegistry.load(input)` -> `List<ScenarioDefinition>` -> `ScenarioPlanner.plan(...)`
  (resolve elements, bind executor, validate, all problems in ONE `ValidationException`) -> `ExecutableScenario`s
  -> run. `Dsat.build()` does everything except opening executors (a dry run, 3.4); `run()` opens one session per
  scenario and returns `RunResult` (`suite()`, `scenarioResults()`, `status()`, `exitCode()` 0/1).
- Input selection: `type:path` prefix (`json:`; a prefix needs >= 2 chars so `C:\x` is a path), else the single
  plug-in whose `supports` accepts the path, else `DsatException` (ambiguous / none). A directory is read
  non-recursively, sorted, unsupported files skipped. Unknown prefix lists the known types.
- Built-in JSON source: one file = one scenario; fields `name`, `description`, `executor{name}`, `elements`,
  `steps[{step_name|name, elements[ "ref" | {inline} ]}]`, `variables`, `depends_on`, `tags`; unknown properties
  fail naming the known ones; `executor.remote` is rejected (8.3a). Inline element = `id` (optional), `name`,
  `action`, `marker`, `code`, `value`, `related_element`, `attributes`.
- Planner: scenario-local dictionary of named inline elements (8.4; a duplicate name is an error); a string
  reference is looked up in the dictionary first, then in the element source (opened only if some reference
  needs it, so the `adapter` section is optional); action names are checked against `ActionRegistry` (unknown
  action, none given); executor omitted -> the only one of the environment (8.3b), else an error listing
  them; unknown executor key / type are problems; a scenario needs a name, >= 1 step, named non-empty steps.
  Variables = scenario variables overridden by step variables. Every problem is prefixed with the origin
  (`file: scenario 'x', step 'y': ...`).
- Plug-ins: `SeleniumPlugin`, `RestAssuredPlugin`, `SqlitePlugin` bundle the in-module executors/actions/sources;
  `Dsat.build()` discovers `DsatPlugin` and `Action` via `ServiceLoader` (`discovery(false)` turns it off),
  then adds the explicit `.plugin(..)`, `.action(..)`. The same plug-in class registered twice collapses
  (by id); a different class with the same id is an `IllegalStateException`. CSV element source and the JSON
  scenario source are always on (core built-ins).
- Proof of "done when": `LineScenarioSourcePlugin` (test fixture, a `.lines` format) is added through a
  throw-away `DsatPlugin` in `DsatBuilderTest` with no change to core.
- Tests: `JsonScenarioSourcePluginTest`, `ScenarioSourceRegistryTest`, `ScenarioPlannerTest`,
  `DsatBuilderTest` (incl. end-to-end REST run through a file-based env against a local `HttpServer`),
  rewritten `ElementIndexTest`, `ScenarioCloseTest`; `SuiteExecutorValidationTest` removed (covered by the
  planner/JSON tests).

### Judgment calls in step 6 (the doc is silent; check them)

- The builder lives in `com.equbik.dsat` (not `com.equbik`): `DSAT.java` and `Dsat.java` would collide on
  Windows. `DSAT` is deleted.
- Inline element `id` is optional; `${ref:..}`/outputs need an explicit id. Inline `relatedElement` defaults
  to null, CSV rows keep `""` (bug 3.2#3 untouched).
- No multi-scenario JSON arrays: one file = one scenario. A directory input is non-recursive, so an `env.json`
  lying in the same directory would be read as a scenario.
- An empty step and missing names are now validation errors at `build()` (before: a runtime
  `StepActionException`). Unknown actions in unskipped or skipped elements alike fail at `build()`.
- The CLI exit code is 1 when any action failed (before: 0 always), 2 for usage / `DsatException`.
- `ElementIndex` is storage-only now (`find`, `definedNames`); unmatched names are reported by the planner.
- `ExecutorRegistry.builtIn()`, `ElementSourceRegistry.builtIn()` and `ActionRegistry.builtIn()` remain for
  tests; SQLite is no longer in the core registry used by the builder (it comes with `SqlitePlugin`).
- Not implemented in step 6 (later steps): `pluginDir` (9), `dependsOn`/`tags` handling. Done since in step 7:
  `listener` and the reporters.

## 1b. Step 5 details (commit: see `git log`)

- The `adapter` section of env.json keeps its format (`"adapter": "<type>"`, `adapter_path`, `table`); the
  source type is the value of the `adapter` key, matched ignoring case (before: exactly `csv` / `db`).
  Typed configs `CsvSourceConfig` (`adapter_path`) and `SqliteSourceConfig` (`adapter_path`, `table`, default
  `auto_elements`) are bound strictly (unknown properties fail with `AdapterConfigException`).
- CSV: positional columns as before; the optional 10th column `attributes` is `key=value;key2=value2`
  (key trimmed, value kept as written and may contain `=`, but not `;`; empty pairs ignored; a pair without a
  key or a repeated key fails with the element id and file). Rows without the column have no attributes.
- SQLite does not read attributes (the doc only specifies the CSV column).
- `ElementIndex`: key (scenario, step, name), the first row wins (as before); a name with no element, or a
  step without an `elements` list, fails at DSAT construction, before any executor opens; all problems are
  reported in one message with scenario, step and the names defined for that step (B4 fixed; before they were
  silently dropped). Rows with a null scenario/step are just never matched.
- The source is read once per run (before: once per scenario) and closed right after `load()`.
- `ElementSource.close()` is a default no-op without a checked exception (the doc sketch only said
  `extends AutoCloseable`).
- Tests: `ElementLoadingTest` (CSV + attributes), new `ElementIndexTest`, `ElementSourceRegistryTest`
  (csv/db/unknown/custom type, SQLite through a temp database), `ApiContractTest` additions.

## 1a. Step 4 details (commit: see `git log`)

- `Substitution` (generic, no action names): marker, value, code and attribute values of an element COPY.
  Single pass, replaced text is never rescanned. `$NAME` matches declared step variables only (longest key
  first). `${env:NAME}` reads the environment, `${ref:<id>.<field>}` reads `element.<id>.<field>` from the
  scenario context. Unresolvable env/ref (and malformed ref) throw `ElementActionException`
  "scenario S, step T, element N (id I): can't resolve <placeholder>: reason".
  Runs per element at execution time in `ElementActionPerform.invokeAction` (so `${ref}` sees earlier
  outputs); skipped elements are not substituted. `StepActionPerform` has no substitution any more.
- Outputs are stored in the scenario context: POSTRequest stores the response `id` as
  `element.<id>.id` (Integer); GetLocalStorage stores `element.<id>.value` (String).
- `RestActions.prepare` (works on the copy, so no `isConfigured` guard):
  - `relatedElement != null`: SetGlobalHeader takes `value` from `element.<related>.value` if stored (the old
    dead code-24 token rule, revived); every other action appends `/<element.<related>.id>` to the marker if stored.
  - `relatedElement == null`, GET/PUT/DELETE, non-empty (substituted) value: `marker + "/" + value`.
    POST and SetGlobalHeader never append the value.
- `LegacyBridge` passes `context.scenario()` as an optional trailing constructor parameter when the legacy
  class declares one (POSTRequest, GetLocalStorage); other classes keep their constructors.
- Tabs live in `SeleniumBrowser.getTabs()` (per session); `DriverContent` / `ResponseContent` (package-private
  helpers) replace `StaticVariables.driverContent/connectionContent`. B13: `UUID.randomUUID()` in
  `ActionResult` and `DSAT`.
- Tests: new `ScenarioContextTest`, `SubstitutionTest`, `RestActionsPrepareTest`; `StepSubstitutionTest`
  rewritten (generic substitution through `ElementActionPerform` with a recording registry, copy semantics,
  skipped elements, unresolved ref, `StepActionPerform` knows no action names);
  `RestScenarioCharacterisationTest`, `ScenarioCloseTest`, `ActionRegistryTest` take a context.

### Deviations from the doc agreed with the user in step 4

- An undeclared `$NAME` stays literal instead of being an error (step variables are optional text; only
  `${env:..}` and `${ref:..}` fail when unresolved).
- The REST url rule fires for any non-empty value when `relatedElement == null` (not only for variable
  references), for GET/PUT/DELETE.

### Behaviour changes to be aware of

- Ids and shared data are per scenario now (they were static, shared by every scenario of the run). Sharing
  across scenarios must go through `scenario.suite()` explicitly; nothing does that yet.
- Substitution now applies to every action and to marker, value, code and attributes (before: per action name,
  exact-match value rules for most). A value that merely contains a declared `$NAME` is replaced too.
- The templates loaded from the element source are no longer mutated, so repeated runs see the same data.

## 3. Notes

### 3.1 Design decisions taken in steps 0–3 (check against the doc)

- `PluginRegistry` is partial (agreed with the user): `executor()`, `actions()` and, since step 5,
  `elementSource()`, (step 6) `scenarioSource()` and (step 7) `reporter()`; it is complete as in 3.3.
- The api reuses `Element` and `Status` from the `framework` packages (they move in step 8).
- `ActionResult.of(...)` is an additive helper required by the legacy bridge.
- Superseded in step 4: `LegacyActionContext.scenario()` now returns the real context, and substitution is
  generic in `Substitution` (see section 1a); the per-action-name rules below are historical.
- Substitution in `StepActionPerform.preConfigElements` (steps 0–3, removed in step 4) was keyed by action name:
  - SendKeys/ThreadSleep/UploadFile/RobotKeys: value rule.
  - ClickElement/GetSimpleText: marker rule (previously only codes 12/7; merged per 4.2).
  - POSTRequest: body (`code`) substitution. PUTRequest: marker + body. GETRequest/DELETERequest: marker.
  - The marker rule for REST applies only when `relatedElement == null` and the variable exists
    (no more `/null` suffix). POST/PUT bodies are now substituted, which fixes B1.
  - SetGlobalHeader has no rule; the old code-24 token rule was dead and was dropped.
- Unknown action is detected when the element runs (not at validation, that is step 6); skipped
  elements are not resolved. Qualified names (`selenium:X`) are not implemented.
- The registry ignores a repeated registration from the same origin and fails on a different one.

### 3.1a Decisions and judgment calls taken in step 3 (check against the doc)

- `ExecutorRegistry` is its own class in `framework/executors` (not yet inside `PluginRegistry`);
  a duplicate plug-in type throws `IllegalStateException`; the entry `type` is matched ignoring case,
  the env key exactly. Unknown key, missing `type` and unknown type are `ExecutorException`s that
  list the defined keys/known types.
- Local vs remote Selenium is the plug-in's own decision from the entry's `remote` flag. A scenario
  with `executor.remote` is rejected by `SuiteActionPerform.validateExecutor` (decision 8.3a), as is an
  executor name that is not an env key. 8.3b (omit `executor` when only one is defined) is left to step 6.
- Typed configs are bound strictly (unknown JSON properties fail, except `type`/`remote`) and no longer
  depend on `com.equbik.experiments` (new local `Highlight`, `Sleep`, `SeleniumConfig`).
- B7 fixed: `AWebElement` takes highlight/sleep from `SeleniumBrowser`, so the Environment parameter was
  removed from `ScenarioActionPerform`, `StepActionPerform`, `ElementActionPerform` and `LegacyActionContext`.
- B6 fixed together with the `Long` cast: one `HttpClientConfig` holds both timeouts.
- `ScenarioActionPerform.close()` failure policy: log a warning and swallow (the scenario's own result or
  exception wins).
- `Execution extends ExecutorSession` stays as a marker for the ~24 legacy `TakeAction` classes.

### 3.2 Pre-existing bugs found

1. FIXED in step 6: the CLI passed file paths where content was expected (NPE). `Dsat.build()` now reads
   the environment file and the scenario sources read their files; `DsatBuilderTest` runs end to end.
2. FIXED in step 3: a `Long` socket/connection timeout caused a `ClassCastException` (and B6 lost the
   first timeout). The example `env.json` has `socket_timeout`/`connection_timeout` = 5000 again.
3. CSV-loaded elements have `relatedElement == ""` (not null), so the `relatedElement == null`
   rules never fire for CSV data (they do for SQLite). Left as is on purpose.
4. FIXED in step 4: `Element` is Lombok `@Data`, so `hashCode` covers mutable fields and
   `StaticVariables.isConfigured` keyed by `Element` was fragile. `StaticVariables` is deleted.
5. FIXED in step 7 (B3): an exception in a scenario used to escape `run()`: no report, no later scenarios. Now the
   scenario is reported as Failed, the report is written and the exit code is 1 (the session close was fixed in step 3).

### 3.3 Housekeeping

- Do not touch `src/main/java/com/equbik/experiments` (decision 8.6). The user's staged deletion
  of `experiments/Main.java` is intentionally not in any commit.
- The gitignored local data under `src/main/resources/scenarios` still uses numeric action codes and
  needs a one-time conversion to names.
- Commit per step with the trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`;
  use `git add <paths>; git commit -m ... -- <paths>` so the staged `Main.java` deletion stays out.
- Keep CRLF in docs and sources; use edit/create tools; `core.autocrlf=true`.
- Do not create planning/notes markdown files other than this one.
- A run writes `results/<suite>.json` into the working directory unless the environment has `"reports": []` or an
  `output` for the `json` report; tests that run a suite use `"reports": []` so nothing is written.

## 4. Prompt to continue in a new chat

```
Context: Java / Maven test automation framework (DSAT) in C:\Users\Emil\IdeaProjects\DSAT2.
The architecture is decided. Read .docs\IMPLEMENTATION_PROGRESS.md first (steps 0-7 are done and
committed: 9f4abf1, b4891be, 4a0a8b5, c4c2fcb, 7461954, eae8cfb, a922945, cb34883; sections 2 and 3 there
list the facts the module split needs), then
.docs\MODULAR_ARCHITECTURE_PROPOSAL.md: section 8 (decisions, final; they win over code sketches),
then section 3.1 (modules), section 3.3 (discovery, the shade warning), section 6 (step 8) and the sections it
refers to (9.1 priorities 1 and 2, 9.5e test-jar, 10.2 one multi-module repository, section 7 risks, section 1
"test of success"), and .docs\PROJECT_OVERVIEW.md for current-code facts.

Task: implement step 8 of section 6 only (Maven split and standard bundle), exactly as the proposal describes it.
Check section 6 of the proposal for the "done when" criteria and the exact scope before starting.
Do it in compiling sub-steps inside the one step: first move Element/Status/result models into the api so
`com.equbik.dsat.api` imports nothing from `com.equbik.framework`, then split the modules, then the bundle.

Rules: do not start step 9 (no `pluginDir`, no `plugins/` loader). Keep it compiling and behaviour-preserving;
run mvn test (Maven is at C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd,
not on PATH) from the parent after every sub-step; the test count must not drop. The "done when" is the section 1
test of success: dsat-core compiles with no Selenium, RestAssured or sqlite-jdbc on its classpath, enforced by a build
rule (ArchUnit or Maven Enforcer banned dependencies), and the shaded jar keeps every META-INF/services file merged
(check it, do not assume). One commit with the trailer "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>",
using a pathspec commit so the user's staged deletion of experiments/Main.java stays out; use `git mv` or pathspecs
that include the moved files. Use the edit and create tools, keep CRLF. Do not touch
src/main/java/com/equbik/experiments (decision 8.6; it stays out of the modules). Do not create markdown files except
updating .docs\IMPLEMENTATION_PROGRESS.md at the end. Ask me before deviating from the doc, and ask me about what the
doc leaves open: groupId (the proposal says both `com.equbik` and `com.equbik.dsat`), the publishing target (Maven
Central or GitHub Packages, "to be chosen in step 8"), the release pipeline, and whether the api may depend on Lombok.
```
