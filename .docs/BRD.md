# DSAT – Business Requirements Document

## Contents

1. [Overview](#1-overview)
2. [Terms and conventions](#2-terms-and-conventions)
3. [Product scope](#3-product-scope)
4. [Functional requirements](#4-functional-requirements)
5. [Executor requirements](#5-executor-requirements)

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
