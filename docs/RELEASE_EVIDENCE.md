# V2 release evidence (teaching run)

This records a **passing teaching run under a declared fixture**. It is not a
verified researcher integration and makes no production claim. Independent
operation, continuous custody, public availability and live settlement are
outside it.

## Tested revisions

| Item | Value |
|---|---|
| PRF framework pin (`deps.edn`) | `aa46e0297779a37526bb2be69753677cc94ba9c7` (head of `integration-dev` when pinned, 2026-12-23) |
| Learning repository base commit | `85695059ba6848ac1e0fd56c0b3aacd5b8aa1bb8` plus uncommitted V2 changes (dirty-state indicator `:dirty` is recorded in every bundle) |
| Java / Clojure | Java 17+, Clojure 1.12.0 |
| Test identity scope | `:teaching-fixture` |

## Test results

`clojure -M:test`: **44 tests, 517 assertions, 0 failures, 0 errors.**

- The 13 pre-existing tests (47 assertions: packet validation and the checkpoint
  head-observation exercise) pass unchanged against the new pin. They were not
  run against the previous candidate pin, so no before/after comparison is claimed.
- Acceptance matrix 01 to 21 (`test/prf/network/dag/v2/acceptance_test.clj`,
  one `tNN-` test per row) plus golden vectors, policy validation, half-open
  intervals, strict EDN, user-owned export, explicit provider and the
  three-question report, plus the DAG-06 integration checks and notebook.

## Command transcript (clean checkout, default flags)

```
clojure -M:artifact-demo       --out target/v2/01                       exit 0   bundle root sha256:beea47eff6baf8a104d342cbad5873690e7dda7e553747d485d8cd6706f7d27e
clojure -M:replication-demo    --from target/v2/01 --out target/v2/02   exit 0   bundle root sha256:eeb8d0181c63ebdfbf53c1237ad3b0dc4c3509287d292f1d7c279312232a63ca
clojure -M:retention-demo      --from target/v2/02 --out target/v2/03   exit 0   bundle root sha256:87a1d2a510b2f7f7d370a9b5c0018d4d014cabc701509628b918092f7904536d
clojure -M:recovery-demo       --from target/v2/03 --out target/v2/04   exit 0   bundle root sha256:d08a29e544d8c4cd9906a4bbc9bcec9a6e5ec5ae24071158e9781fdb2223fdea
clojure -M:availability-report --from target/v2/04 --root D --as-of 11  exit 0   coverage 5/6
clojure -M:availability-report ... --as-of 11 --require-complete       exit 1   incomplete scope
clojure -M:availability-report ... --as-of 12 --require-complete       exit 0   coverage 6/6
clojure -M:availability-report ... --as-of 12 --no-index --require-complete  exit 1   completeness UNKNOWN
clojure -M:verify-bundle --from target/v2/04 --offline --expect-root sha256:d08a29e544d8c4cd9906a4bbc9bcec9a6e5ec5ae24071158e9781fdb2223fdea   exit 0   VALID (14 checks)
clojure -M:verify-bundle --from target/v2/04 --offline --expect-root sha256:00..00  exit 1   untrusted root
clojure -M:integration-check --from target/v2/04 --expect-root sha256:d08a29e544d8c4cd9906a4bbc9bcec9a6e5ec5ae24071158e9781fdb2223fdea  exit 0   4 verified, 1 fails closed, 1 not applicable
clojure -M:artifact-demo --out target/v2/01 (again)                     exit 1   refuses to overwrite
clojure -M:run                                                          exit 0   packet example unchanged
```

Exercise index root: `sha256:a6fd88b0db374156a2c5b6c7e299b15fe611ab16a14cd07a12bdb966eaca0f09`. Providers in stages 2 to 4 ran as separate JVMs.

## Observed results against the spec

