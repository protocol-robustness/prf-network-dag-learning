# PRF Researcher Repository V1 — Minimum Executable Implementation Contract

**Proposed · 21 December 2026 · RR-01 through RR-05**

**Parent** — PRF_RESEARCHER_REPACKAGING_REPOSITORY_V1.md, proposed. This contract selects the first executable increment and proposes amendments to the parent. No implementation, exercise or independent qualification is asserted.

## 1. The result a researcher must be able to inspect

Two separately instantiated repositories answer one question.

> At a single protected-withdrawal snapshot, how much of each request can be allocated when 70 units are available against 100 requested, and can a second researcher reproduce the allocation and account for the entire shortfall?

A runs the pinned allocation scenario and shares a candidate with its evidence. B verifies the package, executes the scenario afresh, compares the outcomes and contributes a separate accounting check. B combines the comparison and accounting evidence into one scoped conclusion. A verifies that conclusion from B’s return package. A clean verifier can repeat the checks after both working directories disappear.

**The pass condition is a verifiable round trip.** Opening two repositories, exchanging signed files or reproducing an aggregate total alone cannot satisfy it.

### Acceptance vector

Use integer units and stable beneficiary identifiers. Select the existing protected-withdrawal fixture where it expresses this exact case. Otherwise add a minimal fixture through the owning scenario adapter. Record the actual revision, fixture root, snapshot identifier, asset, unit scale, allocation policy and applicable effect contracts before running.

| Beneficiary | Requested | Allocated | Unmet |
|---|---:|---:|---:|
| Alice | 50 | 35 | 15 |
| Bob | 30 | 21 | 9 |
| Carol | 20 | 14 | 6 |
| **Total** | **100** | **70** | **30** |

The 70 units are already available for allocation after any applicable restrictions. Never subtract a reserve twice. No later refund, top-up, transfer, fee or settlement enters this snapshot. The vector requires simple proportional allocation without binding caps or fractional remainders. Record the actual rounding policy even though this case does not distinguish rounding rules.

**Expected conclusion**

> For this snapshot and policy, both executions allocated 35, 21 and 14 units to Alice, Bob and Carol respectively. The allocation used all 70 available units. The remaining requests totalled 30 units, distributed as 15, 9 and 6.

The conclusion concerns this fixture only. It establishes neither general allocator correctness nor entitlement to payment, independence, consensus, ratification or settlement. A and B use the same pinned implementation and can share its defects.

## 2. Decisions and limits

- Use one template, provisionally named `prf-researcher`, with one researcher principal and one active key per instance. Keep private material outside the repository. Support local exchange with no hosting or public push.
- Default to private research. The demo profile explicitly permits exchange of the synthetic case and enumerated dependencies between A and B. A candidate is a distribution status. It confers no claim, acceptance or ratification status.
- Prefer `output-policy.v2` for new instances. Dispatch by explicit schema. Preserve v1 bytes, roots and historical behaviour. Missing disclosure authority denies new export. Migration requires a new root and explicit compatibility record.
- Use strict execution, persisted evidence and full replay. No summary-only shortcut in this exercise. Separate observed re-execution from an admitted independence assessment. Leave independence unassessed unless upstream evidence establishes it.
- Keep the parent’s twelve policy concerns in one pinned profile using shared validation and resolution. Document inherited settings, required settings and disabled capabilities. Disabled operations reject invocation. No twelve-engine implementation requirement.
- Run locally with pinned dependencies. No new simulator, registry, identity service, consensus implementation, financial ledger, database or network service. No financial effects from research activity. Incentives remain disabled for this increment.
- Defer formal challenges, adjudication, ratification, rewards, complete supersession workflows, key rotation, witness networks, public discovery and continuous availability. EAS-08, GS-02 and live claims infrastructure enter scope only if the selected owner path actually depends on them. Never bypass a required check.

## 3. RR-01 · Establish the executable baseline

Before building the template, commit a short capability map. For each row record the owner repository and revision, actual command or callable function, inputs, outputs, success predicate, negative test and any gap. Names below describe responsibilities. Confirm exact interfaces from the pinned source.

