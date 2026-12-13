# DSAT - Data Structured Automation Testing
## Complete Project Analysis & Roadmap

**Last Updated:** November 28, 2026  
**Version:** 0.3.0  
**Author:** Emil Vasilyev  
**Status:** Active Development  
**Verified against:** source at commit `6a14927` (by reading the code; the suite was not executed for this review)

---

## 📋 Executive Summary

**DSAT** is a test automation framework that shifts away from traditional Page Object Model (POM) patterns toward **data-driven test design**. Instead of creating numerous test classes and methods, testers describe test "elements" in a data structure (CSV or SQLite) and reference them from JSON scenarios.

**Core Philosophy:** "Move from code-heavy testing to data-driven testing"

**Current state in one paragraph:** the Selenium (Chrome) path is functional. The RestAssured path is currently inconsistent because of an action-code mismatch (see [Known Bugs](#-known-bugs), B1). There are no automated tests, no CI, and several correctness issues that should be fixed before new features are added.

---

## 🎯 Project Purpose

DSAT targets the **maintenance overhead and learning curve** of classic test automation, where QA engineers must:
- Build and maintain class hierarchies (POM)
- Write repetitive test methods
- Handle dependencies and configuration in code

**DSAT's approach:** decouple test logic (Java action classes) from test definition (data rows + JSON scenarios).

---

## 🏗️ Architecture Overview

### High-Level Flow
```
Launcher (CLI entry point)
    ↓
DSAT (orchestrator)
    ├─ SuiteActionPerform (parse config & scenarios)
    │   ├─ Parses scenario JSON files
    │   ├─ Parses environment JSON
    │   ├─ Builds executor map (selenium.local / selenium.remote / restassured)
    │   └─ Builds AdapterConfig (CSV or SQLite)
    │
    ├─ For each scenario: AdapterProvider → Adapter (elements per step)
    │
    ├─ performSuite(): for each scenario, sequentially
    │   └─ ScenarioActionPerform
    │       ├─ Creates Execution (SeleniumBrowser / RestAssuredSetup)
    │       ├─ For each step: StepActionPerform
    │       │   ├─ Pre-configures elements (variable substitution, by action code)
    │       │   └─ For each element: ElementActionPerform
    │       │       └─ Loads the action class by reflection and calls takeAction()
    │       └─ postJobs() (quit browser if quit_driver = true)
    │
    └─ getSuiteResult(): writes results/<suite-uuid>.json
```

### Core Components

#### 1. `Launcher`
- CLI entry point: `<env.json> <scenario1.json> [scenario2.json ...]`
- Calls `performSuite()` then `getSuiteResult()`
- No argument validation (see B10)

#### 2. `DSAT` (orchestrator)
- Builds `Map<Scenario, Adapter>` and the executor map
- `performSuite()` runs scenarios one at a time
- `getSuiteResult()` writes the JSON report and returns `SuiteResult`
- Picks the executor from the scenario's `executor.name` + `executor.remote`

#### 3. `SuiteActionPerform` (configuration & parsing)
- Validates each scenario has `name`, `executor.name` and at least one step
- From env.json takes the **first** executor of each kind and registers it under a fixed key:
  - `selenium.remote` (type `selenium`, `remote: true`)
  - `selenium.local` (type `selenium`, `remote: false`)
  - `restassured`
- Executor classes (`Selenium`, `RestAssured`) are instantiated by reflection

#### 4. `ScenarioActionPerform`
- Creates the `Execution` in its constructor (this opens the browser)
- Runs steps in order, then `postJobs()`

#### 5. `StepActionPerform`
- Substitutes step variables into elements — **only for specific action codes**, not generically (see [Variable Substitution](#variable-substitution))
- Runs the step's elements in order, passing the previous action status forward

#### 6. `ElementActionPerform`
- Runs the action only if the previous status is `Success` or `Null`; otherwise produces a `Skipped` result
- Resolves the class `behavior.selenium.<ActionName>` or `behavior.restassured.<ActionName>` by reflection

#### 7. Adapter system
- **CSV** (`"adapter": "csv"`) — `MapCSVElements`, Apache Commons CSV, header row required
- **SQLite** (`"adapter": "db"`) — `MapSQLiteElements`, `SELECT * FROM <table>`; table defaults to `auto_elements`
- Both load **all** elements, then `ElementsPerStep` filters by scenario + step + name in memory. `QueryDBElements` (query-based retrieval) is commented out/deprecated.

#### 8. Executions
- **`SeleniumBrowser`** — Chrome only. Local (`ChromeLocal`, needs `driver` + `chromium` paths) or remote (`ChromeRemote`, `RemoteWebDriver` against `host_name` + `host_port`). Uses an explicit `WebDriverWait`, opens `resource_url`, maximizes the window.
- **`RestAssuredSetup`** — sets the global `baseURI` and optional socket/connection timeouts.

#### 9. Action classes
All implement `TakeAction.takeAction()` and return an `ActionResult`.

**Selenium** (`behavior/selenium`): `ClickElement`, `SendKeys`, `GetSimpleText`, `ClickEnter`, `FocusAndClick`, `ThreadSleep`, `IframeSwitch`, `DefaultFrame`, `ClickTab`, `UploadFile`, `SetCurrentWindow`, `ChangeBrowserTab`, `ClickJS`, `JSExecutor`, `GetLocalStorage`, `RobotKeys`, `RobotEnter`, `ClickStaleElement`

Helpers (`behavior/selenium/advanced`): `AWebElement` (applies `GlobalHighlight` and `GlobalSleep` before each action)

**RestAssured** (`behavior/restassured`): `GETRequest`, `POSTRequest`, `PUTRequest`, `DELETERequest`, `SetGlobalHeader`

Helpers: `TakeActionRestAssured` (shared request logic), `ResponseVerify` (collects response code, timing and body into the result — it is **not** an action and asserts nothing)

#### 10. Models
See [Data Structures](#-data-structures-used).

---

## 📁 Project Structure

```
DSAT2/
├── src/main/
│   ├── java/com/equbik/
│   │   ├── Launcher.java                    # Entry point
│   │   ├── DSAT.java                        # Orchestrator
│   │   └── framework/
│   │       ├── adapters/                    # CSV, SQLite adapters
│   │       ├── behavior/                    # Actions (selenium, restassured)
│   │       ├── executions/                  # SeleniumBrowser, RestAssuredSetup, Chrome drivers
│   │       ├── executors/                   # Executor configs (Selenium, RestAssured)
│   │       ├── models/                      # element_model, input_models, output_models
│   │       ├── perform/                     # Suite/Scenario/Step/Element performers
│   │       └── services/                    # JSONParser, StaticVariables, StatusMessage, dictionaries
│   │
│   └── resources/
│       ├── META-INF/MANIFEST.MF
│       ├── Scheme.png                       # Architecture diagram
│       └── scenarios/                       # ⚠️ *.json and *.csv here are gitignored (local only)
│
├── results/                                 # Generated reports (gitignored)
├── pom.xml
├── README.md
└── PROJECT_OVERVIEW.md                      # This file
```

`../src/test` exists but is empty.

---

## 🔧 Configuration Files Explained

### 1. `env.json` — Environment

```json
{
  "executor": {
    "selenium": {
      "type": "selenium",
      "remote": false,
      "resource_url": "https://...",
      "wait": "10",
      "driver": "path/to/chromedriver",
      "chromium": "path/to/chrome",
      "args": ["--remote-allow-origins=*"],
      "quit_driver": true,
      "highlight": { "color": "black", "border": 3 },
      "sleep": { "sec": 2 }
    },
    "restassured": {
      "type": "restassured",
      "base_url": "http://localhost:8080",
      "socket_timeout": 5000,
      "connection_timeout": 5000
    }
  },
  "adapter": {
    "adapter": "csv",
    "adapter_path": "path/to/elements.csv"
  }
}
```

| Key | Applies to | Notes |
|---|---|---|
| `type` | all | `selenium` or `restassured` |
| `remote` | selenium | `true` → `RemoteWebDriver` |
| `resource_url` | selenium | Required; opened on start |
| `wait` | selenium | Required; seconds for the explicit `WebDriverWait` (string holding a number) |
| `driver`, `chromium` | selenium local | Both required for local Chrome |
| `host_name`, `host_port` | selenium remote | Joined into the hub URL: `host_port` may be `4444`, `4444/wd/hub`, `:4444/wd/hub` or `/wd/hub`; a `host_name` without a scheme gets `http://` (B9 fixed) |
| `args` | selenium | Chrome arguments (e.g. `--headless=new`) |
| `quit_driver` | selenium | Quit the browser after the scenario |
| `highlight` | selenium | Optional element highlighting |
| `sleep.sec` | selenium | Optional fixed pause before **every** action |
| `base_url` | restassured | Required |
| `socket_timeout`, `connection_timeout` | restassured | Optional (see B6) |
| `adapter.adapter` | adapter | `csv` or `db` |
| `adapter.adapter_path` | adapter | CSV file path, or SQLite file path (prefixed with `jdbc:sqlite:`) |
| `adapter.table` | adapter (db) | Optional; default `auto_elements` |

⚠️ The Selenium executor entry must currently be keyed exactly `"selenium"` — `AWebElement` looks it up by that literal name (see B7).

### 2. Elements (CSV / SQLite)

```csv
id,scenario,step,name,marker,action_type,code,value,related_element
1,framework,google_main_page,search_bar_click,"//textarea[@name='q']",1,,,
2,framework,google_main_page,search_bar_write,"//textarea[@name='q']",2,,$SEARCH,
```

- `id` — unique identifier (also the key for data shared between elements)
- `scenario` — must equal the scenario JSON `name`
- `step` — must equal a `step_name` in that scenario
- `name` — referenced from the step's `elements` list
- `marker` — XPath (UI), endpoint path (API), header name (`SetGlobalHeader`), or storage key (`GetLocalStorage`)
- `action_type` — numeric code, see [Action Codes](#action-codes)
- `code` — JSON body (POST/PUT) or JavaScript (`JSExecutor`)
- `value` — a variable placeholder (e.g. `$SEARCH`) or literal value
- `related_element` — `id` of another element whose stored result is needed (created entity id, or stored token)

### 3. Scenario JSON

```json
{
  "description": "My test scenario",
  "name": "scenario_name",
  "executor": { "name": "selenium", "remote": false },
  "steps": [
    {
      "step_name": "step_1",
      "elements": ["element_1", "element_2"],
      "variables": { "$SEARCH": "automation testing" }
    }
  ]
}
```

- `executor.name` — `selenium` or `restassured`; `executor.remote` selects `selenium.remote` vs `selenium.local`
- `variables` — optional, scoped to that step only

### Variable Substitution

Substitution is **not generic**. `StepActionPerform.preConfigElements` applies it per hard-coded action code:

| Codes | What is substituted |
|---|---|
| 2, 8, 13, 25 | `value` is replaced by the variable it names (only if that variable exists; otherwise the literal `$NAME` is used) |
| 7, 12 | the placeholder inside `marker` is replaced by the variable value |
| 19 | every variable key found in `code` is replaced |
| 20, 22 | `marker` becomes `marker + "/" + value` (when no `related_element`) |
| 21 | both of the above |
| 24 | `value` is set from `StaticVariables.sharedData[related_element]` |

Data is passed **between** steps/scenarios not through variables but through static maps: `StaticVariables.ids` (id returned by a POST, keyed by element id) and `StaticVariables.sharedData` (e.g. a token read by `GetLocalStorage`).

### Action Codes

Source of truth: `StaticVariables.action(int)`.

| Code | Action | Code | Action |
|---|---|---|---|
| 1 | ClickElement | 13 | UploadFile |
| 2 | SendKeys | 14 | SetCurrentWindow |
| 3 | GetSimpleText | 15 | ChangeBrowserTab |
| 4 | ClickEnter | 16 | ClickJS |
| 5 | FocusAndClick | 17 | JSExecutor |
| 23 | GetLocalStorage |
| 7 | GetSimpleText (marker substitution) | 25 | RobotKeys |
| 8 | ThreadSleep | 26 | RobotEnter |
| 9 | IframeSwitch | 27 | ClickStaleElement |
| 10 | DefaultFrame | **118** | GETRequest |
| 11 | ClickTab | **119** | POSTRequest |
| 12 | ClickElement (marker substitution) | **120** | GETRequest (by id) |
| | | **121** | PUTRequest |
| | | **122** | DELETERequest |
| | | **124** | SetGlobalHeader |

⚠️ **REST codes are inconsistent across the code base.** Commit `6a14927` moved them from 18–24 to 118–124 in `StaticVariables`, but `StepActionPerform` still pre-configures 19–24 and the local sample `elements.csv` still uses 18–22. See B1.

---

## 📊 Data Flow Example

### UI scenario (Selenium) — local sample `sc12.json` (`mygov`)

```
├─ Executor: selenium (local)
├─ Step entry_page
│  ├─ close_popup      (id 16) → ClickElement
│  └─ entry_login_btn  (id 15) → ClickElement
├─ Step asanlogin_page   variables: $PIN, $PASS
│  ├─ by_pin_page      (id 17) → ClickElement
│  ├─ pin_input        (id 18) → SendKeys $PIN
│  ├─ pass_input       (id 19) → SendKeys $PASS
│  └─ enter_btn        → no such element in elements.csv (it is named
│                        enter_by_pin_btn) → silently dropped (see B4)
└─ Step main_page        variables: $SEC
   ├─ sleep            (id 24) → ThreadSleep $SEC
   └─ get_token        (id 21) → GetLocalStorage → sharedData["21"]
```

### API scenario (RestAssured) — local sample `sc1.json` (`dsat`), intended flow

```
├─ Executor: restassured (base_url from env.json)
└─ Step dsat_users
   ├─ get_all         → GET    /api/v1/users
   ├─ post_user_dsat  → POST   /api/v1/users   (body from `code`; returned id stored in ids["10"])
   ├─ get_by_id       → GET    /api/v1/users/{id of element 10}
   ├─ put_user_dsat   → PUT    /api/v1/users/{id}
   ├─ delete_by_id    → DELETE /api/v1/users/{id}
   └─ get_all         → GET    /api/v1/users
```

This flow does not work with the current code and sample data (B1). The sample also defines `$PUT_*` variables while the PUT body uses `$USERNAMEC`-style placeholders, so the PUT body would not be substituted.

### Failure semantics
- An action that fails returns `Failed`; every following action in that step **and in all later steps of the same scenario** is `Skipped`. The next scenario starts clean.
- A REST action is `Failed` when the HTTP status is 400 or more, unless the element's `expected_status` attribute says otherwise (e.g. `expected_status=404`, `4xx,5xx`); B8 is fixed (the line was written before it).
- Configuration-type errors (unknown action, empty step, reflection failure) throw and **abort the whole suite without writing a report** (B3).

### Output
`results/<suite-uuid>.json`:

```
SuiteResult { suiteName, scenarioResultsList[] }
  ScenarioResult { scenarioName, stepResultsList[] }
    StepResult { stepName, actionResultsList[] }
      ActionResult { status, transaction, startTime, endTime, executionContent{} }
```

`executionContent` holds `actionInfo` plus page title/URL (Selenium) or content type, headers, cookies, response code, timing and body (RestAssured). Status exists only at action level.

---

## 🚀 Current Capabilities

- ✅ Selenium UI automation on Chrome, local or remote (`RemoteWebDriver`)
- ✅ Element highlighting and global per-action pause
- ✅ REST actions: GET, POST, PUT, DELETE, one global header (subject to B1)
- ✅ CSV and SQLite element sources
- ✅ Passing a created entity id / stored token between elements
- ✅ JSON report with action-level status and timings
- ✅ Logging via `java.util.logging` (default configuration; `fine` messages are hidden by default)
- ✅ Typed exceptions per layer (`AdapterException`, `ExecutorException`, `ExecutionException`, `ScenarioActionException`, `StepActionException`, `ElementActionException`)
- ✅ Executable fat jar via `maven-assembly-plugin`

---

## ❌ Current Limitations

### Framework
1. **Sequential execution only**
2. **No assertions** — no "verify element/text/response" action; `GetSimpleText` reads text but nothing compares it; HTTP status is not checked
3. **Substitution tied to action codes** — adding an action usually means editing `StepActionPerform`
4. **No retry / recovery** — apart from `ClickStaleElement`, which is itself faulty (B2)
5. **No screenshots or video**
6. **No suite/scenario/step status roll-up**, and the process exit code does not reflect failures
7. **Global mutable state** (`StaticVariables`, RestAssured statics) shared across scenarios

### Technology
1. **Chrome only**
2. **Manual driver management** — explicit `driver` and `chromium` paths (the local sample uses absolute Windows paths)
3. **Remote execution exists but is basic** — Chrome options only, no capabilities/credentials for cloud grids
4. **No Playwright / Appium**

### Code quality
1. **No tests** (`../src/test` is empty)
2. **Magic numbers** — action codes are bare ints in two places that have drifted apart
3. **Reflection by class name** — typos surface only at run time
4. **Duplicated boilerplate** across Selenium action classes
5. **Elements are mutated in place** during substitution

### DevOps
1. No CI workflow, no Dockerfile
2. No example suite in the repository (samples are gitignored)
3. JSON-only reporting

---

## 🐞 Known Bugs

Found by code review; each should be confirmed with a test when fixed.

| # | Severity | Where | Problem |
|---|---|---|---|
| B1 | 🔴 High | `StaticVariables.action`, `StepActionPerform.preConfigElements`, element data | REST codes are 118–124 in the action map but 19–24 in pre-configuration and 18–22 in sample data. With old codes the action name is `null` and the suite aborts ("Mentioned Action is not available"). With new codes the action runs but body/marker/token substitution is skipped. |
| B2 | 🔴 High | `ClickStaleElement` | The retry counter only decrements on `StaleElementReferenceException`. After a successful click the loop clicks again indefinitely; after three stale failures it reports `Success` without having clicked. |
| B3 | 🔴 High | `DSAT.performSuite`, `ScenarioActionPerform.startScenario` | Exceptions thrown mid-run propagate out: no report is written and `postJobs()` is skipped, leaving the browser open. |
| B4 | 🟠 Medium | `ElementsPerStep.getStepElements` | Element names with no match are silently dropped, so a typo makes a step pass with fewer actions. |
| B5 | 🟠 Medium | `StepActionPerform.setHTTPMarker` | For codes 20/22 with no `related_element` and no matching variable, the marker becomes `.../null`. |
| B6 | 🟠 Medium | `RestAssuredSetup` | Each timeout setter assigns a fresh `RestAssured.config`, so setting both keeps only the connection timeout. |
| B7 | 🟠 Medium | `AWebElement` | Reads highlight/sleep from `environment.getExecutor().get("selenium")`; any other key name causes a `NullPointerException`. |
| B8 | 🟠 Medium | `TakeActionRestAssured` | 4xx/5xx responses count as `Success`. POST additionally requires an integer `id` in the JSON response, otherwise it is `Failed`. |
| B9 | 🟡 Low | `ChromeRemote` | URL is `hostName + hostPort` with no separator. |
| B10 | 🟡 Low | `Launcher` | No arguments → `ArrayIndexOutOfBoundsException` instead of a usage message. |
| B11 | 🟡 Low | `DSAT.scenariosElements` | Scenarios are keys of a map and `Scenario` is a mutable Lombok `@Data` class; passing an identical scenario twice runs it once. |
| B12 | 🟡 Low | `SetGlobalHeader` | Replaces the global request specification, so only one global header can be active. |
| B13 | 🟡 Low | `StaticVariables.uuidGeneration()` | Name-based UUID derived from the current timestamp; two calls in the same clock tick return the same id. |
| B14 | 🟡 Low | `StepActionPerform` / `ScenarioActionPerform` logging | Step variables (which may hold credentials) are logged at `info`. |

---

## 🔄 Data Structures Used

```java
class Element {
    Integer id;
    String scenario;
    String step;
    String name;
    String marker;
    Action actionType;        // { String actionName; int actionType; }
    String code;
    String value;
    String relatedElement;
}

class Scenario {
    String description;
    String name;
    Executor executor;        // { String name; boolean remote; }
    List<Step> steps;
}

class Step {
    String stepName;                  // JSON: step_name
    List<String> elements;
    Map<String, String> variables;
}

class SuiteResult    { String suiteName;    LinkedList<ScenarioResult> scenarioResultsList; }
class ScenarioResult { String scenarioName; LinkedList<StepResult> stepResultsList; }
class StepResult     { String stepName;     LinkedList<ActionResult> actionResultsList; }

class ActionResult {
    Map<String, String> executionContent;
    Status status;            // Success | Failed | Skipped | Null
    String transaction;
    String startTime;         // UTC, ISO local date-time
    String endTime;
}
```

---

## 🎓 Supported Use Cases

### ✅ Reasonable today
1. Simple web UI flows on Chrome (clicks, typing, iframes, tabs, uploads, JS)
2. Login flows needing native key input (`RobotKeys`, `RobotEnter`)
3. Smoke-level navigation checks where "the element was found and acted on" is the assertion
4. Small suites maintained by people comfortable editing CSV/JSON

### ⚠️ Limited or not yet possible
1. REST CRUD flows — designed for, blocked by B1 and lacking status assertions
2. Anything requiring explicit verification of text or response content
3. Parallel or large suites
4. Non-Chrome browsers, mobile, desktop applications
5. Cloud grids needing credentials/capabilities
6. Performance or visual testing

---

## 🧭 Reviewer's Vision: Stabilize → Simplify → Scale

The roadmap below adds large features (Playwright, Appium, parallelism, dashboards). My recommendation is to **not start any of them yet**. The core has a broken REST path, no assertions and no tests; every new executor would inherit those problems. The order I would follow:

### Phase 0 — Make it correct (about 1–2 weeks)

**0.1 One source of truth for actions (fixes B1, removes magic numbers).**
Replace the int map and the `if (typeId == …)` chain with an enum that carries both the class and the pre-configuration rule. Keep the old REST codes as aliases so existing CSV/DB data keeps working:

```java
public enum ActionType {
    CLICK(1, "ClickElement", Prep.NONE),
    SEND_KEYS(2, "SendKeys", Prep.VALUE),
    POST(119, "POSTRequest", Prep.CODE, 19),
    GET_BY_ID(120, "GETRequest", Prep.HTTP_MARKER, 20),
    // ...
    ;
    // code, className, prep, legacy aliases; static Map<Integer, ActionType> lookup
}
```

Unknown codes should fail at load time with the element id in the message, not at execution time with a `null` class name. Whether 18–24 or 118–124 is canonical is the author's call; the important part is that the action map, the pre-configuration and the data agree.

**0.2 Fix `ClickStaleElement` (B2).**

```java
for (int attempt = 1; ; attempt++) {
    try {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath(element.getMarker()))).click();
        break;
    } catch (StaleElementReferenceException e) {
        if (attempt == 3) throw e;
    }
}
```

Re-locating inside the loop matters: retrying on the same stale reference can never succeed.

**0.3 Always produce a report and always clean up (B3).**
Wrap step execution in `try/finally` so `postJobs()` runs, and convert unexpected exceptions into a `Failed` `ActionResult` instead of letting them escape. Have `Launcher` exit non-zero when any action failed — without that, CI integration is meaningless.

**0.4 Fail loudly on bad data (B4, B5, B10).**
Unmatched element names, missing variables for a placeholder, and missing CLI arguments should each produce a clear error naming the scenario/step/element.

**0.5 Small targeted fixes.**
- B6: build one `RestAssuredConfig` with both timeouts.
- B7: give `AWebElement` the executor config actually selected for the scenario.
- B9: build the remote URL properly (or accept a single `hub_url`).
- B11: hold scenarios in a list of pairs instead of a map keyed by a mutable object.
- B12: add to the existing request specification instead of replacing it.
- B13: `UUID.randomUUID()`.
- B14: mask variable values in logs.

**0.6 Add assertions (B8 and limitation 2).**
This is the biggest functional gap: a test framework that cannot assert. Minimum set:
- `VerifyText` / `VerifyElementPresent` for Selenium
- expected HTTP status for REST actions (e.g. a new `expected` column, defaulting to "any 2xx")
- optional JSON-path equality check on the response body

**0.7 Tests for the framework itself.**
JUnit 5 for `JSONParser`, both adapters, `ElementsPerStep`, substitution and the action registry — all testable without a browser. Use WireMock for the REST actions. Commit a small self-contained example suite under a non-ignored path so a fresh clone can run something.

### Phase 1 — Simplify and speed up

| Area | Today | Proposal | Benefit |
|---|---|---|---|
| Fixed sleeps | `sleep.sec` pauses before every action; | Prefer explicit waits; keep global sleep as a debug-only option | Usually the largest run-time saving |
| Driver setup | Explicit `driver`/`chromium` paths | Make both optional and let Selenium Manager (built into Selenium 4.6+) resolve them | Removes machine-specific paths; unblocks CI/Docker |
| Element loading | Whole CSV/table re-read per scenario; linear scan per element name | Load once per suite, index by `(scenario, step, name)` | Scales with element count |
| Action map | `HashMap` rebuilt on every `action()` call | Static registry (see 0.1) | Minor, but free |
| Reflection | `Class.forName` + constructor lookup per action | Registry of factories (`Map<ActionType, ActionFactory>`), or cache constructors | Compile-time safety, faster |
| Substitution | Per-code rules, mutates shared `Element` | Generic `$VAR` replacement across `marker`, `value`, `code` on a **copy** of the element | New actions need no core edits; safe reuse of elements |
| Shared state | Static maps in `StaticVariables`, RestAssured statics | A `ScenarioContext`/`SuiteContext` object passed to actions; per-request `RequestSpecification` | Prerequisite for parallel execution |
| Selenium actions | Same constructor/try-catch/result boilerplate in ~19 classes | Abstract base class with a template method | Less code, uniform error handling |
| Results | Status only per action | Roll-up status and duration per step/scenario/suite | Readable reports, CI gating |
| Logging | JUL defaults | Ship a `logging.properties`; moving to SLF4J is optional, not urgent | Control over verbosity |

### Phase 2 — Scale
Only after the above: parallel execution (cheap once state is no longer static — the drivers are already `ThreadLocal`), CI workflow + Docker (trivial once driver paths are gone and headless works), then additional executors.

### What I would drop or defer
- **Dashboard (React + PostgreSQL)** and a **performance-testing module** are separate products; an Allure/HTML report covers the need at a fraction of the cost.
- **BDD/Cucumber** contradicts the core idea (data instead of code/DSL); defer until users ask.
- **Playwright before stabilization** would double the surface of every bug above.

---

## 🛠️ Upgrade Recommendations (after Phase 0)

### 🔴 High priority

1. **Assertions and expected-status checks** — see 0.6. Effort: low–medium.
2. **Generic variable substitution + action registry** — see 0.1 and Phase 1. Effort: medium.
3. **Retry/recovery policy** — one configurable retry wrapper for transient Selenium exceptions instead of per-action variants. Effort: low–medium.
4. **CI readiness** — Selenium Manager, headless via `args`, non-zero exit code, GitHub Actions workflow. Effort: low.
5. **Parallel scenario execution** — `ExecutorService` over scenarios with a configurable pool; requires removing static state first. Effort: medium.

### 🟠 Medium priority

6. **Screenshot on failure** — attach the path to `executionContent`. Effort: low.
7. **HTML reporting** — Allure or a simple generated page from the existing JSON. Effort: medium.
8. **Docker** — image plus `docker-compose` with Selenium Grid. Effort: low.
9. **More browsers** — Firefox/Edge behind the existing local/remote split. Effort: low–medium.
10. **Secrets handling** — resolve `${ENV_VAR}` in variables and env.json. Effort: low.

### 🟡 Lower priority

11. **Playwright executor**
12. **Appium executor**
13. **Cloud grid capabilities** (BrowserStack, Sauce Labs) on top of the remote driver
14. **Plugin loading for custom actions** from external jars
15. **Test data setup/cleanup hooks**

Effort estimates are rough guesses, not measured.

---

## 🧩 Adding a Custom Action (today)

`ElementActionPerform` needs no change — actions are found by reflection.

1. Create a class in `behavior.selenium` (constructor `(Execution, Element, AWebElement)`) or `behavior.restassured` (constructor `(Execution, Element)`) implementing `TakeAction`.
2. Register a numeric code → class name in `StaticVariables.action()`.
3. If it needs variable substitution, add its code to the matching branch in `StepActionPerform.preConfigElements`.

---

## 📋 Modernization Checklist

### Correctness (Phase 0)
- [ ] B1 action-code unification
- [ ] B2 `ClickStaleElement` loop
- [ ] B3 report + cleanup on failure, non-zero exit code
- [ ] B4/B5/B10 validation errors
- [ ] B6–B14
- [ ] Assertion actions and HTTP status checks

### Code quality
- [ ] Unit tests for parser, adapters, substitution, registry
- [ ] Integration tests (WireMock for REST, headless Chrome for UI)
- [ ] Action codes as enum
- [ ] Base class for Selenium actions
- [ ] Remove static mutable state
- [ ] Javadoc for public API

### DevOps
- [ ] GitHub Actions workflow
- [ ] Dockerfile / docker-compose with Selenium Grid
- [ ] Coverage (JaCoCo), dependency vulnerability check
- [ ] Committed example suite

### Dependencies
- [ ] Review versions (Selenium 4.18.1, RestAssured 5.4.0, Jackson 2.17.0, Lombok 1.18.30, commons-csv 1.10.0, sqlite-jdbc 3.45.1.0)
- [ ] Set Lombok scope to `provided`

---

## 🔐 Security Considerations

1. ⚠️ **Credentials in scenario files** — variables such as PINs/passwords are stored in plain text in scenario JSON. The sample files are gitignored, which is the only protection.
2. ⚠️ **Credentials in logs** — step variables are logged at `info` (B14).
3. ⚠️ **Sensitive data in reports** — REST results include response headers, cookies and bodies; tokens can end up in `../results` (gitignored, but shared when reports are shared).
4. ⚠️ **No input validation** of file paths and URLs.
5. ℹ️ The SQLite table name is concatenated into the query. It comes from the local env.json, so risk is low, but it should be validated.

**Recommendations:** resolve secrets from environment variables, mask them in logs and reports, and add an option to redact response headers/cookies.

---

## 📈 Suggested Sequence for the Next 12 Months

### Q1 2027
- [ ] Phase 0 complete (bugs, assertions, tests)
- [ ] Action registry + generic substitution
- [ ] CI workflow, headless, Selenium Manager

### Q2 2027
- [ ] Remove static state, parallel execution
- [ ] Screenshots on failure, HTML report
- [ ] Docker

### Q3 2027
- [ ] More browsers, cloud grid capabilities
- [ ] Playwright executor
- [ ] Secrets handling

### Q4 2027
- [ ] Appium executor
- [ ] Plugin loading for custom actions
- [ ] v1.0 release

---

## 🚀 Quick Start

```bash
mvn clean package

java -jar target/dsat-0.2.0-jar-with-dependencies.jar \
    path/to/env.json \
    path/to/scenario1.json [path/to/scenario2.json ...]
```

Notes:
- A fresh clone contains **no** sample env/scenario/element files (`src/main/resources/scenarios/*.json` and `*.csv` are gitignored); create your own from the templates above.
- A local Selenium run needs a chromedriver and a Chrome/Chromium binary whose paths are set in env.json.
- Relative paths (adapter path, `../results`) resolve against the working directory.

---

## 📊 Technology Stack

- **Language:** Java 25 (was 17 when this overview was written)
- **Build:** Maven, `maven-assembly-plugin` (fat jar, main class `com.equbik.Launcher`)
- **UI:** Selenium 4.54.0 (was 4.18.1)
- **API:** RestAssured 7.0.0 (was 5.4.0)
- **JSON:** Jackson 2.23.0 (was 2.17.0)
- **CSV:** Apache Commons CSV 1.14.1 (was 1.10.0)
- **DB:** sqlite-jdbc 3.54.1.0 (was 3.45.1.0)
- **Boilerplate:** Lombok 1.18.48 (was 1.18.30)
- **Logging:** `java.util.logging`

To add: JUnit 5, WireMock (tests). Optional later: SLF4J/Logback, Allure.

---

## ❓ FAQ

### Q: Can I run tests in parallel?
A: No. Scenarios run sequentially, and shared static state has to be removed first.

### Q: Can I run against Selenium Grid?
A: Yes — set `"remote": true` on a Selenium executor with `host_name`/`host_port`, and `"remote": true` in the scenario's `executor`. Chrome only.

### Q: How do I verify a value or a response code?
A: Not possible yet; there are no assertion actions. This is the top functional gap.

### Q: How do I add custom actions?
A: See [Adding a Custom Action](#-adding-a-custom-action-today).

### Q: Is this production-ready?
A: Not yet. It is usable for small Chrome UI flows, but the REST path is inconsistent, nothing asserts results, and there are no tests. Phase 0 is the path to "ready".

---

## 📞 Contact & Support

**Author:** Emil Vasilyev  
**Email:** emilvasily@gmail.com  
**LinkedIn:** https://www.linkedin.com/in/emilvas/  

**Repositories:**
- Initial release (per README): https://github.com/Emilvasily/dsat
- Remotes configured in this working copy: https://github.com/eQubik/dsat2 and https://gitlab.com/qubiktms/structureupdate

**License:** See LICENSE file

---

## 📝 Document Metadata

- **Created:** November 28, 2026
- **Last Updated:** November 28, 2026
- **Document version:** 1.1 (corrected against source; added Known Bugs and Reviewer's Vision)
- **Audience:** Developers, QA Engineers
