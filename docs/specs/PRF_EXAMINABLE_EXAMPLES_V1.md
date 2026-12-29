# PRF Examinable Examples V1 — Research Reachability, Reasoning, Reassessment, Economically Secured Persistence, Subcontracting and Subsequent Obligations

**Specification 1.0.0 · 29 December 2026 · Research preview**  
**Target name** `prf-examinable-examples` · **First notebook** *Anatomy of an Over-Withdrawal* · **Case** OW-01

## 1. Decision and definition of done

A reader starts with a disputed payment and can work backwards to the decision, its premises, the evidence available then, the people or services relied on, and the exact policy that assigned consequences. The reader can change one premise, recompute the consequences and explain which historical conclusions survive.

Use the existing DAG learning repository. Make the example, question and evidence the entry point. Retain the existing DAG, checkpoint, availability and ESAP exercises as reachable lessons. Use the preferred name in the documentation first. A remote rename is a separate operational change after checking Git URLs, pinned consumers, CI, badges, published documentation and branch protections. Keep existing namespaces and aliases working.

The first release is complete when an independent examiner can verify the saved case against an external root, inspect the historical and revised views from a clean checkout, reproduce all acceptance vectors, and distinguish simulated assumptions from observations. A supplied ruling or relationship is an input whose authenticity requires separate evidence.

**Delivery status.** This package supplies a working fixed case, Clerk-format source, native evaluator, focused tests, a browser reading edition and the integration contract. The full native bundle, authenticated observations, measured recovery and repository-wide qualification remain separate. Sections 2–10 define the target contract. Section 11 identifies what was exercised.

## 2. Pinned starting point

