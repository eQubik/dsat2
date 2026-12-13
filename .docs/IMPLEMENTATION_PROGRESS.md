# DSAT – Implementation progress (steps 0–9 of the modular architecture)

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

| 8 Maven split + standard bundle | `3e4c96e` (details: section 1e) | parent pom + `dsat-bom`, `dsat-api`, `dsat-core`, `dsat-cli`, `dsat-dist` and `plugins/dsat-{executor-selenium,executor-restassured,elements-sqlite}` under groupId `com.equbik.dsat`; packages renamed to `com.equbik.dsat.{api,core,cli,selenium,restassured,sqlite}`; `Element`/`Status`/result models/`ElementData`/exceptions/legacy helpers moved into the api (api imports nothing from core); Enforcer `bannedDependencies` keeps Selenium, RestAssured and sqlite-jdbc out of core and api, and core out of the plug-ins; shaded `dsat-dist` jar with merged services (checked by `ShadedJarIT`); `dsat-api` test-jar with `ActionTestKit`; GitHub Packages as `distributionManagement`; the release pipeline is deferred |

| 9 External `plugins/` directory | `e86b2c6` (details: section 1f) | `dsat-core` `core/plugins`: `PluginDirectory` (checks every `*.jar` of a folder, ONE parent-first `URLClassLoader`, `AutoCloseable`), `ApiCompatibility`, `CodeSources`, `PluginListing`; `dsat-api`: `ApiVersion` (`CURRENT` from a Maven-filtered `dsat-api.properties`, manifest attribute `DSAT-API-Version`); `Dsat.builder().pluginDir(Path)` / `.startupListing(Consumer)`, `Dsat` is `AutoCloseable`; CLI `--plugins <dir>` and a default `plugins/` next to the jar; duplicate action / plug-in id / service class now name the jar files; start-up listing; the SQLite plug-in joined the `dsat-dist` bundle; proof: `PluginDirectoryTest`, `DsatPluginDirTest`, `PluginsFolderTest`, `PluginsFolderShadedJarIT` (jars built at test time, run through the builder and `java -jar`) |

`mvn test` (from the repository root, the parent): 351 unit tests, all green (api 18, processor 10, core 175,
selenium 24, restassured 20, dist 104), and `mvn verify` adds 22 integration tests on the shaded jar and the plug-in
jars (`ShadedJarIT` 5, `PluginsFolderShadedJarIT` 12, `PluginFatJarsIT` 5). These are the counts after the review
fixes of section 6 (the counts of steps 0-9 were 229 and 14, and 286 and 22 at the start of the review). Maven is
not on PATH here: `C:\Users\Emil\.m2\apache-maven-3.9.16\bin\mvn.cmd` (3.9.16; the IntelliJ-bundled 3.8.1 is no longer
used), with `JAVA_HOME=C:\Users\Emil\.jdks\temurin-25.0.5.1` (Temurin 25 LTS). The poms target Java 25
(`maven.compiler.release`), see section 5.0 item 1. The test counts above are unchanged on Java 25 and after the
dependency upgrade of section 5.0 item 2 (`mvn clean verify` green).

## 2. Remaining

**Nothing is left in section 6: steps 0-9 are done.** Open items, none of them a step of the proposal:

- The release pipeline (CI that builds, deploys to GitHub Packages and attaches the `dsat-dist` jar to a release per
  tag) stays deferred to the very end, the user's call. Only `distributionManagement` (GitHub Packages,
  `https://maven.pkg.github.com/eQubik/dsat2`, server id `github`) is configured.
- The installer CLI (`dsat plugin add|list|remove`) and the Docker image now exist (section 5.1 d); the Docker files
  have not been built or run yet (no Docker here). The annotation processor of 8.7 exists too: `dsat-processor`,
  section 5.1 c.
