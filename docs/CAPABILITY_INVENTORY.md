# Capability inventory (DAG-01)

Required by section 2 of the V2 spec before coding. One row per operation in
section 5. Rows were filled by calling the pinned upstream, not by reading its
docstrings. Where upstream has no capability the learning repository supplies a
clearly labelled **teaching fixture** under `prf.network.dag.v2.*`, and the
corresponding *integrated* claim stays blocked.

- **Pinned revision:** `aa46e0297779a37526bb2be69753677cc94ba9c7`
  (head of the framework's `integration-dev` branch when pinned, 2026-12-23).
  The pin is the immutable SHA in `deps.edn`; the branch name is never
  resolved at run time and no sibling checkout is consulted.
- **Status values:** *verified* (called, behaved as stated), *missing* (searched,
  no capability), *untested* (exists, but not exercised here and why).
- Every bundle records this revision, the learning repository revision and a
  dirty-state indicator (`provenance` in the bundle manifest).

| # | Operation (section 5 intent) | Owner | Revision | Entry point | Minimal call | Observed result | Status |
|---|---|---|---|---|---|---|---|
| 1 | Structured identity (`artifact create`) | PRF framework | `aa46e02` | `resolver-sim.hash.canonical/domain-hash` | `(domain-hash "prf-learning-probe.v1" {:a 1})` | 64-hex digest; reused for every learning root | **verified** |
| 2 | Immutable, idempotent store (`artifact inspect / publish`) | PRF framework | `aa46e02` | `resolver-sim.io.content-addressed-store/put-if-absent!` | write, rewrite, write different content under one key | `:created`, then `:exists`, then `:hash-content-collision` error. Stores canonical-EDN *maps* only, so it cannot hold arbitrary exact-byte components. | **verified** (partial fit). The learning store `v2.artifact` is a teaching fixture. |
| 3 | All-or-nothing artifact-set verification | PRF framework | `aa46e02` | `resolver-sim.publish.manifest/verify-set` | stage dir with one file, intact then modified | intact: `{:ok true ...}`; modified: `{:ok false :reason :incomplete-or-modified ...}`. The docstring says `:ok?`; the observed key is `:ok`. | **verified** |
| 4 | Signed publication certificate | PRF framework | `aa46e02` | `resolver-sim.publish.verify/verify-publication [dir trust-policy]` | not called | It certifies a tree promoted by the upstream out-of-process publisher (`publication.json`, `:artifact-publisher` role). Producing one here would impersonate that authority. | **out of scope**: no local publisher authority exists, so no claim is made |
| 5 | Announce provider and locator (`artifact announce`) | none | `aa46e02` | none | namespace search for announce, retention, availability, retrieval, mirror, storage-commitment | Only `economics/pool_availability` matched, and it is unrelated (liquidity) | **missing**. Teaching: `announcement` records in the bundle. |
| 6 | Locate / fetch with verification (`artifact locate / fetch --verify`) | none for artifacts | `aa46e02` | none | same search | No artifact retrieval transport. The checkpoint adapter in this repo serves checkpoint packages only. | **missing**. Teaching: `v2.transport` (loopback HTTP, quarantine, promote). |
| 7 | Replicate with dependencies (`artifact replicate --dependencies`) | PRF framework (relations only) | `aa46e02` | `resolver-sim.researcher.relations/check-relations` | all 6 artifacts, authors and dependency edges as derivations; again with C removed | intact: `{:ok? true}`; without C: `:relation-dangling` | **verified** for relation integrity (`-M:integration-check`). Byte transfer is **missing**; teaching: `transport/fetch-closure!`. |
| 8 | Retention commitment, probe, observation, determination, entitlement (`artifact retain`) | none | `aa46e02` | none | `resolver-sim.incentives.api` surface listed | Only researcher-reward policy, eligibility and obligation builders (a different lifecycle). No retention or availability contract. | **missing**. Teaching: `v2.retention` (`prf-learning-*` schemas, simulated credits). |
| 9 | Recursive availability (`artifact availability --recursive`) | none | `aa46e02` | none | same search | No capability | **missing**. Teaching: `v2.simulate/graph-probe`, `v2.report`. |
| 10 | Recover and verify (`artifact recover / verify`) | PRF framework (repository verify only) | `aa46e02` | `resolver-sim.researcher.verify/verify-repository [repo]` | called on an empty repository | `{:ok? false}`; failed checks `policy-set, manifest, pins, checkpoints, relationships`. Needs a research-profile manifest, a floor-compliant policy set and simulator-run artifacts. | **fails closed**; no repository pass is claimed. Recovery is **missing**; teaching: `stages/recovery-stage!`. |
| 11 | Offline verification and replay | learning repository | this repo | `-M:verify-bundle` | see release evidence | Replays ledger, reports, counterfactual and projection root from the bundle alone | **verified** (teaching bundle; not an upstream receipt) |
| 12 | Signature and disclosure admission | PRF framework (signing) | `aa46e02` | `resolver-sim.benchmark.signing/verify-signature-with-public-key-content` | each artifact root and its signer key (PEM), then wrong key and wrong root | all 6 verify; wrong signer key and different root rejected | **verified** for signature authenticity only. Eligibility, disclosure and role admission stay fixture-only (`artifact/admit`). |
| 13 | Challenge integration | PRF framework | `aa46e02` | `resolver-sim.network.researcher-challenges/build-challenge` | an observation-dispute contribution | `:invalid-challenge`. Upstream accepts only `:adversarial-finding` bounties over a subject root. | **not applicable** (domain mismatch). The labelled teaching decision table in `v2.retention` stays separate. |
| 14 | Reference allocation (Alice's A) | PRF `prf-pro-rata-allocation` | transitive pin | `prf.pro-rata.*` | not called | Heavier than the lesson needs. `fixture/allocate-teaching` is a labelled teaching calculation. | **untested** |
| 15 | Researcher export round trip | PRF framework | `aa46e02` | `publish.manifest/verify-set`, `io.content-addressed-store`, `researcher.relations/check-relations` | export of 19 files, then one byte changed; 6 manifests through the store; relations | intact passes, tampered fails `:incomplete-or-modified`; store `:created`, `:exists`, collision on different content; relations as row 7 | **verified** per operation. A full Researcher Repository V1 qualification is not producible from these artifacts (row 10). |
| 16 | Notebook walkthrough | learning repository | this repo | `notebooks/v2_availability_walkthrough.clj` | loaded with `PRF_V2_BUNDLE` set, unset and pointing at a tampered bundle | shows coverage, ledger and earned tables from the verified bundle; unset or tampered gives a visible gap and no numbers | **verified** here. It lives in this repo because `prf-notebooks` has uncommitted work of its own; port it there when wanted. |

## What this means for claims

- A passing teaching run establishes behaviour under the declared fixture. It is
  **not** a verified researcher integration.
- Rows 5 to 10 are missing upstream. No verifier, hash or ledger was copied
  from upstream, and nothing here is represented as an upstream receipt.
- Row 12 is fixture-only. Matching bytes never imply admission; the test suite
  checks that a missing disclosure or a wrong required signer denies admission
  even when every byte verifies.
- DAG-06 was run item by item with `clojure -M:integration-check`: rows 7, 12
  and 15 are verified against upstream operations at the pinned revision; rows
  10 and 13 were attempted and report the observed fail-closed and
  domain-mismatch results; row 4 needs an authority this repository does not
  have. Each verified row covers one operation only. None qualifies the
  research or turns the teaching fixture into an upstream receipt.
