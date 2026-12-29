# OW-01 qualification report

Date: 2026-12-29. Implementation revision `5f0bbdaa536a6d74aa8dbb0b543ffddd330b4d6c` (bookmark `examinable-examples-ow01`). Stacked on `esap-v1` at `4b10dfc0939cc9cccbaa7a935f7a6c3a601cdb3b` (draft PR #4, not merged). `main` is `c7d25239…`. Framework pin `aa46e0297779a37526bb2be69753677cc94ba9c7` (unchanged, no local checkout used). This report is a later documentation-only commit.

## Inputs

| Item | Result |
|---|---|
| ZIP SHA-256 `b10c8435…5b90` | Matches. `sha256sum -c SHA256SUMS` passes for all 7 files |
| `case.edn` SHA-256 `6f5009e8…1838` | Matches, unchanged control, checked in the fresh clone |
| Reference output and HTML | Comparison aids only. The HTML carries a visible "frozen reference" note |

## Suites (all `clojure -M:test`)

| Run | Revision | Result |
|---|---|---|
| Baseline | `4b10dfc0` (ESAP) | 116 tests, 1202 assertions, 0 failures, 0 errors |
| Final, fresh `git clone`, clean tree | `5f0bbdaa` | 157 tests, 1562 assertions, 0 failures, 0 errors |

No existing test was weakened. ESAP and DAG controls remain covered by existing suites (E 500, F 400, 100 returned; ESAP P2 150/50/300/100).

## External root and reproduction

```
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (prn (b/run! "/tmp/ow-clone-out"))'
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (let [r (b/verify "/tmp/ow-clone-out" "<root>")] (System/exit (if (:valid? r) 0 1)))'
```

Bundle root from the fresh clone: `sha256:5f6e254e043c2dfb12c641c72c9662ec94c13eb90f572a0994cf459589ee4981`. Two runs produced byte-identical directories. Verification in separate processes: valid, 15 checks, correct root. With a zero root only `:external-root` fails. The root includes the recorded source revision, so it changes at any other commit.

## OW-01 to OW-14

| ID | Evidence | Status |
|---|---|---|
| OW-01 | `ow-01-exact-vectors-and-rounding`, `ow-01-scenario-admissibility` (70 to [35 21 14], 50 to [25 15 10], 51 rejected without a rounding rule) | passed |
| OW-02 | `ow-02-six-orderings-and-every-prefix`, `ow-02-receipt-identity` (9-row table, duplicate and foreign receipts) | passed |
| OW-03 | `ow-03-rollback-scopes` | passed |
| OW-04 | `ow-04-replay-d1-at-known-cutoff` (D2 linked to D1, F2 to F1) | passed |
| OW-05 | `ow-05-remove-only-dissent` | passed |
| OW-06 | `over_withdrawal_bundle_test` (correct objection, wrong successor, missing copy, all copies lost) | passed |
| OW-07 | `ow-07-terminal-diversity-and-independent-control`, `ow-07-control-and-cycle-claims` | passed |
| OW-08 | `ow-08-repair-obligation-identity-and-closure` | passed |
| OW-09 | `ow-09-policy-change-identity-and-delta` | passed |
| OW-10 | bundle tests: missing ESAP, bad root, wrong schema give gaps; valid ESAP shown as comparison only | passed (valid ESAP path covered by test; notebook exercised only the gap path) |
| OW-11 | five tamper kinds, raw and resealed, root mismatch and semantic failure exercised independently | passed |
| OW-12 | `ow-12-decision-1-with-readers-3-and-4` | passed |
| OW-13 | fresh-JVM verification with neutral cwd, wrong root and tampered report exit 1 | passed |
| OW-14 | Existing suite green with tests registered in the runner; notebook loaded and served by Clerk in valid, invalid, missing and unset states | passed (no visual browser inspection) |

## Properties reported separately

Integrity and replay are established. Authorship, operational independence, continuous availability and payment are not established. Rulings, relationships and receipts are simulated inputs.

## Footprint (`docs/OW01_REUSE_AND_FOOTPRINT.md`)

Evaluation about 895 lines, verification, bundle and run 387, fixtures and data 356, presentation 393, tests 690. No new dependencies. Shared code changed: one schema entry in `bundle.clj` and a schema guard in `verify.clj` so the ordinary verifier refuses `ow-bundle.v1`.

## Limitations and open points

- Subset selection in the notebook is by editing a documented var, not checkboxes. Served HTML was checked as text, not in a browser.
- Probes are four point-in-time loopback fetches. Repair closure evidence is an operator-recorded input.
- No external root pins `records.edn` probe events apart from the bundle root.
- No overturned-observation path exists in the OW data; F1 superseded by F2 is the only revision case.
- A reassessment does not reverse a recorded repair (same ledger limit as ESAP).
- Clerk is not in `deps.edn`; it arrives transitively via the framework pin. Env-dependent notebook cells need `^:nextjournal.clerk/no-cache`.
- A second Claude session produced a separate candidate (`examinable-examples-ow01-native`, with its own bundle format, dispatch branch and `:ow-demo` alias). It is not reviewed or merged here. Choose between candidates before merging either.
- Rename: checklist only, nothing renamed. Consumers found in sibling repos are listed there. `infra/manifests/components.yml` pins an older revision.

## Merge recommendation

Merge `esap-v1` (#4) first, then rebase this branch. Then decide between the two candidates. Keep the remote rename a separate operational change.

## Follow-up after merge of PR #5

Implementation revision `8891828873ff83114aebd73c1c5ecaaac04d73a6` (branch `ow01-port-followups`, based on merged `main` `54a16c6`). Fresh clone, `clojure -M:test`: 159 tests, 1570 assertions, 0 failures, 0 errors (merged main reported 157 and 1562).

Added: `scenario-reliance-tolerant.edn` with policy `:reliance-tolerant-v2` (test `ow-09-reassessment-policy-change`: new policy identity, one delta, D2 reject to permit at cutoffs 3 and 4, D1 and the historical replay unchanged; the overlay is not added to the saved bundle's scenario set); `ow-13-verification-needs-no-network`, which verifies the saved run under `unshare -rn` (no network interface) and prints NOT EXERCISED where that is unavailable.

Observed on that revision: `b/run!` root `sha256:6ba87cedc609a14a9d7007ac0bc1475ed555e2da018ed932d473c6ea14cd93a3`; verification with the network namespace disabled: valid, 15 checks. Clerk static build in valid, missing and invalid states: the missing and invalid pages contain no case-derived result and the valid page does. Browser interaction is still unexecuted.

Open, outside this repository: `infra/manifests/components.yml` pins an older revision of this repo and must be updated by its owner before the remote rename.

## Browser check of the notebook (closes the "no browser" gap)

The notebook now has an in-page selector for receipt subset, funding and reader cutoff (`v/grid`; rows are precomputed from the verified case and carry a recorded, reader-selected or hypothetical label). It was served by `clerk/serve!` and driven in headless Chromium with Playwright: `python3 scripts/ow01_notebook_browser_check.py http://localhost:7799`, exit 0. Alice plus Carol at revised funding and reader cutoff T3 showed paid 49, open 21, aggregate excess 0, individual excess 14, committed shortfall 20, objection missing, reasoning incomplete, labelled recorded; the same receipts at funding 70 were labelled hypothetical; no console error. In the missing state the page showed the gap, no selector and no case result. A first attempt failed because Clerk passes elided data to a render function; `:transform-fn clerk/mark-presented` fixed it. Not exercised: invalid state in the browser (covered by static build), other browsers, screenshots reviewed by a person.

## Coverage of the three specification documents

`PRF_EXAMINABLE_EXAMPLES_V1.md` and `PRF_EXAMINABLE_EXAMPLES_AGENT_V1.md`: every deliverable is implemented and tested except the items in this report's limitations (remote rename, the external consumer pin, ESAP-specific OW retention which needs a verified link that does not exist). `PRF_RESEARCHER_REPOSITORY_V1_MINIMUM_EXECUTABLE_IMPLEMENTATION_CONTRACT.md` (RR-01 to RR-05) is a separate, proposed project: a two-repository researcher template over owner repositories in a pinned monorepo that is not part of this repository, and its parent specification is not present. It has not been started.
