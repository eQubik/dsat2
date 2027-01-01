# DSAT – Business Requirements Document

## Contents

1. [Overview](#1-overview)
2. [Terms and conventions](#2-terms-and-conventions)
3. [Product scope](#3-product-scope)
4. [Functional requirements](#4-functional-requirements)
5. [Executor requirements](#5-executor-requirements)
6. [Open questions](#6-open-questions)

---

## 1. Overview

DSAT is a wrapper framework for running individual tests or groups of tests (suites). It adds a layer on top of popular tools and formats:

| Area | Supported technologies |
|---|---|
| Test execution | Selenium, Playwright, RestAssured, Appium and others |
| Reporting | Allure and others |
| Scenario description | Several popular formats, including JSON, YML and Feature files |

This document describes the target behaviour of DSAT. Some requirements go beyond the current implementation.

---

## 2. Terms and conventions

### 2.1 Terms

| Term | Meaning |
|---|---|
| **Run** | One launch of DSAT with one or more scenarios. |
| **Suite** | The group of scenarios executed in a run. |
| **Environment file (env file)** | A file with settings shared by the scenarios of a run: `adapter`, `executor`, `reports`, `variables`. |
| **Scenario** | A test description made up of one or more steps. |
| **Step** | An ordered part of a scenario that contains one or more elements. |
| **Element** | The smallest unit of a step: an action together with its data. |
| **Adapter / source** | The external storage that elements are loaded from. |
| **Inline element** | An element defined directly in the scenario. |
| **Executor** | A plug-in that performs actions with a specific technology, e.g. Selenium. |
| **Action** | An operation provided by an executor, e.g. `ClickElement`. |
| **Planner** | The component that builds the execution plan of a run. |
| **Reporter** | A plug-in that produces the report of a run. |

### 2.2 Conventions

- **Must** marks a mandatory requirement; **may** marks an optional capability.
- Each requirement has a unique ID in the form `<AREA>-<number>`.
- Scenario statuses named in this document are **failed** and **skipped**.

---

## 3. Product scope

### 3.1 Current modules

| Module | Description |
|---|---|
| `dsat-api` | The contracts plug-ins are built against: `Action`, `@DsatAction`, `DsatPlugin`, `ExecutorPlugin`, `ElementSourcePlugin`, `ScenarioSourcePlugin`, `ReporterPlugin`, `Element`, `ActionResult`. |
| `dsat-core` | The engine and the `com.equbik.dsat.Dsat` builder; JSON scenarios, CSV elements, the JSON report, the `plugins/` folder loader and the plug-in installer. |
| `dsat-cli` | `com.equbik.dsat.cli.Launcher`, a thin `main`. |
| `plugins/dsat-executor-selenium`<br>`plugins/dsat-executor-restassured`<br>`plugins/dsat-elements-sqlite` | The built-in plug-ins (an executor and its actions, or an element source). |
| `dsat-processor` | Annotation processor: generates `META-INF/services/com.equbik.dsat.api.Action` from `@DsatAction`. |
| `dsat-dist` | The standard bundle: core, CLI and the three plug-ins as one executable jar. |
| `dsat-bom` | Aligns the versions of all DSAT artifacts. |

### 3.2 Modules required before the production launch

These modules do not significantly change the existing code base.

| Area | Module | Purpose |
|---|---|---|
| Input | `plugins/dsat-input-feature` | Scenarios described in Feature files |
| Input | `plugins/dsat-input-yml` | Scenarios described in YML |
| Planning | `plugins/dsat-core-planner-plain` | Plain planner; must be part of the core |
| Planning | `plugins/dsat-core-planner-parallel` | Parallel planner |
| Execution | `plugins/dsat-executor-playwright` | Playwright executor |
| Execution | `plugins/dsat-executor-appium` | Appium executor |
| Reporting | `plugins/dsat-reporter-allure` | Allure reporter |

### 3.3 Planned independent modules

These modules differ from the core functionality or complement it.

| Module | Description |
|---|---|
| **DSAT Agents** | Distributes test execution across machines: one master agent and multiple subordinate agents that share the work. Optional; provided subject to conditions. |
| **DSAT Server + Listener** | Runs DSAT as a permanently running server and allows message brokers to be connected. |
| **DSAT Recorder** | Creates adapters and scenarios through external plug-ins that connect DSAT to third-party systems (TMS, MS, etc.). |

---

## 4. Functional requirements

### 4.1 Environment configuration

| ID | Requirement |
|---|---|
| ENV-01 | The user may specify an env file explicitly or pass its individual elements inside a scenario. |
| ENV-02 | An env file may contain the following elements: `adapter`, `executor`, `reports`, `variables`. |
| ENV-03 | `variables` in the env file are global variables that relate to the environment settings. |
| ENV-04 | If the env file defines only one executor, a scenario may omit its executor. |
| ENV-05 | If scenario values contradict, conflict with or reassign env file values, the scenario values must take priority. |
| ENV-06 | If an env file is present, but a scenario refers to a missing or invalid setting and does not define the corresponding env element itself, the scenario must be marked as **failed**. |

**Running without an env file**

| ID | Requirement |
|---|---|
| ENV-07 | DSAT must look inside the scenario for both the specified executor(s) and their settings. |
| ENV-08 | Because no adapter is available, every element must be defined inline. |
| ENV-09 | Because no `reports` are available, each scenario may specify its own reporter. Scenarios without this block must use the default reporter. |

### 4.2 Scenarios

| ID | Requirement |
|---|---|
| SCN-01 | A scenario may use more than one executor, so its steps may be performed by different executors. Example: obtain a token through Selenium, then call an API with it. |
| SCN-02 | A scenario must contain at least one item in the `steps` array. |
| SCN-03 | A scenario may define `variables` specific to that scenario. |
| SCN-04 | A scenario may have an optional `description` field. |
| SCN-05 | A scenario may have an optional `tags` array. |

### 4.3 Scenario dependencies and planning

| ID | Requirement |
|---|---|
| DEP-01 | All specified scenarios must be collected into a dependency plan, regardless of how the planner (`plugins/dsat-core-planner-plain` or `plugins/dsat-core-planner-parallel`) builds the run map. |
| DEP-02 | The dependency plan is built from the `name` and `depends_on` fields of the scenarios. `depends_on` refers to the `name` of another scenario, which makes a hierarchy of dependent scenarios possible. |
| DEP-03 | `name` and `depends_on` are independent of each other: a scenario may have both, either one or neither. |
| DEP-04 | A scenario without a `name` must still be included in the run as an unnamed scenario. |
| DEP-05 | `depends_on` may be alias. |
| DEP-06 | `depends_on` may contain a single value or an array of values. |
| DEP-07 | A scenario that refers to a missing scenario must be marked as **skipped**. One missing scenario in `depends_on` is enough. |
| DEP-08 | Every scenario in a hierarchy depends on the status of its ancestor. If the ancestor is **skipped** or **failed**, the entire branch must be marked as **skipped**. |
| DEP-09 | Scenarios share context(tokens, produced variables, etc.) ONLY between dependent scenarios. Child scenario inherits context from its ancestors. Ancestors of the same level do not share context. |
| DEP-10 | Scenarios of the same level even with the same ancestors do not share context to prevent inconsistency in parallel running. |

### 4.4 Steps

| ID | Requirement |
|---|---|
| STP-01 | Steps must always run sequentially. |
| STP-02 | Every step except the first depends on the status of the previous step. |
| STP-03 | A step must contain at least one element. Otherwise, the scenario must be marked as **failed**. |
| STP-04 | A step may define `variables` specific to that step. |
| STP-05 | If variables are duplicated or conflict, step `variables` must take priority over those of higher levels. |
| STP-06 | Steps may be duplicated. |
| STP-07 | A step may have an optional `description` field. |

**Resulting variable priority** (ENV-05, STP-05), from highest to lowest: step → scenario → env file.

### 4.5 Elements

| ID | Requirement |
|---|---|
| ELM-01 | An element may be defined inline or refer to a source (a value from the adapter). |
| ELM-02 | If an inline element and a source element have the same name, the inline values must be applied. |
| ELM-03 | `attributes` may contain multiple `key=value` pairs separated by `;`. |

**Element fields**

| Definition | Fields |
|---|---|
| Source element | `id`, `scenario`, `step`, `name`, `marker`, `action_type`, `code`, `value`, `related_element`, `attributes` |
| Inline element | `id`, `name`, `action`, `marker`, `code`, `value`, `related_element`, `attributes` |

### 4.6 Actions

The action is specified in `action` for an inline element and in `action_type` for a source element.

| ID | Requirement |
|---|---|
| ACT-01 | If more than one executor is specified, the action must be qualified with the executor, e.g. `selenium:ClickElement`. |
| ACT-02 | If only one executor is specified, the action may be given without the executor, e.g. `ClickElement`. |
| ACT-03 | Every executor plug-in and its actions must be logged before the suite starts. |
| ACT-04 | An unknown action must stop the entire suite before any scenario runs, and the known actions must be logged. |

### 4.7 Placeholders

| ID | Requirement |
|---|---|
| PLH-01 | Placeholders may be used in the `marker`, `value`, `code` and `attributes` fields. |
| PLH-02 | The supported forms are `$VAR`, `${env:VAR}` and `${ref:<id>.<field>}`. |
| PLH-03 | The result of a placeholder replacement must not be scanned again. |

**Placeholder syntax**

| Syntax | Replaced with | Rules |
|---|---|---|
| `$VAR` | A variable of the step or scenario | If the variable is not assigned, the value is passed as `$VAR`. |
| `${env:VAR}` | An environment variable; intended for secrets | The value is masked in logs and reports. It is checked at start: an unset variable stops the run. |
| `${ref:<id>.<field>}` | An output stored by an earlier element of the same scenario | The `id` must belong to an element that runs earlier. Example: `${ref:11.id}` is the `id` stored by a `POSTRequest`. |

### 4.8 Run results and reporting

| ID | Requirement |
|---|---|
| RUN-01 | By default, failed scenarios must be ignored when the status of the whole run is determined. |
| RUN-02 | The whole run must fail because of a failed scenario only if the launch explicitly requests it. |
| RUN-03 | A report must be generated in every case, regardless of the run status. |

---

## 5. Executor requirements

### 5.1 Selenium

**Predefined actions**

`ChangeBrowserTab`, `ClickElement`, `ClickEnter`, `ClickJS`, `ClickStaleElement`, `ClickTab`, `DefaultFrame`, `FocusAndClick`, `GetLocalStorage`, `GetSimpleText`, `IframeSwitch`, `JSExecutor`, `RobotEnter`, `RobotKeys`, `SendKeys`, `SetCurrentWindow`, `ThreadSleep`, `UploadFile`

**Marker handling**

| ID | Requirement |
|---|---|
| SEL-01 | The `marker` value may start with the `xpath:` or `css:` prefix. |
| SEL-02 | If the prefix is present, the corresponding `By.` method must be called through reflection. |
| SEL-03 | If the prefix is absent, the marker must not be treated as a page element to look up in the driver. |

**Supported browsers**
`Chrome`, `Firefox`, `Edge`, `Safari`. Only remote browsers are supported. All the local browsers must be run through a remote driver, e.g. Selenium Grid or Selenoid. All the connections to legacy local settings should be removed.


### 5.2 RestAssured

**Predefined actions**

`GETRequest`, `POSTRequest`, `PUTRequest`, `DELETERequest`, `SetGlobalHeader`

**Marker and response handling**

| ID | Requirement |
|---|---|
| RST-01 | With the `path:` prefix, the marker is the path after `base_url`. |
| RST-02 | With the `url:` prefix, the marker is the full path and overrides the executor's `base_url`. |
| RST-03 | A response with status 400 or higher must fail unless the element's `expected_status` attribute says otherwise. Example values: `404`; `4xx,5xx`; `200,404`. |

### 5.3 Playwright

**Predefined actions**

`fill`, `type`, `press_sequentially`, `press`

**Supported browsers**
`Chrome`, `Firefox`, `Edge`, `Safari`.

### 5.4 Appium

**Predefined actions**

`SendKeys`, `ClickElement`

---

## 6. Open questions

Review findings: duplicated terms, contradictions, mismatches and gaps. Fill in the **Answer** column.

### 6.1 Terminology and duality

| # | Refs | Question | Answer |
|---|---|---|---|
| Q-01 | 2.1, ACT-04, RUN-01, 4.7 | **Run** vs **Suite**: ACT-04 says "stop the entire suite", `${env:VAR}` "stops the run", RUN-01 talks about "the whole run". Are they the same? If yes, which term stays? | They are the same, but Suite is the correct and preferred term. |
| Q-02 | 2.1, 3.1, 3.3, ELM-01 | **Adapter / source / element source** (`ElementSourcePlugin`, `dsat-elements-sqlite`, "CSV elements") all name one concept. Which term is canonical? What does "Recorder creates adapters" mean if an adapter is a storage? | Adapter is the correct term. Existing plugins and the new ones need to be aligned accordingly. Recorder related clarifications will be postopened in this document later |
| Q-03 | 2.1, DEP-01 | **Execution plan** (Planner term), **dependency plan** and **run map** (DEP-01): one artifact or several? | These all are the same artifact, but run map term is the preferred one |
| Q-04 | ENV-01, ENV-02, ENV-06 | The env file's `adapter`, `executor`, `reports`, `variables` are called "elements", which clashes with **Element** (smallest unit of a step). Rename them to "sections" or "settings"? | Rename them to "fields" |
| Q-05 | ENV-02, ENV-09, 2.1 | The env key is `reports`, but the term and the scenario block are "reporter". What are the exact key names in the env file and in a scenario? | reports |
| Q-06 | ENV-02, ENV-04, ENV-07 | The env key is singular `executor`, yet ENV-04 and ENV-07 allow several executors. Is it `executor` or `executors`? Is it an object or a list? | executors, as a list |
| Q-07 | 4.5, 4.6 | The action field is `action` for inline elements and `action_type` for source elements. Is this intentional, or should a single name be used? | We will go with "action" |
| Q-08 | ENV-03, PLH-02 | `${env:VAR}` reads an OS environment variable, while env-file `variables` are also called environment variables. How does a user tell them apart? Rename one of them (e.g. `${secret:VAR}`)? | There is a priority described, no conflict should arise |
| Q-09 | 2.1, 4.5 | "Source element" is used in 4.5 but not defined in 2.1. Add it to the terms? | In this exact case Source Element is an element that comes from adapter |
| Q-10 | DEP-08, DEP-09 | "Ancestor" is used both for the direct parent and for any upstream scenario. DEP-09 says "Ancestors of the same level do not share context"; should it say "siblings"? | Yes |
| Q-11 | 3.1, 3.2 | Module names don't match the contracts: `dsat-input-*` vs `ScenarioSourcePlugin`, `dsat-elements-*` vs `ElementSourcePlugin`, `dsat-core-planner-*` under `plugins/`. Align them (e.g. `dsat-scenarios-yml`, `dsat-planner-plain`)? | Nope. Let's stay as is |

### 6.2 Contradictions and mismatches

| # | Refs | Question | Answer |
|---|---|---|---|
| Q-12 | 3.2 | `plugins/dsat-core-planner-plain` "must be part of the core" but lives under `plugins/`. Is it a plug-in or part of `dsat-core`? | Must be a part of the bundle to be correct. It's a plugin even if it's a simple sequential type of run, but without it or any other planner Suite should be able to run. |
| Q-13 | 3.1, 3.2 | `dsat-api` has no planner contract (e.g. `PlannerPlugin`), yet two planner plug-ins are required. Add one? | Contract needs to be added |
| Q-14 | ENV-01, ENV-08 | ENV-01 lets a scenario pass any env element, including `adapter`; ENV-08 says no adapter is available without an env file. Can a scenario declare its own adapter? | Scenario cannot declare its own adapter, but allows elements to be inline, so there is no need in declaring a separate adapter |
| Q-15 | ENV-06, ACT-04, 4.7 | Configuration errors are handled in three ways: missing setting fails the scenario (ENV-06), unknown action stops the suite (ACT-04), unset `${env:VAR}` stops the run. What is the intended rule? Should all of them be validated before the start? | Yes, before the start |
| Q-16 | RUN-03, ACT-04, 4.7 | RUN-03 requires a report "in every case". Is a report produced when the suite stops before any scenario runs? | Yes, a fail report with the appropriate error message/logs |
| Q-17 | ENV-05, ENV-09, RUN-03 | If each scenario may have its own reporter, how is the run report produced: one per reporter, one per scenario? Can a scenario override the env-file `reports` when an env file exists (ENV-05)? | Basic json report should be generated anyway for all the scenarios, however if scenario declares its own reporter, it may produce additional report only with this exact scenario's info and required suite info. Additional report can't contain info related to other scenarios. Scenario still produces basic json report even if additional report is produced |
| Q-18 | ENV-03, PLH-02, 4.4 | The variable priority includes env-file variables, but `$VAR` is defined as "a variable of the step or scenario". Does `$VAR` resolve env-file variables? | Nope |
| Q-19 | DEP-09, 4.7 | A child inherits its ancestors' context (DEP-09), but `${ref}` is limited to "the same scenario". How does a child read an ancestor's output? What are "produced variables", and which actions produce them? | Should be proposed as a part of "parallel execution"'s implementation |
| Q-20 | ENV-04, ACT-01, ACT-02 | "Only one executor is specified": counted in the env file, the scenario or the whole run? If the env file defines two executors and a scenario uses one, must its actions be qualified? | Only if adapter declares one executor and scenario refers to this exact executor, then qualification can be ommited, in all other cases it's required |
| Q-21 | DEP-09, DEP-10 | DEP-10 repeats the last sentence of DEP-09. Merge them? | Merge |
| Q-22 | ACT-03, ACT-04 | Both require logging the known actions. Merge them? | Merge |
| Q-23 | 5.1 | "Only remote browsers are supported", but `RobotEnter`/`RobotKeys` (if based on `java.awt.Robot`) act on the local machine, and `UploadFile` needs a file on the node or a `LocalFileDetector`. Keep, rework or drop these actions? | Keep |
| Q-24 | SEL-02 | Resolving the `By.` method from the prefix through reflection fails for `css:`: the method is `By.cssSelector`, not `By.css`. Is an explicit mapping acceptable? Should other strategies (`id:`, `name:`, `linkText:`) be supported? | css should be mapped to `By.cssSelector`. For user it should stay css. Other strategies not planned now |
| Q-25 | 5.3 | Playwright supports Chromium, Firefox and WebKit, not Safari; Chrome and Edge are Chromium channels. Reword the list? Is Playwright also remote-only like Selenium? | Reword the list. Yes, remote only |
| Q-26 | 5.3 | Playwright's `type` is deprecated in favour of `press_sequentially`, and both are listed. Drop `type`? | Drop `type` |
| Q-27 | 5.1–5.4 | Action names are PascalCase for Selenium, RestAssured and Appium (`ClickElement`) but lowercase for Playwright (`press_sequentially`). Which convention applies? | lowercase is correct, conflicts with existing code will be handled |
| Q-28 | 5.1 | Possible duplicate Selenium actions: `ClickEnter` / `RobotEnter`, `ChangeBrowserTab` / `ClickTab` / `SetCurrentWindow`. How do they differ, and are all of them needed? | Would stay as is |
| Q-29 | 2.2, 4.4, 4.7, 5.1 | 2.2 says every requirement has an ID and uses only must/may. The variable priority, the placeholder Rules column and "Supported browsers" are normative without IDs, and 5.1 uses "should". Add IDs and replace "should"? | Yes |

### 6.3 Gaps and undefined behaviour

| # | Refs | Question | Answer |
|---|---|---|---|
| Q-30 | 2.2, STP-02 | Only **failed** and **skipped** are named. What is the status of a successful scenario? Which statuses do steps and elements have (STP-02 relies on step status)? | existing statuses applied |
| Q-31 | STP-02 | When a step fails, is the scenario failed and are the remaining steps skipped? Inside a step, do the remaining elements run after one fails? | Fail strategy should be applied as a separate requirement. Elements can have optional field "allow_failure" accepting true/false. If not presented fail as now. Suite fail strategy should be documented and handled separately. |
| Q-32 | SCN-02, STP-03 | STP-03 marks a scenario failed if a step has no elements; SCN-02 gives no outcome for a scenario without steps. Failed, skipped or suite stop? Are both checked before the start or at runtime? | Mentioned requirements always fails the scenario. Checked before the start |
| Q-33 | DEP-05 | "`depends_on` may be alias": alias of what? No `alias` field is defined. | "name" of one scenario can be "get the token from microsoft", another one can have "get the token from google". "get the token" in "depends_on" should run them all |
| Q-34 | DEP-02, DEP-04 | What happens if two scenarios have the same `name`? How are cycles (A → B → A) and self-dependencies handled? | last one in case of same names wins. Careful handling of the same names should be handled by user. Loops, cycles and self-dependencies are not allowed |
| Q-35 | DEP-06, DEP-08, DEP-09 | With several parents, does one failed parent skip the child? If two parents' contexts hold the same key with different values, which wins? Where does inherited context sit in the variable priority (4.4)? | Failed parent skips all child scenarios. Context sharing should be proposed as mentioned earlier |
| Q-36 | ELM-01, ELM-02, 4.7 | How does an inline element refer to a source element? ELM-02 matches by `name`, `${ref}` uses `id`: which is the key? Does the inline element replace the whole source element or only the fields it sets? | inline element replace the whole source element |
| Q-37 | 4.5, 4.4, DEP-04 | Source elements have `scenario` and `step` fields, but steps have no name or ID and scenarios may be unnamed. How are source elements bound to a step (by index?) and to an unnamed scenario? | `scenario` and `step` columns are legacy. Proposal on removing them should be provided |
| Q-38 | STP-06, 4.7 | What does "steps may be duplicated" mean? If a step repeats, its element `id`s repeat; which one does `${ref:<id>}` point to? Is `id` unique per scenario or per run? | id unique per scenario, so if the step is duplicated and element ids repeat, `${ref:<id>}` points to the last occurrence |
| Q-39 | 4.5 | `code` and `related_element` have no defined meaning. What are they for? | code is a special field preserved for specific plugins. related_element is a legacy. Proposal on removing them should be provided |
| Q-40 | ELM-03 | How are `;` and `=` escaped inside attribute values? In inline JSON/YML elements, is `attributes` a string or an object? | attributes should be handled by each plugin in its own way, for json it's an optional object |
| Q-41 | PLH-02, 4.7 | An unassigned `$VAR` passes through silently, while an unset `${env:VAR}` stops the run. What happens with `${ref}` to a missing or later element? Should an unassigned `$VAR` log a warning? How is a literal `$` written, and how is `$VAR` delimited from following text (`$VARsuffix`)? | ${ref} passes through silently also, if refers to a missing value. Yes, log a warning. For provided example: `$VAR` in `$VARsuffix` should be replaced with value if it's presented, like `123suffix` |
| Q-42 | 4.7 | In `${ref:11.id}`, is `<field>` an element field or a key of the action's output (e.g. a JSON response field)? Which outputs does each action store (e.g. `GetSimpleText`, `POSTRequest`)? | Output handling should be deffered to a different section of this document to discuss proposals for each type of situations |
| Q-43 | PLH-01 | Placeholders are allowed only in element fields. Should `${env:VAR}` also work in env-file and executor settings (e.g. `base_url`, a grid URL with credentials)? | Existing behavior needs to be review before making decision |
| Q-44 | 4.7 | Does masking still apply after a secret is copied into inherited context or stored as an output available via `${ref}`? | Context handling related answer provided earlier |
| Q-45 | RUN-01, RUN-02 | If failed scenarios are ignored by default, what makes a run fail: skipped scenarios, configuration errors? How does a launch "explicitly request" failure (CLI flag, env key)? Which exit codes are used? | Failed scenarios aren't ignored by default, they should fail the whole suite if not mentioned otherwise. Existing behavior should be analyzed for flag presence |
| Q-46 | SCN-05 | What are `tags` used for: filtering, reporting? If a filter excludes a parent, are its children skipped (DEP-07)? | tags deffered for future implementations |
| Q-47 | ENV-09 | What is the default reporter: the JSON report of `dsat-core`? Is it also used when an env file exists but has no `reports`? | Yes |
| Q-48 | ENV-06, ENV-07 | ENV-06 covers a missing setting only when an env file exists. Without an env file, is a scenario with missing executor settings also failed? | Yes |
| Q-49 | ACT-01 | Is the qualifier the plug-in type (`selenium`) or a named executor instance? How can one scenario use two Selenium executors (e.g. Chrome and Firefox)? | plug-in type. Executors contained in an array of executors |
| Q-50 | DEP-09, DEP-10, 5.2 | Is `SetGlobalHeader` global to the scenario, to its descendants or to the whole run? Run-wide scope would break context isolation under the parallel planner. Is the Selenium driver session shared between dependent scenarios? | SetGlobalHeader's behavior proposal needs to be compared to existing behavior. Selenium driver session is not shared, only values |
| Q-51 | RST-01, RST-02 | What happens if a RestAssured marker has no prefix? Where is `base_url` defined? Is a `PATCH` request needed? | base_url defined in env's executor section. Yes |
| Q-52 | RST-03 | If `expected_status` is `200,404` and the response is 201, does the element fail, i.e. does `expected_status` replace the "400 or higher" rule entirely? | rules should ne proposed, like 20*, 40*, etc |
| Q-53 | SEL-03 | Without a prefix, what is the marker: a URL, a duration, a raw value? 5.1 has no navigation action; how does a test open a page? | Marker is url/path in case of restassured. " how does a test open a page?" ? |
| Q-54 | 5.3, 5.4 | Playwright has no click or navigation actions and no marker rules; Appium has no marker rules and no platform list (Android, iOS). Are these sections complete? | These two plugins would be implemented later before deployment |
| Q-55 | 1, 3.2 | How do Feature (Gherkin) steps map to DSAT steps and elements? | Proposal awaits |
| Q-56 | 3.3 | What does "MS" stand for in "TMS, MS"? Which conditions apply to DSAT Agents? | External plugins, Recorder, Agents, etc will be documented later |
