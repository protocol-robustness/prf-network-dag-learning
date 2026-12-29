# OW-01 reuse and footprint

Measured on 2026-12-29 with `wc -l` at the tree that contains this file. Lines
are physical lines. No abstraction was extracted for this measurement.

## 1. Lines by category

| Category | File | Lines |
|---|---|---:|
| Evaluation | `src/prf/network/dag/v2/over_withdrawal.clj` | 578 |
| Evaluation | `src/prf/network/dag/v2/over_withdrawal_records.clj` | 197 |
| Evaluation | `src/prf/network/dag/v2/over_withdrawal_replay.clj` | 120 |
| Verification and bundle | `src/prf/network/dag/v2/over_withdrawal_bundle.clj` | 267 |
| Verification and bundle (live run, imperative shell) | `src/prf/network/dag/v2/over_withdrawal_run.clj` | 120 |
| Fixtures and data | `examples/over-withdrawal/case.edn` | 21 |
| Fixtures and data | `examples/over-withdrawal/records.edn` | 309 |
| Fixtures and data | `examples/over-withdrawal/scenario-funding-51.edn` | 9 |
| Fixtures and data | `examples/over-withdrawal/scenario-funding-51-largest-remainder.edn` | 9 |
| Fixtures and data | `examples/over-withdrawal/scenario-reasoning-gated.edn` | 8 |
| Presentation | `src/prf/network/dag/v2/over_withdrawal_view.clj` (new) | 226 |
| Presentation | `notebooks/anatomy_of_an_over_withdrawal.clj` | 167 |
| Tests | `test/prf/network/dag/v2/over_withdrawal_test.clj` | 287 |
| Tests | `test/prf/network/dag/v2/over_withdrawal_bundle_test.clj` | 324 |
| Tests | `test/prf/network/dag/v2/over_withdrawal_view_test.clj` (new) | 79 |

Totals:

| Category | Lines |
|---|---:|
| Evaluation | 895 |
| Verification and bundle (including live run) | 387 |
| Fixtures and data (case, records, scenarios) | 356 |
| Presentation (view and notebook) | 393 |
| Tests | 690 |
| **Code, tests and notebook, excluding fixtures** | **2365** |

`docs/specs/Anatomy-of-an-Over-Withdrawal.html` (35 lines) is a frozen reference
edition. It is not counted and was not regenerated.

## 2. Reuse of existing functions

These are existing functions that OW-01 calls, not copies.

| Shared namespace | Functions used by OW-01 |
|---|---|
| `prf.network.dag.v2.fixture` | `allocate-teaching` (through `over-withdrawal/allocate` for `:none`), `closure` (dependency closure), `cycle?` (records) |
| `prf.network.dag.v2.artifact` | `build-artifact`, `open-store!`, `publish!`, `load-artifact`, `remove-artifact!`, `artifact-root` (objection and successor artifacts) |
| `prf.network.dag.v2.bundle` | `write-bundle!`, `read-bundle`, `esap-schema` |
| `prf.network.dag.v2.verify` | `verify-bundle`, reached through `requiring-resolve` for the optional ESAP control |
| `prf.network.dag.v2.stages` | `provenance` (revision, dirty state, framework pin) |
| `prf.network.dag.v2.util` | `edn-str`, `read-edn`, `read-bytes`, `write-new!`, `temp-dir`, `delete-tree!`, `refuse-existing-out!`, `digest`, `sha256-hex`, `canonical-safe`, `domain-root`, `path`, `list-files` |

OW-01 writes its own `ow-bundle.v1` schema and does not pass through the ordinary
`verify-bundle` dispatch. The schema check is explicit in `over_withdrawal_bundle`.

## 3. Reuse opportunities (not implemented)

None of these was extracted, because a second independent consumer of the same
behaviour does not yet exist (spec section 8).

- **ESAP and OW bundle reading.** `over_withdrawal_bundle/verify` and the ESAP
  path in `esap_bundle` both read a bundle, check its schema and verify its
  root. Their shared shape is visible but was not compared line by line.
- **Gap-first notebook sections.** `notebooks/v2_availability_walkthrough.clj`
  and the new OW notebook each show a visible gap when evidence is missing. The
  helper `over-withdrawal-view/table-or-gap` does the same job for OW only.
- **Two text renderers.** `verify/render-text` and
  `over-withdrawal-bundle/render` both project a verify result to text.
- **Repair and obligation ledgers.** `over_withdrawal_records` (obligation ids,
  issue, close) and the ESAP repair obligations may share an identity pattern.
  This was not checked against `esap.clj`.
- **Esap-context dispatch.** `over_withdrawal/esap-context` reaches the verifier
  through `requiring-resolve`. A direct `require` would be simpler if the
  namespaces are free of cycles. This was not tested.

## 4. Not established

- Whether the full repository test run passes on the final tree. The result is
  reported in the final report, not here.
- Duplicate detection. No clone-detection tool was run. The overlaps above are
  inspection-level, not measured.
- Whether `over_withdrawal_records.clj` (the record and obligation rules) counts
  as evaluation or as a fixture. It is counted as evaluation.
- Clerk's provenance. It is not declared in this repository's `deps.edn`. It
  arrives transitively through the pinned framework dependency
  (`protocol-robustness/framework` at `aa46e0297779a37526bb2be69753677cc94ba9c7`,
  which pins `io.github.nextjournal/clerk` 0.18.1158). A notebook reader therefore
  depends on that SHA.
- Whether the bundle written by `run!` is portable to another machine. Provenance
  records a local revision and dirty state only.
