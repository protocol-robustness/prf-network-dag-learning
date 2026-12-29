# ESAP production integration boundary

Date: 2026-12-29. Applies to: `docs/specs/ESAP_APPLICATION_V1.md` (`esap-app/1.0.0`) and the reference `docs/specs/ESAP-1.0.0.md`.
Host: `prf-network-dag-learning` at `c7d25239a99d697d03ad6d0bfb314a00cc317751`; framework pin `aa46e0297779a37526bb2be69753677cc94ba9c7`.

This document states what must exist before real value is at risk. It is not a readiness claim. At present ESAP is a teaching and research artifact: all credits are simulated, observers are assumed, responses are unauthenticated, and no custody or payment adapter exists. Nothing here establishes production assurance.

## 1. Prerequisites before value is at risk

| Prerequisite | Why it is needed | What exists now | Minimum evidence to proceed | Status |
|---|---|---|---|---|
| Authenticated fresh responses | An unsigned response can be replayed or forged, so it cannot establish retrieval | `transport/http-get` sends `X-Prf-Nonce`; the response is not checked against it or signed (inventory E-13) | Provider-signed response bound to the nonce and a time, verified by the observer, with a replay test | Missing |
| Independent control assessment | Corroboration counts distinct control groups. Group labels are assumptions | Group labels in the scenario; `assess-independence` groups endpoints by their disclosed controller label, treats an undisclosed label as unknown, and does not verify the labels | Written assessment of controllers, infrastructure, operators and funding for each provider and observer, refreshed on change | Missing |
| Reliable clock | Deadlines (ticks 5, 6, 7, 8, 9) and expiry must be decided by a common source | Integer ticks in the simulation | Agreed time source with stated tolerance; deadlines expressed as UTC instants; a rule for clock disagreement | Missing |
| Bounded appeals | An unbounded challenge process can hold settlement indefinitely | Teaching challenge decision table in `retention/vet-challenges`; upstream challenge integration is not applicable at the pin (inventory row 13) | Fixed appeal window, maximum number of appeals, and an admitted final authority; a late ruling cannot reopen settlement | Missing |
| Durable evidence beyond the dispute period | Evidence disappearing after payout removes the ability to examine a failure | Local bundle files under `target/`; not retained elsewhere | Evidence retained for at least the dispute period plus the settlement grace, in a store independent of the evaluated providers (§2) | Missing |
| Funded repair | A credible gap requires a source of repair funds that does not depend on adjudication | Simulated repair line (`repair-reserve`) | Pre-funded repair reserve per programme; repair spend recorded; repair not gated on adjudication | Missing |
| Rehearsed exit | Provider exit or sponsor exit must not strand the bytes | Nothing rehearsed | Documented exit runbook; a rehearsal with an offline publisher and a fresh reader; measured recovery time | Missing |
| Audited custody | Bonded principal must be held and disbursed under control that can be audited | Appeal-bond kernel models posting and disposition (inventory E-24 to E-25); no custody | Custody adapter with verifiable receipts (E-27), independent audit, and reconciliation of adapter balances to kernel balances | Missing |

Nothing in the table is satisfied by a passing simulation. A simulated pass shows that the rules are self-consistent under fixed inputs.

## 2. Evidence-bundle self-availability

An evidence bundle is the record that shows what was observed, decided and paid. The bundle is itself an artifact. It can be lost, so it needs retention. The naive answer, retaining the bundle with its own bundle, does not terminate.

Rules for ESAP:

1. The bundle is not retained recursively. Retention is required for the bundle's root, which is named in a separately held record.
2. The root and its verifier are exported to at least one channel that the evaluated providers do not control. An example is a publisher copy outside the provider set, with the root recorded out of band.
3. A separately recoverable copy of the manifest, the policy files and the verifier is kept, so that a failed provider cannot also remove the evidence needed to examine its failure (ESAP-1.0.0 §5).
4. A fresh reader can recover the bundle from the independent copy and re-run offline verification against the recorded root.

Remaining dependency: an independent export channel and a trusted root delivered out of band. Neither exists in this repository. The `availability-report` on the existing teaching bundle returns coverage `0/6` at the first stage (inventory E-17); the bundle is therefore not self-availability evidence at any stage.

