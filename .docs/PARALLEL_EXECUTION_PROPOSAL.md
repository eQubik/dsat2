# DSAT – Proposal: Connected Scenarios & Parallel Execution

**Status:** Proposal (no production code changed)
**Based on:** `PROJECT_OVERVIEW.md` (v1.1) and the experiment `experiments/dependen_scenarios/Main.java`

---

## 1. What the experiment (`Main`) does today

Input: a flat list of `Scenario(name, Dependencies(name, dependsOn))`. `dependsOn == null` means "root".

| Step | Method | Behaviour |
|---|---|---|
| 1 | `scenarioMap` | `name → Scenario` lookup |
| 2 | `buildDependencyList` | One `ScenarioDependency(parent, child)` edge per scenario; `parent` is `null` for roots |
| 3 | `groupScenariosByRoot` | For each root, `addScenarioWithChildren` collects the root and all descendants by recursive pre-order DFS |
| 4 | `printGroupedScenarios` | Prints each group |

Result for the sample data — 7 independent groups (**connected components / trees**):

| Group | Scenarios | Size |
|---|---|---|
| `1a` | 1a, 1_1a, 3_1a, 1_2a, 1_3a, 1_4a, 2_1a | 7 |
| `1b` | 1b, 1_1b, 1_2b | 3 |
| `1c`…`1g` | one each | 1 ×5 |

**What is valuable:** the idea is right. Scenarios in different groups share nothing, so groups can run concurrently; inside a group the DFS order guarantees a parent always runs before its children.

### Gaps that must be closed before it can drive real execution

| # | Gap | Consequence |
|---|---|---|
| G1 | Unknown `dependsOn` → `getOrDefault(..., null)` | A typo silently turns the scenario into a **root** and it runs without its prerequisite |
| G2 | Cycles (`a→b→a`) or self-dependency | No root is reachable → scenarios are **silently dropped** |
| G3 | Duplicate names overwrite each other in `scenarioMap` | One scenario silently lost (same family as B11 in the overview) |
| G4 | Only one parent per scenario | Cannot express "run after A **and** B" |
| G5 | `groupScenariosByRoot` / `addScenarioWithChildren` rescan the whole edge list per node | O(n²); fine for 15, poor for thousands |
| G6 | A group is flattened to a sequential list | Siblings (e.g. `1_1a` and `2_1a`) are **forced to run one after another** even though they only need `1a` |
| G7 | No weights, no worker count, no balancing | The 7-scenario group becomes the bottleneck while other workers idle |
| G8 | No failure semantics | Unclear what happens to children when a parent fails |
| G9 | Dependencies are only `name` strings inside a separate `Dependencies` object | Not yet part of the real scenario JSON/model |

### Why grouping alone is not enough (balancing)

Running **one group per worker** with 3 workers gives (LPT bin-packing: biggest group first):

```
W1: [1a-group (7)]                      → 7 units
W2: [1b-group (3), 1c, 1d]              → 5 units
W3: [1e, 1f, 1g]                        → 3 units      makespan = 7
```

Scheduling at **scenario** level (a child becomes ready the moment its parents finish) with the same 3 workers:

- critical path = `1a → 1_1a → 1_2a → 1_3a → 1_4a` = 5
- total work / workers = 15 / 3 = 5
- lower bound = max(5, 5) = **5**, and a greedy "longest remaining path first" schedule reaches it (verified by hand: t1 `1a,1b,1c` · t2 `1_1a,1_1b,1d` · t3 `1_2a,3_1a,2_1a` · t4 `1_3a,1_2b,1e` · t5 `1_4a,1f,1g`).

**≈ 29 % shorter (7 → 5 units)** on the sample, purely from scheduling. So the target design is a **DAG scheduler**, with the experiment's "groups" kept as the unit for analysis, reporting and optional worker affinity.

---

## 2. Target design

### 2.1 Connection between scenarios (data model)

Add an optional field to the scenario JSON. Accept a string or an array (the string form is what the experiment already models):

```json
{
  "name": "update_user",
  "description": "Needs the user created by create_user",
  "depends_on": ["create_user"],
  "executor": { "name": "restassured", "remote": false },
  "steps": [ ... ]
}
```

Model change (`Scenario` in `framework/models/input_models`):

```java
private List<String> dependsOn = List.of();   // JSON: depends_on, empty = root
```

Semantics (must be documented in README):

1. A scenario starts only when **all** parents finished with status `Success`.
2. If any parent is `Failed` or `Skipped`, the child is **not run** and gets a `Skipped` scenario result with reason `parent <name> failed`, transitively. (Configurable later: `"run_on_parent_failure": true`.)
3. Scenarios without `depends_on` stay fully independent – existing suites behave exactly as before.
4. Names must be unique across the suite (this also fixes B11).
5. **Data hand-off:** a child may read values produced by its ancestors (created ids, tokens). Data written by a scenario is visible to its descendants only, never to unrelated scenarios (see 2.4).

