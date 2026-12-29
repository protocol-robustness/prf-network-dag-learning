# PRF Examinable Examples: Anatomy of an Over-Withdrawal (OW-01)

> Research preview. All amounts are simulated credits. The target name is
> `prf-examinable-examples`. The repository is still `prf-network-dag-learning`,
> and a remote rename is a separate, checked change (see
> [the rename checklist](docs/PRF_EXAMINABLE_EXAMPLES_RENAME_CHECKLIST.md)).

## The question

**How could a correct 70-credit allocation leave a 20-credit shortfall, what could
the original approver have known, and which conclusions can a later reader still
verify?**

Short answer, from the recorded case in [`examples/over-withdrawal/`](examples/over-withdrawal/case.edn):

- At T1 one funding observation recognised 70. The approval splits it as whole
  shares, 35, 21 and 14 for Alice, Bob and Carol. The rule and the aggregate
  cover test passed under that observation.
- At T3 a correction recognised 50, effective from T1. The revised target is
  25, 15 and 10. The approver's decision D1 is kept unchanged. A reassessment
  D2 rejects fresh reliance on the same plan.
- **Alice plus Carol** is the case to read first. They receive 49, 21 is still
  promised, and the result is 0 aggregate excess, 14 individual excess and a
  20 committed shortfall. The three measures overlap, so never add them.
- What a later reader can still verify is the arithmetic, the replay of D1 and
  D2 from recorded inputs, and whether the objection can be retrieved at each
  cutoff. Authorship, independent operation, continuous availability and
  payment are not established.

## Shortest working route

Run from the repository root with Java 17+ and the Clojure CLI.

```sh
# 1. Tests for this example (the full suite is `clojure -M:test`, about 4 minutes)
clojure -M -e '(require (quote prf.network.dag.v2.over-withdrawal-test)) (let [r (clojure.test/run-tests (quote prf.network.dag.v2.over-withdrawal-test))] (System/exit (if (clojure.test/successful? r) 0 1)))'

# 2. Examine the fixed case (one line)
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal :as ow])) (prn (ow/examine))'

# 3. Save a bundle (prints the bundle root; keep that root outside the directory)
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (prn (b/run! "/tmp/ow-out"))'

# 4. Verify in a fresh process with the external root you obtained separately
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (prn (:valid? (b/verify "/tmp/ow-out" "<external-root>")))'

# 5. Read it in Clerk (headless server; open the printed URL or curl the root)
PRF_OW_BUNDLE=/tmp/ow-out PRF_OW_ROOT=<external-root> clojure -M -e "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:browse? false :port 7788}) (clerk/show! \"notebooks/anatomy_of_an_over_withdrawal.clj\")"
```

`b/run!` runs the case live into a new directory and writes `ow-bundle.v1`.
Its own self-check is not independent. `b/verify` reads only that directory and
the root you pass in, and it reports every check separately. The notebook shows
one of three states:

| State | When | What the notebook shows |
|---|---|---|
| valid | Bundle present, every check passes against the external root | Verified results, D1, D2, payment subsets, cutoffs, service and repair |
| missing | `PRF_OW_BUNDLE` unset, or no directory there | A visible gap. The fixed teaching case is labelled *unverified fixed case* and is not evidence |
| invalid | Bundle present, but a check fails (raw or resealed edit, wrong or absent root) | The failed checks and a visible gap. No case-derived results |

Optional ESAP comparison is shown only with `PRF_ESAP_BUNDLE` and
`PRF_ESAP_ROOT`, both independently pinned. It never supplies OW funding.

## Four reader routes

Each route reuses the same case, records and bundle.

- **Researcher: challenge a premise.** Open the notebook and change
  `selected-receipts`, `selected-funding`, `decision-cutoff` or `reader-cutoff`.
  Changed values are labelled *hypothetical* or *reader-selected*. For a different
  funding or policy, the overlays in `examples/over-withdrawal/scenario-*.edn`
  produce a new assessment and a delta against the baseline.
- **Operator: restore a missing artifact.** The objection's exact bytes are the
  artifact at risk. Retrieval status is shown per cutoff. Restoring the exact
  objection changes historical reasoning coverage. It does not move money, change
  D1 or D2, or cure the shortfall. See the `all-copies-lost` variant in
  `runs/` of a saved bundle.
