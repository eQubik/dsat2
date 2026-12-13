# DSAT
## Data Structured Automation Testing
DSAT is a toolkit that facilitates an approach to test automation development by combining key testing frameworks and tools into a convenient wrapper. In DSAT, I focused on moving away from traditional structures for building UI, API, and other types of test automation (such as POM), towards flexibility. If previously you had to create myriad classes and test methods, and then painfully maintain them, now all you need to do is describe your "elements" in the desired data structure (hence the name Data Structured Automated Testing), assigning them a specific type of action, and then use them in your test scenario. Supporting your tests becomes much simpler with this approach, and the barrier to entry into automation is lowered to the ability to use a notepad.

Since the initial release (https://github.com/Emilvasily/dsat), which was more like a preview of the complete version, I've been actively involved in developing and enhancing DSAT. It was hard to imagine how much interesting and helpful functionality I could serve into a single tool. Now, I have a development plan, and I intend to regularly add new features that expand its capabilities. Soon, I will add support for Playwright, and Appium and WireMock are also on the roadmap. Additionally, my main priority at the moment is to make it easy to integrate into your CI. Being in the process of development, I improve the quality of the code day by day, mastering the features of Java (I've made a lot of progress while working on DSAT), and I look forward to your suggestions on this part.
## Getting started

DSAT is a multi-module Maven project (Java 25, groupId `com.equbik.dsat`). The core only knows how to read scenarios and elements, plan a run and write a report; everything that touches a technology (Selenium, RestAssured, SQLite) is a plug-in found through `ServiceLoader`.

| Module | What it is |
|---|---|
| `dsat-api` | The contracts plug-ins are built against: `Action`, `@DsatAction`, `DsatPlugin`, `ExecutorPlugin`, `ElementSourcePlugin`, `ScenarioSourcePlugin`, `ReporterPlugin`, `Element`, `ActionResult`. |
| `dsat-core` | The engine and the `com.equbik.dsat.Dsat` builder; JSON scenarios, CSV elements, the JSON report, the `plugins/` folder loader and the plug-in installer. |
| `dsat-cli` | `com.equbik.dsat.cli.Launcher`, a thin `main`. |
| `plugins/dsat-executor-selenium`, `plugins/dsat-executor-restassured`, `plugins/dsat-elements-sqlite` | The built-in plug-ins (executor and its actions, or an element source). |
| `dsat-processor` | Annotation processor: generates `META-INF/services/com.equbik.dsat.api.Action` from `@DsatAction`. |
| `dsat-dist` | The standard bundle: core, CLI and the three plug-ins as one executable jar. |
| `dsat-bom` | Aligns the versions of all DSAT artifacts. |

### Build and run

1. Clone the repository and build the bundle: `mvn -DskipTests package`. The jar is `dsat-dist/target/dsat-dist-<version>.jar`.
2. Run a suite: an environment file, then one or more scenarios (a file or a directory; name the format with a prefix if the extension is unusual, e.g. `json:scenario.txt`):

```bash
java -jar dsat-dist-<version>.jar env.json scenario_api.json [scenario_ui.json ...]
```

The exit code is `0` when everything passed, `1` when any action failed and `2` for bad arguments or an invalid configuration. `java -jar dsat-dist-<version>.jar --version` prints the version. A run writes `results/<suite>.json` into the working directory (see `reports` in the environment file to change that). Values read from `${env:NAME}` placeholders of the elements (also as Base64, URL-encoded, hex or JSON-escaped text) are replaced with `****` in the log and in what every report and listener receives; a report entry with `"mask": false` (or `listener(l, false)` in the builder) keeps them. A relative `adapter.adapter_path` is looked up next to the environment file first, then relative to the working directory.

A complete example (environment, scenarios and `elements.csv` for Selenium and RestAssured) is in `dsat-core/src/test/resources/example/`, and a Selenium Grid example in `docker/example/`.

### How a run works

- **`Dsat`** (`dsat-core`) is the one entry point: `Dsat.builder().env("env.json").scenarios("scenario.json").build().run()` returns a `RunResult` (with `exitCode()`). The CLI does exactly that. The builder also accepts plug-ins, actions and listeners in code (`plugin(..)`, `action(..)`, `listener(..)`) and a plug-in folder (`pluginDir(..)`).
- **Scenario source** reads the scenario files into a canonical `ScenarioDefinition` (the built-in one reads JSON). **Element source** loads the elements those scenarios name (CSV, or SQLite from the SQLite plug-in), chosen by `adapter` in the environment file.
- **`ScenarioPlanner`** resolves every step's elements, binds the executor and the actions and validates everything before anything runs, so a missing action, executor or element stops the run with a message instead of failing half-way.
- **Executor** plug-in (`selenium`, `restassured`) opens a session per scenario and closes it at the end. An **`Action`** (`ClickElement`, `SendKeys`, `GETRequest`, ...) is looked up by executor and name from the `action_type` of an element and performed in the scenario's session.
- **Reporter** plug-ins receive the results; the built-in `json` reporter writes `results/<suite>.json`.

Scenarios run one after another for now.

### Reference

**Environment file** (JSON). Unknown executor, adapter and report entries are bound by their plug-in, so the keys depend on the `type`.

| Key | Meaning |
|---|---|
| `executor` | Object of named executors. Each entry has a `type` (`selenium`, `restassured`, or a plug-in's own). A scenario picks one by its key. |
| `executor.<key>` (`selenium`) | `resource_url`, `wait` (seconds), `args` (browser arguments), `quit_driver`, `highlight` (`color`, `border`), `sleep` (`sec`). Local browser (`"remote": false`): `driver` and `chromium` paths, both mandatory. Remote browser (`"remote": true`): `host_name`, `host_port`. |
| `executor.<key>` (`restassured`) | `base_url`, `resource_url`, `socket_timeout` and `connection_timeout` in milliseconds. |
| `adapter` | The element source. `adapter` names its type: `csv` or `sqlite`, with `adapter_path` (the file; looked up next to the environment file first). `sqlite` also takes `table`. |
| `reports` | Optional list of reports. Absent: the built-in `json` report is written to `results/`. Present (even empty): exactly these. An entry is `{"type": "json", "output": "results", "mask": true}`; `mask` is common to all reports. Text values may use `${env:NAME}`. |

**Scenario file** (JSON, one scenario per file). Unknown properties are an error.

| Field | Meaning |
|---|---|
| `name`, `description` | The scenario's name (used in the report) and a free-text description. |
| `executor` | `{"name": "<key of the environment file>"}`. May be omitted when the environment defines exactly one executor. |
| `variables` | Variables of the whole scenario: `{"$NAME": "value"}`. |
| `steps` | List of steps: `step_name` (or `name`), `variables` (extend or override the scenario's) and `elements`. |
| `elements` (in a step) | A name (an element of the element source for this scenario and step) or an inline object with `id`, `name`, `action`, `marker`, `code`, `value`, `related_element` and `attributes`. An inline element wins over a source element of the same name. |
| `elements` (in the scenario) | Inline elements that any step of the scenario may reference by name. |
| `depends_on`, `tags` | Read, but not handled yet. |

The CSV element source reads these columns, in this order (the header row is skipped): `id,scenario,step,name,marker,action_type,code,value,related_element`, and optionally `attributes` (`key=value` pairs separated by `;`).

**Actions** are looked up by the executor's type and the name in `action` / `action_type`; `selenium:ClickElement` (qualified) is the same as `ClickElement` for a Selenium scenario. The built-in ones:

- `selenium`: `ChangeBrowserTab`, `ClickElement`, `ClickEnter`, `ClickJS`, `ClickStaleElement`, `ClickTab`, `DefaultFrame`, `FocusAndClick`, `GetLocalStorage`, `GetSimpleText`, `IframeSwitch`, `JSExecutor`, `RobotEnter`, `RobotKeys`, `SendKeys`, `SetCurrentWindow`, `ThreadSleep`, `UploadFile`. The `marker` is an XPath for most of them (a storage key for `GetLocalStorage`).
- `restassured`: `GETRequest`, `POSTRequest`, `PUTRequest`, `DELETERequest`, `SetGlobalHeader`. The `marker` is the path after `base_url`. A response with status 400 or more fails unless the element's attribute `expected_status` says otherwise (`404`, `4xx,5xx`, `200,404`).

Start-up lists every plug-in and its actions; an unknown action stops the run before anything is opened and lists the known ones.

**Placeholders** are replaced in the `marker`, `value`, `code` and attribute values of an element when it runs:

| Syntax | Replaced with |
|---|---|
| `$NAME` | The step or scenario variable with that key. A name that is not declared stays as written. |
| `${env:NAME}` | The environment variable (for secrets; it is masked in logs and reports). Checked at start: an unset variable stops the run. |
| `${ref:<id>.<field>}` | An output stored by an earlier element of the same scenario, e.g. `${ref:11.id}`, the id a `POSTRequest` stored. The `id` must belong to an element that runs earlier. |

A replacement result is not scanned again.

### Plug-ins

- **Maven**: a plug-in project depends on `dsat-api` (scope `provided`) and, for a single action, adds `dsat-processor` (scope `provided`) and annotates the class with `@DsatAction(executor = "...", name = "...")`; the processor writes the service file. Import `dsat-bom` to keep the versions aligned.
- **Drop-in folder**: a jar placed in a `plugins` folder next to `dsat.jar` (or given with `--plugins <dir>`) is loaded at start-up, which prints the plug-ins it found. A plug-in jar must be self-contained and declare the `DSAT-API-Version` manifest attribute; the build attaches such a `<artifactId>-<version>-plugin.jar` to every built-in plug-in.
- **Installer**: `java -jar dsat.jar plugin add|list|remove ...` manages that folder. `add` takes an alias (`selenium`, `restassured`, `sqlite`), Maven coordinates `group:artifact:version[:classifier]` (from `--repo <url|dir>`, the `DSAT_PLUGIN_REPO` variable or Maven Central), a URL or a jar on disk, and checks the jar before installing it. The standard bundle already contains the built-in plug-ins, so the installer is for third-party jars and for a lean host.

### Docker

`Dockerfile` builds the bundle into an image (non-root user, plug-ins volume at `/opt/dsat/plugins`, working directory `/work`); `docker/docker-compose.yml` starts it together with a Selenium Grid (the image has no browser):

```bash
docker build -t dsat .
docker run --rm -v "$PWD/tests:/work/tests" dsat tests/env.json tests/scenario.json
docker compose -f docker/docker-compose.yml run --rm dsat
```

The image and the compose file have not been verified on a machine with Docker yet.

Due to the high workload, writing a comprehensive documentation takes me a long time. I'm also working on a series of video tutorials to make it easier for you to start working with the DSAT.
So, please stay connected and don't forget to follow me:
https://www.linkedin.com/in/emilvas/