| Responsibility | Starting point for discovery | Evidence to retain |
|---|---|---|
| Scenario execution and replay | Owner scenario runner, verifier and result-root operations | Clean baseline run, replay, strict invariant IDs and result projection |
| Allocation and capital | Protected-withdrawal fixture, pro-rata allocator and capital lifecycle owner | Snapshot inputs, beneficiary IDs, policy and availability derivation |
| Identity and receipt | Parent §§2 and 9, evidence commitments, attestation and relationship policies | Valid test binding and rejected wrong signer |
| Packaging | PRF Manifest V1, resolution and application specifications | Offline dependency closure and missing-root rejection |
| Output | Forensic policy definitions §3.3 and proposed v2 | Historical v1 fixture and explicit v2 export decision |
| Research | Existing research verify, compare, combine, complete and derivation operations | Actual supported input classes, verification and a rejected unsupported composition |

Use the pinned monorepo until extraction is available. Capture failing baseline commands as evidence. Where the full withdrawal workflow fails, isolate an existing owner-supported allocation step only if it exercises the same snapshot semantics. Report that narrower scope explicitly. Never substitute a hard-coded result, skip a required invariant or report whole-workflow qualification.

**Exit** — The owner produces the vector and verifies it in a fresh process. Record any missing composition capability separately and continue independent packaging work. If no qualifying owner path exists, mark the positive demonstration blocked and retain the failing run.

## 4. RR-02 · Instantiate and verify a repository

Keep the parent layout. Add a single entry point and a thin runner. Names here are proposed. Reuse equivalent existing paths where available.

| Path | Responsibility |
|---|---|
| `research.edn` | Versioned PRF manifest referencing the current research snapshot |
| `researcher.edn` | Public principal, key reference, declared relationships and roles |
| `pins.edn` | Exact simulator revision, runtime, profiles, contracts, policies and packages |
| `policies/` | Resolved profile and applicable policy documents |
| `scenarios/` | Reproducible inputs and declared question |
| `packages/` | Verified dependencies needed for offline replay |
| `evidence/` | Immutable commitments, runs, envelopes, accepted imports, comparisons and conclusions |
| `reports/` | Disposable summaries citing authoritative roots |
| `scripts/verify.clj` | Read-only verification entry point |
| `bb.edn` | Minimal tasks that delegate to owners and orchestrate the exercise |

Use existing canonical encodings and root functions. Keep file-byte integrity distinct from semantic result identity. Pin exact versions, never moving branch names. A manifest references immutable members by root. A signed export envelope references the completed manifest. Keep the envelope, its receipt and later observations outside that manifest to avoid self-reference. Each update creates a new snapshot. Historical references resolve by exact root.

A verifier starts from an explicitly trusted local runner and approved pins. Treat imports as data. Reject escaping paths, conflicting duplicate entries and unapproved executable dependencies before replay. Never execute an imported repository’s scripts on receipt. Provision approved dependencies before the offline test.

**Exit** — A and B initialise in separate directories with distinct test identities and no shared writable state. Each resolves its manifest offline. An unresolved pin or unknown schema fails with a named reason. No private key enters either export.

## 5. RR-03 · A produces the candidate and B reproduces it

1. A records the question, fixture, policy and input roots before execution. Run the owner in strict mode. Retain execution status, qualification, evaluated invariant IDs, persisted evidence and replay result separately.
2. A issues a candidate referencing the exact run and subject. Package the allowlisted dependency closure, attestation label, disclosure decision and signed envelope. Use the existing candidate representation if available. If the upstream claim operation requires prior reproduction, use a permitted evidence exchange without asserting a claim.
3. B stages the package outside the accepted inbox. Verify integrity, sender binding, signature, type, applicable relationship requirements, pins, disclosure and root closure. Perform the required replay under the cited pins. Record a rejected receipt and reason on failure. Admit only after checks pass.
4. B records a local retrieval and verification observation over the received root. It establishes availability to B at that observation only.
5. B starts a new owner execution with a fresh output directory and separate run receipt. Supply scenario inputs and approved dependencies only. Keep A’s expected outputs out of the execution input. A’s replay receipt cannot stand in for B’s new run.
6. Bind B’s replication record to A’s candidate, B’s own run evidence and the subject. Retain B’s own identity and execution provenance even where identical content deduplicates.

**Exit** — B can reproduce after A’s repository becomes inaccessible. Exact re-import is idempotent for accepted artifacts and logical contributions. A fresh observation may record a new retrieval without counting another reproduction.

## 6. RR-04 · Compare, contribute and combine

### 6.1 Compare like with like

Use the owner comparator. Establish subject compatibility before comparing outcomes. Bind the question, snapshot, beneficiary and request identities, asset and units, scenario inputs, allocator policy, execution profile and relevant pins. Distinct researcher identities, receipt times, directories and signatures belong to provenance.