| Source | Revision and role |
|---|---|
| [DAG learning main](https://github.com/protocol-robustness/prf-network-dag-learning/tree/c7d25239a99d697d03ad6d0bfb314a00cc317751) | c7d25239a99d697d03ad6d0bfb314a00cc317751 · compatibility baseline |
| [ESAP branch snapshot](https://github.com/protocol-robustness/prf-network-dag-learning/tree/4b10dfc0939cc9cccbaa7a935f7a6c3a601cdb3b) | 4b10dfc0939cc9cccbaa7a935f7a6c3a601cdb3b · implementation target. This supersedes the earlier c0a7351 report for source review only. |
| [Framework dependency](https://github.com/protocol-robustness/prf-network-dag-learning/blob/4b10dfc0939cc9cccbaa7a935f7a6c3a601cdb3b/deps.edn) | aa46e0297779a37526bb2be69753677cc94ba9c7 · Clojure 1.12.0 |
| [Existing notebook](https://github.com/protocol-robustness/prf-network-dag-learning/blob/4b10dfc0939cc9cccbaa7a935f7a6c3a601cdb3b/notebooks/v2_availability_walkthrough.clj) | Preserve its verified-reader pattern and explicit evidence gaps. |

If the ESAP stack has merged, implement against its verified successor and record the new revision. Otherwise stack the example on the ESAP revision or run the basic case on main with the ESAP section explicitly unavailable. Never substitute a local framework checkout silently. Record source identity and dirty state. A run root containing source provenance can change across commits even when outcomes agree.

## 3. The reader's contract

Every example ships a question, versioned case, inspectable reasoning, one consequential counterexample, expected and actual outputs, independent verification instructions, a negative control and a statement of limits. Each presentation answers four questions.

1. What was believed and what action followed?
2. Which evidence, assumptions, authority and rules supported it at that time?
3. What changed, who depended on it, and what can still be established?
4. Which subsequent actions are eligible, by whom, with what funding and evidence?

The repository index should lead with OW-01, then offer short routes for a researcher (challenge a premise), an operator (restore a missing artifact), a protocol designer (change the rule) and a reviewer (verify a sealed run). Reuse one set of inputs across the routes.

### Separate three times

- **Effective time** says when a fact describes the world.
- **Known time** says when a record became available to this decision maker. Use a committed sequence to break ties or treat events as a batch.
- **Examination time** says when a reader attempted retrieval and verification.

For a historical decision at T1 examined at T4, select only decision inputs known by T1, then assess retrieval using T4 observations. Later records can revise a belief about T1 without entering the T1 replay. Record both cutoffs. A failed retrieval today does not establish that the same retrieval failed yesterday.

### Four operations, initially just functions or report sections

| Operation | Required input | Output and failure treatment |
|---|---|---|
| Reach | Subject revision, purpose, reader class, graph snapshot, retrieval cutoff | Exact required, verified, missing, inaccessible, invalid and unobserved members, with dependency paths and evidence IDs |
| Reason | Typed decision, policy, recorded inputs and rule versions | Premises, rule results, contrary evidence, assumptions and the conclusion each supports |
| Examine | Prior record, its original policy and decision cutoff, current evidence view | Replay match, mismatch or unknown, plus separate availability and provenance assessments |
| Reassess | Parent decision, explicit changes, new policy and knowledge cutoff | New immutable determination, changed and unchanged dependencies, resulting action eligibility and unresolved issues |

Never turn absence of evidence into a positive result. A verified contradiction can establish failure even if another independent test remains unknown. Deny a new irreversible action when a mandatory premise is false or unknown. Carry a reason for each status. A failed execution is different from an adverse conclusion.

## 4. OW-01 · Anatomy of an Over-Withdrawal

**Starting statement.** Given competing requests, determine whether a fixed approval is fully covered by recognised funding, whether surviving payments exceed revised shares, and whether the original decision can still be examined.

A facility with independent liquidity advances against observed funding in a different settlement domain. The teaching case assumes its receipts survive the correction. There is no claim about a specific chain, bridge, deployed contract or finality mechanism. A common rollback is a distinct control.

| Tick | Record known at this cutoff | What the reader can establish |
|---|---|---|
| 1 | F1 recognises 70. Requests are 50, 30 and 20. D1 approves 35, 21 and 14. | The whole-unit rule and aggregate cover test pass under F1. Dissent warns of revision risk. |
| 2 | Three distinct concurrent receipts pay 70. | The plan is executed. The correction is still unknown. |
| 3 | F2 recognises 50 effective at tick 1. The remote objection is unavailable. | D2 rejects fresh reliance on the 70 plan. Arithmetic is reachable. Full reasoning through the remote path is incomplete. |
| 4 | The exact objection is restored. A replacement store is declared. | Historical reasoning becomes reachable. D1, D2 and payments remain unchanged. |

The request vector sums to 100. Multiply each request by recognised funding and divide by 100 using exact arithmetic. Funding of 70 gives [35,21,14]. Funding of 50 gives [25,15,10]. Reject an uncommitted rounding rule. Funding of 51 is a negative control. The revised target is a benchmark. It grants no entitlement and does not rewrite an executed approval.

### Exposure ledger

Let P be total surviving payments, F recognised funding, pᵢ payments to i, rᵢ the revised share and O surviving unpaid promises. In the prefix experiments O sums max(0, original approvalᵢ − pᵢ). In a full rollback O is explicitly zero.

- Aggregate excess = max(0, P − F).
- Individual excess = Σ max(0, pᵢ − rᵢ).
- Committed shortfall = max(0, P + O − F).

The measures overlap. None establishes a realised net loss after recourse. Do not add them or offset them with unrelated retention collateral.

| Surviving payments at F=50 | Paid | Open | Aggregate | Individual | Committed |
|---|---:|---:|---:|---:|---:|
| None, approval survives | 0 | 70 | 0 | 0 | 20 |
| Alice | 35 | 35 | 0 | 10 | 20 |
| Bob | 21 | 49 | 0 | 6 | 20 |
| Carol | 14 | 56 | 0 | 4 | 20 |
| Alice and Bob | 56 | 14 | 6 | 16 | 20 |
| Alice and Carol | 49 | 21 | 0 | 14 | 20 |
| Bob and Carol | 35 | 35 | 0 | 10 | 20 |
| All three | 70 | 0 | 20 | 20 | 20 |
| Approval and receipts void | 0 | 0 | 0 | 0 | 0 |

Treat a payment as a stable receipt identity, independent of retry order. For each of six permutations examine every prefix. A fixed set must produce identical results under reordering. Reject duplicate and foreign receipt identities. This tests order invariance of accounting. It does not exercise transaction races or prove serialisability.

### Reasoning record

| ID | Proposition and rule | Disposition |
|---|---|---|
| P1 | Approved amounts equal exact shares under F1 | True at D1 and still true when replayed |
| P2 | F1 covers the original commitments | True under F1 |
| P3 | Funding cannot be revised independently of payment | Unsupported. Reviewer disputes it. D1's policy accepts this exposure. |
| P4 | Latest admissible funding covers the original plan | True at T1. False at T3 under F2. |
| P5 | Complete decision reasoning is retrievable from the designated service | False during the stipulated objection outage. Unknown if no probe exists. |
| D1 | P1 and P2 suffice under the original illustrative policy | Approve at T1. This rule makes no irrevocability guarantee. |
| D2 | P4 fails. Therefore reject renewed reliance on the same plan. | Preserve D1, link F2 and require a separate remedy decision. |

The objection in OW-01 concerns surviving payments. The earlier ESAP objection concerns fractional allocations. Give them different identities. A successful ESAP replay cannot prove that OW-01's objection was retained.

## 5. Reachability and input consumption

Resolve purposes from an explicit index before examining stores. Include the requested root. Reject unknown purposes, unknown graph nodes, missing membership definitions, ambiguous revisions and cycles. A successful closure traversal alone cannot establish availability.

| Purpose | Minimum committed members |
|---|---|
| Arithmetic | Requests, selected funding revision, recipe and exact result |
| Reasoning | Arithmetic plus rule, objection and disposition |
| Historical decision | Reasoning plus original approval, authority basis, eligibility policy and decision-time index |
| Current exposure | Applicable funding, surviving receipts, original promises and rollback assumptions |
| Current reliance | Current exposure plus decision-specific requirements and blockers |
| Service accountability | Terms, assignments, relationships, observations, challenges, rulings and recovery evidence |

For each member, retain its version and expected root, path from the question, observation cutoff and reader class. Show whether it was declared, supplied, consumed, influential or excluded with a reason. Test influence by holding other inputs fixed. Removing the remote objection changes reasoning reachability. Replacing F1 with F2 changes coverage. Restoring the objection cannot cure the shortfall.

Distinguish a known missing object from a failed access check, a corrupt reply and an unobserved endpoint. A denied reader cannot infer universal loss. Pin a reader's authority separately from host credentials. Preserve overwritten and overturned evidence in history while excluding it from current admission where appropriate.

## 6. Subscription, subcontracting and subsequent obligations

Model a subscription as a bounded set of promised services. S1 is active on [1,5). The subscriber contracts with the lead for two distinct terminal stores, an exact historical revision and repair upon confirmed loss. The lead remains responsible unless an authorised successor explicitly transfers responsibility. Delegation confers neither release nor additional payment rights.

| Relationship | At T1 | At T4 |
|---|---|---|
| Primary → A → storage | X | X |
| Primary → B → storage | X | Y |
| Distinct terminal stores | 1 of 2 | 2 of 2 |
| Independent control established | Unknown | Unknown |

Version the relationship snapshot and bind each assertion to source, effective interval and knowledge time. A reported Y is evidence of a distinct identifier only. A production independence rule must also assess control and common dependencies. Detect loops. Unknown or hidden links remain unknown. Do not treat different names as separate controllers.

**Lifecycle.** At T1 flag diversity noncompliance independently of retrieval success. At T3 issue one repair obligation triggered by missing original bytes. Bind parent, event, subject revision, responsible lead, authority, deadline, funding source and intended beneficiary. Derive a stable identity from parent, trigger and obligation type. An identical retry is idempotent. Conflicting terms for the same identity fail. At T4 require fresh exact-byte retrieval, recipient and replacement evidence before closure. If all copies disappear, keep the gap visible and report loss. Closure cannot retroactively erase the failure.

Replacement, renewal, reassessment, cancellation and coverage of a successor are distinct subsequent events. An amended contract requires explicit authority, acceptance and prospective effect. Preserve accrued liabilities through expiry. Subscriptions do not create an unbounded entitlement to funds. Bind budgets separately to fee, collateral and repair. New financial obligations need committed funding. A nonfinancial demonstration must explicitly say so.

## 7. Economically secured persistence

Use a verified ESAP run as an independent control. Preserve the pre-existing fee-only DAG baseline of E 500, F 400, 100 returned. For the ESAP P2 reference expect 200 sponsor credits split 150 earned and 50 returned, and 400 principal split 300 released and 100 assigned to repair. Show amounts only from verified evidence. These figures describe distinct programmes.

A service outcome, entitlement, disposition and paid receipt are separate. Never infer attribution from silence. Distinguish a simulated authority from verified authorship. Preserve the bond funder and refund beneficiary. Do not silently net provider principal against subscriber losses.

For a future OW-specific retention run require a verified link from the programme's covered revision to the actual OW artifact root. Until then identify ESAP as a comparison only. If absent, show a gap in that section. A valid OW case may still be examined independently.

## 8. Minimum implementation contract

Keep the current repository, dependencies and commands. One case file, one small application namespace, one notebook and focused tests supply the first slice. Add one example section to the current README and register tests with the existing runner. Use existing Clojure CLI invocation until a second example justifies shared discovery.

| Existing implementation | Minimum change |
|---|---|
| v2.fixture/allocate-teaching, closure, cycle? | Reuse exact shares and dependency traversal. Validate the local case index separately. Preserve existing Q/I/A/B/C/D meanings. |
| v2.artifact, transport, simulate | In the native integration, publish the objection as an exact artifact and use existing fresh-reader probes for outage and restoration. |
| v2.retention, v2.esap | Keep reward and collateral decisions unchanged. Consume verified results. Do not create another economic ledger. |
| v2.bundle/read-bundle, write-bundle! and v2.verify/verify-bundle | Accept an external expected root, check schema and validity before display. Preserve existing dispatch. Never pass an unrecognised example schema through the ordinary verifier. |
| v2.stages/provenance and existing verifier checks | Record actual commit, dirty state and framework pin. Recompute derived outcomes from inputs, compare saved results and identify failed checks. |
| v2.over-withdrawal | Isolate case reading, exposure, historical selection, reachability, service view and report projection. Keep all numbers out of notebook business logic. |
| Clerk notebook | Display inputs and the verified projection. Label counterfactuals. Render a visible gap when primary verification fails. |

**Minimum integration delta after this package**

1. Register the supplied test namespace and index the lesson. Run a clean baseline on the chosen branch. Preserve the prior examples and aliases.
2. Use the existing bundle writer for a saved run or an independently pinned companion index referencing already verified bundles. Keep OW-specific checks in the application namespace. Commit case, purpose index, policies, observations, both decisions, receipts, responsibility paths, successor events, input accounting and provenance. Pin the verifier by revision. Keep the external root outside the directory.
3. Replace the fixed loss and restoration assertions with recorded retrieval evidence for the OW objection. Keep the fixed scenario as a deterministic test. Verify exact bytes at a fresh reader. Add separate historical decision and retrieval cutoffs.
4. Add immutable links for D2 → D1, F2 → F1 and repair → S1. Verify resulting obligations, triggers and funding references. A policy edit produces a new assessment. Record excluded observations and open gaps.
5. Reuse the existing bundle dispatch for ESAP. For an independent companion index, validate every required member and cross-reference before rendering. Do not extend shared dispatch solely for display. Add a new dispatch branch only if issuing a distinct native bundle format.

No new runtime dependency, framework schema, generic reasoning language, graph database, storage daemon, billing system, token, Solidity deployment or upstream repository change is needed. Defer extraction until a second independent example consumes the same behaviour. Report lines of evaluation separately from verification, fixtures and presentation.

## 9. Acceptance matrix

| ID | Experiment | Required observation |
|---|---|---|
| OW-01 | Original calculation and revision | Exact vectors, whole shares, conservation. Reject 51 without rounding policy. |
| OW-02 | Six permutations and every prefix | All eight sets match section 4. Unknown and duplicate receipts fail. |
| OW-03 | Change rollback scope | No payouts with promises gives 20 committed. Voiding both gives zero. |
| OW-04 | Replay D1 after F2 arrives | D1 unchanged. T3 sees F2. Exclude future knowledge from T1. |
| OW-05 | Remove only dissent | Arithmetic survives. Full reasoning through the service fails. |
| OW-06 | Correct objection, wrong successor, missing copy | Only the exact revision restores original coverage. |
| OW-07 | Shared X, replacement Y, unknown controller, cyclic path | Report terminal diversity separately from independent control. Reject cyclic claims. |
| OW-08 | Repeat repair trigger, expire or replace service | One obligation. No duplicate liability or retrospective deletion. |
| OW-09 | Change policy and rerun | New identity and delta. Historical replay still uses the original. |
| OW-10 | Missing ESAP, bad external root, wrong schema | Gap without invented amounts. Baseline OW results unchanged. |
| OW-11 | Alter case, receipt, report or obligation, including resealed variants | External root or semantic replay rejects the affected run. |
| OW-12 | Historical decision time 1, reader cutoffs 3 and 4 | Same D1, incomplete then restored reasoning coverage. |
| OW-13 | Independent replay from exported run | Fresh process verifies with external root, no sibling checkout or live services. |
| OW-14 | Existing repository suite and notebook | Prior fee controls preserved. Test runner includes new tests. Notebook opens with and without optional ESAP. |

A named test is insufficient on its own. Record command, exact revision, input root, observed outputs, reported limitations and failed controls. Distinguish unknown, failed and unexecuted checks. Do not claim all rows from the focused scope below.

## 10. Reproduction and release

Verify the ZIP against the digest supplied separately. Extract to a temporary directory and run `sha256sum -c SHA256SUMS` there. In a clean checkout of the ESAP target, copy the four new files under examples, src, notebooks and test at their existing relative paths. Check for local conflicts before copying. The files are additive. From repository root run the following with the repository's Java, Clojure CLI and pinned dependencies available.

```sh
clojure -M -e '(require (quote prf.network.dag.v2.over-withdrawal-test)) (let [r (clojure.test/run-tests (quote prf.network.dag.v2.over-withdrawal-test))] (System/exit (if (clojure.test/successful? r) 0 1)))'
clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal :as ow])) (prn (ow/examine))'
clojure -M -e '(require (quote [nextjournal.clerk :as clerk])) (clerk/serve! {:port 7777}) (clerk/show! "notebooks/anatomy_of_an_over_withdrawal.clj")'
```

Use the existing Clerk classpath from the repository walkthrough. If unavailable, load the notebook with `clojure -M -e '(load-file "notebooks/anatomy_of_an_over_withdrawal.clj")'` and inspect the result. To include ESAP, obtain a trusted root separately, export PRF_ESAP_BUNDLE and PRF_ESAP_ROOT, run the existing verify-bundle alias with --from and --expect-root, then start Clerk. Never treat an internally supplied digest as independent provenance.

## 11. Evidence for this release

Case SHA-256 over the exact EDN file including its final newline is `6f5009e8c11e883d3372d2f1ff476a669070fcef61cac7ed2ff2edb1009f1838`. This digest pins the fixed case only. It is separate from PRF canonical roots. The included reference output is derived, not authoritative.

**Executed here.** Clojure 1.12.0 ran the new namespace and loaded the notebook headlessly. The isolated harness used the allocation and graph traversal function definitions taken from the pinned fixture source. Four focused tests passed with 98 assertions. The browser edition uses the eight Clojure-derived payment rows. Its JavaScript selection logic passed for eight combinations and four cutoffs under a simulated DOM.

**Remaining qualification.** No full repository classpath run, native ESAP bundle replay, Clerk server, visual browser inspection, external retrieval, signature check, live payment or deployment was performed. The teaching case assumes its graph, observation schedule, correction, receipt survival and repair. The local file contains the objection even during simulated remote loss. The fixed evaluator supports this case only. The complete saved-run verifier, second time axis, on-disk OW artifact recovery, challenged relationship histories and idempotent successor issuance remain acceptance work. No GitHub rename, commit, push or merge was performed.
