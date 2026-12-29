# ESAP Application Specification 1.0.0 (`esap-app/1.0.0`)

Status: draft for the ESAP v1 application in this repository. Date: 2026-12-29.
Reference: `docs/specs/ESAP-1.0.0.md` (research preview, ZIP SHA-256 `393233a738d779ff31f8263f631f20ce376107fd79d17f2f4ec09e8a4dba6138`).
Host: `prf-network-dag-learning` at `c7d25239a99d697d03ad6d0bfb314a00cc317751`, framework pin `aa46e0297779a37526bb2be69753677cc94ba9c7`.
Capability evidence: `docs/CAPABILITY_INVENTORY.md`, section "ESAP capability inventory".

This specification states what the ESAP application owns, what the host supplies, how each version axis changes, and what each verification level does and does not establish. It makes no production assurance claim. Every economic amount is a simulated credit.

## 1. Application and host boundary

| The application supplies | The host supplies (framework and learning repository) | Neither supplies in v1 |
|---|---|---|
| Subject: exact bytes or manifest, roots and the explicit dependency closure | Domain-separated hashing (`resolver-sim.hash.canonical`) | Storage services and replication infrastructure |
| Permitted readers and access policy reference | Byte store with quarantine and promote-on-verify (`prf.network.dag.v2.artifact`, `transport`) | Encryption and key custody |
| Required window: explicit UTC start and end, or ticks in the simulation | Set and relation checks (`publish.manifest/verify-set`, `researcher.relations/check-relations`) | Blockchain, tokens, or payment rails |
| Providers and their assignments per slot and epoch | Signature verification primitive (`benchmark.signing`) | Identity provider and legal determination of identity |
| Observers and their control-group claims | Appeal-bond kernel: post, disposition, conservation (`resolver-sim.economics.appeal-bond`) | Trusted clock |
| Evidence rules: what counts as complete, wrong, missing, corrupt | Offline bundle format and verifier (`bundle`, `verify`) | Independent control assessment |
| Clock source and deadline rules | Coverage and report rendering (`report`) | Custody of bonded assets |
| Economic terms: fee, bond, asset, refund beneficiary, forfeiture destination | Deterministic fee ledger (teaching; `retention/ledger-at`, `settle`) | |
| Challenge policy and the admitted outcome source | CLI and stage orchestration (`cli`, `stages`) | |
| Authority identities and admission rules | | |
| Consequence policy and fallback provider rules | | |
| Recovery procedure and release (pinned source, rules and vectors) | | |

Rule: the host never decides an outcome that the application has not defined. The application never computes a signature, hash or byte check that the host has already defined.

## 2. Version axes

Each axis versions independently. Changing one axis does not change another. A change that alters any outcome for an existing input requires a new policy identity and a new release. Previous verifiers and their results remain available.

| Axis | Identifies | Changes when | Frozen at |
|---|---|---|---|
| Application spec | `esap-app/1.0.0` | Rules in this document change | Programme acceptance |
| Artifact schema | Manifest shape and allowed types (`prf-learning-artifact.v1`, or the ESAP example `esap.example.objection/1`) | Field set or types change | Manifest root |
| Logical identity | Publisher namespace and stable ID | Never for an existing series | Programme acceptance |
| Revision | Exact byte digest, length, format, version, predecessor | Any byte change | Acceptance of the root |
| Body and manifest | Component digests and manifest root | Component set or any component changes | Manifest root |
| Dependency closure | Resolved closure of roots, index, traversal policy, exclusions | Dependency set changes | Acceptance (no moving latest alias) |
| Retention policy | Policy root (defaults resolved before hashing) | Any policy value changes | Programme acceptance |
| Programme | Scope, resolved policy, clock, assignments, authorities, funding, fallback | A new agreed programme only | Programme ID |
| Assignment | Provider for a slot and epoch | Reassignment; effective only at a future boundary | Each epoch boundary |
| Economic terms | Fee, bond, asset, refund beneficiary, forfeiture destination | Agreed change only | Liability key |
| Challenge policy | Objection and dispute rules | Rule change | Programme acceptance |
| Determination | Closed determination root per slot and epoch | Recomputed from evidence at a cutoff | Cutoff |
| Recovery record | Repair source, replacement provider, fresh retrieval, latency, uncovered windows | Each recovery | Recovery cutoff |
| Settlement disposition | Hold, earn, return, refund, forfeit, repair with exact amounts | Once per liability (final) | Final write |
| Evidence bundle | Bundle manifest root over files | Any file changes | Bundle root |
| Verifier implementation | Verifier revision and pinned source | Verifier code changes | Release |