Compare allocations and unmet requests by stable identity, then totals, unallocated available capital, execution status, qualification and required invariant outcomes. Where unmet values are derived, retain the exact derivation. Use three explicit outcomes.

| Outcome | Meaning | Permitted action |
|---|---|---|
| Equivalent | Compatible subjects and equal required observations | Proceed to accounting and composition |
| Different | Compatible subjects with a measured difference | Preserve per-field deltas and withhold the agreement conclusion |
| Incomparable | Missing compatibility evidence or different subjects | Record the incompatibility and withhold the agreement conclusion |

Do not require equality of complete run bundles. Do not ignore a changed economic field merely because the aggregate root or total appears equal.

### 6.2 B adds a distinct accounting finding

Use owner invariants where available. B checks the original requests against the observed allocations for each execution. The check consumes observed rows and the pinned input independently of the report. It never allocates funds or generates a replacement result.

- Each requested identity appears exactly once. No extra beneficiary receives an allocation.
- For every row, allocation lies between zero and request. Unmet equals request minus allocation.
- In this exact no-remainder case, allocated amount times total requested equals requested amount times available capital for every beneficiary.
- Total allocated equals 70, total unmet equals 30 and their sum equals 100. Available capital remaining equals zero.

Record the rule version, input roots, evaluated checks, actual values and outcome. Missing or unevaluated checks block the conclusion. If the owner lacks a required check, contribute it through the owning extension boundary and record its status.

### 6.3 Compose a machine-verifiable conclusion

| Node | Required direct dependencies |
|---|---|
| A candidate | Question, subject, A run and qualification evidence |
| B replication | A candidate, B run and qualification evidence |
| Comparison | A candidate, B replication, comparator policy and observed deltas |
| Accounting finding | Original input, both observed results, check definition and check evidence |
| B conclusion | Comparison, accounting finding, scoped statement and derivation rule |

Use the upstream combination operation to retain both contributions. Apply the owner’s supported derivation or completion operation where required to establish the final statement. A comparison alone cannot establish conservation. An accounting check alone cannot establish reproduction. Reject any combination that loses either dependency, broadens the subject or upgrades authority.

If upstream can only collect references, save that collection and mark executable derivation blocked. A hand-written summary or template-local rule engine cannot satisfy RR-04. Record the smallest missing owner capability and a failing fixture.

Composition preserves both source histories. New content, replication and comparison do not supersede A’s candidate. Only an explicit authorised replacement within the same lineage can change its head. Existing citations continue to resolve.

**Exit** — B signs and exports the conclusion with its full permitted evidence closure. A imports it and independently verifies the dependency graph, both executions, comparison, accounting and derivation. A’s receipt records verification only.

## 7. RR-05 · Make the exercise repeatable

Expose the following proposed template tasks or documented equivalents. The exercise driver must invoke the same operations available to individual researchers. Keep owner commands visible in the run log.

```bash
bb rr:baseline
bb rr:exercise --case protected-shortfall --out ./work/run-01
bb rr:verify --bundle ./work/run-01/return --offline
bb rr:negative --case protected-shortfall --out ./work/controls-01
```

The baseline records the revision and prerequisites. The exercise creates A and B in an unused output directory, performs the exchange and writes the return bundle. Verification starts in a fresh process with only the return bundle, preapproved runtime, trust configuration and pinned dependencies. The negative suite uses isolated copies. Never overwrite a previous run.

### Verification and export order

1. Resolve schema, trust bindings, pins and package integrity.
2. Verify immutable evidence, signatures, referenced roots and applicable lineage constraints.
3. Replay required runs and evaluate qualification and invariant coverage.
4. Verify interaction records, comparisons and derivations in dependency order.
5. Evaluate disclosure, attestation, status and class-specific export requirements over those results.
6. Produce a verification decision bound to the exact snapshot, profile and selected export set. Export only those verified bytes. Reject changes between verification and export.

The export gate consumes verification results and never invokes the enclosing verifier. Local verification and permission to distribute are separate decisions. An explicitly allowed pre-reproduction candidate can pass the exchange gate. Publication as a qualified claim additionally requires every applicable upstream condition, including independent reproduction where mandated. Halted runs cannot qualify. A label cannot strengthen the underlying evidence.

### Required controls

Use owner reason codes where present. The labels below identify expected failure categories. Record the actual code and failing stage. For semantic controls, rebuild valid outer commitments and test signatures so that a superficial integrity failure cannot count as success.

