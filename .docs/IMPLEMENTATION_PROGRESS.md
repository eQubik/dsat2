# DSAT – Implementation progress (steps 0–2 of the modular architecture)

Status date: December 2, 2026. Spec: `MODULAR_ARCHITECTURE_PROPOSAL.md` (section 8 decisions win
over code sketches; section 6 is the step list). Current-code facts: `PROJECT_OVERVIEW.md`.

## 1. Done

| Step | Commit | Result |
|---|---|---|
| 0 Safety net | `9f4abf1` | Example in `src/test/resources/example/` (`env.json`, `scenario_ui.json`, `scenario_api.json`, `elements.csv`); JUnit 5.10.2 + surefire 3.2.5 in `pom.xml`; characterisation tests for CSV loading, element-per-step filtering, substitution rules, and a REST scenario against a local JDK `HttpServer` |
| 1 `api` package | `b4891be` | `com.equbik.dsat.api`: `Action`, `@DsatAction`, `ActionContext`, `ActionResult` (`success()`, `failed(msg)`, `of(...)`), `SimpleActionResult`, `Attachment`, `ExecutionInfo`, `ScenarioContext`, `SuiteContext`, `ExecutorSession`, `ExecutorPlugin`, `ExecutorConfig`, `ActionProvider`, `DsatPlugin`, `PluginRegistry`; `Element.attributes` + `attribute(name)` |
| 2 Action registry | `4a0a8b5` | `framework/actions/ActionRegistry` (lookup by executor + name only); `framework/behavior/LegacyBridge`; providers `behavior/selenium/SeleniumActions` (19 actions, executor `selenium`) and `behavior/restassured/RestActions` (5 actions, executor `restassured`); `ElementActionPerform` has no `Class.forName`/`instanceof`; `StaticVariables.action` deleted; `Element.actionType` is a raw `String`; sample data uses names; duplicate (executor, name) throws `IllegalStateException`; unknown name gives the 9.5f message |

`mvn test`: 51 tests, all green. Maven is not on PATH here:
`C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd` (3.8.1).
JDK 17; the pom targets 17 although the docs say Java 21.

## 2. Remaining (steps 3–9 of section 6, not started)

3 Executor SPI · 4 Context + generic substitution · 5 Element source SPI · 6 Canonical input +
scenario source SPI + `Dsat` builder · 7 Reporter SPI · 8 Maven split + standard bundle ·
9 External `plugins/` directory. Details and "done when" criteria: section 6 of the proposal.

Already in place as prerequisites for step 3: `Execution extends ExecutorSession`;
`SeleniumBrowser.type()` = `selenium`, `RestAssuredSetup.type()` = `restassured`; `close()`
implemented on both. `ExecutorPlugin`/`ExecutorConfig` exist as interfaces but nothing implements them.

Step 3 must still do: merge `Selenium`/`RestAssured` executors into `ExecutorPlugin`s; raw executor
config (`Environment.Executor` = `type` + raw node); lookup by env key only; `close()` in `finally`
(`postJobs` in `ScenarioActionPerform` is untouched); fix the `Long` timeout cast (see 3.2).

## 3. Notes

### 3.1 Design decisions taken in steps 0–2 (check against the doc)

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

### 3.2 Pre-existing bugs found, not fixed

1. `JSONParser.parseScenario/parseEnvironment` take JSON content, but `SuiteActionPerform` passes
   file paths, so the CLI entry fails with an NPE. Tests read file content themselves. (Step 6.)
2. A `Long` socket/connection timeout in `RestAssuredSetup.setParam` causes a `ClassCastException`;
   the example env has no timeouts because of this. Related to B6. (Step 3.)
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
The architecture is decided. Read .docs\IMPLEMENTATION_PROGRESS.md first (steps 0-2 are done and
committed: 9f4abf1, b4891be, 4a0a8b5), then .docs\MODULAR_ARCHITECTURE_PROPOSAL.md: section 8
(decisions, final; they win over code sketches), then sections 3.3, 4.1, 5.2 and 6 (step 3),
and .docs\PROJECT_OVERVIEW.md for current-code facts and bugs C6, C7, C8, C9, B3, B7.

Task: implement step 3 of section 6 only (Executor SPI):
- merge the Selenium/RestAssured executors into ExecutorPlugin implementations (SeleniumBrowser and
  RestAssuredSetup stay ExecutorSession implementations);
- raw executor config: Environment.Executor holds only `type` + the raw node;
- executor lookup by env key only (drop the `type` + `remote` fallback);
- close() in a finally block (replace the postJobs logic in ScenarioActionPerform);
- fix the Long timeout ClassCastException in RestAssuredSetup (see progress doc 3.2) and restore
  the timeouts in src/test/resources/example/env.json if the tests show it works;
- keep the existing characterisation tests green; add tests for the executor lookup and close().

Rules: do not start step 4. Keep it compiling and behaviour-preserving; run mvn test (Maven is at
C:\Program Files\JetBrains\IntelliJ IDEA 2022.1.2\plugins\maven\lib\maven3\bin\mvn.cmd, not on PATH).
One commit with the trailer "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>",
using a pathspec commit so the user's staged deletion of experiments/Main.java stays out. Use the
edit and create tools, keep CRLF. Do not touch src/main/java/com/equbik/experiments (decision 8.6).
Do not create markdown files except updating .docs\IMPLEMENTATION_PROGRESS.md at the end. Ask me
before deviating from the doc.
```