## 3. Identity distinctions

The following identities are distinct. None implies another.

| Identity | Binds | Does not establish |
|---|---|---|
| Logical | Publisher namespace and stable ID | That any byte sequence is correct |
| Content | Exact bytes (digest and length) | That the bytes are the accepted version, or that they are served now |
| Lineage | Predecessor digest chain | That the successor was authorised |
| Publication authority | Which authority may publish a successor for a series | That the bytes are retrievable |
| Acceptance | That a programme accepted a root into scope at a stated time | That the root is available or eligible |
| Availability | Observed retrieval of a root by a named observer at a stated tick | Continuous custody, or independent operation |
| Economic eligibility | A determination that a slot and epoch earns its fee | Any payment, or any bond outcome |

## 4. Liability key

A liability is identified by `(programme-id, tranche, slot, epoch)`. A bond is bound to one liability key and its terms. A slot reassignment takes effect only at a future boundary. Payment and disposition are never keyed by challenge count.

### 4.1 Evidence sets and overturned observations

Three evidence sets are kept apart, each by an existing identity:

| Set | Contents | Root in the determination |
|---|---|---|
| Historical evidence | Every observation recorded for the bond key by the cutoff, overturned or not, with its objection as known at that cutoff | `historical-evidence-root` |
| Admitted evidence at a cutoff | Admitted rows in the observation window, with the objection status visible at the cutoff | `admitted-evidence-root` |
| Determination inputs | Admitted rows less objections upheld by the cutoff. A ruling binds this set | `evidence-root`, with `input-ids` |

An observation is identified by its bond key, observer, received tick and reply digest under the evidence domain. The objection is not part of that identity. An objection has a filing tick, `at`, which must not be later than the challenge close, and a knowledge tick, `known-at`, which defaults to `at`. An objection is visible at a cutoff only when it is known by then. So an original determination is reproducible at its own cutoff even when an objection is learnt later.

The historical root includes overturned observations. The determination-input root excludes them, and the reassessment records each excluded input with its reason. Both decisions are reconstructed from the bundle alone at their own cutoffs.

### 4.2 Same-controller treatment

`:same-controller` is an explicit policy field, resolved with its default before hashing, so it is part of the policy root and the bond key. The default is `:collapse-by-control-group`: observers under one control group count as one witness. `:reject` refuses the second observer instead. Under either rule, a repeated observer identity for the same bond key is rejected, and an observer whose control relationship is unknown never contributes corroboration.

### 4.3 Recipients and refund beneficiary

Economic disposition is separate from recipient identity and role. The result's `:recipients` map gives, for each flow, a recipient `{:id .. :role ..}` and a `:reason`. Roles are `:provider`, `:sponsor`, `:third-party-funder`, `:repair-reserve`, or `:none` where no principal was posted. The amounts are the same six-part vector as before.

The committed `:refund-beneficiary` is `:funder` by default, which resolves to the party that posted the principal. The policy may name `:provider` only when `:provider-may-receive-principal?` is `true`. That flag is committed and bound into the policy root. A third-party principal therefore cannot reach the provider unless the committed terms authorise it. The retired `:refund-to-sponsor` outcome is gone; `:release` and `:hold` remain, and the recipient carries the difference.

## 5. Policy catalogue

The catalogue names six policies. Each policy is a separate file under `examples/policies/` named `esap-<id>.edn`. Those files are written by another work stream. The names below are the contract for this specification. If a file differs from the description here, the file is the policy and this section must be amended before release.

