# PRF Network DAG Learning V2 — Research Artifact Publication, Availability, Independent Replication, Retention Incentives and Recovery

**Proposed implementation contract · 23 December 2026**  
**Target** [protocol-robustness/prf-network-dag-learning](https://github.com/protocol-robustness/prf-network-dag-learning) · **Audience** Researchers, archivists, application authors and educators

## 1. The lesson

> Alice publishes a result. Bob reproduces it. Carol questions its scope. Alice goes offline. Can a new researcher still examine the conclusion, including Carol’s objection? Which archivists earned their rewards, and what evidence supports each credit?

A learner should finish with a portable evidence bundle and the ability to answer those questions from a fresh directory. The decisive exercise is to remove the last accessible copy of the objection while leaving the numerical result intact. Show precisely what can still be checked. Restore the same bytes and show what changes.

V2 adds an executable lesson to the existing DAG and checkpoint exercises. It proposes no change to network consensus, canonical PRF schemas or the validity of earlier decisions. All economic values are simulated. A successful local run establishes behaviour under a declared fixture. Independent operation, continuous custody, public availability and live settlement remain outside that claim.

### Decisions for the first implementation

- Anyone with permission to hold the data can mirror it. Only an admitted, funded commitment earns the reference retention reward. The author can publish from an ordinary researcher repository.
- Keep publication, evidence of retrieval, contractual performance, research merit and payment as separate records. A dissenter and a supporter qualify under identical retention rules.
- Start with one small fixture, filesystem storage, loopback HTTP, a deterministic clock and integer credits. Require no cloud account, wallet, blockchain or background service.
- Use the same observation history to compare policies. Change the policy root and evaluation run, leave the observations intact, and label counterfactual results separately.
- Make the smallest useful release work with the default published dependency pin. Gate integrations that require newer upstream APIs independently.

## 2. Boundaries and prerequisites

The [existing example](https://github.com/protocol-robustness/prf-network-dag-learning/blob/main/README.md) validates a network-bound packet and separately demonstrates signed checkpoint observations. The [learning namespace](https://github.com/protocol-robustness/prf-network-dag-learning/blob/main/src/prf/network/dag/learning.clj) already uses PRF canonical hashing and evidence DAG validation. Preserve both paths and their limitations. A checkpoint observation does not demonstrate that referenced bodies were served.

At drafting, [deps.edn](https://github.com/protocol-robustness/prf-network-dag-learning/blob/main/deps.edn) pins framework revision `0c0134c4b34f121c8b2201657270198425f89f28`. The README identifies a newer checkpoint API requirement. Record the actual tested revision in every run. Never silently resolve a sibling checkout or a moving branch.

| Owner | Responsibility |
|---|---|
| PRF framework and relevant upstream packages | Reusable identity, verification, relationship, evidence, challenge, accounting and evaluation functions where available. Own any new canonical contracts. |
| Researcher repository | Authorised export, pinned inputs, research identities, disclosure decision, signed envelope where required, independent execution and comparison. |
| Learning repository | Teaching fixtures, command wrappers, local stores, HTTP framing, scripted faults, walkthroughs, example policies and expected results. |
| Application or sponsor | Chooses the scope, admissible providers, relationships, retention periods, prices, funding, authorities, uncertainty rules and disclosure restrictions. |
| Host | Supplies local paths, ports, storage credentials and process controls. A host override cannot silently change an economic rule. |
| prf-notebooks | Reads saved runs, explains comparisons and links each number to evidence. No substitute observations when a bundle is missing. |

**Dependency check before coding.** Add a short capability inventory with one row per operation in §5. Record owner, revision, entry point, minimal call, observed result and status (verified, missing or untested). Reuse confirmed APIs. A missing production capability permits a clearly labelled teaching fixture under a learning namespace. It blocks the corresponding integrated claim. Never copy a verifier, infer admission from a hash, or represent a simulated ledger as an upstream receipt.

This contract complements *PRF Researcher Repository V1 — Minimum Executable Implementation Contract*, especially its separate inbox, disclosure checks and fresh-process round trip. Preserve the original package and envelope when available. Keep any learning index external to them.

## 3. Reference research and exact graph

Use the protected withdrawal snapshot with requests of 50, 30 and 20 units and 70 distributable units. The simple proportional case allocates 35, 21 and 14. Unmet amounts are 15, 9 and 6. The teaching question concerns this snapshot only. No subsequent refund or balance movement belongs to it.

| ID | Author and artifact | Direct required inputs |
|---|---|---|
| Q | Sponsor’s question and scope | None |
| I | Alice’s exact input snapshot and execution recipe | Q |
| A | Alice’s allocation result | I |
| B | Bob’s fresh comparison against A | A, I |
| C | Carol’s objection with a second example | Q |
| D | David’s conclusion scoped to the original snapshot, with dissent preserved | B, C |

Carol tests whether the displayed proportional rule always produces whole units. With two equal requests of 1 and only 1 available, exact proportional shares are ½ and ½. Integer settlement requires an additional rule. This defeats an overgeneralisation while leaving Alice’s original arithmetic intact. David must state both findings.

Each ID denotes one immutable artifact with its own required component bytes. The primary report counts distinct artifact roots, including D, once each. A missing required component makes its artifact incomplete. Expose component failures separately. Record the expected graph in a pinned, independently available exercise index so missing bodies do not remove themselves from the denominator. Cross-check recovered manifests against the index. If the expected closure cannot be established, report unknown completeness.

**Two checks answer different questions.** Recompute A using the approved local recipe and I, then compare against A under Q. Examining D additionally requires B, C and D. A successful replay of A cannot fill in C. A teaching calculation must be labelled as such. Claim an upstream researcher reproduction only after a separate approved owner execution and comparison.

### Starting placement

| Store | Contents after setup | Purpose |
|---|---|---|
| Alice | Q, I, A | Original publisher |
| Bob, Carol and David | B, C and D respectively | Original publications |
| Archive E | Q, I, A, C | Full copy of the funded set |
| Archive F | Q, I, A, B, C, D | Second copy of the funded set and extra voluntary copies |
| New reader | Empty | No shared cache or implicit access to fixtures |

The sponsor funds **S = {Q, I, A, C}** as one set per provider. Its manifest lists exact roots and component requirements. B and D remain voluntarily hosted. A paid commitment to S does not promise full preservation of D. This deliberate difference makes coverage gaps visible.

## 4. Publication and retrieval contract

### 4.1 Publish from the researcher’s own checkout

1. Choose an existing, disclosure-approved export or the supplied public teaching fixture. Resolve its exact identity and list required dependencies, formats and byte lengths. Never serve a checkout, private inbox or unfiltered working tree.
2. Stage allowlisted bodies into a new store. Verify every declared identity using its owning format. Preserve the original bytes, manifest and existing signature envelope. Reject unexpected files, unsafe paths, symlink escapes, missing required inputs and unapproved types.
3. Atomically expose the verified snapshot under its root. Publishing identical content twice leaves one stored object. A different body under an occupied root is rejected. Changes to evidence create a new root with an explicit predecessor reference when applicable.
4. Announce the provider and locator separately. Hand the reader a trusted root through the exercise index or a separately verified export. A server cannot choose the expected identity for the reader.
5. From a fresh process, discover a permitted locator, fetch into quarantine, verify lengths and identities, then promote the object. Apply any required authentication, disclosure and admission checks separately before research use. Never execute received scripts.
6. Stop the author’s server. Fetch again from the mirror with an empty reader store. Show the selected provider, expected and observed roots, missing inputs and receipt.

**Optional Git exercise.** Publish only the reviewed export directory to a learner-controlled repository or release after explicit publication approval. Pin an immutable commit and path or a release asset with its expected digest. Fetch from a clean directory and reverify. A moving branch, release label or remote URL supplies a location only. Keep the default walkthrough entirely local.

### 4.2 Minimal transport

Support separate filesystem directories and read-only loopback HTTP. Proposed routes are `GET /artifacts/{root}` for a manifest and `GET /objects/{digest}` for exact bytes. Use a local announcement file for discovery. No write API or peer discovery service is required.

Use configured origins, strict root parsing, bounded sizes, timeouts and traversal limits. Disable redirects and custom EDN readers. Reject cycles, conflicting declarations and undeclared external fetches. Return distinct outcomes for absent, denied, timed out, malformed and mismatched bodies. Observe the named provider directly during retention checks. A fallback retrieval helps the reader but cannot earn the failed provider credit.

### 4.3 Records and identity

The following are minimum information requirements. Field spellings are illustrative. Use existing owner contracts wherever available.

| Record | Required information |
|---|---|
| Artifact | Schema, type, subject, exact component identities, typed dependency roots and any owner-required pins. Preserve native root semantics. |
| Announcement | Artifact or set root, provider, permitted locator, start, expiry, announcement identity and withdrawal reference where applicable. |
| Commitment | Programme, funded set, policy and budget roots, provider, slot, effective interval, admission evidence and commitment ID. |
| Probe | Unique challenge ID, run, target provider, expected set, observer, epoch, deadline and fresh request binding. |
| Observation | Probe reference, attempted provider, per-object outcomes, verified roots, observed interval, evidence references and observer binding. |
| Determination | Policy, evaluation cutoff, considered and rejected observations with reasons, applicable disposition, outcome and prior record if revised. |
| Entitlement | Stable economic key, beneficiary, integer units, determination root and funding source. Separate delivery receipt if applicable. |
| Recovery | Missing root, prior failure reference, source and destination, verified body identity, recheck and new announcement. |

Keep provider locations, observation timestamps, rewards and later receipts outside research identity. Use the owning canonicaliser for structured identities and the declared digest over exact component bytes. For teaching-only records, use versioned, domain-separated `prf-learning-*` schemas with golden vectors. Avoid self-references. A repeated observation may be new evidence, but it never creates a second economic slot.

## 5. Researcher command experience

All aliases below are proposed. Existing `-M:run`, `-M:test` and the separately gated `-M:head-demo` retain their current roles. The learning repository owns only the demonstration entry points. The middle column maps intent to candidate shared commands, pending the inventory in §2.

| Teaching entry point | Researcher intent | Visible result |
|---|---|---|
| `-M:artifact-demo` | `artifact create / inspect / publish / announce` | Author export, immutable roots, permitted locators and reader handoff |
| `-M:replication-demo` | `artifact locate / fetch --verify / replicate --dependencies` | Per-provider receipts and successful retrieval after Alice exits |
| `-M:retention-demo` | `artifact retain / availability --recursive` | Ten epochs of observations, classifications and credit entries |
| `-M:recovery-demo` | `artifact recover / verify` | Missing objection, failed and successful recoveries, unchanged D |
| `-M:availability-report` | `artifact availability / inspect` | As-of coverage, economic evidence and gaps by root |
| `-M:verify-bundle` | Offline verification and replay | Reconstructed graph, evidence checks and ledger reconciliation |

Each demo runs independently using a new output directory. Also support the following connected walkthrough. Each stage reads the prior immutable bundle, reconstructs isolated stores in a new directory and emits a successor bundle. Never depend on a running process from a previous stage.

```sh
clojure -M:artifact-demo --out target/v2/01
clojure -M:replication-demo --from target/v2/01 --out target/v2/02
clojure -M:retention-demo --from target/v2/02 --out target/v2/03
clojure -M:recovery-demo --from target/v2/03 --out target/v2/04
clojure -M:availability-report --from target/v2/04 --root D --as-of 11
clojure -M:verify-bundle --from target/v2/04 --offline
```

Resolve D through the pinned index and display its full root. Provide flags for a user-owned export, a policy file and an explicit provider. Refuse overwrites. Exit zero for a correctly demonstrated expected fault, while visibly reporting the fault. Verification of an invalid bundle or a failed expected assertion exits nonzero. A report can succeed while returning incomplete coverage. An explicit `--require-complete` must fail on incomplete or unknown scope.

## 6. Independent replication and observation

**Replication test.** Separate processes use disjoint stores with no links to the author’s storage. Copy verified bytes, stop the author, isolate the source directory, clear the reader cache and re-fetch from each archive. Change a mirror locator and show the same artifact root. Remove one mirror and show that the other still serves the body.

**Independence test.** Record provider identity, disclosed control group, infrastructure group, observer relationships and assessment basis separately. The reference policy accepts E and F as distinct simulated groups and requires an observer outside the provider’s control group. Five endpoints under one controller count as one control group. Unknown relationships remain unknown. Deny the second funded slot if required independence is unestablished. Never infer independence from different keys, hosts or URLs.

The dashboard must show actual local topology separately from simulated eligibility. Two local JVMs demonstrate separate retrieval paths on one machine. They provide no independent-operator attestation. An integrated profile needs the application’s admitted relationship evidence and policy evaluation.

**Observation test.** One scheduled full-set retrieval per provider per epoch is sufficient for the teaching fixture. Bind each probe to its epoch, set, provider and observer. Verify all required bytes in a fresh reader. Do not satisfy probes from the reader’s cache. Record attempts, retries and the precise endpoint used. Fixture IDs can be deterministic. Live nonces and runtime timings belong in preserved raw evidence.

A positive result establishes retrieval by this observer during this observation. It does not establish continuous retention, exclusive possession, independent infrastructure or global availability. A provider proxying another archive can pass a retrieval test. Make this an explicit limitation and discussion exercise.

## 7. Reference incentive policy

The application supplies the following replaceable example in `examples/policies/retention.edn`. Resolve defaults before computing its policy root. Missing mandatory values fail validation. Policy changes affect future commitments only unless an explicitly authorised successor applies.

```clojure
{:schema :prf-learning-retention/v1
 :unit :simulated-credit
 :budget 1000
 :epochs [1 11]
 :slots 2
 :reward-per-slot-per-epoch 50
 :coverage :all-required
 :observation :full-retrieval
 :independence :distinct-admitted-control-groups
 :resolution-grace-epochs 1
 :unresolved-at-deadline :return
 :redistribute? false
 :slashing? false}
```

Intervals are half-open. The funded epochs are 1 through 10. The fixture binds the resolved policy to S, two eligible provider assignments and a single prefunded budget. Reject duplicate assignments, overlapping slot claims or maximum liability above the budget. The assignment identifies the beneficiary at the epoch boundary. Replacements take effect at a future boundary without creating another unit of liability.

### 7.1 Determination and challenge

For every funded slot and epoch reserve exactly 50 credits. Apply the following rules to evidence available at the evaluation cutoff.

| Evidence | Immediate outcome | Economic effect |
|---|---|---|
| Admissible complete retrieval, no unresolved material conflict | Eligible | Earn 50 once |
| Confirmed provider failure under the fixture rule | Ineligible | Return 50 |
| Timeout, observer outage, missing evidence or conflicting admissible outcomes | Undetermined | Hold 50 until resolution or deadline |
| Wrong epoch, wrong set, replay, self-observation or malformed evidence | Reject that evidence | Recompute from remaining evidence. Absence alone remains undetermined. |
| Unfunded replica or observation outside the term | Outside programme | No reservation or reward |

The fixture confirms failure when two eligible observers independently record the same missing required root or the same incorrect bytes from the assigned endpoint within the designated probe window, with no admissible contradictory success. A single timeout never establishes fault. A valid, unopposed full success suffices. Any material contradiction requires examination.

An eligible challenge references the exact observation or pending determination, policy and contested reason. Demonstrate one defective submission, one upheld objection and one rejected objection. A defective submission cannot create a hold. A valid unresolved dispute holds only the affected open slot. A designated fixture reviewer outside the affected parties records the evidence and reason. Ambiguous or conflicting valid dispositions remain undetermined. This is a teaching decision table, with upstream challenge integration separately gated.

Close each epoch after its observation and challenge window. Resolve held slots using evidence about that epoch through the close of the next epoch, including a settlement-only close at 11 for epoch 10. Return unresolved amounts at that deadline with reason `unproven`. Do not label them provider faults. Later recoveries cannot prove earlier performance. Closed entries are immutable. Later findings append to the forensic history without rewriting a final transfer.

### 7.2 Accounting and idempotency

One economic key per **programme, funding tranche, slot and epoch**. Bind provider, commitment, policy and funded set to the authorised assignment for that key. A different probe, evaluation ID, replacement commitment or policy version cannot mint another entitlement for the same capacity. Exact retries return the existing result. Conflicting writes fail with a reference to the original entry.

Use one atomic accounting transition per change. At each cutoff reconcile mutually exclusive balances:

`prefunded = future + held + earned-unpaid + paid + returned`

All terms are non-negative integers. A payment moves earned-unpaid to paid once. Returned amounts are outside the spendable programme balance. A crash between recording eligibility and issuing a receipt must be recoverable by replay of the same key. The default exercise stops at earned-unpaid. A separate simulated payment test exercises duplicate delivery.

### 7.3 Golden run

At epoch 0 replicate the funded set. Alice then disconnects. At epochs 3 and 4 remove C from F and confirm the absence from both eligible observers. E still serves C. Restore F from E before epoch 5 and perform a fresh probe. All other funded probes succeed.

| Epochs | E earned | F earned | Returned | Explanation |
|---|---:|---:|---:|---|
| 1–2 | 100 | 100 | 0 | Both complete |
| 3–4 | 100 | 0 | 100 | F lacks C |
| 5–10 | 300 | 300 | 0 | Both complete again |
| **Total** | **500** | **400** | **100** | **1,000 reconciled** |

At close of epoch 4 the balances are 600 future, 0 held, 300 earned-unpaid, 0 paid and 100 returned. At close of epoch 10 there are 18 earned slots, two failed slots and no outstanding holds. No reward flows to E for F’s failure.

**Uncertainty branch.** Fork the fixture before epoch 3. Replace F’s confirmed failure at epoch 3 with an observer outage. At close 3, expect 700 future, 50 held, 250 earned-unpaid and zero returned. At close 4 with no further evidence for epoch 3 and the usual epoch 4 failure, expect 100 returned, of which 50 is unproven. A second branch supplies timely, admissible epoch 3 success evidence before the deadline. Expect 950 earned and 50 returned at the end. The observer outage branches must not alter the golden run.

## 8. Recovery and examination over time

After the funded term, disconnect Carol and remove C from both serving archives at epoch 11. Leave a separately sealed, authorised backup offline. The reader, provider processes and probes cannot consult the setup fixtures, evidence bundles or backup as implicit fallback sources. Count only declared serving origins. Retained evidence may itself contain recoverable bytes, so the correct claim is loss of access within the declared scope.

| Cutoff | Verified members of D’s closure | Serving funded archives with C | A replay | D fully examinable |
|---|---:|---:|---|---|
| 2 | 6/6 | 2 | Pass | Yes |
| 3 | 6/6 | 1 | Pass | Yes |
| 5 | 6/6 | 2 | Pass | Yes |
| 11 | 5/6 | 0 | Pass | No |
| 12 | 6/6 | 1 | Pass | Yes |

At each cutoff run separate whole-graph probes for the report. A successful probe of S alone cannot establish availability of B or D. The archive count identifies the originally funded providers, including after expiry. Direct publisher copies are reported separately.

1. At 11, explain the missing path D → C and list every failed attempt. D itself is still retrievable. Preserve its original result, dissent edge and historical observations.
2. Try a revised objection under C’s old root. Quarantine it and leave coverage at 5/6. A legitimate revision would receive a new identity.
3. Explicitly authorise recovery from the sealed backup. Verify C against its prior trusted root, restore E, issue a new announcement and retrieve into an empty reader at 12.
4. Confirm identical roots for all six artifacts and the same historical ledger. Recovery earns zero under the expired commitment. A separate recovery bounty requires independent funding, eligibility and duplicate prevention.

If no authorised copy can be found, preserve the unresolved gap. Neither a digest nor a descendant can regenerate missing evidence.

## 9. Reporting, comparison and forensics

Emit both concise text and EDN. Each report names its target, expected closure, provider scope, policy root, observation cutoffs, freshness limit and exclusions. List distinct expected, verified, incomplete, denied, unknown and stale roots. A stale success remains historical evidence. It cannot satisfy a current probe. Distinguish missing bodies from invalid identities and access restrictions.

The walkthrough must answer three questions directly.

- **What can I examine?** Show direct and recursive coverage, dissent coverage, fresh replay status, missing paths and the conclusions affected by each missing root.
- **Who supplied it?** Show observed providers, last successful retrieval, replication by declared group, unknown relationships, recovery time and the difference between reader success and each provider’s performance.
- **Who earned what?** Show commitment, observation, determination, slot, amount, unused budget and reason. Allow traversal from a number to its supporting raw evidence and back.

**Required counterfactual.** Re-evaluate the golden observations with a second teaching policy that pays 20 for Q, 10 for I, 10 for A and 10 for C per provider per epoch. Use the same total cap, same assignments and no redistribution. F earns 40 in each deficient epoch. E earns 500, F earns 480 and 20 returns. The two policies differ by 80 credits despite identical observed availability. Neither comparison generates a second payment. Ask which policy better serves a sponsor who requires the entire set.

Optional comparisons include scarcity, preservation of dissent, independent infrastructure, dependency coverage and recovery. Count unique admitted dependencies and cap any impact-based reward. Exercise fabricated references, duplicate identities and self-induced outages before proposing payment for those measures.

### Portable evidence bundle

Each run writes a new directory containing a versioned manifest, pinned graph and policy, approved research export or explicit missing references, placement and fault timeline, raw probes, observations, rejected evidence, determinations, ledger, recovery history, report and runtime provenance. Record source revisions, dirty-state indicator, test identity scope, actual topology and simulated assumptions. Exclude credentials, undisclosed material and private keys.

Pin or hand off the bundle root separately. Verify all bound records before replay. Run offline in a fresh process after removing both author and reader directories. Reconstruct as-of reports from recorded observations, never by scanning whatever files happen to exist now. Compare deterministic graph, outcomes and balances separately from run-specific ports, timestamps, nonces and signatures. Retain raw evidence unchanged. Offline replay establishes consistency with recorded observations, not the truth of a physical network event.

The optional Clerk walkthrough in [prf-notebooks](https://github.com/protocol-robustness/prf-notebooks) reads two bundles or two policy evaluations, lets the reader select a cutoff, and shows missing dependencies and the corresponding ledger entries. Every visual has a plain-text equivalent. Missing evidence produces a visible gap, never a fixture substitution.

## 10. Delivery sequence and acceptance

Keep changes small. Put the learner journey in the README, the fixture under `examples/research/`, application defaults under `examples/policies/` and fault timelines under `examples/scenarios/`. Use the existing `src/prf/network/dag/` and matching test tree. Keep generated stores and evidence under ignored `target/` directories.

| Increment | Deliverable | Exit condition |
|---|---|---|
| DAG-01 | Owner inventory, public fixture, index, publication and clean reader | Tests 01–04 pass with default pin |
| DAG-02 | Mirroring, loopback retrieval and recursive report | Tests 05–08 pass after source isolation |
| DAG-03 | Funded commitments, simulated observations and balances | Tests 09–13 pass. First incentive lesson usable |
| DAG-04 | Failure, recovery, challenge branches and comparison | Tests 14–18 pass |
| DAG-05 | Offline verification, documentation and reproducible clean run | Tests 19–21 pass. V2 teaching release complete |
| DAG-06 | Separate integration follow-up | Researcher export round trip, upstream admissions and notebook verified individually against identified revisions |

### Acceptance matrix

| ID | Exercise | Required assertion |
|---|---|---|
| 01 | Recreate and republish identical content | Same owner identity, one stored object, no duplicate contribution |
| 02 | Relocate a mirror, then edit evidence | Locator change leaves root unchanged. Evidence edit changes root. |
| 03 | Fetch corrupted, oversized or path-escaping content | No promotion, no arbitrary reads, specific rejection preserved |
| 04 | Import with missing disclosure or wrong required signer | Deny admission even when bytes match. Label fixture-only checks. |
| 05 | Stop Alice and remove author access | Fresh reader obtains verified A from E and F separately |
| 06 | Give five endpoints a common controller | One simulated group. Unknown control cannot qualify a second slot. |
| 07 | Remove a shared input and introduce a cycle in separate runs | Count I once, report impacted descendants, reject cyclic graph |
| 08 | Remove C from F only | Reader succeeds via E. F receives no credit for E’s response. |
| 09 | Execute the golden run twice | 500 + 400 + 100, same deterministic projection, no duplicate payment |
| 10 | Replay probes, self-observe or change set or epoch | Reject invalid evidence without disturbing valid observations |
| 11 | Omit observer, then resolve or expire | Both branches match §7.3 including reason codes |
| 12 | Overbook budget or assign a slot twice | Reject before commitment without balance changes |
| 13 | Retry after simulated interruption and duplicate delivery | One economic key, one payment, conservation at every cutoff |
| 14 | Submit a defective challenge and a valid disputed observation | Defect has no effect. Only the disputed open slot can be held. |
| 15 | Uphold, reject or conflict on a timely challenge in separate runs | Apply valid disposition once. Conflict remains held until resolved or expired. |
| 16 | Lose C from all serving sources | 5/6, original arithmetic passes, D incomplete, no erasure of dissent |
| 17 | Recover wrong then correct bytes after term | Wrong copy quarantined, correct copy restores 6/6, no extra credits |
| 18 | Re-evaluate identical observations by component | 980 earned, 20 returned, no additional transfer |
| 19 | Replay from bundle alone and mutate one bound observation | Clean replay matches. Mutation fails against trusted bundle root. |
| 20 | Query 11 again after 12 and remove the expected index in a negative control | Historical 5/6 persists. Missing closure yields unknown, never 100%. |
| 21 | Fresh checkout, documented prerequisites and default commands | Existing packet tests still pass. No implicit local override, external service or live funds. |

**Release evidence.** Preserve the tested revision, command transcript, output roots, observed test counts, negative controls and unresolved upstream gaps. Distinguish a passing teaching run from a verified researcher integration. A production claim requires its own separate qualification.

## 11. Educator’s closing questions

1. Why did F lose credit when the reader could still obtain every artifact?
2. What exactly did Bob reproduce while Carol’s objection was missing?
3. What did the sponsor purchase for the extra 80 credits under component pricing?
4. Which evidence would distinguish two independent archives from two endpoints operated by one party?
5. What could a sponsor change if the entire conclusion must remain examinable after epoch 10?

A successful learner can answer each question by pointing to a specific root, observation, policy rule or ledger entry in the saved run.