| ID | Mutation or control | Expected result |
|---|---|---|
| N01 | Remove a pinned package with network disabled | Unresolved pin, no fallback |
| N02 | Alter an evidence byte under the original root | Integrity rejection before replay |
| N03 | Sign as a different principal | Sender binding rejected |
| N04 | Omit disclosure permission or supply legacy v1 alone | Local historical verification preserved, export denied |
| N05 | Claim signed evidence when the evidence is unattested | Attestation upgrade rejected |
| N06 | Mark halted execution qualified or omit a required invariant | Qualification rejected in each variant |
| N07 | Substitute A’s receipt for B’s fresh execution | No second execution established |
| N08 | Change snapshot or units while keeping numerical rows | Incomparable subject |
| N09 | Inject 34, 22, 14 into one comparator input | Same total, different rows, no agreement |
| N10 | Feed 34, 22, 14 to both sides of the accounting check | Agreement alone cannot pass proportionality |
| N11 | Drop either contribution or cite a report in its place | Missing authoritative support |
| N12 | Change the conclusion to assert payment or consensus | Unsupported consequence rejected |
| N13 | Repeat the same valid import | Same logical roots and counts, no new replication |
| N14 | Remove both source directories and all generated reports | Offline return verification still succeeds |
| N15 | Remove a required evidence object from the return bundle | Incomplete closure rejected without source access |
| N16 | Change the selected export after verification | Stale decision rejected |

N09 and N10 exercise the owner comparison and accounting boundaries directly. Also test a tampered run end to end and expect earlier replay rejection. N13 and N14 are positive controls. Run every control from a passing baseline and confirm the baseline still passes afterwards.

### Evidence of completion

Produce a machine-readable summary and a short Markdown report. Retain the following alongside each run.

- Template and owner revisions, runtime versions, package roots, profile roots, exact commands, exit codes and logs.
- A and B public principal references, question and fixture roots, run and replay receipts, qualification and evaluated check IDs.
- Transfer manifests, signed envelopes, acceptance decisions and observation roots.
- Comparison, accounting and conclusion roots, derivation dependencies and A’s return receipt.
- Per-control mutation, expected stage, actual stage, reason, result and evidence reference.
- A second clean exercise with the same semantic inputs. Compare stable result projections and scoped conclusions. Explain any provenance-dependent root differences.

Each task returns zero only when its stated contract holds. The negative suite succeeds only when every expected rejection or success occurs at the intended boundary. A blocked or skipped required step returns nonzero with a machine-readable reason. Preserve partial evidence. Never manufacture the missing successor artifacts.

## 8. Implementation sequence and acceptance

| Increment | Deliverable | Completion evidence |
|---|---|---|
| RR-01 | Owner map and executable fixture | Pinned baseline, replay and gaps |
| RR-02 | Isolated template instances | Offline resolution and policy controls |
| RR-03 | Candidate exchange and fresh execution | A and B run receipts and verified import |
| RR-04 | Composition and return exchange | Two distinct contributions and A’s verification |
| RR-05 | Clean repeat and mutation suite | Two runs, all controls and completion report |

Keep each increment reviewable. Changes to an owner belong in its repository with their own tests. Record the exact resulting pin in the template. Leave unrelated archive changes untouched. Run each repository’s documented validation, including `bb validate` where provided. Report baseline failures separately.

**Functional** means the required implementation exists and its focused tests pass. **Exercised** requires the entire round trip, clean repeat and controls. **Independently qualified** requires a separate eligible reviewer, fresh reproduction and a recorded decision under the applicable upstream policy. Two local test keys do not establish reviewer independence.

The minimum executable increment is complete at **exercised** status. The parent specification’s broader acceptance and independent qualification remain open. Report the highest demonstrated status for each increment and distinguish qualification of a scenario from qualification of the repository implementation.

## 9. Follow-on work

1. Exchange a genuine divergent finding, challenge it, correct it through explicit supersession and verify that the old citation and open obligations survive.
2. Exchange signed checkpoints and detect conflicting observed histories. One observation cannot establish global non-equivocation or enduring availability.
3. Add independent assessment and ratification under upstream policy, then model eligible research incentives through the shared financial state. Keep recognition, obligation and payment distinct.

## Agent handoff

Start with RR-01. Locate and run the smallest qualifying owner path before creating new abstractions. Continue through all unblocked increments. Return the exact reproduction commands, revision map, evidence locations, per-increment status, failing controls and smallest missing upstream capability. Keep the template usable by one researcher without a running service.
