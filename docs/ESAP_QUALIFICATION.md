# ESAP qualification (skeleton)

Status: skeleton. Date recorded: 2026-12-29. Every cell that is not yet filled reads `TODO(final)`. This document makes no qualification claim until the final sections are complete.

Applies to: `docs/specs/ESAP_APPLICATION_V1.md` (`esap-app/1.0.0`), `docs/specs/ESAP-1.0.0.md`, `docs/ESAP_PRODUCTION_BOUNDARY.md`, `docs/CAPABILITY_INVENTORY.md` (section "ESAP capability inventory").

## 1. Pins and provenance

| Item | Value | Status |
|---|---|---|
| Learning repository HEAD (`esap-v1`) | `c7d25239a99d697d03ad6d0bfb314a00cc317751` | Recorded |
| PRF framework pin | `aa46e0297779a37526bb2be69753677cc94ba9c7` | Recorded |
| ESAP ZIP SHA-256 | `393233a738d779ff31f8263f631f20ce376107fd79d17f2f4ec09e8a4dba6138` | Recorded; matches |
| ESAP `manifest.json` SHA-256 | `ac537b8f4df2fde5a0a56e151c5915f0cc0ee654a016c8992d7ce183d2aaf648` | Recorded; matches |
| Material differences | See `CAPABILITY_INVENTORY.md`, "ESAP capability inventory", "Pins and provenance" | Recorded |

## 2. Baseline results

Recorded before the ESAP application work began. The repository was untouched; the only untracked files were the pre-existing `ESAP-1.0.0.*` files.

| Item | Value |
|---|---|
| Command | `clojure -M:test` |
| Revision | `c7d2523` |
| Date | 2026-12-29 |
| Result | 48 tests, 551 assertions, 0 failures, 0 errors |
| Duration | About 2.5 minutes |
| Earlier release note | `docs/RELEASE_EVIDENCE.md` records 44 tests and 517 assertions at a different base. The counts are not comparable |

## 3. Final results

| Item | Value |
|---|---|
| Command | TODO(final) |
| Revision | TODO(final) |
| Date | TODO(final) |
| Tests | TODO(final) |
| Assertions | TODO(final) |
| Failures and errors | TODO(final) |

## 4. Scenario matrix

Rows are policies. Columns are scenarios. Each cell records the observed outcome and the test that produced it.

| Policy | Golden (E1, F1, E2, F2-recovered) | Outage | Late success | Wrong historical version | Timeout | Conflicting | Challenged then overturned | Replay across programmes | Exact expiry | Double final write | Recovery with fresh reader |
|---|---|---|---|---|---|---|---|---|---|---|---|
| P0 (fee-only control) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |
| P1 (default ESAP v1) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |
| P2 (chronic absence) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |
| P3 (replay and expiry) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |
| conservative | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |
| alt-failure (negative control) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) | TODO(final) |

Policy files are named `examples/policies/esap-<id>.edn`. Their existence and digests are TODO(final).

## 5. Negative verification

| Negative control | Expected result | Observed | Test |
|---|---|---|---|
| Tampered artifact body | Rejected, no promotion | TODO(final) | TODO(final) |
| Wrong expected root | Untrusted root, exit 1 | TODO(final) | TODO(final) |
| Missing dependency | Closure refused | TODO(final) | TODO(final) |
| Cyclic dependency | Refused, not counted as coverage | TODO(final) | TODO(final) |
| Slashing requested in fee policy | Rejected (`policy/slashing-not-supported`) | TODO(final) | TODO(final) |
| Principal repaired on timeout alone | Rejected (EI-04) | TODO(final) | TODO(final) |
| Principal repaired on a single adverse report | Rejected (EI-04) | TODO(final) | TODO(final) |
| Fee earned on an unverified response | Rejected (EI-03) | TODO(final) | TODO(final) |
| Ruling after the deadline | Rejected (EI-08) | TODO(final) | TODO(final) |
| Evidence from another programme | Rejected (EI-07) | TODO(final) | TODO(final) |
| Second conflicting final write | Rejected (EI-02) | TODO(final) | TODO(final) |
| Repeated identical final write | Read, no change (EI-02) | TODO(final) | TODO(final) |
| Bond disposition without admitted outcome | Rejected (`outcome-not-admitted`) | TODO(final) | TODO(final) |
| Bond timeout | Unavailable at the pin (inventory E-26) | TODO(final) | TODO(final) |
| Verifier run with wrong external manifest digest | Exit 1 | TODO(final) | TODO(final) |

## 6. Footprint

| Item | Value |
|---|---|
| Source files added or changed under `src/` | TODO(final) |
| Test files added or changed under `test/` | TODO(final) |
| Policy files under `examples/policies/` | TODO(final) |
| Documentation files under `docs/` | TODO(final) |
| Lines added and removed (`git diff --stat` against `c7d2523`) | TODO(final) |
| New dependencies | TODO(final) |
| Upstream framework changes | None intended; TODO(final) to confirm |

## 7. Answers to six questions

The six questions are not reproduced here. Their text must be supplied before this section can be completed.

| No. | Question | Answer | Evidence |
|---|---|---|---|
| Q1 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |
| Q2 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |
| Q3 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |
| Q4 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |
| Q5 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |
| Q6 | TODO(final): question text to be supplied | TODO(final) | TODO(final) |

## 8. Verification levels at qualification

Each level is reported separately, as specified in `docs/specs/ESAP_APPLICATION_V1.md` §9.

| Level | Established by this qualification | Present status |
|---|---|---|
| Integrity | TODO(final) | TODO(final) |
| Reproducible execution | TODO(final) | TODO(final) |
| Authenticated provenance | TODO(final) | TODO(final) |
| Independent operation | TODO(final) | TODO(final) |
| Continuous availability | TODO(final) | TODO(final) |
| Actual economic settlement | TODO(final) | TODO(final) |
