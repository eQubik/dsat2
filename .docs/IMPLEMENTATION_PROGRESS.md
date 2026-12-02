# DSAT – Implementation progress (steps 0–3 of the modular architecture)

Status date: December 2, 2026. Spec: `MODULAR_ARCHITECTURE_PROPOSAL.md` (section 8 decisions win
over code sketches; section 6 is the step list). Current-code facts: `PROJECT_OVERVIEW.md`.

## 1. Done

| Step | Commit | Result |
|---|---|---|
| 0 Safety net | `9f4abf1` | Example in `src/test/resources/example/` (`env.json`, `scenario_ui.json`, `scenario_api.json`, `elements.csv`); JUnit 5.10.2 + surefire 3.2.5 in `pom.xml`; characterisation tests for CSV loading, element-per-step filtering, substitution rules, and a REST scenario against a local JDK `HttpServer` |
| 1 `api` package | `b4891be` | `com.equbik.dsat.api`: `Action`, `@DsatAction`, `ActionContext`, `ActionResult` (`success()`, `failed(msg)`, `of(...)`), `SimpleActionResult`, `Attachment`, `ExecutionInfo`, `ScenarioContext`, `SuiteContext`, `ExecutorSession`, `ExecutorPlugin`, `ExecutorConfig`, `ActionProvider`, `DsatPlugin`, `PluginRegistry`; `Element.attributes` + `attribute(name)` |
| 2 Action registry | `4a0a8b5` | `framework/actions/ActionRegistry` (lookup by executor + name only); `framework/behavior/LegacyBridge`; providers `behavior/selenium/SeleniumActions` (19 actions, executor `selenium`) and `behavior/restassured/RestActions` (5 actions, executor `restassured`); `ElementActionPerform` has no `Class.forName`/`instanceof`; `StaticVariables.action` deleted; `Element.actionType` is a raw `String`; sample data uses names; duplicate (executor, name) throws `IllegalStateException`; unknown name gives the 9.5f message |
| 3 Executor SPI | see `git log` (commit "Step 3") | `framework/executors/Selenium` and `RestAssured` are `ExecutorPlugin`s (types `selenium`, `restassured`); `ExecutorRegistry` (`builtIn()`, `register`, `open(environment, name, context)`) looks up by env key only, then by the entry's `type`; `EnvironmentExecutorConfig` implements `ExecutorConfig` (`as()` binds the raw node); `Environment.Executor` = `type` + raw `JsonNode`; typed configs `SeleniumLocalConfig`/`SeleniumRemoteConfig`/`RestAssuredConfig` live in `framework/environments` and are bound strictly (unknown properties fail); `ScenarioActionPerform(session, adapter, scenario)` closes the session in `finally` (`postJobs` gone; a failing `close()` is logged and does not hide the scenario outcome); `DSAT` opens a session per scenario via the registry; `Executor`, `ExecutorProvider`, `ExecutionProvider`, `Executions`, `StaticVariables.executors()` deleted |

`mvn test`: 82 tests, all green. Maven is not on PATH here:
`C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd` (3.8.1).
JDK 17; the pom targets 17 although the docs say Java 21.

## 2. Remaining (steps 4–9 of section 6, not started)

4 Context + generic substitution · 5 Element source SPI · 6 Canonical input +
scenario source SPI + `Dsat` builder · 7 Reporter SPI · 8 Maven split + standard bundle ·
9 External `plugins/` directory. Details and "done when" criteria: section 6 of the proposal.

Prerequisites for step 4 now in place: `ExecutorPlugin.open(config, ScenarioContext)` is called by
`ExecutorRegistry.open`, but `DSAT.performSuite` passes `null` as the context (the built-in plug-ins
ignore it). Step 4 must create the real `ScenarioContext` per scenario and pass it there.
`LegacyActionContext` has no Environment any more and `service()` returns `Optional.empty()`.

## 3. Notes

### 3.1 Design decisions taken in steps 0–3 (check against the doc)

- `PluginRegistry` is partial (agreed with the user): only `executor()` and `actions()`; no
  `elementSource`/`scenarioSource`/`reporter` yet.
- The api reuses `Element` and `Status` from the `framework` packages (they move in step 8).
- `ActionResult.of(...)` is an additive helper required by the legacy bridge.
- `LegacyActionContext.scenario()` throws `UnsupportedOperationException` until step 4.
- Substitution in `StepActionPerform.preConfigElements` is keyed by action name:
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
4. `Element` is Lombok `@Data`, so `hashCode` covers mutable fields and `StaticVariables.isConfigured`
   keyed by `Element` is fragile. Goes away with step 4.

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
The architecture is decided. Read .docs\IMPLEMENTATION_PROGRESS.md first (steps 0-3 are done and
committed: 9f4abf1, b4891be, 4a0a8b5, and the "Step 3" commit, see git log), then
.docs\MODULAR_ARCHITECTURE_PROPOSAL.md: section 8 (decisions, final; they win over code sketches),
then sections 4.3, 5.1 and 6 (step 4), and .docs\PROJECT_OVERVIEW.md for current-code facts and
bugs C2, C3, C5, B13. Also read the parallel-execution proposal (PARALLEL_EXECUTION_PROPOSAL.md),
step 4 is the same work.

Task: implement step 4 of section 6 only (Context + generic substitution):
- ScenarioContext replaces the StaticVariables state (ids, isConfigured, sharedData, tabs);
  DSAT.performSuite creates it per scenario and passes it to ExecutorRegistry.open (now null);
- substitution on element copies, generic (no action codes/names in StepActionPerform);
- REST url/token logic moves to RestActions.prepare;
- keep the existing tests green and add tests for the context and the substitution.

Rules: do not start step 5. Keep it compiling and behaviour-preserving; run mvn test (Maven is at
C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd, not on PATH).
One commit with the trailer "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>",
using a pathspec commit so the user's staged deletion of experiments/Main.java stays out. Use the
edit and create tools, keep CRLF. Do not touch src/main/java/com/equbik/experiments (decision 8.6).
Do not create markdown files except updating .docs\IMPLEMENTATION_PROGRESS.md at the end. Ask me
before deviating from the doc.
```