| Spec expectation | Observed |
|---|---|
| Alice's allocation 35 / 21 / 14, unmet 15 / 9 / 6 | matches (`fixture/allocate-teaching`) |
| Carol: shares 1/2 and 1/2, integer settlement needs another rule | matches |
| D's closure has 6 artifacts; C's has 2 | matches |
| Golden run: E 500, F 400, 100 returned, 1,000 reconciled | matches; 18 earned slots, 2 failed, 0 holds |
| After epoch 4: 600 future, 0 held, 300 earned-unpaid, 0 paid, 100 returned | matches |
| Outage branch at close 3: 700 future, 50 held, 250 earned-unpaid, 0 returned | matches |
| Outage branch at close 4: 100 returned, of which 50 `unproven` | matches (`{:unproven 50 :provider-failure 50}`) |
| Late-success branch: 950 earned, 50 returned | matches |
| Component policy: E 500, F 480, 20 returned, 80 apart, no second payment | matches; counterfactual labelled, payments `:none` |
| Section 8 table (cutoffs 2, 3, 5, 11, 12) | 6/6 with 2 archives; 6/6 with 1; 6/6 with 2; **5/6 with 0**; 6/6 with 1. A replay passes at all five; D examinable at all but 11 |
| Recovery earns zero; historical ledger unchanged | matches (`same-ledger-after-recovery?` true) |
| Two full independent runs agree on the deterministic projection | projection root `sha256:c700fdc13939265d8e45c4e4b4d948360ce4aeab00ff2f88650dc3872bf818b7` in both; bundle roots differ because ports, nonces and timings are run-specific |

## Negative controls exercised

- Corrupted, oversized and path-escaping content: no promotion, specific rejection kept; read-only server returns 405 to POST and 404 to traversal.
- Missing disclosure and wrong required signer: admission denied although every byte verifies.
- Common-controller endpoints and unknown relationships: no second slot.
- Missing shared input and cyclic expected graph: I counted once, descendants A, B, D reported; cyclic index gives unknown, not coverage.
- Replayed probe, self-observation, wrong set, wrong epoch: rejected without disturbing valid observations.
- Overbooked budget, duplicate and overlapping assignments, missing mandatory policy value: rejected with no balance change.
- Defective challenge: no effect. Valid dispute holds only its slot. Uphold, reject and conflict applied once.
- Interrupted settlement, duplicate delivery, conflicting ledger write: one payment per economic key, conservation at every cutoff 0 to 11.
- Wrong bytes under C's old root: quarantined, not promoted, coverage stays 5/6.
- Bundle: in-place edit fails the bound file digest; a re-sealed mutation fails the trusted root and, without one, the ledger replay.
- Missing index: completeness unknown, never 100%.

## DAG-06: individually verified integrations

`clojure -M:integration-check` runs each item against the pinned upstream and
reports what was observed. Each verified row covers one operation.

| Item | Upstream operation | Result |
|---|---|---|
| Export relation round trip | `researcher.relations/check-relations` | **verified**; removing C yields `:relation-dangling` |
| Export byte integrity | `publish.manifest/verify-set` (19 files) | **verified**; one changed byte yields `:incomplete-or-modified` |
| Canonical store round trip | `io.content-addressed-store/put-if-absent!` | **verified**; re-put is `:exists`, different content is `:hash-content-collision` |
| Admission signature | `benchmark.signing/verify-signature-with-public-key-content` | **verified**; wrong key and wrong root rejected. Eligibility and disclosure stay fixture-only |
| Researcher repository verification | `researcher.verify/verify-repository` | **fails closed** on an empty repository; needs simulator-run artifacts. No repository pass is claimed |
| Challenge integration | `network.researcher-challenges/build-challenge` | **not applicable**: only `:adversarial-finding` bounties are accepted |
| Notebook | `notebooks/v2_availability_walkthrough.clj` | **verified** with a good bundle, no bundle and a tampered bundle (visible gap, no substitution) |
| Signed publication certificate | `publish.verify/verify-publication` | **out of scope**: needs the upstream publisher's authority |

## Unresolved upstream gaps

See `docs/CAPABILITY_INVENTORY.md`. In short: announcement, artifact retrieval,
replication transfer, retention commitments and determinations, recursive
availability and recovery have **no upstream owner at this pin** and are teaching
fixtures. A full Researcher Repository V1 qualification, upstream challenge
integration for observation disputes and a signed publication certificate are not
achievable at this pin from these artifacts (see DAG-06 above). The notebook lives
in this repository; `prf-notebooks` was left untouched because it has uncommitted
work of its own.
`integration-dev` is an integration branch rather than a reviewed release, so
replace the pin when a reviewed revision exists.
