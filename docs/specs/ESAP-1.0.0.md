# Economically Secured Artifact Persistence
## Reference application 1.0.0 · 29 December 2026 · Research preview

**Offer a bounded service.** A sponsor specifies the exact bytes that a future reader must be able to obtain, from whom, over which interval and under what evidence rules. Providers earn fees for demonstrated retrieval. A separate bond can finance repair after an attributable breach. A successful observation establishes service at that observation. Neither a reward nor a penalty establishes uninterrupted custody.

**First decision.** Extend the existing DAG learning exercise with one application-owned policy and one pure function projecting a closed determination into a proposed bond disposition. Keep the current fee-only run as a control. Leave PRF core, Sew, storage services and Solidity unchanged for the experiment. Introduce a common package only after a second application consumes the same interface.

### 1. Start with the piece most likely to disappear

Alice publishes a proportional allocation. Bob checks it. Carol shows why that result cannot be generalised to integer payments. Two equal requests for one unit give exact shares of ½ each. David preserves that objection in a scoped conclusion. An archive can serve the headline result while losing the evidence that limits it.

This release carries the actual [research fixture source](https://github.com/protocol-robustness/prf-network-dag-learning/blob/c7d25239a99d697d03ad6d0bfb314a00cc317751/src/prf/network/dag/v2/fixture.clj) as fixture.clj, Git blob a11ccc0d6001c474fd10d3c5192594383c9c8d73. C-1.json is a portable rendering of its objection C. C-2.json is an illustrative successor adding a rounding note. Both arithmetic claims are checked. The JSON bodies have their own identities. Neither is a canonical PRF envelope, a signed publication by Carol or a qualified researcher receipt.

| Reader’s question | Minimum scope in the pinned exercise |
|---|---|
| Can I recover the exact objection? | C body at the funded version. This is the offline example. |
| Can I examine its original scope? | C and question Q, including manifests |
| Can I replay Alice’s calculation? | Q, input and recipe I, allocation A and a runnable pinned environment |
| Can I examine David’s conclusion including dissent? | Closure of D including B, A, I, C and Q. The learning programme funds Q, I, A and C. B and D need separate coverage. |

Publish these scopes independently. A successful C retrieval says nothing about B. If C disappears, preserve earlier successful observations, report the current gap, retrieve from another provider and recheck the same root. A later recovery cannot change an earlier fee or breach. A reader with a local copy can still examine it during an outage.

### 2. Version the promise separately from the bytes

| Identity | Binding and change rule |
|---|---|
| Logical series | Publisher namespace and stable ID. Use an authorised publication record for lineage. Parallel successors may coexist. |
| Revision | Exact byte digest, length, format, version and predecessor. The portable example hashes the file including its final LF. The native adapter must verify the PRF manifest and bodies under their original domains. |
| Coverage | Freeze the root and explicit members or resolved dependency closure at acceptance. Preserve the index, traversal policy and exclusions. Reject missing required dependencies and cycles. No moving latest alias. |
| Programme | Freeze scope, resolved policy, clock, assignments, authorities, funding and fallback. Changes require a new agreed programme. Renewal may cover old and new versions simultaneously. |
| Liability | Reuse programme ID, tranche, slot and epoch. Bind one bond ID to that key and its terms. A slot reassignment takes effect only at a future boundary. Never key payment by challenge count. |
| Evidence | Keep exact request, response or failure record, observer, group, provider, target, nonce, times, challenge history, authority decision, verifier revision and cutoff. Link consumed evidence and excluded inputs with reasons. |
| Release | Pin source, rules and vectors together. A fix that changes outcomes gets a new policy identity. Keep the prior verifier and results available. |

For this fixed example only, programme ID is SHA-256 of the parsed policy serialised as sorted compact ASCII JSON. Its profile selects the fixed rules below. Evidence uses the same encoding over sorted observer group, receipt tick and response digest tuples, with the liability key bound separately in the decision. The release manifest hashes exact file bytes. These local conventions have no upstream authority.

### 3. Worked two-epoch comparison

Two slots E and F have distinct assumed controllers. Each has two service windows. Reserve 50 fee credits and 100 independently funded provider credits per slot-window before opening. The sponsor funds 200 and providers separately post 400. Amounts are illustrative. X and Y are assumed distinct observer groups outside both providers. Times are relative ticks within each window.

1. By tick 5 collect full responses. One complete response without contradiction earns eligibility. Two distinct groups returning wrong bytes corroborate failure for this single body. Contradictions, timeouts or a single adverse report leave uncertainty.
2. Allow objections through tick 6. At tick 7 close clear fee outcomes. A disputed observation must first pass the existing challenge process. Hold unresolved fees until tick 9, then return them to the sponsor.
3. Return principal on clear success. For corroborated wrong bytes require an independently admitted, final, attributable finding over this key and evidence at tick 7 or 8 before assigning principal to repair. Otherwise release principal to its refund beneficiary at tick 9. A late ruling cannot reopen settlement. The Python example supplies synthetic finality and group assertions. It exercises no real dispute procedure.
4. Record a single final disposition per liability, with exact recipient amounts. Treat identical retries as reads, reject conflicting final writes, and record actual withdrawals separately. The example computes proposed balances only.

| Event | Earned | Returned fee | Released bond | Repair |
|---|---:|---:|---:|---:|
| E serves C1 twice | 100 | 0 | 200 | 0 |
| F serves C2 for C1 in epoch 1, adverse finding admitted | 0 | 50 | 0 | 100 |
| F serves C1 in epoch 2 | 50 | 0 | 100 | 0 |
| Total | 150 | 50 | 300 | 100 |

Without the adverse ruling, fees are identical and all 400 principal returns. Under a fee-only agreement, the same service earns 150 with 50 returned and zero principal posted. A different policy could penalise chronic absence, but this version lets a silent provider escape a principal penalty. Measure that incentive before adopting the policy. A provider that can save more by withholding than it expects to lose in fees, future business and enforceable penalties may rationally withhold. Test common outages, colluding observers, shared backends and replacement costs against the fee-only control.

**Repair procedure.** On a credible gap immediately source the old bytes from a surviving copy, verify, replicate to a replacement, and require a fresh independent retrieval. Do not wait for adjudication. Pre-fund emergency repair separately. Record recovered scope, latency, uncovered windows and repair spend. If all copies vanish, record loss. A reserve cannot reconstruct missing information.

### 4. Minimum native implementation

Reviewed [DAG learning revision c7d2523](https://github.com/protocol-robustness/prf-network-dag-learning/tree/c7d25239a99d697d03ad6d0bfb314a00cc317751) pins framework aa46e0297779a37526bb2be69753677cc94ba9c7. The [inventory](https://github.com/protocol-robustness/prf-network-dag-learning/blob/c7d25239a99d697d03ad6d0bfb314a00cc317751/docs/CAPABILITY_INVENTORY.md) distinguishes local teaching functions from upstream contracts. This is a source review. The native walkthrough was not executed for this release.

| Existing asset | Reuse or delta |
|---|---|
| v2.fixture/build-research, build-index and closure | Select C by its native root and commit scope. Add one successor fixture and one wrong-version reply. |
| v2.artifact, transport, simulate, bundle and verify | Reuse body checks, fresh readers, recording and offline replay. Keep teaching identifiers local. |
| [v2.retention](https://github.com/protocol-robustness/prf-network-dag-learning/blob/c7d25239a99d697d03ad6d0bfb314a00cc317751/src/prf/network/dag/v2/retention.clj) | Reuse determine, economic-key and ledger-at. resolve-policy explicitly rejects slashing. Preserve that guard. Use separate terms pointing to the unchanged fee programme. |
| New application function | Given verified programme and key, closed fee evidence, terms, admitted ruling and cutoff, emit hold, refund or repair with amounts and supporting roots. Reject mismatched scope, stale decisions, reversed evidence and duplicate liability. |
| v2.report and notebook | Show fee and bond columns separately. Trace both to evidence. Distinguish observed, challenged, determined, entitled and paid. |
| Conditional Bonds V1 | Future custody adapter only. Bind principal, asset, authority, terms, refund beneficiary and timeout. Verify exact disposition and payment receipts. Keep sponsor-funded rewards outside principal. |

For the first native PR add a policy fixture, a projection function and table-driven tests in the learning repository. No daemon, new registry, general-purpose staking module, storage protocol, token or independent CLI is needed. Keep the offline Python vectors as acceptance examples and retire duplicate logic when native parity is established.

Run the pinned repository's artifact-demo, replication-demo, retention-demo, recovery-demo and verify-bundle aliases as documented in its README. Preserve the documented 500 / 400 / 100 fee baseline. Add the version swap in a separate run. Require identical fee outputs with the bond projection on and off for the same observations. Test a challenged and overturned failure, replay across programmes, exact expiry, double finalisation and recovery with a fresh reader. Verify the saved bundle against an independently retained root.

### 5. Beyond research

For a generic subject the application supplies immutable bytes or a manifest, permitted readers, coverage, clock, provider assignments, evidence rules and consequences. A build archive can require source, lockfile and binary. An encrypted signature archive can commit only to ciphertext and an access-policy reference. Test authorised key recovery separately. A successful ciphertext read gives no evidence of decryptability, consent or signature authenticity.

For a seven-year service, pin explicit UTC start and end instants, pre-agree renewal and migration rules, and report funded-through separately from requested-through. Check provider overlap before retiring copies. Test recovery with an offline publisher and rotate access without silently changing the funded ciphertext identity. A new ciphertext needs a linked version and overlap. Avoid public disclosure of private bodies or identifying metadata.

Before value is at risk require authenticated fresh responses, independent control assessment, a reliable clock, bounded appeals, durable evidence beyond the dispute period, funded repair, rehearsed exit and audited custody. A relay can proxy a single surviving store. Full retrieval alone cannot establish independent replicas. An unavailable observer cannot establish provider fault. Keep a separately recoverable copy of the manifest, policies and verifier so the failed provider cannot also remove the evidence needed to examine its failure.

### 6. Offline verification

Check the ZIP digest against the release message before extraction. Inside the extracted directory run python3 verify.py followed by a space and the external manifest digest in that message. Python 3.9+ standard library suffices. Output vectors are ordered as earned fee, returned fee, held fee, released principal, repair principal, held principal. Only E1, F1, E2 and F2-recovered contribute to the baseline. Other rows are alternate histories or earlier cutoffs.

The verifier checks file integrity, lineage, arithmetic, evidence binding and conservation under fixed synthetic inputs. The external digest detects changes relative to the published copy. It provides no publisher signature, trusted timestamp, proof of live storage or payment. Changing policy.json alone does not implement a new policy.