## 3. Generalisation

The same boundary applies to other subjects. The application supplies bytes or a manifest, readers, coverage, clock, providers, evidence rules and consequences (ESAP-1.0.0 §5). The host supplies identity, store, verification and bond primitives.

| Subject | What is committed | What must be separately evidenced | Notes |
|---|---|---|---|
| PRF research artifacts | Exact bodies, manifests and dependency closure of a research claim | Each scope (for example, an objection C separately from a conclusion D) needs its own coverage record | A retrieval of one scope says nothing about another (ESAP-1.0.0 §1) |
| Protocol assurance evidence | Exact evidence bundle, verifier revision and inputs | Verifier reproducibility on the recorded inputs; independence of the assessor | Verifier output is evidence of consistency, not of the protocol's correctness |
| Encrypted handwritten signatures | Ciphertext digest and length; access-policy reference | See the separation table below | Ciphertext is not the signature; access is not consent |
| Dispute evidence | Exact request and response records, observer, group, nonce, times, challenge history, authority decision | Admission decision and its authority | Adverse observation alone is not misconduct (ESAP application §6) |
| Software releases | Source, lockfile and binary, each committed by digest | Each component verified separately; the lockfile pins the dependency set | Binary availability does not establish source availability |
| Archival | Exact bytes and version chain | Format readability and key availability over the archive period | Format obsolescence is an input to the retention decision |

### Encrypted handwritten signatures: what each property establishes

| Property | Question | Evidence source | Not established by |
|---|---|---|---|
| Ciphertext availability | Can the exact ciphertext bytes be retrieved? | Digest-verified retrieval | Decryptability, access authority, authenticity |
| Decryptability | Can the ciphertext be decrypted now? | Key availability test with an authorised key | Consent, or that the plaintext is a genuine signature |
| Access authority | Who is authorised to obtain the key or plaintext, and under which policy version? | Access-policy record and its admission | Authenticity of the signature |
| Authenticity | Is the signature genuine for the named signer? | Signature verification under an admitted signer key, and provenance of the signing event | Any of the three above |

A successful ciphertext read establishes only the first row. Access-policy changes must not change the ciphertext identity silently. A new ciphertext requires a linked version and an overlap period (§4).

## 4. Seven-year retention worked example

Scenario: sponsor requests that a specific revision of an exact ciphertext archive remain retrievable for seven years. All times are UTC. Intervals are half-open: a window starts at its instant and ends before the next. Providers are named by role (P-A, P-B, P-C). Amounts are not specified. This example is illustrative and is not a commitment.

Definitions used:

- **Requested-through:** the end the sponsor asks for. Fixed at 2034-01-01T00:00:00Z.
- **Funded-through:** the end covered by paid, prefunded service. Changes only by funding events.
- A **liability** exists for each slot and epoch inside funded-through. Coverage beyond funded-through is unfunded and must be reported as such.

