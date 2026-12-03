# DSAT – Implementation progress (steps 0–5 of the modular architecture)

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
| 5 Element source SPI | step 5 commit in `git log` (details: section 1b) | `api`: `ElementSourcePlugin`, `ElementSource`, `SourceConfig`, `PluginRegistry.elementSource(...)`; core `framework/adapters`: `ElementSourceRegistry` (`builtIn()`, `register`, `open(environment)`), `EnvironmentSourceConfig`, `ElementIndex` (the single indexer, fails on unmatched names); `csv/CsvElementSource(+Plugin, Config)` with the optional trailing `attributes` column; `sql/SqliteElementSource(+Plugin, Config)`; `Environment.Adapter` = `type` + raw node; `AdapterConfig`, `AdapterConfigProvider`, `AdapterProvider`, `AdapterMethods`, `ElementsPerStep`, `AdapterCSV/SQL`, `CSV/SQLElementsPerStep`, `Map*Elements`, `Adapters` enum deleted |

`mvn test`: 123 tests, all green. Maven is not on PATH here:
`C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd` (3.8.1).
JDK 17; the pom targets 17 although the docs say Java 21.

## 2. Remaining (steps 6–9 of section 6, not started)

6 Canonical input +
scenario source SPI + `Dsat` builder · 7 Reporter SPI · 8 Maven split + standard bundle ·
9 External `plugins/` directory. Details and "done when" criteria: section 6 of the proposal.

State handed to step 6: `DSAT` loads the elements once (`ElementSourceRegistry.open(environment)` ->
`load()` -> `ElementIndex`) and gets each scenario's `Adapter` (step name -> elements) from
`ElementIndex.forScenario(scenario)`, which fails with an `AdapterException` for every unmatched element name.
`Adapter` is now only that per-scenario result holder; `ScenarioActionPerform` still takes it. Step 6 should
replace it with the canonical model (inline elements, scenario-local dictionary 8.4) and make the `adapter`
section optional. `ElementSourceRegistry.builtIn()` lists CSV and SQLite in-module (like `ExecutorRegistry`);
the `PluginRegistry` has `executor`, `elementSource` and `actions` only.
`ScenarioContext` is real and flows `DSAT` -> `ExecutorRegistry.open` and
`ScenarioActionPerform` -> `StepActionPerform` -> `ElementActionPerform` -> `LegacyActionContext.scenario()`.
`LegacyActionContext.service()` still returns `Optional.empty()` (no services until a later step).
Nothing writes to `SuiteContext` automatically; it is the explicit cross-scenario channel (section 1a).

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
  `elementSource()`; no `scenarioSource`/`reporter` yet (steps 6-7).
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

1. `JSONParser.parseScenario/parseEnvironment` take JSON content, but `SuiteActionPerform` passes
   file paths, so the CLI entry fails with an NPE. Tests read file content themselves; `DSAT` therefore
   has no end-to-end test. Not fixed. (Step 6.)
2. FIXED in step 3: a `Long` socket/connection timeout caused a `ClassCastException` (and B6 lost the
   first timeout). The example `env.json` has `socket_timeout`/`connection_timeout` = 5000 again.
3. CSV-loaded elements have `relatedElement == ""` (not null), so the `relatedElement == null`
   rules never fire for CSV data (they do for SQLite). Left as is on purpose.
4. FIXED in step 4: `Element` is Lombok `@Data`, so `hashCode` covers mutable fields and
   `StaticVariables.isConfigured` keyed by `Element` was fragile. `StaticVariables` is deleted.

### 3.3 Housekeeping

- Do not touch `src/main/java/com/equbik/experiments` (decision 8.6). The user's staged deletion
  of `experiments/Main.java` is intentionally not in any commit.
- The gitignored local data under `src/main/resources/scenarios` still uses numeric action codes and
  needs a one-time conversion to names.
- Commit per step with the trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`;
  use `git add <paths>; git commit -m ... -- <paths>` so the staged `Main.java` deletion stays out.
- Keep CRLF in docs and sources; use edit/create tools; `core.autocrlf=true`.
- Do not create planning/notes markdown files other than this one.

## 4. Prompt to continue in a new chat

```
Context: Java / Maven test automation framework (DSAT) in C:\Users\Emil\IdeaProjects\DSAT2.
The architecture is decided. Read .docs\IMPLEMENTATION_PROGRESS.md first (steps 0-5 are done and
committed: 9f4abf1, b4891be, 4a0a8b5, c4c2fcb, 7461954, and the step 5 commit in `git log`), then
.docs\MODULAR_ARCHITECTURE_PROPOSAL.md: section 8 (decisions, final; they win over code sketches),
then section 5 (canonical input), section 3.4 (builder), section 6 (step 6) and the sections it refers to, and .docs\PROJECT_OVERVIEW.md for current-code facts.

Task: implement step 6 of section 6 only (Canonical input + scenario source SPI + Dsat builder), exactly as the proposal describes it.
Check section 6 of the proposal for the "done when" criteria and the exact scope before starting.

Rules: do not start step 7. Keep it compiling and behaviour-preserving; run mvn test (Maven is at
C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd, not on PATH).
One commit with the trailer "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>",
using a pathspec commit so the user's staged deletion of experiments/Main.java stays out. Use the
edit and create tools, keep CRLF. Do not touch src/main/java/com/equbik/experiments (decision 8.6).
Do not create markdown files except updating .docs\IMPLEMENTATION_PROGRESS.md at the end. Ask me
before deviating from the doc.
```