| Id | File | Role | Fee rule | Principal rule | Failure classification |
|---|---|---|---|---|---|
| P0 | `esap-p0.edn` | Fee-only control | One complete verified retrieval earns the fee; otherwise the fee returns to the sponsor | No principal | Determination only |
| P1 | `esap-p1.edn` | Default ESAP v1 | As P0 | Two distinct control groups return wrong bytes for the same root; an admitted final attributable finding exists at tick 7 or 8; then repair. Otherwise refund at tick 9 | As §6 |
| P2 | `esap-p2.edn` | Chronic-absence variant | As P0 | As P1, plus a rule that counts missing responses across consecutive windows. Not adopted until its incentive effect is measured | As §6, with the missing-response count rule |
| P3 | `esap-p3.edn` | Sponsored principal: third-party funder distinct from the provider | As P1 | As P1; released principal goes to the committed third-party funder, repaired principal to the repair reserve, and never to the provider unless `:provider-may-receive-principal?` is committed | As §6 |
| conservative | `esap-conservative.edn` | Limit false penalties | As P1, fee held until tick 9 for any disputed observation | As P1, with three distinct control groups required for corroboration; ruling must be final by tick 8 | As §6 |
| alt-failure | `esap-alt-failure.edn` | Simulated authority example: two timeouts count as a corroborated failure | As P1 | Repair needs an admitted, final, attributable finding under the simulated authority (`:authority-kind :simulated`). See §4.4 | Not recommended |

Common timing (all policies, ticks within each service window): responses collected by tick 5; objections through tick 6; fee outcomes closed at tick 7; bond ruling admitted at tick 7 or 8; unresolved fees and principal settled at tick 9. A late ruling cannot reopen settlement.

### 4.4 Simulated admissibility and authenticated authority

Every ruling in this specification is simulated admissibility: a recorded input that the policy's admission rules accept. It is not authenticated authority, and nothing verifies that the named panel really made it. The policy field `:authority-kind` must be `:simulated`, and every disposition that consults a ruling says so in its reasons. Under alt-failure, a corroborated timeout that is admitted is also marked not enforceable. Timeouts and synthetic observations therefore do not establish a real-world financial breach. ESAP v1 implements no authority infrastructure.

## 6. Determination vocabulary

The vocabulary has two levels. Observation terms describe one response. Determination terms describe a closed slot and epoch.

| Term | Kind | Eligibility effect | Corroborates failure | Bond trigger | Note |
|---|---|---|---|---|---|
| successful retrieval | observation | Supports eligibility (one complete, verified response without contradiction) | No | No | Root and length match |
| wrong artifact | observation | None alone | Yes, with a second distinct control group | Only through an admitted final attributable finding | Bytes do not match the accepted root and are not a known predecessor |
| wrong historical version | observation | None alone | Yes, with a second distinct control group | As wrong artifact | Bytes match a predecessor root; reported separately |
| missing | observation | None | Weak; never corroborates alone | No | Absent response |
| corrupt | observation | None | Only a verified digest or length mismatch | No alone | Distinct from wrong artifact |
| provider unavailable | observation | None | No | No | Reachability of the provider |
| observer unavailable | observation | None | No | No | Never supports provider fault |
| transport failure | observation | None | No | No | Timeout, refused redirect, oversized body |
| conflicting | determination | Undetermined | No | No | Contradictory observations in the same window |
| insufficient independent evidence | determination | No fee earned | No | No | Fewer than the required distinct groups |
| challenged | adjudication status | Fee held until resolved | No | No | Objection raised by the deadline |
| overturned | adjudication outcome | Removed from determination inputs at each cutoff at which the objection is known and upheld; the determination is recomputed. Stays in historical evidence | No | No | Excluded inputs are recorded with reasons |
| final attributable failure | determination | Ineligible; fee returned | Yes | Yes, repair principal | Requires corroboration and an admitted final finding over the same key and evidence digest |

**Adverse observation is not misconduct.** A timeout, an unavailable observer, a transport failure, a single adverse report, or a contradiction produces uncertainty (`undetermined`). Uncertainty can hold or return a fee under the timing rules. It cannot, alone, produce a principal penalty or a final attributable failure.

## 7. Economic invariants

Each invariant must have an executable check in the verifier or in the acceptance tests.