| Instant (UTC) | Event | Requested-through | Funded-through | Provider set | Required record |
|---|---|---|---|---|---|
| 2027-01-01T00:00:00Z | Service starts; programme accepted with the exact root of ciphertext revision R1; policy `esap-p1.edn`; access-policy reference AP-1 | 2034-01-01T00:00:00Z | 2029-01-01T00:00:00Z (24 months) | P-A primary, P-B replica | Programme root; acceptance record; manifest and policy copies to the independent store (§2) |
| 2027-01-01 to 2029-01-01, every window | Routine probes; one complete response per window earns the fee; missing responses hold, not penalise | 2034-01-01 | 2029-01-01 | P-A, P-B | Determinations per slot and epoch; fee ledger |
| 2028-10-03T00:00:00Z | Renewal decision window opens (90 days before funded-through) | 2034-01-01 | 2029-01-01 | P-A, P-B | Renewal request, with scope and amount |
| 2028-12-18T00:00:00Z | Funding renewal executed; funded-through extended | 2034-01-01 | 2032-01-01 | P-A, P-B | Funding record; new programme amendment if terms change |
| 2030-03-01T00:00:00Z | P-A gives notice of exit, effective 2030-09-01T00:00:00Z. Notice is not a breach | 2034-01-01 | 2032-01-01 | P-A (notice), P-B | Notice record; no determination is made from notice alone |
| 2030-04-01T00:00:00Z | P-C onboarded as replacement; independence assessment for P-C completed before assignment | 2034-01-01 | 2032-01-01 | P-A, P-B, P-C (staging) | Independence assessment for P-C; reassignment record scheduled for a future boundary |
| 2030-05-01T00:00:00Z | First full verified retrieval from P-C, matching R1's root | 2034-01-01 | 2032-01-01 | P-B, P-C | Fresh-reader receipt for P-C |
| 2030-09-01T00:00:00Z | Reassignment takes effect at the boundary. P-A copy retired only after P-B and P-C each hold a verified copy | 2034-01-01 | 2032-01-01 | P-B, P-C | Overlap record showing two independent verified copies before retirement |
| 2031-02-01T00:00:00Z | Storage migration of P-B's copy from storage generation 1 to 2; root and length unchanged | 2034-01-01 | 2032-01-01 | P-B, P-C | Migration record with pre and post digests; retrieval from generation 2 matches root |
| 2031-02-15T00:00:00Z | Post-migration full retrieval; generation 1 copy kept until 2031-03-15T00:00:00Z | 2034-01-01 | 2032-01-01 | P-B, P-C | Retrieval receipt; retirement record dated 2031-03-15 |
| 2031-09-01T00:00:00Z | Access-policy change AP-1 to AP-2 (reader group changed). Ciphertext R1 unchanged; access record is a new linked record | 2034-01-01 | 2032-01-01 | P-B, P-C | Access-policy records AP-1 and AP-2 with dates; no change to R1's digest |
| 2031-10-03T00:00:00Z | Renewal decision window opens for funded-through 2032-01-01 | 2034-01-01 | 2032-01-01 | P-B, P-C | Renewal request |
| 2031-12-01T00:00:00Z | Funding renewal executed; funded-through extended to the requested end | 2034-01-01 | 2034-01-01 | P-B, P-C | Funding record covering the full requested period |
| 2032-06-01T00:00:00Z | Key custodian rotation for the decryption key (if encryption is in scope of the subject) | 2034-01-01 | 2034-01-01 | P-B, P-C | Custodian rotation record |
| 2032-06-15T00:00:00Z | Authorised key recovery drill from two custodians, separately from the retrieval test | 2034-01-01 | 2034-01-01 | P-B, P-C | Key-recovery drill result, kept apart from retrieval results |
| 2032-07-01T00:00:00Z | Version preservation: a correction is proposed as R2 with predecessor R1. R1 remains retained and retrievable. Programme names R1 until an agreed amendment | 2034-01-01 | 2034-01-01 | P-B, P-C | R2 proposal with predecessor digest; overlap; no moving latest alias |
| 2033-06-01T00:00:00Z | Independent recovery drill: offline copy of manifest, policy and verifier; P-B treated as absent; fresh reader recovers R1 from P-C; root matches | 2034-01-01 | 2034-01-01 | P-C (and drill reader) | Drill record; offline verification result; recovery latency |
| 2033-10-01T00:00:00Z | Exit rehearsal for sponsor and providers; run-book reviewed | 2034-01-01 | 2034-01-01 | P-B, P-C | Rehearsal record |
| 2034-01-01T00:00:00Z | Requested-through reached. Last window closes | 2034-01-01 | 2034-01-01 | P-B, P-C | Final determinations for the last window |
| 2034-01-15T00:00:00Z | Settlement grace of 14 days ends (application-defined). Final disposition written once per liability | 2034-01-01 | 2034-01-01 | none | Single final disposition per liability key; actual receipts recorded separately |

Variant: no funding renewal at 2031-12-01. Funded-through stays 2032-01-01. From 2032-01-01 the requested scope is unfunded. The report must show coverage at requested-through as unfunded and must not show repair funded beyond that instant.

Variant: P-B fails in 2031-05. Coverage stays at the surviving copies. Repair is sourced from P-C under the pre-funded repair line, followed by a fresh retrieval. The earlier successful windows remain earned, and the failure does not change them.

## 5. Candidate upstream extractions