Open question for the author (affects design, see §6): does a child **reuse the parent's browser session** (e.g. already logged in) or start a fresh one with only the data handed over? Proposal default: **fresh session + data hand-off**, which is safe for parallelism. Session reuse can be an opt-in later (`"session": "inherit"`) and implies pinning the child to the parent's worker.

### 2.2 `ScenarioGraph` – the productionised version of `Main`

New package `com.equbik.framework.scheduling` (the experiment stays untouched as a sandbox).

```java
record Node(Scenario scenario, Set<String> parents, Set<String> children) {}

final class ScenarioGraph {
    static ScenarioGraph build(List<Scenario> scenarios);     // validates, throws ScenarioGraphException
    List<Node> roots();
    List<List<Scenario>> components();                         // what Main prints today
    Map<String, Integer> heights(Map<String, Long> weights);   // longest weighted path to a leaf
}
```

`build` does, in order:

1. Index by name; **fail on duplicates** (G3).
2. Resolve every `depends_on` entry; **fail on unknown names** and list scenario + missing name (G1).
3. **Kahn's topological sort**; if not all nodes are emitted, report the remaining names as a cycle (G2).
4. Pre-compute `children` adjacency maps once → O(V+E) instead of O(n²) (G5).

`components()` replaces `groupScenariosByRoot`, using union–find or BFS over the undirected adjacency, so it also works for multi-parent scenarios (a node with two parents from different trees merges those trees into one component; the experiment's "one root per group" would break there – G4).

### 2.3 Balancing

Two layers, both small:

**a) Weights.** `weight(scenario)` in priority order:
1. measured duration from the previous report in `../results` (`ScenarioResult` actions have `startTime`/`endTime` – already produced by the framework),
2. fallback: number of elements across steps,
3. fallback: `1`.

**b) Scheduling policy: "ready queue, longest remaining path first" (critical-path list scheduling).**

```
priority(s) = weight(s) + max(priority(child) for child in s.children)     // "height"
ready       = PriorityQueue ordered by priority desc, then name (deterministic)
```

- Start: all roots go to `ready`.
- A worker takes the highest-priority ready scenario.
- On completion: decrement `pendingParents` of each child; when it reaches 0 (and no parent failed) the child enters `ready`. If a parent failed, mark the whole subtree `Skipped` immediately.

This is the classic Graham/critical-path heuristic: never worse than 2× optimal, and optimal on the sample. It also removes the need for a separate "bin packing" step because balance happens dynamically at run time (self-balancing even if weights are wrong).

**c) Resource caps (separate from thread count).** Parallelism is limited by what the executors can provide, not just CPU:

| Executor | Suggested cap |
|---|---|
| `selenium.local` | CPU/RAM bound – e.g. `min(threads, 4)` |
| `selenium.remote` | Grid session limit |
| `restassured` | usually the thread count |

Implement with one `Semaphore` per executor key (`selenium.local`, `selenium.remote`, `restassured`). A scenario acquires its permit before creating the `Execution` and releases it in `finally`. A worker blocked on a permit should not hold up other ready scenarios, so acquire with `tryAcquire` and re-queue the scenario if the cap is hit (or keep it simple: cap = pool size per type in the first version).