- Library jars: a jar in the plugins folder without the `DSAT-API-Version` attribute and service files is rejected
  (the user's choice), so a plug-in that needs a third-party library has to carry it itself (fat jar) or sit in the
  bundle. The thin jars of the real plug-ins (`dsat-executor-restassured` and so on) are NOT usable in the folder as
  they are (no `DSAT-API-Version` entry, libraries not in the folder); use the self-contained
  `<artifactId>-<version>-plugin.jar` that the build attaches next to each of them (section 5.1 b).
- `README.md` and the proposal's section 9 snippets were refreshed (section 5.1 e).
- `LegacyActionContext.service()` still returns `Optional.empty()`; nothing writes to `SuiteContext` automatically.
- `src/main/resources/scenarios` (gitignored local data) no longer exists; the experiments code lives in the top-level
  `experiments/` directory, outside every module (8.6).
- The proposal said 9.1 lists only Selenium and RestAssured for the bundle; the user decided in step 9 to add SQLite
  too (section 1f).

State after step 9: the repository is a multi-module Maven build (section 1e). `Dsat.builder()...build().run()` is
the one entry point (`com.equbik.dsat.Dsat` in `dsat-core`); plug-ins are discovered by `ServiceLoader` over `DsatPlugin`
and `Action` with the builder's class loader, or with the shared loader of the plugins folder when `pluginDir(..)` is
given (section 1f), and added explicitly with `.plugin(..)` / `.action(..)`. The CLI
(`com.equbik.dsat.cli.Launcher`, arguments `[--plugins <dir>] <environment.json> <scenario> [...]`, exit 0 / 1 failed
action / 2 usage, `DsatException` or a duplicate). `PluginRegistry` has `executor`, `elementSource`, `scenarioSource`,
`reporter` and `actions`; the registries are in `dsat-core` (`ActionRegistry`, `ExecutorRegistry`,
`ElementSourceRegistry`, `ScenarioSourceRegistry`, `ReporterRegistry`, all under `com.equbik.dsat.core.*`). The
shaded bundle (`dsat-dist`) contains core + cli + Selenium + RestAssured + SQLite elements.

## 1f. Step 9 details (commit: see `git log`)

Decisions the user took (the proposal left them open):

- Manifest attribute `DSAT-API-Version: <version>` (the version of `dsat-api` the plug-in was built against).
  Compatibility rule: the same major and minor while the API is 0.x (0.2.x runs 0.2.*, patch and a `-SNAPSHOT` suffix
  are ignored), the same major from 1.0 (`ApiCompatibility`). The version running is `ApiVersion.CURRENT`, read from
  `dsat-api.properties` that Maven filters (`${project.version}`) in `dsat-api`, because neither the shaded manifest
  nor the reactor class directories carry an `Implementation-Version`.
- Default folder: the CLI uses `--plugins <dir>` / `--plugins=<dir>` (anywhere among the arguments, once), else a
  `plugins/` directory next to the jar the launcher runs from; a missing default folder is silent. The builder loads a
  folder only when `pluginDir(Path)` is called, so embedding and tests behave as before. A directory that is given
  explicitly and does not exist is a `DsatException`.
- `pluginDir` takes ONE directory; only the `*.jar` files directly in it (any case), sorted by name; no single jar
  files, no recursion.
- A bad jar fails the run (nothing is skipped): unreadable zip, no `DSAT-API-Version` attribute, no
  `META-INF/services/...DsatPlugin` or `...Action` entry (comment-only files do not count), an invalid or incompatible
  version: all `DsatException`s naming the jar (and, for the version, both versions and what the host accepts). The
  Launcher prints the message and exits 2. Consequence: a library jar cannot sit in the folder (section 2).
- Duplicates are an `IllegalStateException` (as every other duplicate before, so the builder tests stay valid; the
  Launcher also catches it and exits 2) and name the files: `duplicate action stub:Hello: com.acme.One (first.jar) and
  com.acme.Two (second.jar)`; the same for `duplicate plug-in id 'x': ...`. `ActionRegistry`/`CorePluginRegistry` build
  the origin with `CodeSources.describe(class)` = `class (file name)` (the whole path for a class directory). The same
  service class declared by two jars, or by a jar and the bundle, is caught by `PluginDirectory` before anything is
  loaded (`ServiceLoader` would silently keep only one): `duplicate Action com.acme.A: one.jar and two.jar`. No
  override: a plug-in action named like a built-in one (`restassured:GETRequest`) is the same error (9.5a).
- Start-up listing: always printed, bundled plug-ins included. The CLI sends it to stdout
  (`startupListing(System.out::println)`), the builder logs it at INFO through `java.util.logging` unless a sink is
  given. Format: `DSAT plug-ins (n):` then per plug-in `  <id>  <class> (<file>)` and
  `    actions: <executor:Name>, ...` (what its providers brought), then `DSAT actions (n):` with
  `  <executor>:<Name>  <class> (<file>)` for the single actions (`Action` services, `.action(..)`). It is printed
  before the environment and scenarios are read.
- `Dsat` is `AutoCloseable`: `close()` closes the plug-in loader (releases the jars, matters on Windows); `run()` does
  not, so one `build()` can run twice. A failing `build()` closes the loader itself. The CLI closes it after the run.
- The SQLite plug-in (`dsat-elements-sqlite` + sqlite-jdbc) is now part of the `dsat-dist` bundle (compile scope);
  `ShadedJarIT` expects three `DsatPlugin` entries and checks that `META-INF/services/java.sql.Driver` kept
  `org.sqlite.JDBC`. The jar grew to 51 MB.

How it works: `Builder.build()` opens `PluginDirectory.open(dir, classLoader)` (checks above, then one
`URLClassLoader(urls, parent)`; parent-first, so `dsat-api` and Selenium/RestAssured classes always come from the
bundle); `ServiceLoader.load(DsatPlugin.class, loader)` and `ServiceLoader.load(Action.class, loader)` use that loader
explicitly (it also sees the parent's services, so the classpath is not loaded twice); with `discovery(false)` only
providers whose class was defined by the plug-in loader are kept. Programmatic `.plugin(..)`/`.action(..)` come after.

Tests (the jars are compiled at test time from source strings against `dsat-api` only, by `PluginJars` in the
`dsat-core` test-jar, so their classes are NOT on the test class path and a jar is the only place they can come from):
`ApiCompatibilityTest` (5), `PluginDirectoryTest` (15: empty/missing/file, order, shared loader and parent-first API,
not-a-plug-in cases, versions, not a zip, same class in two jars, redeclaring a bundle class, `close()` frees the jar),
`DsatPluginDirTest` (9: a jar adds an action and an executor and runs, control without the folder, discovery off,
missing folder, duplicate action / plug-in id, bad version, not a plug-in, closing after success and after a failed
build), `PluginsFolderTest` in `dsat-dist` (4: the real RestAssured executor gets `PluginHello` from a dropped jar,
duplicate with a built-in action and with a bundled plug-in id, parent-first), `LauncherArgumentsTest` (4), and the
integration test `PluginsFolderShadedJarIT` (9, separate JVM, `java -jar dsat-dist-0.2.0.jar`): unknown action without
the folder (exit 2, bundle listed), `--plugins <dir>` runs the scenario (exit 0, report JSON has the plug-in's
message), a `plugins/` next to a copy of the jar with no argument, a missing default folder is silent, two jars with the
same action (exit 2, both jars named), an action named like a built-in (names `my-actions.jar` and the shaded jar), an
incompatible API version, a jar that is not a plug-in, a missing `--plugins` directory.

Changed existing behaviour: the duplicate plug-in id message is now `duplicate plug-in id 'x': A (a.jar) and B (b.jar)`
(was `Plug-in id 'x' is used by two plug-ins: A and B`; `DsatBuilderTest` adjusted); action origins in duplicate
messages carry the file. A run without a plug-in directory does the same as before apart from the listing.

Verified, not assumed: the shaded jar's `META-INF/services/com.equbik.dsat.api.DsatPlugin` lists exactly the Selenium,
RestAssured and SQLite plug-ins (`ShadedJarIT`), the plug-in jars of the folder are only on the plug-in loader (their
classes are not in the bundle; the listing shows `com.acme.dsat.PluginHello (my-actions.jar)`), Enforcer still keeps
Selenium, RestAssured and sqlite-jdbc out of core and api (no dependency was added to either).

## 1e. Step 8 details (commit `3e4c96e`, made by the user from the working tree)

- Layout (groupId `com.equbik.dsat`, version `0.2.0`, Java 17 when this step was made, Java 25 since section 5.0 item 1):
  `pom.xml` (`dsat-parent`, aggregator; third-party and sibling versions in `dependencyManagement`; plug-in versions in
  `pluginManagement`) · `dsat-bom` (no parent on purpose, so a user can import it; version kept in step by hand or
  `mvn versions:set`; lists api, api test-jar, core, cli, both executors, sqlite, dist) · `dsat-api` · `dsat-core` ·
  `dsat-cli` · `dsat-dist` · `plugins/dsat-executor-selenium` · `plugins/dsat-executor-restassured` ·
  `plugins/dsat-elements-sqlite`. The old single `dsat` artifact (`com.equbik:dsat`) and the assembly plug-in are gone.
- Packages moved (the user chose "rename now"): `com.equbik.framework.*` and `com.equbik.Launcher` no longer exist.
  `com.equbik.dsat.api` (+ `.results`, `.legacy`, test helpers in `.testing`), `com.equbik.dsat` (`Dsat`, `RunResult`,
  `DsatException`, `ValidationException`, in core) and `com.equbik.dsat.core.{actions,adapters(.csv),context,environments,
  executors,input(.json),models.input_models,perform,pipeline,plugins,reports,services}`, `com.equbik.dsat.cli.Launcher`,
  `com.equbik.dsat.selenium` (`Selenium`, `SeleniumPlugin`, `SeleniumBrowser`, `ExecutionException`, `.config`,
  `.drivers.chrome`, `.actions`, `.actions.advanced`), `com.equbik.dsat.restassured` (`RestAssured`, `RestAssuredPlugin`,
  `RestAssuredSetup`, `.config`, `.actions` incl. `HTTPMethods`), `com.equbik.dsat.sqlite`.
- What moved into `dsat-api` so that it imports nothing from core: `Element`, `Status`, `Fields`, `ElementData` (the
  `element.<id>.id/value` keys), `AdapterException`, `AdapterConfigException`, `ExecutorException` (all in
  `com.equbik.dsat.api`); `results.{ActionResult, StepResult, ScenarioResult, SuiteResult, StatusRollUp}` (the report
  models keep their names, so there are two `ActionResult`s: the interface `api.ActionResult` for actions and the
  legacy class `api.results.ActionResult` that the reports and the `TakeAction` classes use); `legacy.{TakeAction,
  Execution, StatusMessage, LegacyBridge}`. `LegacyBridge` is now generic: `bridge(type, parameterTypes, argumentsFromContext)`;
  `SeleniumActions` and `RestActions` give it their constructor shape. The api depends on `jackson-annotations` and on
  Lombok (`provided`, the user agreed).
- Plug-ins depend on `dsat-api` only (+ their technology, `jackson-annotations`, Lombok). `ActionRegistry.builtIn()` and
  `ExecutorRegistry.builtIn()` are deleted; `ElementSourceRegistry.builtIn()` now registers CSV only. The convenience
  constructors of `ElementActionPerform`/`StepActionPerform`/`ScenarioActionPerform` use an empty `new ActionRegistry()`.
  The four empty placeholders `Appium/Playwright/Testcontainers/WiremockConfig` stayed in core
  (`com.equbik.dsat.core.environments`); `QueryDBElements` (entirely commented out) went to the sqlite module.
- Build rules (maven-enforcer 3.4.1 `bannedDependencies`, phase `validate`, all scopes, transitive): `dsat-core` and
  `dsat-api`: no `org.seleniumhq.selenium`, `io.rest-assured`, `org.xerial:sqlite-jdbc`, `dsat-executor-*`,
  `dsat-elements-*` (api also no `dsat-core`); each plug-in: no `dsat-core`, no `dsat-cli`. Checked by adding RestAssured to
  `dsat-core`: the build fails with the rule's message. `CoreClasspathTest` (3 tests) asserts the same at runtime.
- Shaded jar (`dsat-dist/target/dsat-dist-0.2.0.jar`, 36 MB): `maven-shade-plugin` 3.5.0 with
  `ServicesResourceTransformer`, `ManifestResourceTransformer` (`Main-Class: com.equbik.dsat.cli.Launcher`,
  `Multi-Release: true`), signature files and `module-info.class` excluded, dependency-reduced pom off. Verified, not
  assumed: `META-INF/services/com.equbik.dsat.api.DsatPlugin` in the jar lists exactly `SeleniumPlugin` and
  `RestAssuredPlugin` (17 service files in total, third-party ones merged too), no `.SF/.DSA/.RSA`, no sqlite classes;
  `java -jar` prints the usage and exits 2. `ShadedJarIT` (failsafe 3.2.5, `mvn verify`) checks the services file, that a
  bare `URLClassLoader` over the jar finds both plug-ins with `ServiceLoader`, the manifest and the signatures.
  Shade warns about "overlapping resources" (`META-INF/LICENSE`, `NOTICE`, `DEPENDENCIES`, `MANIFEST.MF`,
  `groovy-release-info.properties`); that is expected and harmless.
- Test-jars: `dsat-api` (test helpers for action authors, 9.5e): `StubExecution`, `MapScenarioContext`, and the new
  `ActionTestKit` (runs one `Action` on one `Element` with a fake session, variables, scenario context and services;
  4 tests). `dsat-core`: `ExampleFiles` (copies the resource to a temp file when it comes from a jar), the example data
  `src/test/resources/example`, `LineScenarioSourcePlugin`.
- Where the tests live: api (13): `ApiContractTest`, `ActionTestKitTest`; core (98): everything that needs no plug-in
  (`RunReportingTest`, `StepSubstitutionTest`, `ScenarioCloseTest`, `SubstitutionTest`, loading, index, JSON source,
  reporters, ...); restassured (7): `RestActionsPrepareTest` (uses `MapScenarioContext`, not core); dist (74): the
  integration tests that need the real plug-ins: `DsatBuilderTest`, `ActionRegistryTest`, `ElementSourceRegistryTest`,
  `BuiltInExecutorPluginsTest`, `ExecutorRegistryTest`, `ScenarioPlannerTest`, `RestScenarioCharacterisationTest`, with
  `testing.BuiltIns` (registries with Selenium, RestAssured and SQLite) in place of the deleted `builtIn()` factories.
  `dsat-elements-sqlite` is a test-scope dependency of `dsat-dist`. The test count went from 185 to 192 (+3
  `CoreClasspathTest`, +4 `ActionTestKitTest`; `ElementActionPerformSourceTest` is the old source-grep test moved out of
  `ActionRegistryTest` so that it runs in core, where the source lives).

### Judgment calls in step 8 (the doc is silent; check them)

- Version was `0.2.0` when step 8 was made; the groupId change (`com.equbik` -> `com.equbik.dsat`) is a break for
  anyone using the old artifact, so the user decided to bump it: all poms are `0.3.0` now (5.2). The proposal's 9.1
  snippets read `com.equbik.dsat`, see 5.1 (e).
- The integration tests live in `dsat-dist` (the one module that has everything), not in a separate `dsat-it` module
  (settled: excluded, 5.3).
- Tests that read relative paths: the example env said `adapter_path: src/test/resources/example/elements.csv`, so the
  dist tests had to overwrite it. Settled (5.2): the example now says `elements.csv` and a relative `adapter_path` is
  resolved next to the environment file (`Dsat.Builder.resolveAdapterPath`); tests that parse the env from a string
  (no file) still set the path by hand.
- The CLI has no `--plugins` flag here (added in step 9); the version flag came later (5.2). `Main-Class` is set only in the shaded jar; `dsat-cli` alone is run
  with `mvn exec:java` or from a user's own project.
- The old `src/main/resources/META-INF/MANIFEST.MF` (IDE artifact, `Main-Class: com.equbik.Launcher`) was deleted.
- `README.md` described the pre-step-6 classes (`DSAT`, `SuiteActionPerform`); settled: rewritten in 5.1 (e).
- Not done on purpose: publishing (credentials), the release pipeline (deferred by the user), sources/javadoc jars,
  an ArchUnit test (Enforcer was chosen; excluded, 5.3), `Action` service files (none exist), an annotation processor
  (8.7, later).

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
  Skipped after an earlier failure, or thrown), `scenarioFinished`, `suiteFinished` in a `finally`. The scenario and
  step events and the durations came later, see 5.4.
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
- A throwing action was still converted to `ElementActionException` in step 7 (9.5d was not done then; done later,
  see 5.5).
- Report files that can't be written are logged, not an error (as before).
- Not implemented (then): duration per step/scenario/suite (done later, 5.4); per-step events (done later, 5.4); a `reports` entry other than `json` ships none (excluded, 5.3).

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
  Windows. `DSAT` is deleted. Confirmed by the user: it stays (the package matches the groupId; the collision reason
  is gone, but moving would only add another source-breaking change).
- Inline element `id` is optional; `${ref:..}`/outputs need an explicit id. Inline `relatedElement` defaults
  to null, CSV rows keep `""` (bug 3.2#3 untouched).
- No multi-scenario JSON arrays: one file = one scenario. A directory input is non-recursive, so an `env.json`
  lying in the same directory would be read as a scenario (settled: excluded, 5.3).
- An empty step and missing names are now validation errors at `build()` (before: a runtime
  `StepActionException`). Unknown actions in unskipped or skipped elements alike fail at `build()`.
- The CLI exit code is 1 when any action failed (before: 0 always), 2 for usage / `DsatException`.
- `ElementIndex` is storage-only now (`find`, `definedNames`); unmatched names are reported by the planner.
- `ExecutorRegistry.builtIn()`, `ElementSourceRegistry.builtIn()` and `ActionRegistry.builtIn()` remained for
  tests in step 6; SQLite is no longer in the core registry used by the builder (it comes with `SqlitePlugin`).
  Superseded in step 8: the `builtIn()` factories are deleted (tests use `testing.BuiltIns`).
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
- SQLite reads the optional `attributes` column (same `key=value;key2=value2` format; a table without the column
  gives no attributes). The parser is shared: `api.AttributesFormat.parse`; both sources wrap its error with the
  element id.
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
- The api reused `Element` and `Status` from the `framework` packages until step 8; they now live in `dsat-api`.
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
  elements are not resolved. Qualified names (`selenium:X`) were added later, see 5.2.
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
   rules never fire for CSV data (they do for SQLite). Left as is on purpose; to be dropped together with
   `relatedElement` as part of the context-sharing item (5.2, 5.3).
4. FIXED in step 4: `Element` is Lombok `@Data`, so `hashCode` covers mutable fields and
   `StaticVariables.isConfigured` keyed by `Element` was fragile. `StaticVariables` is deleted.
5. FIXED in step 7 (B3): an exception in a scenario used to escape `run()`: no report, no later scenarios. Now the
   scenario is reported as Failed, the report is written and the exit code is 1 (the session close was fixed in step 3).

### 3.3 Housekeeping

- `experiments/` is outside every module (decision 8.6; the user moved it to the repository root in the step 8 commit).
  It is now gitignored and untracked (kept on disk, see 5.2); do not re-add it. The staged deletion of
  `experiments/Main.java` went into the step 8 commit.
- The gitignored local data under `src/main/resources/scenarios` (numeric action codes) is gone from the repository,
  nothing to convert (5.2).
- Commit per step with the trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`;
  use `git add <paths>; git commit -m ... -- <paths>` so the staged `Main.java` deletion stays out.
- Keep CRLF in docs and sources; use edit/create tools; `core.autocrlf=true`.
- Build from the repository root: `mvn test` (unit tests of every module), `mvn verify` (also builds the shaded jar and
  runs `ShadedJarIT` and `PluginsFolderShadedJarIT`), `mvn clean verify` before trusting the shaded jar (a stale
  `target/dsat-dist-*.jar` is shaded again otherwise). `-pl <module>` needs `-am` because nothing is installed in the
  local repository.
- Test plug-in jars: `com.equbik.dsat.testing.PluginJars` (in the `dsat-core` test-jar) compiles source strings against
  `dsat-api` and writes a jar with the `DSAT-API-Version` entry and service files; use it instead of putting test
  classes on the class path (a class on the class path would win over the jar, parent-first).
- Big mechanical edits (package renames) were done with the edit tool through parallel sub-agents, one slice of files
  each, from a generated old-to-new FQN list; the compiler found the few same-package accesses that had lost their import.
- Do not create planning/notes markdown files other than this one.
- A run writes `results/<suite>.json` into the working directory unless the environment has `"reports": []` or an
  `output` for the `json` report; tests that run a suite use `"reports": []` so nothing is written.

## 4. Prompt to continue in a new chat

```
Context: Java / Maven test automation framework (DSAT) in C:\Users\Emil\IdeaProjects\DSAT2.
The architecture is decided. Read .docs\IMPLEMENTATION_PROGRESS.md first (steps 0-9 are done and committed, see
`git log`; the post-implementation review of section 6 is closed (R1-R19 are done, moved to 5.3 or skipped);
section 1f, section 2 "Remaining" and the notes in section 3 say what exists), then
.docs\MODULAR_ARCHITECTURE_PROPOSAL.md: section 8 (decisions, final; they win over code sketches), section 6 (nothing
is left in it) and 9.1 ("later": installer CLI, Docker images), 8.7 (annotation processor), and .docs\PROJECT_OVERVIEW.md
for current-code facts. The repository is a multi-module Maven build (dsat-api, dsat-core, dsat-cli, dsat-dist,
plugins/*), groupId com.equbik.dsat, packages com.equbik.dsat.*.

Task: ask me which open item to do next; do not pick one yourself. Nothing is open except what section 5.3 excludes
(release pipeline, `dependsOn` / `tags`, more reporters, context sharing, scenario input, R15, R16, R18); do not start
those unless I ask.
Whatever is chosen: compiling sub-steps, `mvn test` after each, `mvn clean verify` at the end.

Rules: Maven is at C:\Users\Emil\.m2\apache-maven-3.9.16\bin\mvn.cmd (not on PATH; JAVA_HOME=C:\Users\Emil\.jdks\temurin-25.0.5.1, Java 25),
run from the repository root; the test count must not drop (351 unit tests: api 18, processor 10, core 175, selenium 24,
restassured 20, dist 104, plus 22 integration tests). Keep the build rules: dsat-core and dsat-api free of Selenium, RestAssured and sqlite-jdbc
(Maven Enforcer), plug-ins depend on dsat-api only, every META-INF/services file merged in the shaded jar. One commit per
piece of work with the trailer "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>", using a pathspec
commit (`git add <paths>; git commit -- <paths>`) so that nothing the user changed on their own goes in. Use the edit
and create tools, keep CRLF. experiments/ is gitignored and untracked, keep it on disk and do not re-add it (5.2). Do not create markdown files except updating
.docs\IMPLEMENTATION_PROGRESS.md. Ask me before deviating from the doc and about what the doc leaves open.
```

## 5. Pending items (to walk through one by one)

Collected from the continuation prompt (section 4), section 2 "Remaining", the judgment-call lists and the notes.
Nothing here is a step of the proposal; the user picks the order, nothing is started on its own.

### 5.0 Do first (the user's order, before everything below)

- [x] 1. Upgrade to the latest Java. DONE (committed in `812222d`; tests deliberately not run, dependencies untouched except
  Lombok). Decisions: target Java 25 (latest LTS; Java 27 is the newest feature release), chosen by the user over 21
  and 27. Changes in the parent `pom.xml`: `maven.compiler.source/target` 17 replaced by `maven.compiler.release` 25;
  `maven-compiler-plugin` pinned to 3.15.0 (property `compiler.plugin.version`, was unpinned, i.e. the Maven default)
  with `<proc>full</proc>`, because since JDK 23 javac no longer runs annotation processors found on the classpath by
  default (Lombok produced "cannot find symbol getX()" errors without it); Lombok 1.18.30 -> 1.18.48, the one
  dependency change, because Lombok 1.18.30 cannot run on javac newer than 21. No Enforcer `requireJavaVersion` exists.
  Tooling: JDK Temurin 25.0.5.1 installed to `C:\Users\Emil\.jdks\temurin-25.0.5.1` (JDK 17 and 23 left in place);
  Maven 3.9.16 unpacked to `C:\Users\Emil\.m2\apache-maven-3.9.16` (the IntelliJ-bundled 3.8.1 is too old). Checked:
  `mvn -DskipTests -DskipITs clean package` is green for all 9 modules incl. the shaded `dsat-dist` jar (shade 3.5.0
  copes with the class files, version 69). NOT checked: unit / integration tests on 25 (`PluginJars` jars at test
  time, `ShadedJarIT`, `PluginsFolderShadedJarIT`), Selenium / RestAssured / Groovy at runtime on 25, surefire / failsafe
  3.2.5 and byte-buddy 1.14.9 (Mockito-like agents) on 25: do that with item 2. Leftovers: set the project SDK and
  language level to 25 in IntelliJ and point its Maven at 3.9.16 (IDE settings, not in the repo); a harmless
  `sun.misc.Unsafe` warning from Lombok is printed during compilation; README does not state a Java version.
  (Update: item 2 ran the full test suite on Java 25, all green, so the "NOT checked" part is now covered, except
  the live-browser / live-HTTP runtime of Selenium and RestAssured, which no test exercises.)
- [x] 2. Upgrade all dependencies to the latest versions. DONE (committed in `812222d`). Four sub-steps, each followed by
  `mvn clean verify` on Java 25 (229 unit tests: api 13, core 127, restassured 7, dist 82, plus 14 integration tests,
  counts unchanged; Enforcer bans and `ShadedJarIT` / `PluginsFolderShadedJarIT` green each time). Versions, all in
  the parent `pom.xml` (`dsat-bom` holds only the `com.equbik.dsat` artifacts, there was nothing to bring in step):
  - Plug-ins: surefire / failsafe 3.2.5 -> 3.6.1, enforcer 3.4.1 -> 3.7.0, shade 3.5.0 -> 3.6.2, jar 3.3.0 -> 3.5.1,
    compiler 3.15.0 -> 3.16.0; clean 3.5.0, resources 3.5.0, install 3.2.0, deploy 3.2.0 are now pinned in
    `pluginManagement` (they were the unpinned Maven defaults). The 4.0.0-beta plug-ins were not taken (pre-release).
  - Test library: JUnit 5.10.2 -> 6.1.3 (new major, no code change needed).
  - Runtime: Jackson 2.17.0 -> 2.23.0 (still the 2.x line; Jackson 3 `tools.jackson` is a package / API migration, not
    done; `jackson-annotations` has its own version, 2.23, new property `jackson-annotations.version`), commons-csv
    1.10.0 -> 1.14.1, sqlite-jdbc 3.45.1.0 -> 3.54.1.0, Lombok 1.18.48 (already latest from item 1).
  - RestAssured 5.4.0 -> 7.0.0: in 7 the Groovy path engines are optional and `jsonPath()` failed to compile, so
    `dsat-executor-restassured` now declares `io.restassured:json-path-gpath` and `xml-path-gpath` (managed with
    `rest-assured.version`). The default HTTP client is now the JDK one (`http-client-jdk`, runtime), not Apache
    HttpClient, so the shaded jar no longer carries httpclient / httpcore for RestAssured.
  - Selenium 4.18.1 -> 4.54.0: `org.openqa.selenium.html5` / `remote.html5` (`LocalStorage`, `RemoteWebStorage`) are
    gone, so `GetLocalStorage` now reads `window.localStorage.getItem(<marker>)` through `JavascriptExecutor` (same
    result: the String value, null when the key is missing). Not run against a real browser.
  Not verified by any test: real HTTP calls on RestAssured 7 (JDK client, new request defaults) and a real browser on
  Selenium 4.54; a manual smoke run of a scenario is advisable. Harmless JVM warnings during the build: Lombok's
  `sun.misc.Unsafe` and a restricted-native-access notice (add `--enable-native-access=ALL-UNNAMED` later if wanted).

Items 1 and 2 are done; they were independent of the rest.

### 5.1 Candidates named in the prompt

- [ ] (a) EXCLUDED from this implementation, see 5.3. Release pipeline: CI that builds, deploys to GitHub Packages and
  attaches the `dsat-dist` jar to a release per tag. Deferred to the very end (the user's call). Only `distributionManagement` (server id `github`,
  `https://maven.pkg.github.com/eQubik/dsat2`) exists. Not done on purpose: publishing (credentials), sources/javadoc jars.
- [x] (b) Real plug-in jars usable in the `plugins/` folder. DONE (committed in `f1aae38`). Decision: a fat jar per plug-in
  (the "library jars are rejected" rule of step 9 stays). New `plugins/pom.xml` (`dsat-plugins-parent`, between
  `dsat-parent` and the three plug-in modules; the root lists the module `plugins`) runs `maven-shade-plugin` and attaches
  `<artifactId>-<version>-plugin.jar` next to the thin jar (the thin jar, which `dsat-dist` and Maven users take, is
  unchanged). The `-plugin` jar has its libraries inside (Selenium, RestAssured + Groovy path engines, sqlite-jdbc), the
  manifest entries `DSAT-API-Version: ${project.version}` and `Multi-Release`, merged `META-INF/services`, no signature
  files and no `module-info`; `dsat-api` and `jackson-annotations` are left out (the host always has them).
  Proof: `PluginFatJarsIT` in `dsat-dist` (4 tests): manifest / service file / no `dsat-api` in each jar; a "lean host"
  (`target/lean-host`: api, core, cli, Jackson, commons-csv only, copied by `maven-dependency-plugin` 3.8.1, new
  `dependency.plugin.version`) in a separate JVM with only the RestAssured `-plugin.jar` in the folder runs a real GET
  against a local HTTP server; all three jars load together. Proposal 9.1 example B now works with
  `dsat-executor-restassured-<version>-plugin.jar` (the file name has the version and the `-plugin` suffix). Also fixed a
  stale assertion in `ActionRegistryTest` (18 Selenium actions since `EnterByPIN` was removed).
  `mvn clean verify` on Java 25: all green (unit tests 229, integration tests 14 -> 18).
- [x] (c) Annotation processor that generates `META-INF/services/...Action` from `@DsatAction` (8.7). DONE (not
  committed yet). New module `dsat-processor` (`com.equbik.dsat.processor.DsatActionProcessor`, registered through
  `META-INF/services/javax.annotation.processing.Processor`; no dependency on `dsat-api`, it works on names; in the
  root modules, `dependencyManagement` and `dsat-bom`). It writes `META-INF/services/com.equbik.dsat.api.Action`
  (sorted, binary names such as `com.acme.Holder$Nested`) and keeps entries already in the file (a hand-written one
  in `src/main/resources`); after deleting an action class run `clean`, or a stale line stays. A bad class is a
  compile error naming it instead of a `ServiceConfigurationError` at run time: not a class, abstract, not public,
  non-static inner / local, no public no-arg constructor, does not implement `Action`. Use: add `dsat-processor` with
  scope `provided` to a plug-in project. On JDK 23+ javac runs class-path processors only with `-proc:full`
  (Maven `<proc>full</proc>`, as the parent pom already sets). The module compiles with `<proc>none</proc>`.
  Proof: `DsatActionProcessorTest` (10, compiles source strings with `javax.tools`): sorted and nested names,
  `ServiceLoader` over the generated file reads the `@DsatAction` metadata, no annotated class means no file, merge
  with an existing file, each error case, discovery from the class path with `-proc:full`. No built-in plug-in uses it
  (they register through `ActionProvider`). `mvn clean verify` on Java 25: all green.
- [x] (d) Installer CLI (`dsat plugin add|list|remove`) and Docker images (9.1 "later"). DONE (committed in `fb901d6`).
  - Installer: `PluginInstaller` (`dsat-core`, `core/plugins`) does the work, `PluginCommand` (`dsat-cli`, package
    private) reads the arguments and prints; `Launcher` hands everything after a first argument `plugin` to it (so an
    environment file literally named `plugin` is not possible). Usage:
    `dsat plugin add <plugin>... [--plugins <dir>] [--repo <url|dir>]`, `dsat plugin list [--plugins <dir>]`,
    `dsat plugin remove <name>... [--plugins <dir>]`. The folder is `--plugins`, else `plugins` next to the jar (created
    by `add`); not running from a jar needs `--plugins`. Exit 0 done, 1 the operation failed (message on stderr), 2 usage.
  - `<plugin>` is: an alias (`selenium`, `restassured`, `sqlite` = the self-contained `-plugin` jar of the built-in
    plug-in at the running dsat-api version), Maven coordinates `group:artifact:version[:classifier]` (resolved against
    `--repo`, else the `DSAT_PLUGIN_REPO` environment variable, else Maven Central; a repository is an http(s) URL or a
    local directory such as `~/.m2/repository`), an http(s) / `file:` URL, or a jar on disk. A jar from a repository is
    checked against its published `.sha1` (a mismatch stops the install; a missing `.sha1` is only reported).
  - Safety: the jar is downloaded into a hidden staging directory inside the folder, checked alone with the new
    `PluginDirectory.inspect(file, apiVersion)` (manifest, API version, service files), moved in, then the whole folder is
    opened once more with the host class loader, which finds a service class declared twice (two jars, or a jar and the
    bundle). On failure the folder is put back as it was ("Nothing was changed"). Same file name = replaced. Consequence:
    `plugin add selenium` on the standard bundle is refused ("duplicate DsatPlugin ...SeleniumPlugin"), the bundle already
    has it; the installer is meant for the plug-ins the bundle lacks and for third-party jars, or for a lean host.
    `remove` takes a file name (with or without `.jar`) or an artifact id / alias followed by the version; several
    matches are an error. `list` shows each jar with its API version and services, and `NOT A PLUG-IN: <why>` (exit 1).
  - Proof: `PluginInstallerTest` (19, `dsat-core`: file / repository directory / http / alias, checksum ok / wrong /
    missing, not-a-plug-in, wrong API version, duplicate with another jar and with the host, rollback restores the old
    jar, list, remove), `PluginCommandTest` (8, `dsat-dist`: arguments, exit codes, option / environment precedence),
    ITs: `PluginsFolderShadedJarIT` (+3: add then run, remove, the bundle refuses a duplicate) and `PluginFatJarsIT` (+1:
    alias from a Maven-layout repository into a lean host, then a real request). `mvn clean verify` on Java 25: all green
    (unit tests 266: api 13, processor 10, core 146, restassured 7, dist 90; integration tests 22).
  - Not done: nothing is published yet, so the default repository (Maven Central) has no DSAT artifacts until the release
    pipeline (a) exists; use `--repo` meanwhile. No authentication for a private repository (GitHub Packages needs one),
    no version resolution (`group:artifact` without a version), no transitive dependencies (a plug-in jar must be
    self-contained anyway), no signature check beyond SHA-1.
  - Docker: `Dockerfile` in the root (multi-stage: `maven:3.9-eclipse-temurin-25` builds `dsat-dist`, runs on
    `eclipse-temurin:25-jre` as the non-root user `dsat`; entry point `java -jar /opt/dsat/dsat.jar`, working directory
    `/work`, `VOLUME /opt/dsat/plugins` which is the folder next to the jar, so mounted or `plugin add`-ed jars are used
    without an argument), `.dockerignore`, `docker/docker-compose.yml` (a `selenium/standalone-chromium` Grid plus the
    `dsat` service, volumes `dsat-plugins` and `dsat-results`) and `docker/example/{env.json,scenario.json}` (remote
    Selenium: `host_name` `http://selenium`, `host_port` `:4444/wd/hub`). The image has no browser, Selenium scenarios use
    the Grid. NOT VERIFIED: no Docker is installed here, so the image was never built and the compose file never run;
    only the example files were run through the shaded jar (they plan and reach the point of connecting to the missing
    Grid) and the tags `maven:3.9-eclipse-temurin-25`, `eclipse-temurin:25-jre`, `selenium/standalone-chromium:latest`
    were checked to exist on Docker Hub. Try `docker compose -f docker/docker-compose.yml run --rm dsat` once.
- [x] (e) Refresh `README.md` and the proposal's snippets. DONE (committed in `288123c`; documentation only, no code or
  build change, so no test run). `README.md`: the "Getting started" section (it described the deleted `DSAT`,
  `SuiteActionPerform`, `ScenarioActionPerform`, `StaticVariables.action()` and the missing `Scheme.png`, removed in
  step 8) was rewritten for the current state: the module table, build (`mvn -DskipTests package`) and run
  (`java -jar dsat-dist-<version>.jar env.json scenario...`, exit codes 0 / 1 / 2, `results/<suite>.json`), how a run
  works (`Dsat` builder, scenario and element sources, `ScenarioPlanner`, executors, actions, reporters), plug-ins
  (Maven with `dsat-api` / `dsat-processor`, the `plugins/` folder, `dsat plugin add|list|remove`) and Docker (with the
  "never built" caveat of (d)). The intro and the closing paragraphs were left as they were. The scheme picture was
  dropped (the file no longer exists and it drew the old classes). `MODULAR_ARCHITECTURE_PROPOSAL.md`: the 9.1 Maven
  snippet uses groupId `com.equbik.dsat`; the 9.1 drop-in layout shows the folder as built (the bundle already holds
  the built-in plug-ins, folder jars are the self-contained `-plugin.jar` files with `DSAT-API-Version`, `--plugins`,
  the installer aliases); the 9.1 priority table and 9.5 step 1 mention SQLite and the processor; the 3.1 module tree
  lists `dsat-processor`; the section 9 intro no longer says "nothing exists yet". Left as history on purpose:
  section 10 (discussion, e.g. the "gaps" list of 10.3) and the code snippets of sections 3-6 that show the old names.
  Java: the docs say 25 now (the 21 / 17 mismatch is gone, 5.0 item 1); the README states Java 25.

### 5.2 Other open points found in the document

- [ ] EXCLUDED from this implementation, see 5.3. Context sharing: `LegacyActionContext.service()` returns
  `Optional.empty()`; nothing writes to `SuiteContext` automatically (sharing across scenarios must go through
  `scenario.suite()`). `relatedElement` (CSV `related_element`) was originally tied to this: it points to the element
  whose stored result (`element.<id>.id` / `element.<id>.value`) is used by the current one (marker suffix,
  `SetGlobalHeader` token). It is to be reworked together with context sharing, and `relatedElement` and its handling
  (`RestActions.prepare`, the `relatedElement == null` rules, the CSV `""` instead of null, pre-existing bug 3.2 #3)
  are to be dropped as part of that item, not fixed separately. Until then they stay as they are.
- [x] The gitignored local data under `src/main/resources/scenarios` used numeric action codes. NOT APPLICABLE: the
  folder (and the top-level `src/`) no longer exists in the repository, so there is no data to convert. The scenario
  files that exist (`dsat-core/src/test/resources/example`, `docker/example`) already use action names, and
  `JsonScenarioSourcePlugin` reads `action` as a name. If old local data turns up, rewrite its codes to names by hand.
- [ ] EXCLUDED from this implementation, see 5.3. Scenario fields `dependsOn` / `tags` are read but not handled.
- [x] Reports: duration per step/scenario/suite and per-step events. DONE, see 5.4. A reporter other than `json` is
  EXCLUDED from this implementation, see 5.3.
- [x] 9.5d: a throwing action is a Failed result. DONE, see 5.5.
- [x] Qualified action names (`selenium:X`). DONE: `ActionRegistry.find` / `describeUnknown` accept `executor:Name` when
  the qualifier is the scenario's executor (another qualifier is a validation error); `ElementActionPerform` hands
  actions and providers the element copy with the plain name, so `RestActions.prepare` still sees `GETRequest`.
- [x] SQLite element source reads the optional `attributes` column. DONE, see section 1b (`AttributesFormat`).
- [ ] EXCLUDED from this implementation, see 5.3. A directory scenario input is non-recursive, so an `env.json` in the
  same directory is read as a scenario; no multi-scenario JSON arrays (one file = one scenario).
- [x] CLI version flag. DONE: `java -jar dsat-dist-<version>.jar --version` prints `dsat <version>` and exits 0 (only as
  the single argument). The version is `Implementation-Version` of the shaded jar's manifest (`${project.version}`,
  set in `dsat-dist/pom.xml`); outside a jar (IDE, `mvn exec:java`) it prints `dsat unknown`. Checked by
  `LauncherArgumentsTest`, `ShadedJarIT` (manifest entry) and by running the built jar.
- [ ] EXCLUDED from this implementation, see 5.3. An ArchUnit test (Enforcer was chosen in step 8) and a separate `dsat-it`
  module (integration tests live in `dsat-dist`).
- [x] Judgment calls of steps 4, 6, 7 and 8 (sections 1a, 1c, 1d, 1e) were walked through with the user, one by one.
  CONFIRMED (kept as they are): step 4 (a literal undeclared `$NAME`; the REST url rule for any non-empty value),
  step 6 (optional inline element id; empty step / missing name fail at `build()`; exit code 1 on a failed action;
  unknown action fails at `build()` even in skipped elements), step 7 (a throwing scenario does not abort the suite;
  only `RuntimeException` is caught; an unwritable report is only logged), step 8 (the old `MANIFEST.MF` stays
  deleted). CHANGED and done: the version is bumped from `0.2.0` to `0.3.0` in every pom (the plug-in API check
  accepts `0.3.x`, so jars built for `0.2.x` are refused; `mvn clean` is needed once to drop stale jars in `target`),
  and a relative `adapter_path` of the environment file is resolved next to that file when it exists there (else as
  before, relative to the working directory); the example env uses `elements.csv` (`DsatBuilderTest`,
  `ExampleParsingTest`). KEPT FOR NOW, broader decision EXCLUDED (see 5.3): the reporters get the unsubstituted
  template element. The builder package `com.equbik.dsat` (not `com.equbik`) was reviewed last and CONFIRMED: it stays.
  The proposal's 9.1 bundle note was updated for SQLite (1f). Item closed.
- [x] Housekeeping: `experiments/` is excluded from git and no longer tracked, but kept on disk. Done with
  `git rm -r --cached experiments` plus a `/experiments/` entry in `.gitignore`; the files were not deleted. This
  supersedes "stays untouched" (8.6).

### 5.3 Exclusions (explicitly NOT part of this implementation)

Decided by the user. Do not start these, and do not pick them up as a "next item", unless the user asks again.

- 5.1 (a) Release pipeline: the CI / GitHub Actions workflow that builds, deploys to GitHub Packages and attaches the
  `dsat-dist` jar to a release per tag (including an optional PR/push CI workflow, the `.github/` folder, publishing
  credentials, sources/javadoc jars). The existing `distributionManagement` (server id `github`,
  `https://maven.pkg.github.com/eQubik/dsat2`) stays as it is. Open questions kept for later: version scheme (manual
  pom bump or tag-driven), tag format (`v0.2.0`), whether to add a PR/push CI, repo/package visibility.
- 5.2 Scenario fields `dependsOn` / `tags`: handling them (ordering / skipping by dependency, filtering by tag) is left
  to a different implementation. They stay read but not handled; do not touch them here.
- 5.2 Reports: more reporters than the built-in `json` (JUnit XML, Allure, HTML, console summary, ...), in core or as
  plug-ins. The SPI is ready for them (`ReporterPlugin` + `RunListener` with the events of 5.4); none is written here.
- 5.2 Context sharing (`LegacyActionContext.service()`, automatic `SuiteContext` writes) together with `relatedElement`
  and its handling: left to a different implementation, as one item. Do not fix the `relatedElement == ""` (CSV) vs
  null mismatch (3.2 #3) or touch `RestActions.prepare`'s related-element rules here.
- 5.2 Scenario input: the directory input stays non-recursive (so an `env.json` lying in the same directory is read as
  a scenario) and a JSON file stays one scenario (no multi-scenario arrays). Left to a different implementation; do not
  change the directory scanning or the scenario file format here.
- 5.2 Step 8 leftovers: an ArchUnit test (Maven Enforcer `bannedDependencies` plus `CoreClasspathTest` already enforce
  the layering) and a separate `dsat-it` module (the integration tests stay in `dsat-dist`). Do not add them here.
- 5.2 What a reporter / `RunListener` receives: today the unsubstituted template element, so secrets (`${env:..}`) stay
  out of reports. The broader decision (what the reports and listeners should carry: substituted values, masking,
  per-report options) is left to a different implementation; do not change it here. (Later: R4 added masking of
  `${env:}` values and the per-report `mask` option, and every listener now gets masked copies.)
- 6.4 R15 Executor type mismatch: the planner validates actions against `ExecutorPlugin.type()`, while
  `ElementActionPerform` looks them up by `ExecutorSession.type()`, so a third-party plug-in whose two `type()`s differ
  passes `build()` and aborts at run time. Left to a different implementation; do not change it here. Options noted:
  look up by `ExecutableScenario.executorType` at run time, or (preferred) check the two types right after
  `ExecutorRegistry.open` in `Dsat.runScenario`, fail that scenario and close the session, and state the contract in
  the `type()` Javadoc of `ExecutorPlugin` and `ExecutorSession`.
- 6.4 R16 Input validation: `Launcher.Arguments.parse` takes any unknown `--option` as a positional argument
  (`--help` only works because one positional is a usage error; `--plugin dir env.json sc.json` reads `--plugin` as
  the environment file), and duplicate scenario names in one suite and an action name containing `:` are not
  rejected. Left to a different implementation; do not change it here.
- 6.4 R18 Installer trust: the installer verifies a download only against the `.sha1` of the same server and accepts
  `http://` repositories and URLs, while the jar it installs is code that runs. Known in 5.1 (d) ("no signature check
  beyond SHA-1"). A risk to revisit with the release pipeline (5.1 (a), also excluded); do not change it here.

### 5.4 Reports: durations and step events (done)

- `Timing` (`dsat-api`, `results`): `now()` is the UTC time stamp text (the format `ActionResult` already used) and
  `millisBetween(start, end)` the duration in ms (never negative; null when a time is missing or not a time stamp).
- `StepResult`, `ScenarioResult`, `SuiteResult` got `startTime` and `endTime`; with `ActionResult` all four have a
  computed `getDurationMs()` (Long, null until it ends, so it is left out of the JSON then). It is serialised in the JSON
  report and ignored when reading a report back (same pattern as `status`). The old 2-argument constructors stay.
- Who sets the times: `StepActionPerform.process` (step, end in a `finally`), `Dsat.run` (scenario around the
  executor open / run / close, so a scenario that threw or did not open has them; suite, end set before `suiteFinished`).
  The `scenario setup` step of `ScenarioFailure` has start = end.
- `RunListener` got 3 default no-op events: `scenarioStarted(String scenarioName)` (before the executor opens, always
  paired with `scenarioFinished`), `stepStarted(String scenarioName, String stepName)`, `stepFinished(StepResult)`.
  Order: `suiteStarted`, `scenarioStarted`, (`stepStarted`, `actionFinished`*, `stepFinished`)*, `scenarioFinished`,
  `suiteFinished`. `CompositeRunListener` forwards them with the same "log and go on" rule.
- Judgment call (check it): an exception that ends a step is now recorded as the step's Failed action by
  `StepActionPerform.process` itself (`ScenarioFailure.addFailure`), before `stepFinished`, so a listener sees the
  failure in the step result. `ScenarioActionPerform.hasRecorded(e)` tells `Dsat.runScenario` not to record it a second
  time; exceptions outside a step (executor open, setup) are still recorded by `ScenarioFailure.record`. The results
  are the same as before; only the moment changed.
- Tests: `RunReportingTest` (order of all events, a throwing step, an executor that does not open, times at every level
  nested in their parent, JSON fields, JSON read back), `TimingTest`.

### 5.5 9.5d: a throwing action is a Failed result (done)

- `ElementActionPerform.invokeAction`: a `RuntimeException` from the action's `prepare` or `execute` becomes a Failed
  `ActionResult` like a returned `failed(...)`: `actionInfo` = the exception message (its class name when there is
  none), `exception` = the class of the exception that was thrown (not `ElementActionException`; the old
  "Action invocation failure:" prefix is gone). The element's `actionFinished` event and the later elements work as for
  a returned failure: the rest of the step and the following steps are Skipped, the scenario is reported with them
  instead of ending at the element.
- Judgment call (check it): what still throws `ElementActionException` and aborts the scenario (Failed, reported by
  `StepActionPerform` / `ScenarioFailure` as in 5.4) are the failures that are not the action's own: a name that does
  not resolve and a placeholder that does not substitute (`${env:..}` / `${ref:..}`). Only `RuntimeException` is turned
  into a result; an `Error` still escapes.
- Tests: `RunReportingTest` (a throwing action: events, Skipped rest, `exception` content; one with no message; the
  abort path now uses an unresolvable `${ref:}` instead of a throwing action).

Rules for whichever item is taken: compiling sub-steps, `mvn test` after each (351 unit tests must not drop), `mvn clean
verify` at the end (22 integration tests), one pathspec commit per piece of work with the Co-authored-by trailer.

## 6. Post-implementation review (December 7, 2026)

An independent review of the code at `8d679f0` (branch `develop`, clean working tree) against this document and
`MODULAR_ARCHITECTURE_PROPOSAL.md`. When it was written it only recorded findings (**no code, build or other
documentation was changed**). **Update (December 14): every finding is closed (done, moved to 5.3 or skipped, each
marked in place); 6.5 is corrected.** Counts in 6.1 are as at the start of the review (the current ones are in
section 1).

### 6.0 How to use this section

- Every finding has an id (`R1` ... `R19`). Refer to it by that id in commits and when asking the user.
- "Confirmed by running" means the behaviour was reproduced on the built `dsat-dist-0.3.0.jar`; "by reading" means it
  follows from the source and was not executed.
- **Ask the user which finding to take; do not pick one yourself** (the rule of section 4 still holds). Suggested
  order: R1, R2, R3 (small, each a correctness problem a first user meets), then R6, R9, then R4 and R5 together.
- Findings marked **NEEDS A DECISION** reverse or extend something the user confirmed or excluded earlier (5.2, 5.3,
  5.5). Ask before touching them, and quote the earlier decision in the question.
- Each fix needs a test that fails before it; "How to reproduce" says what such a test looks like. Rules as before:
  `mvn test` after each sub-step, `mvn clean verify` at the end, the counts of 6.1 must not drop, one pathspec commit
  per finding with the Co-authored-by trailer, CRLF, update this section (mark the finding `[x]` with the commit).

### 6.1 What was checked, and what is fine

- `mvn clean verify` on Java 25 (Maven 3.9.16): BUILD SUCCESS. **Current counts: 286 unit tests (api 18, processor 10,
  core 154, restassured 7, dist 97) and 22 integration tests (`ShadedJarIT` 5, `PluginsFolderShadedJarIT` 12,
  `PluginFatJarsIT` 5).** The "229 / 14" of sections 1, 4 and 5 is out of date. Jars: `dsat-dist-0.3.0.jar` 52.6 MB;
  `-plugin.jar` of Selenium 27.8 MB, RestAssured 9.9 MB, SQLite 11.6 MB.
- Steps 0-9 are in the code as sections 1 and 1a-1f describe them. The proposal's "test of success" holds: core and
  api have no Selenium, RestAssured or sqlite-jdbc (Enforcer in both poms, `CoreClasspathTest`), the plug-ins depend on
  `dsat-api` only (Enforcer in each plug-in pom), and an action, executor, element source, scenario source or reporter
  is added with no edit to core (`ServiceLoader`, the builder, the `plugins/` folder).
- RestAssured 7 timeouts work (5.0 item 2 left real HTTP unverified): `socket_timeout` 1000 against a local server
  that answers after 4000 ms gave a Failed action after 1028 ms.
- One `build()` runs twice (`run()`; `run()`), each with its own suite name and report.
- Planner validation (unknown action / executor / element, duplicate inline name, qualified names), the plug-in folder
  checks and the installer's rollback behave as documented.
- The probes: the CLI through `java -jar` with small environment files, and the builder through a scratch class run
  with `java -cp dsat-dist-0.3.0.jar Probe.java` against a JDK `HttpServer`. They lived outside the repository and
  were deleted.

### 6.2 Defects confirmed by running

- [x] **R1. An `AssertionError` thrown by an action ends the whole run. DONE (suggested fix applied).**
  Fixed: `ElementActionPerform.invokeAction` catches `RuntimeException | AssertionError` (Failed result, `exception` =
  class name); other `Error`s still escape, but `Dsat.runScenario` records the partial scenario (`ScenarioFailure`
  now takes a `Throwable`) into the suite and notifies `scenarioFinished`, so `suiteFinished` and the report show
  where it stopped. Tests: `RunReportingTest` (`anAssertionErrorFromAnActionIsAFailedAction...`,
  `anOtherErrorEndsTheRunButTheReportShowsWhereItStopped`). Core: 156 tests pass.
  Where: `ElementActionPerform.invokeAction` and `getAction`, `StepActionPerform.process`,
  `ScenarioActionPerform.executeSteps`, `Dsat.runScenario` all catch `RuntimeException` only. `AssertionError` is an
  `Error`, and it is what AssertJ, Hamcrest, JUnit `assert*` and RestAssured `.then()...` throw, i.e. what an author
  of a verifying action (proposal 9.5 `VerifyText`) will naturally use.
  Observed: three scenarios, the second has an action that throws `new AssertionError("expected 1 but was 2")`.
  `run()` threw the error; the JSON report held 1 scenario of 3 (the asserting scenario was not in it, the third never
  ran); from the CLI that is a stack trace and exit code 1.
  Conflict: decision 9.5d says "core converts any exception into the same Failed result". The user CONFIRMED "only
  `RuntimeException` is caught" in 5.2 for a throwing *scenario* (step 7) and 5.5 lists it as a judgment call to check.
  Suggested fix: in `ElementActionPerform.invokeAction` treat `AssertionError` like a `RuntimeException` (a Failed
  result, `exception` = the class name); leave the other `Error`s (`OutOfMemoryError`, `LinkageError`, ...) escaping.
  Separately, in `Dsat.run` add the partial result of a scenario that ended with an `Error` to the suite before
  `suiteFinished`, so the report shows where it stopped.
  How to reproduce: `RunReportingTest`-style, an action registered with
  `.action("stub", "Assert", ctx -> { throw new AssertionError("x"); })` between two passing scenarios.

- [x] **R2. Element-source and other set-up errors leave the CLI as a stack trace with exit code 1. DONE.**
  Fixed: `ScenarioPlanner.loadElements` wraps a `RuntimeException` of `sources.open` / `source.load` into a
  `DsatException` naming the adapter type (cause kept); `CsvElementSource` reports a bad row (non-numeric id, fewer
  than 9 columns) as an `AdapterException` with the file and record number; `Dsat.Builder.registerPlugins` turns the
  `IllegalArgumentException` of `ActionRegistry.register(Class)` and every `ServiceConfigurationError` (with or
  without a plug-in folder) into a `DsatException`; `Launcher` prints the message of any `RuntimeException` of
  `build()` and exits 2. Checked: the shaded jar with a missing CSV prints one line, exit 2. Tests:
  `ElementLoadingTest.anInvalidRowIsAnAdapterException...`, `ScenarioPlannerTest.aMissingAdapter...` (now a
  `DsatException` caused by `AdapterConfigException`). Original report:
  Where: `Launcher.main` catches `DsatException | IllegalStateException` around `build()`. `AdapterException` and
  `AdapterConfigException` (`dsat-api`, plain `RuntimeException`s) and whatever a source throws while reading come out
  of `ScenarioPlanner.loadElements` unwrapped.
  Observed (each: stack trace, exit 1; README and section 2 promise a message and exit 2; 1 also means "an action
  failed", so CI cannot tell the two apart):
  missing CSV file (`AdapterException: CSV Mapping skipped due to: nope.csv ...`); a scenario that references a stored
  element with no `adapter` section (`AdapterConfigException`); unknown adapter type (`AdapterConfigException: Wrong
  adapter type 'xml'. Known types: [csv, db]`); a CSV row with a non-numeric id (`NumberFormatException` from
  `CsvElementSource.load`); a CSV row with fewer than 9 columns (`ArrayIndexOutOfBoundsException` from `CSVRecord.get`).
  By reading, the same path: an `Action` service class without `@DsatAction` (`IllegalArgumentException` from
  `ActionRegistry.register(Class)`), a `ServiceConfigurationError` when no plug-in folder is used.
  Suggested fix: core does the wrapping, because a plug-in cannot throw `DsatException` (it lives in core):
  `ScenarioPlanner.loadElements` turns a `RuntimeException` of `sources.open` / `source.load` into a `DsatException`
  that names the adapter type; `CsvElementSource` reports a bad row as an `AdapterException` with the file and the
  record number (as it already does for attributes); `Dsat.Builder.registerPlugins` turns the registration
  `IllegalArgumentException` into a `DsatException`. As a net, `Launcher` prints the message of any `RuntimeException`
  of `build()` and exits 2.
  How to reproduce: `PluginsFolderShadedJarIT`-style process test (exit code and no "Exception in thread"), plus unit
  tests on `Dsat.builder().build()` expecting `DsatException`.

- [x] **R3. RestAssured state leaks from one scenario into every later one. DONE (small fix; the larger one is open).**
  Fixed: `RestAssuredSetup` calls `io.restassured.RestAssured.reset()` in the constructor (before it applies its own
  base URI and timeouts) and in `close()`, so the header of `SetGlobalHeader`, the timeouts and the base URI of one
  session do not reach the next scenario, `run()` or `Dsat`. Test: `RestAssuredSetupTest`. Still open, together with
  B12 and the parallel proposal: the session owning a `RequestSpecification` instead of the statics (two sessions at
  the same time still share them). Original report:
  Where: `RestAssuredSetup` writes the statics `io.restassured.RestAssured.baseURI` and `.config`; `SetGlobalHeader`
  writes `RestAssured.requestSpecification`; `RestAssuredSetup.close()` is empty ("RestAssured state is global").
  Observed: scenario `login` on executor `one` runs `SetGlobalHeader X-Token=secret-of-one`; scenario `other` on
  executor `two` (another `base_url`) sent `X-Token: secret-of-one`; so did a second `run()` of the same `Dsat` and a
  new `Dsat` built afterwards in the same JVM. By reading, the timeouts leak the same way: an executor without
  `socket_timeout` keeps the config of the one opened before it.
  Why it matters: decision 8.3 advertises several executors of one type (`staging-api`, `prod-api`); a token of one
  host goes to the other. It is also the first blocker for `PARALLEL_EXECUTION_PROPOSAL.md`.
  Suggested fix (small): `RestAssuredSetup.close()` calls `io.restassured.RestAssured.reset()`, and the constructor
  resets before it applies its own settings. The real fix (larger, together with B12): the session owns a
  `RequestSpecification` and the actions use it instead of the statics.
  Not excluded by 5.3: that exclusion is about `relatedElement` and `RestActions.prepare`, which this does not touch.
  How to reproduce: `RestScenarioCharacterisationTest`-style, an `HttpServer` that records request headers, two
  scenarios on two `restassured` entries.

- [x] **R4. Substituted values, secrets included, are written to the report and the log.** (decided: masking plus a
  per-report option)
  Where: the listeners get the unsubstituted template element "so secrets are not handed out" (1d, 5.3), but the
  `ActionResult` handed to the same listener is built by the legacy `StatusMessage.getElementAttributes()` from the
  *substituted* element, so `actionInfo` contains its marker. REST results also carry the response body
  (`ResponseVerify`), headers and cookies (`ResponseContent`).
  Observed: marker `/api?token=${env:DSAT_SECRET}` with `DSAT_SECRET=topsecret`: the JSON report contained
  `element marker: /api?token=topsecret`.
  Also (B14): `ScenarioActionPerform.createStepsMap` and the `StepActionPerform` constructor log the step
  variables at INFO, `ElementActionPerform` logs every result at INFO.
  Fixed: `SecretMasker` (core, `core.context`) is created per `Dsat` build, put into the suite context under
  `SecretMasker.KEY`, and `Substitution` registers every value it resolves from `${env:NAME}`. Besides the value it
  learns its trimmed form, each line of a multi-line value, the JSON-escaped, URL-encoded (`+` and `%20`, strict
  upper/lower case), hex and Base64 forms (standard and URL-safe, padded or not, and the three alignments a Base64
  text of the value has inside a longer one, so `Basic base64(user:secret)` is caught). Values shorter than 4
  characters are skipped, Base64 and hex forms shorter than 8, or "1" would garble every text. It is applied
  - to the INFO "Result is:" line and the "Action threw" warning of `ElementActionPerform`, always;
  - to every listener of the run through `MaskingRunListener`, which hands the events on with the texts of the
    results masked, on copies (the results of the run stay as they are). That covers the configured reports (the
    JSON one and any reporter plug-in, which masks nothing itself) and `Dsat.builder().listener(..)`. Opt-outs: the
    report entry `"mask": false` (a common property, must be `true`/`false`, removed before the plug-in binds its
    config class) and `listener(listener, false)`. `RunResult` and the objects of the run are not masked.
  The step variables log needs nothing: variables are the step's own text, `${env:}` is resolved only in the element
  copy that the action sees. Limits: a part of the value, a hash or any other derivation of it is not recognised,
  and a secret is only known from the moment its element is substituted (an earlier event cannot contain it, the
  final suite result is masked as a whole).
  Covered by `SecretMaskerTest`, `MaskingRunListenerTest`, `ReporterRegistryTest` and `DsatBuilderTest`.

- [x] **R5. Actions written against the new API are anonymous in the JSON report. DONE.** (decided: take the suggested
  fix, as fields.) Fixed: `results.ActionResult` has `elementId`, `elementName` and `actionName` (set with
  `forElement(...)`, left out of the JSON when null); `ElementActionPerform.getAction` fills them for every result
  (Success, Failed and Skipped; the action name without its `executor:` qualifier), and `StepActionPerform` passes the
  element that was running to `ScenarioFailure.addFailure` for the exception that ends a step. A failure that is not an
  element's (executor did not open) has none. `MaskingRunListener` keeps them in its copies (name and action masked
  like the step name). The names are never substituted, so R4 is not made worse. JSON report: three new fields per
  action result. Tests: `RunReportingTest.everyActionResultNamesItsElementAndAction`,
  `theJsonReportCarriesTheElementAndActionNames`. Original finding:
  Where: `ElementActionPerform.getAction` copies only status, message and details into `results.ActionResult`; that
  class has no element field. Legacy actions identify themselves through the `StatusMessage` text; an `Action` that
  returns `ActionResult.success()` gives `"executionContent": {"actionInfo": ""}`.
  Observed: the report of a scenario of such actions has no element name, id or action name anywhere.
  Suggested fix: core adds the element's name, id and action name to every action result (fields on
  `results.ActionResult`, or keys in `executionContent`). These three are never substituted, so R4 is not made worse.
  It changes the JSON report, hence the decision.

### 6.3 Defects found by reading (not executed)

- [x] **R6. A browser that fails while opening is never quit.** `Selenium.browser(...)` creates the driver, then calls
  `driver.get(resourceUrl)` and `driver.manage().window().maximize()`. If either throws (bad URL, page-load timeout,
  grid problem) no session is returned, so nothing calls `close()` and the browser process stays. Fix: catch around
  both calls, `driver.quit()` (whatever `quit_driver` says), rethrow. No browser here, so it needs a fake `WebDriver`.
  Fixed: `browser(...)` quits the driver on any failure (regardless of `quit_driver`) and rethrows the original; a
  failing `quit()` is added as suppressed. Covered by `SeleniumBrowserOpenTest` (a `Proxy` fake `WebDriver`).
- [x] **R7. Placeholders are checked when the element runs, not at `build()`.** (decided: build-time check of both
  kinds, with an opt-out for the environment check.) Proposal 4.3 and 5.4
  promise an unresolved placeholder as an up-front validation error (B5). Today a missing `${env:NAME}` or a wrong
  `${ref:<id>.<field>}` aborts the scenario at that element, after the earlier elements had their effects (a POST
  already created data). The step-4 deviation the user agreed to covers only an undeclared `$NAME` staying literal.
  Possible at `build()` in `ScenarioPlanner`: `${env:NAME}` (the environment is known), and that the id of a `${ref:}`
  belongs to an element placed earlier in the same scenario.
  Fixed: `ScenarioPlanner.checkPlaceholders` goes through the elements of a scenario in run order
  (`Substitution.placeholders(element)` finds them in the marker, value, code and attribute values) and adds to the
  `ValidationException` list, naming scenario, step and element: an `${env:NAME}` whose variable is not set; a
  malformed `${ref:}`; a `${ref:<id>.<field>}` whose id is not that of an element that runs earlier in the same scenario
  (own id and elements without an id included). Not checked: `<field>` (an action decides what it stores, so a
  wrong field still aborts at run time) and `$NAME` (stays literal, as agreed). Opt-out:
  `Dsat.builder().checkEnvVariables(false)` for a build that is not on the machine of the run; the `${ref:}` check
  has no switch. There is no command-line switch: the CLI builds and runs in one process. The run-time failure stays
  as the safety net (`RunReportingTest` uses the opt-out to reach it). Covered by `ScenarioPlannerTest`.
- [x] **R8. An aborted scenario does not report its remaining elements and steps.** After a returned or thrown failure
  the rest is Skipped and listed (5.5); after an abort (`ElementActionException`: unresolved placeholder, unresolved
  name) the result ends at the failing element. Make the abort path add the Skipped rest too.
  Fixed: `StepActionPerform.process` adds the Skipped rest of the step after the Failed action of the exception
  (listeners hear each as `actionFinished`); `ScenarioActionPerform` then reports the following steps as Skipped
  (`StepActionPerform.skip()`, with `stepStarted` / `stepFinished` events, after the failing step's own
  `stepFinished`) before rethrowing. Covered by `RunReportingTest` (abort in one step; abort with a second step).
- [x] **R9. The reason an environment file does not parse is lost.** `JSONParser.parseEnvironment` catches everything,
  logs a warning and returns null; `Dsat.Builder.loadEnvironment` then says only "Can't parse the environment file
  'x'". Confirmed by running with an unknown top-level key: the cause (`Unrecognized field "inputs" ... 3 known
  properties`) is only in the `java.util.logging` output. Fix: let `parseEnvironment` throw and put the message into
  the `DsatException` (the class carries a "TODO To be refactored").
  Fixed: `parseEnvironment` throws a `DsatException` (Jackson message, cause kept) and `loadEnvironment` appends it:
  "Can't parse the environment file 'x': Unrecognized field ...". Covered in `DsatBuilderTest`.
- [x] **R10. API members that nothing uses.** (decided: say "reserved", wire nothing, delete nothing.)
  Fixed: the Javadoc of `ExecutorSession.snapshot()`, `ActionResult.attachments()`, `SuiteDefinition`,
  `InputRef.options`, `ActionContext.service()` and `ScenarioActionException` now says "reserved" and what the engine
  does not do yet; `ActionContext.service()` also warns that `ActionTestKit.service(...)` must not be used to cover
  what production does not provide. `ExecutableScenario` documents that the executor type is not used at run time
  (R15 moved to 5.3). The stale comment in `LegacyActionContext` is corrected. No behaviour changed. Original finding: `ExecutorSession.snapshot()` is never called by core (proposal 4.3 meant
  it for `driverContent` / `connectionContent`); `ActionResult.attachments()` is dropped by `ElementActionPerform`;
  `SuiteDefinition`, `InputRef.options` and `ScenarioActionException` are unused; `ExecutableScenario.executorType` is
  not used at run time (see R15); `ActionContext.service()` is always empty in the engine while `ActionTestKit` hands
  out services, so a test can pass on a service production never provides. Either wire them or say "reserved" in the
  Javadoc (as `Attachment` does).
- [x] **R11. Pre-existing bugs that are still in the plug-ins** (the proposal's "still separate" list, unchanged;
  B2, B8, B9, B12 and B14 are fixed; Selenium Manager is left as it is):
  B2 (fixed: `ClickStaleElement` finds the element again and clicks, at most 3 attempts; a click that works ends the
  action, an element that stays stale is Failed; `ClickStaleElementTest` with a fake `WebDriver`; was: loops forever
  after a successful click, `i` was decremented only on `StaleElementReferenceException`);
  B8 (fixed, decided: fail by default, opt out per element: `TakeActionRestAssured` makes a response with status
  400 or more Failed, with `response_code` and the body in the message. An element can declare what it expects in the
  attribute `expected_status`: codes or classes separated by commas (`404`, `4xx,5xx`, `200,404`); then only those
  statuses are Success, so an expected 404 that returns 200 fails; a malformed value is Failed before the request is
  sent. `POSTRequest` no longer needs an `id`: an integer `id` in the response is stored for the related elements,
  anything else stores nothing and is not a failure. Behaviour change: a scenario that relied on a 4xx/5xx being
  Success now needs `expected_status`. Covered by `HttpStatusCheckTest` against a local `HttpServer`; was: a 500 gave
  Success and `POSTRequest` failed unless the response had an integer `id`);
  B9 (fixed: `ChromeRemote.hubUrl` joins `host_name` and `host_port`: `host_port` with its separator (`:4444/wd/hub`,
  `/wd/hub`) is appended as before, without one (`4444`, `4444/wd/hub`) gets the colon, a host with no scheme gets
  `http://`, and the failure message names the URL; `ChromeRemoteTest`; was: plain concatenation);
  B12 (fixed: `SetGlobalHeader` keeps the headers set before and a header set again, in any letter case, replaces its
  value; the session `close()` still resets them; `SetGlobalHeaderTest` against a local `HttpServer`; was: replaced the
  whole global request specification, so only one header was active. The session owning its own
  `RequestSpecification` instead of the statics stays with the parallel-execution work, see R3);
  B14 (fixed: `ScenarioActionPerform` and `StepActionPerform.toString` log the names of the step variables, not their
  values; the masker only knows `${env:}` values, while a variable holds literal text of the scenario file, often a
  credential. This replaces "the step variables log needs nothing" in R4. `VariablesLoggingTest`; the template
  elements logged by `ElementActionPerform` carry only the `$NAME` placeholders). Selenium Manager is not
  used: `driver` and `chromium` paths stay mandatory for a local browser.
- [x] **R12. Test gaps.** (decided: close the item; only the Selenium actions are tested here.)
  Done: `SeleniumActionsTest` runs 14 of the 18 Selenium actions against a fake `WebDriver` that records its calls
  (`ClickElement` also on failure, `SendKeys`, `ClickEnter`, `ClickJS`, `JSExecutor`, `GetSimpleText`, `IframeSwitch`,
  `DefaultFrame`, `SetCurrentWindow`, `ChangeBrowserTab`, `ThreadSleep`, `UploadFile`, `ClickTab`, `FocusAndClick`),
  `GetLocalStorage` after the 4.54 rewrite (script, marker argument, stored `element.<id>.value`), and
  `ClickStaleElementTest` covers `ClickStaleElement` (R11). Not covered: `RobotEnter` and `RobotKeys`
  (`java.awt.Robot` needs a display). The module has the `dsat-api` test-jar as a test dependency for this.
  Not a review item (judged unsuitable, nothing to do): tests inside `dsat-elements-sqlite` and `dsat-cli` (their code
  is tested from `dsat-dist`, where the whole distribution is on the class path), `Selenium.open` past config
  validation (needs a real browser or a driver-factory refactor for no gain), and the Docker image (needs Docker,
  a manual check: `docker compose -f docker/docker-compose.yml run --rm dsat`, see 5.1 (d)).
  DECISION, recorded as the answer to "why does the review list missing tests for modules whose tests exist in
  `dsat-dist`?": it should not have. Where a test lives is not a gap. `dsat-dist` is the module that has every
  plug-in and the CLI on its class path, so tests of the sqlite source, the launcher and the installer belong there,
  and "no tests of their own" is not a finding. A test gap is code that no test runs anywhere. Reviews of this
  project must check the tests of all modules before they report one, and must not report a module as untested
  because its tests are in another module. Do not reopen this item or spend more analysis on test placement.
  Original finding: `dsat-executor-selenium`, `dsat-elements-sqlite` and `dsat-cli` have no tests of their own
  (they are covered only from `dsat-dist`); none of the 18 Selenium actions and nothing after config validation in
  `Selenium.open` is ever executed; `GetLocalStorage` after the Selenium 4.54 rewrite (5.0 item 2) has never run;
  Docker has never been built (5.1 d).
- [x] **R13. Leftovers to delete or correct.** (decided: `AppiumConfig` and `PlaywrightConfig` stay as empty classes
  with a TODO, they belong to the next planned implementation.)
  Done: `TestcontainersConfig`, `WiremockConfig` and `QueryDBElements.java` deleted; the five TODO comments removed
  from `Dsat.java`; Javadoc of `SeleniumPlugin`, `SqlitePlugin` and `RestAssuredPlugin` corrected (no dead
  `{@link}`, no "for now"/"step 8"); the `LegacyActionContext` comment was already corrected earlier; the two
  `.gitignore` lines for the non-existent `/src/main/resources/scenarios` removed; the no-op
  `System.setProperty("file.encoding", ...)` removed from `Launcher` (UTF-8 is the default since Java 18).
  Original finding: Four empty classes in `dsat-core`
  (`core/environments/{Appium,Playwright,Testcontainers,Wiremock}Config`); `QueryDBElements.java` (entirely commented
  out) in the SQLite module; five TODO comments at the top of `Dsat.java`; stale Javadoc in `SeleniumPlugin` ("a
  plug-in of the same module for now"), `SqlitePlugin` ("becomes a plug-in module in step 8"; both and
  `RestAssuredPlugin` link `SeleniumPlugin`, a class they cannot see) and `LegacyActionContext` ("until the plug-in
  work of a later step"); `.gitignore` still lists `/src/main/resources/scenarios/*`; `Launcher` sets `file.encoding`
  at run time, which has no effect.

### 6.4 Minor observations

- [x] **R14.** The 9.5f message now names the environment key plus the type (`for executor 'web' (selenium)`, just
  `'selenium'` when they are equal): `ActionRegistry.describeUnknown(executorName, executorType, name)`, used by
  `ScenarioPlanner`. The run-time message in `ElementActionPerform` stays type-only (a session knows only its type,
  and the planner has already rejected the scenario at `build()`). Original finding: the 9.5f message names the
  executor *type* (`for executor 'selenium'`), the proposal's form is the
  environment key plus the type (`for executor 'web' (selenium)`).
- [x] **R15.** (decided: moved to 5.3, not done here.) The planner validates actions against
  `ExecutorPlugin.type()`, `ElementActionPerform` looks them up by
  `ExecutorSession.type()`. A third-party plug-in whose two `type()`s differ passes `build()` and aborts at run time.
  Use `ExecutableScenario.executorType` at run time, or check the two at `open`.
- [x] **R16.** (decided: moved to 5.3, not done here.) `Launcher.Arguments.parse` takes any unknown `--option` as a
  positional argument (`--help` only works
  because one positional is a usage error; `--plugin dir env.json sc.json` reads `--plugin` as the environment file).
  Duplicate scenario names in one suite and an action name containing `:` are not rejected.
- [x] **R17.** `PluginDirectory.listJars` now uses `toLowerCase(Locale.ROOT)`, so the `.jar` check does not depend on
  the default locale. Original finding: `toLowerCase()` without `Locale.ROOT` (every other place has it). Not
  changed: `ExpectedStatus` in the RestAssured plug-in has one more `toLowerCase()`.
- [x] **R18.** (decided: moved to 5.3, not done here.) The installer verifies a download only against the `.sha1` of
  the same server and accepts `http://`
  repositories and URLs; the jar it installs is code that runs. Known in 5.1 (d) ("no signature check beyond SHA-1");
  recorded here as a risk to revisit with the release pipeline.
- [x] **R19.** (decided: skipped, not suitable; nothing to do.) `docker/docker-compose.yml` uses
  `selenium/standalone-chromium:latest` (not pinned). Judged not suitable to change; do not reopen this item.

### 6.5 Documentation that no longer matches the code

Corrected (December 14). Each row says what was done.

| Where | It said | Actual | Done |
|---|---|---|---|
| This document: section 1 (after the table), section 4 (prompt), 5.0 item 2, the last paragraph of 5.5 | 229 unit tests, 14 integration tests | 286 and 22 (6.1); 349 and 22 after the fixes | Section 1, the prompt and the rules paragraph give the current counts; the counts inside the 5.0 item 2 and 5.1 (b) records stay as history of that moment |
| This document: 5.0 items 1-2, 5.1 (b)-(e) | "not committed yet" | committed: `812222d`, `f1aae38`, `fb901d6`, `288123c` | Hashes put in (item 1 and 2: `812222d`; (b): `f1aae38`; (d): `fb901d6`; (e): `288123c`) |
| This document: section 1, step 9 row | commit "this commit" | `e86b2c6` | Done |
| This document: section 4 (prompt) | offers (b)-(e) as open candidates, "steps 0-9 ... 229 unit tests" | (b)-(e) are done; nothing is open except the exclusions of 5.3 | Prompt rewritten |
| Proposal 9.5 and 10.3 | `ctx.session(SeleniumSession.class)`, `browser.find(...)` | the session class is `SeleniumBrowser` (`getDriver()`, `getWait()`) | Both snippets use `SeleniumBrowser` and `getDriver().findElement(By.xpath(..))`; the 10.3 gap list says what is done |
| Proposal 9.3 | the id created by one scenario is available to the next through the suite context | nothing writes to `SuiteContext` (excluded, 5.3) | Note added |
| Proposal 9.1 (bundle) | Selenium Manager and a logging binding inside the bundle | neither; see R11 | Note added |
| Proposal 4.3, 5.4 | unresolved placeholders are validation errors | run time at the time of the review | Already true after R7 (4.3 carries the note); nothing to change |
| `README.md` | exit code 2 for an invalid configuration | exit code 1 with a stack trace for element-source errors | Already true after R2; nothing to change |
| `README.md` | (missing) | no reference for the environment file, the scenario JSON, the action names or the placeholder syntax | "Reference" section added to `README.md` (the example in `dsat-core/src/test/resources/example/` stays the complete sample) |
