# ESAP V1 qualification report

Date: 2026-12-29. Branch `esap-v1`. Implementation commit `c0a7351` (parent `c7d2523`). Framework pin `aa46e0297779a37526bb2be69753677cc94ba9c7` (unchanged). ZIP SHA-256 `393233a7…6138` and manifest SHA-256 `ac537b8f…2648` match the reference pins. Nothing here claims production assurance.

## 1. Test results

| Run | Revision | Result |
|---|---|---|
| Baseline, before any ESAP work | `c7d2523` | 48 tests, 551 assertions, 0 failures, 0 errors. No pre-existing failures |
| Final | `c0a7351`, clean tree | 99 tests, 1135 assertions, 0 failures, 0 errors |

No existing test was weakened or removed. `retention.clj` is untouched, so the retention policy's rejection of slashing is intact. The DAG baseline (E 500, F 400, returned 100, total 1000) and the component-priced comparison remain covered by the existing acceptance tests, which pass.

## 2. Reproduce

```
clojure -M:esap-demo --out /tmp/esap-final
clojure -M:verify-bundle --from /tmp/esap-final --expect-root <root>
clojure -M:test
```

Bundle root from the committed, clean tree: `sha256:ba8341ba0de3a1cba135827df21c1ad0c65829760b9115b7b112e8dd124f2b4f`. Two runs gave the same root. The root includes the recorded source revision and dirty state, so it changes with the source tree. Verification ran in a fresh process: VALID, 13 checks ok. A wrong external root exits 1.

## 3. Economic reconciliation (P2, simulated credits)

Sponsor funding 200, provider collateral 400. Earned 150, returned fee 50, principal released 300, principal assigned to repair 100, held 0. These match the reference vectors, and 17 of 17 Python vector rows match row by row. The fee-only control gives identical fee outputs with the bond projection on or off.

## 4. Scenario matrix

ESAP-01 to ESAP-34 each have a `deftest` whose name contains its ID, in `test/prf/network/dag/v2/esap_test.clj`. ESAP-30 and ESAP-31 additionally live in `esap_bundle_test.clj`. All pass. Some scenarios reuse existing acceptance tests by reference, namely baseline replay (t09) and bundle tamper (t19), rather than duplicating them. ESAP-01 to ESAP-07 cover identity and versioning, 08 to 14 availability and independence, 15 to 25 economic disposition, and 26 to 34 recovery and forensics.

## 5. Negative verification (bundle level, `esap_bundle_test.clj`)

| Control | Failing check |
|---|---|
| Tampered artifact body, raw | integrity |
| Tampered artifact body, re-sealed | bodies-rehash |
| Tampered policy (collateral 100 to 101), re-sealed | policies-resolve |
| Tampered evidence, re-sealed | judgement-replay, reply-classification |
| Tampered economic outcome, re-sealed | judgement-replay, recorded-dispositions |
| Wrong external root | bundle-integrity (`bundle/untrusted-root`); CLI exit 1, checked manually and not asserted by a test |
| Reordered equivalent inputs | Identical result, by design |

## 6. Verification levels

| Level | Status |
|---|---|
| Integrity | Established against a supplied external root |
| Reproducible execution | Established: judgements, comparison, dispositions and recovery verdicts recomputed from recorded inputs |
| Authenticated provenance | Not established: no signatures |
| Independent operation | Not established: one machine, synthetic observers |
| Continuous availability | Not established: point-in-time observations |
| Actual economic settlement | Not established: proposed amounts only |

The ruling is recorded input. Verification checks that it is admissible under the policy, not that the authority really made it.

## 7. Footprint

| Item | Value |
|---|---|
| New production namespaces | 3: `esap` (418 lines), `esap-fixture` (232), `esap-bundle` (453) |
| New production lines | 1103 new, plus about 40 lines changed in `bundle`, `verify` and `cli` |
| New test lines | 692 (`esap_test` 504, `esap_bundle_test` 188) |
| Policy data | 6 EDN files, 92 lines |
| Notebook | +74 lines |
| Docs | 5 new files and the inventory and README updates |
| New dependencies | None |
| Existing functions reused | `retention/economic-key`, `retention/post`, `retention/empty-ledger`, `retention/resolve-policy`, `util/domain-root`, `artifact/*`, `fixture/build-research`, `build-index`, `closure`, `bundle/write-bundle!`, `transport/*`, `stages/provenance`, `verify` dispatch |
| Duplicated implementation | None known. Python vector logic is re-expressed natively, as the spec intends |
| Candidate upstream extractions | `persistence-disposition` and the bond-policy resolver, once a second real application consumes them |

## 8. The six questions

The task text lists six questions. These are the answers.

1. **How much implementation was necessary?** About 1.1k production lines and 0.7k test lines, without new dependencies. The core projection plus policy resolution is about 400 of those lines. The rest is fixtures and the bundle and verifier.
2. **Which capabilities were already available?** Canonical hashing, artifact store and verification, fixtures and closure, transport and recovery, the retention economic key and ledger, bundles and the offline verifier, and the notebook. Conditional bonds are not available at the pin. The nearest is `appeal-bond`, which has no timeout and no receipts.
3. **Which additions are genuinely general-purpose?** The bond-policy resolver, `persistence-disposition`, the key binding and the idempotent finalisation. The research fixtures are application-specific.
4. **Can a second application use the evaluator unchanged?** A single opaque-byte fixture (ESAP-33) goes through the same function. That is one example, not proof across applications. Extraction upstream should wait for a real second consumer.
5. **What remains before value is at risk?** See `ESAP_PRODUCTION_BOUNDARY.md`. In short: authenticated fresh responses, independently assessed control, a reliable clock, bounded appeals, durable evidence, funded repair, and audited custody.
6. **What can a third party verify without trusting the operator?** Bundle integrity against an external root, and that every recorded outcome follows from the recorded inputs under the committed policy. Not that observers were independent, that the ruling was genuine, or that anything was paid.

## 9. Limitations and deviations

- Identities use the PRF canonical domain hash, not Python's sorted-JSON SHA-256. Semantics match, roots differ.
- Observers under one control group collapse to one witness instead of throwing. Duplicate observer identity is still rejected.
- An admitted ruling must carry an attributable cause (successor substitution). A corrupt body with the same finding is not slashed.
- The behaviour table (silence, cheaper successor, delay, mirroring, shared backend, observer outage) is judgement data about what evidence can distinguish. It is not an incentive analysis and does not show incentive compatibility.
- The recovery run uses in-process loopback providers.
- The walkthrough ran in the working tree, not a fresh clone, and the notebook was only load-tested headless, not served.
- clj-kondo reports no warnings in new code. Older warnings remain in `cli.clj`, `bundle.clj` and the notebook.
- Open questions from implementation:
  - Whether overturned observations should be bound into the evidence root.
  - Whether the same-controller collapse rule should be policy-defined.
  - Whether `attributable-unavailable` in the alt-failure policy is sound without a real authority.
  - Whether `:refund-to-sponsor` needs to be distinct from `:release`.
- Not published. No push, no PR created yet.