Extract only after a second application consumes the same interface. Until then each item stays in the application or the learning repository.

| Candidate | Today | Proposed owner | Proposed interface | Extraction criterion |
|---|---|---|---|---|
| Artifact manifest and domain-separated root | `prf.network.dag.v2.artifact` over `domain-hash` | PRF framework (canonical) | `artifact-root manifest`, `validate-manifest` | A second application uses the same manifest schema and root domain |
| Byte store with verify-then-promote | `artifact/publish!`, `transport/fetch-artifact!` | PRF framework (publish) | `put-object!`, `publish!`, `fetch-verified!` returning an outcome keyword | A second application needs exact-byte components with the same receipt outcomes |
| Offline evidence bundle and verifier | `bundle`, `verify` | Shared evidence module (candidate; the framework's `evidence/attestation_bundle` is a comparable prior art and should be assessed first) | `read-bundle dir {:expect-root}`, `verify-bundle` | A second application verifies a bundle with a trusted root and produces the same check report |
| Determination vocabulary and closed determination | `retention/determine` | PRF research application layer | Closed determination map from observations, policy and cutoff | A second application adopts the same closed vocabulary without changing the outcome of any existing input |
| Observation vetting with control groups | `retention/vet-observations`, `assess-independence` | PRF research application layer | Vetted observation records keyed by provider, observer, group and epoch | A second application shows the same corroboration rule with different groups |
| Appeal-bond kernel | `resolver-sim.economics.appeal-bond` (upstream already) | PRF framework | `build-policy`, `post`, `disposition`, `conservation-errors` | Not extracted. ESAP consumes it. A timeout or receipt extension is proposed only if a second application needs it |
| Programme and liability key | `retention/make-programme`, `economic-key` | Application layer, shared only after the second consumer | `(programme-id, tranche, slot, epoch)` key and programme root | As for the determination vocabulary |

## 5a. Reuse review and future reuse

Review of `esap-bundle` against `bundle`, `verify`, `esap` and the stages, done
after the reviewer decisions. Duplicated logic was removed where a small change
was safe.

| Finding | Action |
|---|---|
| The admission, determination and disposition pipeline ran in both the fixture `judge` and the bundle `replay`. | Extracted into `esap/adjudicate`. Both call it, so the replay cannot drift from the judgement path. |
| The sponsor and collateral sums over the baseline were written out twice. | Extracted as `funded-of` and `posted-of`. |
| A private `vec6` duplicated the fixture's amount vector. | Now the fixture's `vec6`. |
| A small `check` helper is defined in both `verify` and `esap-bundle`. | Left. It is three lines and the two namespaces should not share a helper for it. |
| `verify-bundle` reads the manifest to dispatch, and `esap-bundle/verify` reads it again. | Left. Passing the read bundle would change the verifier signature for a single extra read. |
| The stage's comparison totals and the `esap` totals fold amounts the same way. | Left. The shapes differ (per-judgement amounts against per-policy totals) and the private `esap/totals` is not exported. |
| Packaging goes through `bundle/write-bundle!` and `bundle/read-bundle`. | Already shared. No change. |

Future reuse, without proposing a new framework. A second application could reuse
the following as they stand, if it adopts the same bundle schema or the same
interfaces: the bundle writer, reader and root (`bundle`); the artifact store,
publication outcomes and transport fetch (`artifact`, `transport`); the canonical
domain roots (`util/domain-root`); the policy resolver pattern, which fills
defaults before hashing so that every committed term is in the root; and the
pure `adjudicate` path. Not reusable yet: the research fixtures, the P0 to P3 and
alt-failure vocabulary, the behaviour table, and the recovery choreography. The
extraction criterion in section 5 still applies. A second consumer must exist
before anything moves upstream.

## 6. Non-goals

This version does not implement, and no document or test should describe it as implemented:

- encryption, key generation, key custody or key recovery;
- storage services, replication infrastructure or a retention daemon;
- blockchain, smart contracts, tokens or any settlement chain;
- custody of bonded assets or a payment adapter;
- identity verification, legal determination or regulatory status;
- an independent CLI for ESAP outside this repository.

The bond kernel in the pinned framework is used as a model of posting and disposition. Its use does not imply custody.