Configuration (CLI + optional env.json block; default `1` = today's behaviour):

```json
"execution": { "threads": 4, "limits": { "selenium.local": 2, "selenium.remote": 8 } }
```

CLI: `--threads=N` (parsed before the file arguments; also fixes B10 by adding a usage message).

### 2.4 Making the engine thread-safe (the real work)

The overview already lists this as the prerequisite (limitation 7, Phase 1 "Shared state", Phase 2). Concrete inventory from the code:

| State | Where | Problem in parallel | Fix |
|---|---|---|---|
| `StaticVariables.ids`, `sharedData` | `StaticVariables` (static `HashMap`) | Data race; **cross-scenario leakage** and key collisions (`ids["10"]` from two scenarios) | `ScenarioContext` object per scenario holding `ids` / `sharedData`; passed to `StepActionPerform` → `ElementActionPerform` → actions. Child context is created with a **read-only snapshot** of its parents' final context (this *is* the data hand-off of 2.1) |
| `StaticVariables.isConfigured` (`Map<Element,Boolean>`) | `StaticVariables` | Data race; elements are mutated in place by substitution | Substitute on a **copy** of the element (Phase 1 item) → flag no longer needed |
| `Element` mutated in place | `StepActionPerform.preConfigElements` | Two scenarios sharing an element row corrupt each other | Same copy-on-substitute; adapter keeps immutable templates |
| Chrome drivers | `ChromeLocal` / `ChromeRemote` `ThreadLocal` | **Already thread-confined** ✔ – but a driver is bound to the *thread*, not the scenario | Keep, and make sure `postJobs()` always runs in `finally` (B3) so a pooled thread never inherits a stale driver; `ThreadLocal.remove()` after quit |
| RestAssured globals (`RestAssured.baseURI`, `config`, global request spec, `SetGlobalHeader`) | `RestAssuredSetup`, `SetGlobalHeader` | Process-wide: parallel REST scenarios overwrite each other's base URL/timeouts/headers (B6, B12 get worse) | Build a per-scenario `RequestSpecification` (base URI, timeouts, headers) stored in the `Execution`; actions use `given().spec(execution.spec())` |
| `AWebElement` looks up `executor.get("selenium")` | `AWebElement` | Not a race, but must use the scenario's executor config (B7) | Fix as in overview 0.5 |
| `DSAT.scenariosElements` `Map<Scenario, Adapter>` | `DSAT` | Mutable `@Data` key, built before run (read-only afterwards → safe), but B11 | List of pairs / key by unique scenario name |
| Adapter loading | `MapCSVElements`, `MapSQLiteElements` | Reads per scenario; SQLite connections are not shareable | Load once per suite into an immutable index (Phase 1 item) – read-only sharing is then safe |
| `java.util.logging` | everywhere | Interleaved output | Add `scenarioName` to every log line (thread name or MDC-style prefix) |
| Report building | `DSAT.getSuiteResult` | Results arrive out of order | Collect in `ConcurrentHashMap<String, ScenarioResult>`; write the report in **declaration order** at the end |
| `StaticVariables.uuidGeneration()` | B13 | Same timestamp → same id in two threads | `UUID.randomUUID()` |

### 2.5 Execution engine

New `ParallelSuiteRunner` replacing the loop in `DSAT.performSuite()` (the sequential path stays as `threads == 1`, implemented by the same scheduler so there is **one** code path):

```java
ExecutorService pool = Executors.newFixedThreadPool(threads, namedThreadFactory("dsat-worker-"));
// scheduler state, guarded by one lock (simple and sufficient – scenarios last seconds/minutes)
void onFinished(Scenario s, ScenarioResult r) {
    synchronized (lock) {
        results.put(s.getName(), r);
        for (Node child : graph.childrenOf(s)) {
            if (r.isSuccess() && --pending.get(child) == 0) ready.add(child);
            else if (!r.isSuccess())              skipSubtree(child, s);
        }
        submitReady();               // fills free workers from the priority queue
    }
}
```

Rules:

- Every scenario runs inside `try { … } finally { postJobs(); }` and any exception is converted to a `Failed` `ScenarioResult` (this is overview item 0.3; **required** here because an escaping exception in a pool thread would otherwise stall dependents forever).
- A suite-level timeout and a "fail fast" switch (`--fail-fast`: stop submitting new work after first failure).
- `Launcher` exits non-zero when any scenario failed (0.3) – needed for CI.

### 2.6 Reporting

Extend (backwards-compatible, new optional fields):

```
ScenarioResult { scenarioName, status, dependsOn[], startTime, endTime, worker, skippedReason?, stepResultsList[] }
SuiteResult    { suiteName, durationMs, threads, scenarioResultsList[] (declaration order) }
```

`status` roll-up (overview limitation 6) is a prerequisite for the "parent failed → skip children" decision, so it is delivered in this work, not later.

---

## 3. Implementation steps

Ordered so that every step is shippable, testable without a browser, and keeps today's behaviour until the switch is turned on. Effort figures are rough guesses, like those in the overview.

| # | Step | Deliverable | Depends on | Effort |
|---|---|---|---|---|
| **0** | **Phase 0 prerequisites from the overview**: B3 (always clean up, report + exit code), B11 (no map keyed by `Scenario`), B13, scenario/step status roll-up | Reliable per-scenario status | – | 2–3 d |
| **1** | **JUnit 5 + the experiment as tests.** Port the sample in `Main` into unit tests (expected groups: 7,3,1,1,1,1,1) before refactoring | Safety net | – | 0.5 d |
| **2** | **Model:** add `depends_on` to `Scenario` + `JSONParser`; validate in `SuiteActionPerform` (unique names) | JSON can express links; no runtime effect yet | 0 | 0.5 d |
| **3** | **`ScenarioGraph`:** build, validation (G1–G3), topological order, components, heights. Tests: unknown parent, cycle, self-loop, duplicate, diamond (multi-parent), sample data | Pure, thread-free, fully tested | 1, 2 | 1–2 d |
| **4** | **`ScenarioContext`:** move `ids`/`sharedData` out of `StaticVariables`; thread it through `Suite/Scenario/Step/ElementActionPerform` and actions; copy-on-substitute for `Element`. `StaticVariables` keeps only constants/action map | No static mutable state in the run path. Sequential suites still pass | 0 | 3–4 d |
| **5** | **REST isolation:** per-scenario `RequestSpecification` in `Execution`; fix B6/B12 on the way | REST scenarios independent | 4 | 1–2 d |
| **6** | **Data hand-off:** child `ScenarioContext` initialised from parents' final contexts (read-only snapshot, conflict on same key from two parents → fail at graph validation or last-declared wins – to be decided) | Connected scenarios work, still sequentially in topological order | 3, 4 | 1 d |
| **7** | **Scheduler** (`ParallelSuiteRunner`, ready queue + priority, skip-on-failure, executor semaphores); `--threads`, `--fail-fast`; `threads=1` is the default and uses the same code | Parallel execution | 3–6 | 2–3 d |
| **8** | **Weights from history** (read last report from `../results`), configurable priority | Better balance | 7 | 1 d |
| **9** | **Reporting:** new fields, deterministic ordering, per-scenario log prefix, summary table of per-worker utilisation (shows the balance achieved) | Observable results | 7 | 1 d |
| **10** | **Stress & regression tests:** WireMock REST suite with 50 scenarios / random DAGs run with 1, 2, 8 threads – results must be identical; assert no data leakage between unrelated scenarios; one headless-Chrome smoke test with 2 parallel scenarios | Confidence | 7 | 1–2 d |
| **11** | **Docs:** README + `PROJECT_OVERVIEW.md` (update the FAQ "Can I run tests in parallel?", limitations list, Phase 2 checkbox), example suite with `depends_on` | Documentation | 7 | 0.5 d |
| **12** | *(Optional)* worker affinity / `"session": "inherit"` to reuse a parent's logged-in browser | Faster chains | 7 | 2 d |

Total ≈ 15–20 working days including the Phase 0 items that were required anyway. Steps 1–3 can be done immediately and in parallel with Phase 0, since they do not touch the engine.

---

## 4. Risks & mitigations

| Risk | Mitigation |
|---|---|
| A missed static/shared field causes flaky, order-dependent results | Step 4 deletes the mutable statics (compile errors reveal every user); step 10 runs identical suites at 1/2/8 threads and diffs results |
| Deadlock / hang if a worker dies without reporting | Convert all exceptions to `Failed` results in `finally`; suite timeout; a scenario that never completes is reported as `Failed (timeout)` |
| Selenium Grid / local machine overloaded → timeouts that look like test failures | Per-executor caps (2.3c); default `threads = 1` |
| Tests with hidden implicit ordering (one scenario relies on another's side effects in the DB) now run concurrently | This is exactly what `depends_on` is for – document it; add `--threads=1` as the escape hatch |
| Shared external resources (same test user, same table rows) | Out of scope for the engine; optional future `"resource_lock": "user-1"` (mutex per key) can be added to the scheduler cheaply |
| Static `Chrome*ThreadLocal` leaking drivers on pooled threads | `remove()` + `quit()` in `postJobs()`, always in `finally` |

---

## 5. Acceptance criteria

1. A suite without `depends_on` run with `--threads=1` produces the same report content as today.
2. The sample graph from `Main` (15 scenarios) with 3 threads completes in the theoretical minimum of 5 "slots" when every scenario takes the same time.
3. Invalid graphs (unknown parent, cycle, duplicate name) abort **before** any browser is opened, with a message naming the scenarios.
4. If `1_1a` fails, `3_1a`, `1_2a`, `1_3a`, `1_4a` are reported `Skipped (parent 1_1a failed)`; `2_1a` and all other groups still run.
5. Two unrelated scenarios that both create "element 10" never see each other's ids.
6. Process exit code is non-zero when any scenario failed.

---

## 6. Decisions needed from the author

1. **Parent/child session:** fresh browser + data hand-off (recommended default) or reuse of the parent's session?
2. **Multi-parent:** support `depends_on` as a list from the start (recommended) or keep the single parent of the experiment?
3. **Failure policy:** skip all descendants (recommended default) – or also allow `run_on_parent_failure`?
4. **Same-key conflict** between two parents' shared data: fail validation, or last-declared wins?
5. **Default thread count:** `1` (recommended, backwards-compatible) or `availableProcessors()`?