- **Protocol designer: change the rule.** The policy lives in
  `examples/over-withdrawal/records.edn`. A changed policy gets a new identity and
  a new assessment. The historical replay keeps the original policy, so D1 is
  unchanged. Run the scenario overlays to see the delta.
- **Reviewer: verify a sealed run.** Use a clean checkout and a root obtained
  separately from the bundle. Step 4 above is the verification. A fresh
  process, no sibling checkout and no live service are needed. The notebook's
  valid, missing and invalid states give the same answer as `b/verify`.

## Earlier lessons

The earlier exercises remain reachable. Each link goes to a section below.

- **DAG packet example.** [What the example contains](#what-the-example-contains)
  and [what it does not establish](#what-the-example-does-not-establish).
- **Checkpoint head observation.**
  [Checkpoint head observation](#checkpoint-head-observation-integration-exercise)
  and the [guided checkpoint walkthrough](#guided-checkpoint-walkthrough).
- **Availability, replication, retention and recovery (V2).**
  [V2 lesson](#v2-publication-availability-replication-retention-incentives-and-recovery)
  and its [notebook](#notebook).
- **ESAP: economically secured persistence.**
  [ESAP lesson](#esap-economically-secured-artifact-persistence-teaching) and
  the [ESAP walkthrough](docs/ESAP_WALKTHROUGH.md).
- **Specification.** [`docs/specs/PRF_EXAMINABLE_EXAMPLES_V1.md`](docs/specs/PRF_EXAMINABLE_EXAMPLES_V1.md).
- **Frozen HTML.** [`docs/specs/Anatomy-of-an-Over-Withdrawal.html`](docs/specs/Anatomy-of-an-Over-Withdrawal.html)
  is a frozen reference edition. It was generated before the native evaluator and
  is not evidence of a run. Use the notebook.

---

# Earlier lesson: PRF Network DAG Learning Example

The original README follows, unchanged apart from this heading.

A small, executable learning repo showing how PRF evidence nodes can be packaged
as a network-scoped, forkable DAG and checked independently by two local replicas.

This is a teaching example. It is not a PRF network protocol, canonical PRF
schema, consensus implementation, or production ratification service. “Replica”
in the packet example means a second local verifier given the same packet and a
separately configured trusted network root. The checkpoint exercise adds
loopback HTTP exchange between separate local source processes, but does not
establish an independently operated network or a globally current graph.

## Run it

Requirements: Java 17+ and Clojure CLI.

```sh
clojure -M:run
clojure -M:test
```

The first run fetches the pinned PRF framework dependency. The CLI prints the
network root, graph root, node/head counts, and whether both local replicas
accept the same packet.

## What the example contains

`src/prf/network/dag/learning.clj` builds one immutable network context with a
membership snapshot and a simple ratification policy. It creates a shared claim
basis node, then three child attestations: two approvals and one preserved
rejection/dissent. The child nodes form a fork from the same basis. PRF's
attestation DAG builder gives those nodes canonical content identities and
PRF's node validator checks node hashes, parent references, duplicates and
cycles. The graph wrapper binds the node set to the network context and gets a
separate domain-separated root.

Each local replica checks:

- the network root against its locally trusted expected root;
- that every node carries the same network binding;
- the PRF execution-node DAG validation result;
- declared graph-edge structure and the wrapper's graph root.

The tests mutate the network identity, a node and a node's network binding to
show that mismatched packets fail closed.

## What the example does not establish

The membership list and threshold are illustrative inputs, not authenticated
appointments. The example attestations are structurally valid but not
cryptographically signed, and a `:rejected` claim is only a preserved dissent
record; it is not a policy evaluation. No code here counts votes into an
accepted decision or authorizes a consequential transition. A real consumer
must verify signer identity and eligibility, bind each attestation to the exact
basis and policy, evaluate ratification under its authority policy, and verify
the authorized result again when consuming it.

The packet example does not provide peer discovery, transport, durable replicated
storage, fork choice, append authorization, equivocation handling, ordering,
finality, or a truthful global “latest” view. The separate checkpoint exercise
below demonstrates read-only HTTP exchange and signed head comparison, not those
network services. Content addressing proves that a packet matches its contents;
reachability proves graph connectivity within that packet. Neither proves that
the packet is complete or current.

## Checkpoint head observation (integration exercise)

`src/prf/network/dag/head_observation.clj` adds a deliberately small read-only
HTTP adapter for PRO-94. A source exposes `GET /head?nonce=...`,
`GET /checkpoints/{root}`, and `GET /checkpoints?since={root}`. The latter two
return immutable checkpoint/certificate/reconstruction packages from callbacks
provided by the host. The client sends a fresh random nonce to each head source;
the consumer fetches successor packages from a pinned checkpoint and reconstructs
them with PRF before passing authenticated observations to PRF's
`verify-observed-heads` API. This repo owns HTTP framing only; PRF owns canonical
validation, signatures, network/key binding, freshness, certified-history and
conflict checks. The transport does not accept writes, choose a fork or assert
global latestness. EDN responses are parsed without custom tagged readers and
all routes set `Cache-Control: no-store`.

The API is provided by the PRO-93 PRF checkpoint implementation. The dependency
is pinned to immutable commit `aa46e0297779a37526bb2be69753677cc94ba9c7`, the
head of the framework's `integration-dev` branch when the pin was set. The pin
is the SHA, never the branch name, so a run cannot silently move. The
checkpoint tests and the V2 tests below pass against it. The previous pin was
candidate commit `fa13bf6ec38d41db8b4d9b387ec9173d0c58a2ed` from
[draft PRF pull request #27](https://github.com/protocol-robustness/protocol-robustness-framework/pull/27).
`integration-dev` is an integration line, not a reviewed release, so treat the
pin as a candidate until a reviewed PRF revision replaces it.

```sh
clojure -M:test
clojure -M:head-demo
```

The second command creates a four-witness snapshot and two 2-of-4 certificates
for different successors of the same pinned genesis. It starts two loopback
HTTP source processes; each generates an ephemeral observation key and serves
one immutable successor package. The local coordinator receives each public
key at startup, pins it for this run, requests fresh nonce-bound heads, and
launches two additional fresh JVM verifier processes. Each verifier fetches,
reconstructs and certifies one history from the same pinned genesis; the
coordinator then reports `:conflicting` for the two signed heads. The key
exchange is demo bootstrapping, not an external trust ceremony. The threshold
does not meet the configured
intersection bound, so the certificates are not presented as Byzantine-safe.
The command writes a new EDN evidence bundle containing both checkpoint
packages, certificates, source public keys, signed observations, nonces and
verification results. It refuses to overwrite an existing bundle. Set
`PRF_CHECKPOINT_SOURCE_REVISION` and `PRF_CHECKPOINT_SOURCE_DIRTY` when running
the demo to retain the local PRF checkout's revision and dirty-state indicator
in the bundle. The source
processes and coordinator share one machine and operator, so this is not
evidence of administrative independence or a public network.

The tests also verify that POST is rejected, responses are not cached,
one stale source is enough to classify the observation as stale, replayed nonces
and expired/future observations do not count as current, and invalid signatures
or a wrong network identity fail verification. These checks run against the
exact PRF candidate commit above; the local adapter does not copy or approximate
the verifier. The optional local checkout override remains useful when changing
PRF source during development.

The host application supplies `start-source!` an observation provider that
signs the nonce and current checkpoint for each request. It separately
configures the verifier with pinned source IDs, public keys and independence
groups, plus a certified history reconstructed through PRF. The adapter
generates a distinct nonce per source, then passes both artifacts and nonce
bindings to `prf-verifier`. A matching result means only that the configured
sources freshly reported the same certified head.

This is an integration contract, not a deployed service. The source callbacks
must serve content-addressed immutable package bodies, and operators must retain
fetched observations, packages and conflict evidence if they need a forensic
record. The two source processes have separate ephemeral keys but share a host
and coordinator; they do not establish operator or infrastructure independence.
A source that is one checkpoint behind is stale relative to a separately
reconstructed newer head;
two valid equal-sequence successors of one parent remain `conflicting` with
both packages available for review. Even agreement from two configured sources
cannot exclude a newer checkpoint withheld from both.

## Guided checkpoint walkthrough

The [`prf-notebooks` checkpoint walkthrough](https://github.com/protocol-robustness/prf-notebooks/blob/network-checkpoint-walkthrough/notebooks/network_checkpoint_head_observation.clj)
guides you through running `-M:head-demo`, retaining its evidence bundle, and
inspecting the branch certificates, per-source observations, verifier outcomes
and evidence limits. It uses this repository's existing demo; it does not
reimplement checkpoint construction or verification.

Use a local PRF checkout that exposes the checkpoint API. From this repository,
run the following after setting `PRF_CHECKPOINT_SOURCE_ROOT` to that checkout:

```sh
export PRF_CHECKPOINT_SOURCE_REVISION="$(jj --repository "$PRF_CHECKPOINT_SOURCE_ROOT" log -r @ --no-graph -T 'commit_id')"
export PRF_CHECKPOINT_SOURCE_DIRTY=unknown
# For a Git checkout, use `git -C "$PRF_CHECKPOINT_SOURCE_ROOT" rev-parse HEAD`
# and record `git status --porcelain` separately if the worktree is dirty.
export PRF_NETWORK_DEMO_EVIDENCE="$PWD/target/head-observation-$(date -u +%Y%m%dT%H%M%SZ)-$$.edn"
mkdir -p target
clojure -Sdeps "{:deps {protocol-robustness/framework {:local/root \"$PRF_CHECKPOINT_SOURCE_ROOT\"}}}" \
  -M:head-demo "$PRF_NETWORK_DEMO_EVIDENCE"
```

Then start Clerk from a `prf-notebooks` checkout with the evidence path in the
environment:

```sh
PRF_NETWORK_DEMO_EVIDENCE="$PRF_NETWORK_DEMO_EVIDENCE" clojure -M:prf-host:serve
```

Open `http://localhost:7777/notebooks/network_checkpoint_head_observation.clj`.
The notebook parses and displays the saved bundle. It reports missing or
unreadable files instead of silently substituting fixture results.

## V2: publication, availability, replication, retention incentives and recovery

An executable lesson. Alice publishes a result, Bob reproduces it, Carol
questions its scope, and David concludes with Carol's dissent preserved. Alice
goes offline. Two archives mirror the funded set and are paid, in simulated
credits, for serving it. Then Carol's objection disappears from every serving
archive while the numerical result stays intact. You show exactly what can
still be checked, restore the same bytes, and show what changes.

Everything is a **teaching fixture**: one small dataset, filesystem stores,
loopback HTTP, a deterministic fixture, integer simulated credits, no cloud
account, wallet or blockchain. A passing run establishes behaviour under the
declared fixture. It does not establish independent operation, continuous
custody, public availability or live settlement. The upstream capability
inventory (`docs/CAPABILITY_INVENTORY.md`) says which parts have no upstream
owner yet. The full contract is `docs/specs/PRF_NETWORK_DAG_LEARNING_V2.md`.

### Run the walkthrough

Each stage reads the prior immutable bundle, rebuilds isolated stores in a new
directory and writes a successor bundle. Output directories are never
overwritten. Every command prints a bundle root; pass it back with
`--expect-root` to verify against a root you obtained separately.

```sh
clojure -M:artifact-demo      --out target/v2/01
clojure -M:replication-demo   --from target/v2/01 --out target/v2/02
clojure -M:retention-demo     --from target/v2/02 --out target/v2/03
clojure -M:recovery-demo      --from target/v2/03 --out target/v2/04
clojure -M:availability-report --from target/v2/04 --root D --as-of 11
clojure -M:verify-bundle      --from target/v2/04 --offline
clojure -M:integration-check  --from target/v2/04
```

| Stage | What you see |
|---|---|
| `artifact-demo` | Six immutable artifact roots (Q, I, A, B, C, D), the pinned exercise index, fixture-only admission, republishing identical content, and a reader that starts empty and verifies D's six-artifact closure from its trusted index root |
| `replication-demo` | Archives E (the funded set) and F (everything) run as **separate JVMs**. Alice is stopped and her store removed. Fresh readers still obtain A from E and from F separately, after a locator change, and with one mirror removed |
| `retention-demo` | Ten funded epochs. Each epoch, two observers outside both providers' control groups fetch the full funded set from each provider into a brand-new empty reader. Determinations, challenges and an integer ledger follow. The reference policy yields **E 500, F 400, 100 returned** of 1,000, and a component-priced policy yields F 480 / 20 returned from the *same* observations |
| `recovery-demo` | C leaves both archives at epoch 11. Coverage is **5/6**, A's replay still passes, D is not fully examinable, and the path D to C is named. A revised copy under C's old root is quarantined. An authorised restore from the sealed backup returns **6/6** at epoch 12 and changes no credits |
| `availability-report` | Three questions, answered from recorded probes only: what can I examine, who supplied it, who earned what. `--trace <entry-id>` walks a ledger number back to its raw observations. `--require-complete` exits nonzero on incomplete or unknown scope |
| `integration-check` | DAG-06. Runs six checks against the pinned PRF: relation integrity, byte integrity and store round trip of the export, and signature verification are **verified** (each with a negative control); the full researcher-repository verifier **fails closed** and the challenge builder is **not applicable**, both reported as observed |
| `verify-bundle` | Offline. Verifies every bound file against the bundle manifest, then replays the ledger, reports, counterfactual and projection from recorded observations. Exits nonzero on any mismatch |

Useful flags: `--in-process` (run providers inside one JVM, faster), `--policy`
and `--scenario` (retention stage), `--provider URL` (extra explicit provider in
replication), `--export DIR` (publish your own export laid out as a store plus an
`index.edn`), `--as-of N`, `--freshness N`, `--no-index` (negative control),
`--keep-work`.

Other fault timelines live in `examples/scenarios/`. For example,
`--scenario examples/scenarios/uncertainty-outage.edn` replaces F's confirmed
failure at epoch 3 with an observer outage: 50 credits are held, then returned
as `unproven` (not as a provider fault) at the deadline. With
`uncertainty-late-success.edn` the late but timely evidence arrives, so F earns
450 and 50 is returned.

### Notebook

`notebooks/v2_availability_walkthrough.clj` is a Clerk notebook that reads a saved
bundle (verifying it first) and shows coverage per cutoff, earned credits and the
ledger rows behind them, each with a plain-text equivalent. With no bundle, or one
that fails verification, it shows a visible gap and never substitutes fixture
results:

```sh
PRF_V2_BUNDLE=target/v2/04 clojure -M -e \
  "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:port 7777}) (clerk/show! \"notebooks/v2_availability_walkthrough.clj\")"
```

### The rules in one paragraph

Publication, evidence of retrieval, contractual performance, research merit and
payment are separate records. One economic key exists per programme, funding
tranche, slot and epoch, so a retried or replayed probe cannot mint a second
entitlement. Failure is confirmed only when two eligible observers record the
same missing or wrong root with no admissible success. A single timeout never
establishes fault, absence alone is undetermined, and unresolved holds return at
the deadline as `unproven`. Balances always reconcile:
`prefunded = future + held + earned-unpaid + paid + returned`. A fallback
retrieval helps the reader but never earns the failed provider credit. Four
simulated groups (two providers, two observers) are declared, never inferred
from keys, hosts or URLs.

### What it does not establish

A positive probe means one observer retrieved the funded set during one
observation. It does not establish continuous retention, exclusive possession,
independent infrastructure or global availability. A provider proxying another
archive can pass a retrieval test. Two local JVMs demonstrate separate
retrieval paths on one machine and one operator, not independent operators.
Offline replay shows consistency with recorded observations, not the truth of a
physical network event. Admission checks are fixture-only. The allocation in A is
a labelled teaching calculation, not an upstream researcher reproduction.

### Closing questions, and where the answers are

1. *Why did F lose credit when the reader could still obtain every artifact?*
   Entry for epoch 3, slot 2 in `stage-03/ledger.edn`; its observations show F
   itself returned `:absent` for C while E served it.
2. *What exactly did Bob reproduce while Carol's objection was missing?* The
   arithmetic of A (`replay-a` passes at cutoff 11) and nothing about C. D is
   incomplete at 5/6.
3. *What did the sponsor purchase for the extra 80 credits under component
   pricing?* `stage-03/counterfactual.edn`: partial credit for the components F
   did serve, from identical observations.
4. *Which evidence would distinguish two independent archives from two endpoints
   operated by one party?* Declared control groups and observer relationships
   (`stage-02/independence.edn`), plus an application's admitted relationship
   evidence, which this fixture does not have.
5. *What could a sponsor change if the entire conclusion must remain examinable
   after epoch 10?* Fund B and D as well as S, extend the term, or pay a separate
   recovery bounty with its own funding and duplicate prevention.

### Layout

| Path | Purpose |
|---|---|
| `src/prf/network/dag/v2/` | Teaching fixture: `artifact`, `transport`, `fixture`, `retention`, `simulate`, `bundle`, `report`, `verify`, `stages`, `cli` |
| `examples/policies/` | Reference retention policy and the component-priced counterfactual |
| `examples/scenarios/` | Fault timelines (golden run and uncertainty branches) |
| `test/prf/network/dag/v2/` | Acceptance matrix 01 to 21 and golden vectors |
| `docs/CAPABILITY_INVENTORY.md` | Which operations exist upstream, observed against the pin |
| `notebooks/` | Clerk notebook that reads saved bundles |
| `docs/RELEASE_EVIDENCE.md` | Tested revision, command transcript, counts and negative controls |

Generated stores and bundles stay under the ignored `target/` directory.

## ESAP: economically secured artifact persistence (teaching)

ESAP is a bond policy over one versioned artifact. A sponsor's fee and a
provider's collateral are settled against recorded, admitted observations. The
application spec is `docs/specs/ESAP_APPLICATION_V1.md`, the production boundary
is `docs/ESAP_PRODUCTION_BOUNDARY.md`, and the step-by-step run is
`docs/ESAP_WALKTHROUGH.md`. All amounts are simulated credits.

Aliases (each is a single command and writes a new directory):

```sh
clojure -M:esap-demo     --out target/esap/01                       # every ESAP stage, one run
clojure -M:verify-bundle --from target/esap/01 --expect-root <root> # offline, fresh process
```

`esap-demo` publishes C1 and C2, funds the P2 obligations, records observations,
a version substitution, a challenge, an overturned observation and its
reassessment, a sponsored-principal case, compares six policies, recovers C1 from a
sealed backup and a replacement provider, and re-examines at an earlier cutoff. It saves an `esap-bundle.v1` directory and prints its root. Verification
re-runs the judgement path from the recorded inputs and reports integrity and
reproducible execution as established. Provenance, independent operation,
continuous availability, authenticated authority and actual settlement are
reported as **not established**.

The reviewer decisions are in the bundle as follows:

- **Overturned observations.** Three evidence sets are kept apart: historical
  evidence (every observation recorded by the cutoff, overturned or not), the
  admitted evidence at a cutoff, and determination inputs (which exclude
  objections upheld by the cutoff). Section 6b of the run replays an original
  determination at cutoff 9, an objection learnt at 11 and upheld, and a
  reassessment at cutoff 12 that lists the excluded input with its reason.
- **Same-controller treatment.** `:same-controller` is an explicit policy field,
  defaulting to `:collapse-by-control-group`. It is in the policy root. Duplicate
  observer identity is always rejected. An observer with an unknown control
  relationship never corroborates.
- **Simulated authority.** `:authority-kind :simulated` labels every ruling as
  simulated admissibility, not authenticated authority. The alternative failure
  policy is a simulated example. A timeout under it is not an enforceable breach.
- **Recipients.** Each disposition gives a recipient identity, role and reason for
  each flow. Principal owned by a third-party funder goes to that funder, and the
  provider cannot receive it unless the committed terms say so.

The notebook has an ESAP group that reads a verified bundle from `PRF_ESAP_BUNDLE`
and shows a visible gap when the bundle is missing, of the wrong schema, or invalid:

```sh
PRF_ESAP_BUNDLE=target/esap/01 clojure -M -e \
  "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:port 7777}) (clerk/show! \"notebooks/v2_availability_walkthrough.clj\")"
```

## How to extend the exercise

1. Replace the illustrative membership map with a frozen, authenticated
   authority snapshot and test appointment/removal transitions.
2. Sign each attestation and independently verify keys against that snapshot.
3. Bind attestations to a canonical basis root covering workflow/claim identity,
   question, evidence and policy roots.
4. Add a signed ratification decision that names the exact basis and verifies it
   again at consumption.
5. Only then design a production transport and replication protocol. Specify fork handling,
   append authority, replay protection and how peers establish currentness before
   calling this a network-native DAG.

The PRF APIs in use are pinned in [`deps.edn`](deps.edn), rather than copied into
this repository. The local `prf-learning-*` envelope is deliberately namespaced
to avoid implying that it is an established canonical PRF schema.