| Id | Invariant |
|---|---|
| EI-01 | Conservation per liability: earned + returned + held + future = prefunded fee; released + repaired + held = posted principal |
| EI-02 | At most one final disposition per liability key. Identical retries are reads. Conflicting final writes are rejected |
| EI-03 | No fee is earned without an eligible determination of a complete, verified retrieval at a cutoff no earlier than the receipt tick |
| EI-04 | No principal is repaired without an admitted, final, attributable finding over the same key and evidence digest at tick 7 or 8 |
| EI-05 | No payment or disposition is keyed by challenge count |
| EI-06 | A bond binds one liability key and one set of terms. A reassignment takes effect only at a future boundary |
| EI-07 | Evidence bound to one programme or policy root is rejected under another |
| EI-08 | Decisions after the deadline are rejected. A late ruling cannot reopen settlement |
| EI-09 | Ledger at cutoff c is reproducible from recorded evidence and policy. Later evidence does not change earlier fees or breaches |
| EI-10 | Fee outcomes are identical with the bond projection on and off for the same observations (fee-control parity) |
| EI-11 | Fee outcome is a function of observations and fee policy only. Bond disposition is a function of bond terms and the admitted finding only |
| EI-12 | A recovery after failure earns nothing for the earlier key and changes no earlier fee or breach |
| EI-13 | All balances are non-negative integers |
| EI-14 | Policy change control: P1 and P2 are compared against P0 under common outages and colluding observers before P2 is adopted. The comparison is recorded, not assumed |

## 8. Known semantics that are intentional and must stay visible

- Silence earns nothing and, under P1, costs no principal unless an admitted finding exists. The ZIP reference records this incentive gap. Measure it before adopting any policy that penalises absence (P2).
- A policy file alone does not implement a new policy. Changing `policy.json` requires a new release identity, and the verifier must check the new programme root.
- The bond kernel trusts the adapter to verify funding, principal control and the admitted outcome. ESAP v1 does not provide that adapter.
- A reader's successful retrieval is not any single provider's performance. A fallback helps the reader and earns the failed provider nothing.

## 9. Verification levels

Each level is established separately. A passing result at one level does not establish another.

| Level | Establishes | Does not establish | Present status in this repository |
|---|---|---|---|
| Integrity | Bytes match declared digests and lengths; manifests and bundle files match their roots | That the bytes are the correct or served version | Verified (ZIP `verify.py` file checks; `verify-bundle`; `verify-set`) |
| Reproducible execution | The same inputs and policy give the same ledger, determinations and projection root | That the inputs reflect reality | Verified offline (ZIP baseline `[150, 50, 0, 300, 100, 0]`; bundle replay). Teaching inputs only |
| Authenticated provenance | A signature over a root verifies under a named key and the admission rule passes | That the signer was authorised or that the key is uncompromised | Signature primitive verified upstream. Admission is fixture-only |
| Independent operation | Providers, observers and controllers are distinct as assessed | That assessed independence is true | Not established. Control groups are assumed labels |
| Continuous availability | Retrieval succeeded continuously over stated windows with fresh responses | Any availability between observations | Not established. One observer, simulated ticks, unauthenticated responses |
| Authenticated authority | A ruling was made by the named authority, under a verifiable signature | That the ruling is genuine or the panel was constituted properly | Not established. Rulings are simulated admissibility (`:authority-kind :simulated`) |
| Actual economic settlement | Value moved and a receipt from a real custody or payment adapter exists | Any amount beyond the receipt | Not established. All credits are simulated; no custody adapter |

## 10. Conformance

An implementation conforms to `esap-app/1.0.0` when:

1. Every outcome is reproducible from recorded evidence, policy and programme root (EI-09).
2. Each invariant in §7 has an executable check, and each check is exercised by a negative control.
3. P0 and P1 produce identical fee outputs for the same observations (EI-10).
4. alt-failure is rejected by the acceptance tests for timeout, observer unavailability and transport failure.
5. The verification report states each level in §9 separately, with its present status.
6. The file list in §5 exists, and its digests appear in the release manifest.

## 11. Open items

- The adapter that verifies funding, custody proof and principal control (E-24 in the inventory).
- The admitted outcome source for bond rulings (E-25).
- A timeout and expiry rule at the pinned revision (E-26) and payment receipts (E-27).
- Authenticated fresh responses (E-13).

Production prerequisites are in `docs/ESAP_PRODUCTION_BOUNDARY.md`.
