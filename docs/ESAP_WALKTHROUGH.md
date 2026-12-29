# ESAP walkthrough (researcher)

This walkthrough runs the ESAP stage from the repository and shows the output it
actually produced. Every amount is a simulated credit. The run is a teaching
fixture: it establishes integrity and reproducible execution of a saved bundle,
and nothing else (see the last section).

## Setup

```sh
cd prf-network-dag-learning
clojure -M:test                 # optional: 99 tests, 1135 assertions, 0 failures
```

The ESAP sources are not yet committed, so this run used the working tree rather
than a fresh clone. A fresh clone will need these files committed first; that clone was not tested. The
untracked ESAP sources are `src/prf/network/dag/v2/esap*.clj`, the
`test/prf/network/dag/v2/esap*_test.clj` files, `examples/policies/esap-*.edn` and the
ESAP docs. Output goes to `/tmp/esap-out`, outside the repository, and the run
refuses to overwrite an existing directory.

## Run the stage

```sh
rm -rf /tmp/esap-out
clojure -M:esap-demo --out /tmp/esap-out
```

Exit status 0 means every declared expectation was met. The stage prints its
walkthrough and the bundle root. Output from this run (the root is the value
used in every later step):

```text
ESAP stage (teaching fixture; simulated credits)
1. Publish C1 and C2 (lineage shown)
   C1 v1 root sha256:558a7aedd0fb9cccc0ab6c1a23f1a81e129467cbba32ec88f95c1e6479165d75
   C1 digest sha256:1ea2dfa7aaf2cad51987677705c5da4bdd9bc61a990f38728f0751ab93f2aec7, 204 bytes
   C2 v2 root sha256:cf29097b1c9b713ee6a0a33fef10122899e0983144df4e6b0e101e6284f735a3
   C2 previous-root sha256:558a7aedd0fb9cccc0ab6c1a23f1a81e129467cbba32ec88f95c1e6479165d75 (C1 root)
   lineage of C2 against C1: verified
   publication: {:C1 :created, :C2 :created, :generic :created}
2. Identity and dependency revisions
   research dependency index root sha256:a6fd88b0db374156a2c5b6c7e299b15fe611ab16a14cd07a12bdb966eaca0f09
3. Funded obligation under P2 (four windows, bond per window)
   P2 policy root sha256:ca0ea1df09924e378afd298f359ae84b4234be3ddf36f3b987559898a01ff3cb
4. Independent observations
  E1 window 1 (C1)                   E1                   [50 0 0 100 0 0]
  E2 window 2 (C1)                   E2                   [50 0 0 100 0 0]
5. Historical version substitution
  F1 serves C2 for C1                F1                   [0 50 0 0 100 0]
6. Challenge and determination
  Y objection open at 6, read at 7   F1-challenge-open    [0 0 50 0 0 100]
  Y objection upheld at 6, read at 9 F1-challenge-upheld  [0 50 0 100 0 0]
7. Comparative policies (same facts, see comparison.edn)
   alt-failure   earned 150 returned  50 held   0 released 300 repair 100
   conservative  earned 150 returned  50 held   0 released 300 repair 100
   p0            earned 150 returned  50 held   0 released   0 repair   0
   p1            earned 150 returned  50 held   0 released   0 repair   0
   p2            earned 150 returned  50 held   0 released 300 repair 100
   p3            earned 150 returned  50 held   0 released 300 repair 100
   behaviour table (distinguishable by evidence?)
   remain-silent            false
   serve-cheaper-successor  true
   delay-until-expiry       false
   mirror-on-demand         false
   shared-backend           false
   exploit-observer-outage  false
8. Collateral disposition (P2 baseline, simulated credits)
  E1 + F1 + E2 + F2                  earned 150, returned 50, held 0; released 300, repair 100, held 0
   sponsor funded 200; collateral posted 400
9. Recovery of C1 from an alternative source
   original-archive       origin                 absent
   mirror-wrong-copy      mirror-wrong           mismatch
   sealed-backup          sealed-backup          ok
   replacement-provider   replacement            ok
   recovered bytes identical to C1: yes; quarantined wrong copy: yes
   F2 window 2 served the recovered bytes: [50 0 0 100 0 0]
10. Permanent-loss variant
  C1 lost everywhere                 F2-permanent-loss    [0 50 0 100 0 0]
11. Generic opaque artifact through the same disposition path
  archive, exact bytes               generic-exact        [50 0 0 100 0 0]
  archive, one byte altered          generic-corrupt      [0 50 0 100 0 0]
12. Re-examination at an earlier cutoff
  F1 at cutoff 8 (ruling admitted)   F1-cutoff-8          [0 50 0 0 100 0]
  F1 at cutoff 6 (ruling after cutoff) F1-cutoff-6          [0 0 50 0 0 100]
All declared expectations met.
Bundle root sha256:0f06d400b208c0a29a3ed80ff0c583729835b4876a33409cb7de2b1a0fbfef5c
```

Vectors read as `[earned returned-fee held-fee released-principal
repair-principal held-principal]`.

## The eleven steps

Steps 1 to 12 of the run output are one stage. The steps below name what each
part shows and where the recorded value lives in the bundle.

### 1. Publish

Section 1 above. `artifacts/index.edn` holds the identity records. C1 is version 1
and C2 is version 2 with an explicit lineage claim: `previous-root` equals C1's root
and `previous-digest` equals C1's digest, by an authorised author. The bodies are
in `bodies/c1.edn` and `bodies/c2.edn`.

### 2. Inspect identity and lineage

```sh
clojure -M -e '(prn (select-keys (read-string (slurp "/tmp/esap-out/artifacts/index.edn")) [:c1 :c2-lineage]))'
```

Output from this run:

```text
{:c1 {:bytes 204, :digest "sha256:1ea2dfa7aaf2cad51987677705c5da4bdd9bc61a990f38728f0751ab93f2aec7", :logical-id "prf-learning/C", :root "sha256:558a7aedd0fb9cccc0ab6c1a23f1a81e129467cbba32ec88f95c1e6479165d75", :version 1}, :c2-lineage {:ok? true, :problems []}}
```

The C1 root, digest and length, and the C2 lineage check (`:ok? true`). The dependency revisions are in `dependencies/index.edn`, whose root
is the value in section 2.

### 3. Funded obligation under P2

Section 3 gives the P2 policy root. `policies/p2.edn` holds the raw policy and the
resolved terms, which were re-resolved and checked during verification. P2 posts
a reward of 50 and collateral of 100 per window, over four windows: 200 sponsor
fees and 400 bond credits in total. `p0` and `p1` are reward-only, so they post
no collateral and repair nothing (section 7).

### 4. Independent retrieval and observations

Section 4. The two controls X and Y observe E's bytes in each window
(`judgements.edn`, rows of `E1` and `E2`). Each row records the observer, control
group, received tick and reply digest; the reply class is re-derived from the body
bytes during verification.

### 5. Historical version substitution

Section 5. `F1` serves C2 for C1. C2 is a verified successor of C1, not corrupt
bytes. The judgement is an adverse corroborated failure, and the ruling (final,
authorised, inside the ruling window) attributes it to `:attributable-wrong-version`.
Result: returned fee 50 and repair 100.

### 6. Challenge and determination

Section 6. An open objection at tick 6 makes the determination `disputed`, so the
fee and principal are held at cutoff 7. An upheld objection removes the objected
observation from the window, leaving one adverse group, which is not corroborated.

### 7. Compare policies

```text
   alt-failure   earned 150 returned  50 held   0 released 300 repair 100
   conservative  earned 150 returned  50 held   0 released 300 repair 100
   p0            earned 150 returned  50 held   0 released   0 repair   0
   p1            earned 150 returned  50 held   0 released   0 repair   0
   p2            earned 150 returned  50 held   0 released 300 repair 100
   p3            earned 150 returned  50 held   0 released 300 repair 100
```

The same facts settle under every policy. The full table is in `comparison.edn`
(`:policies`). The behaviour table is in the same file: `serve-cheaper-successor`
is the only behaviour the evidence can distinguish, and only after an admitted
final ruling. This is a judgement about what the evidence can tell apart, not a
payoff model or an incentive-compatibility claim.

### 8. Inspect the collateral disposition

```sh
clojure -M -e '(prn (read-string (slurp "/tmp/esap-out/dispositions.edn")))'
```

Output from this run:

```text
{:baseline-ids ["E1" "F1" "E2" "F2"], :per-judgement {"E1" [50 0 0 100 0 0], "F1-challenge-open" [0 0 50 0 0 100], "generic-exact" [50 0 0 100 0 0], "E2" [50 0 0 100 0 0], "F1" [0 50 0 0 100 0], "F1-cutoff-8" [0 50 0 0 100 0], "F2-permanent-loss" [0 50 0 100 0 0], "F1-challenge-upheld" [0 50 0 100 0 0], "F2" [50 0 0 100 0 0], "generic-corrupt" [0 50 0 100 0 0], "F1-cutoff-6" [0 0 50 0 0 100]}, :totals {:earned 150, :held-fee 0, :held-principal 0, :released-principal 300, :repair-principal 100, :returned-fee 50}}
```

Sponsor 200 (earned 150, returned 50, held 0). Collateral 400 (released 300,
repair 100, held 0). Each judgement is conserved, checked during verification.

### 9. Recover the original C1

```sh
clojure -M -e '(prn (read-string (slurp "/tmp/esap-out/recovery/receipts.edn")))'
```

Output from this run:

```text
{:recovered-digest "sha256:1ea2dfa7aaf2cad51987677705c5da4bdd9bc61a990f38728f0751ab93f2aec7", :root "sha256:558a7aedd0fb9cccc0ab6c1a23f1a81e129467cbba32ec88f95c1e6479165d75", :steps [{:outcome :absent, :provider :origin, :source "original-archive"} {:detail {:component "objection.edn", :detail :digest}, :outcome :mismatch, :provider :mirror-wrong, :source "mirror-wrong-copy"} {:outcome :ok, :provider :sealed-backup, :source "sealed-backup", :verified-length 204} {:outcome :ok, :provider :replacement, :source "replacement-provider", :verified-length 204}]}
```

The original archive no longer holds C1 (absent). A mirror with the right
manifest and corrupt bytes fails the digest check and is quarantined, not
promoted. A sealed backup verifies every identity and yields the exact bytes. A
replacement provider serves them to a fresh reader, which also verifies them. Each
receipt is kept, so the failures stay visible. Recovery does not change the
historical ledger: the recovered bytes count for `F2` in window 2, which is the
result shown in section 9.

### 10. Export and verify independently

The bundle directory is the export. It holds bodies, policies, inputs, recorded
judgements, dispositions, comparison, recovery receipts, expected outcomes and a
manifest that binds every file by digest. Verify it in a fresh process from the
directory and the root alone:

```sh
clojure -M:verify-bundle --from /tmp/esap-out --expect-root sha256:0f06d400b208c0a29a3ed80ff0c583729835b4876a33409cb7de2b1a0fbfef5c
```

Output from this run (exit status 0):

```text
Bundle sha256:0f06d400b208c0a29a3ed80ff0c583729835b4876a33409cb7de2b1a0fbfef5c: VALID
  ok   bundle-integrity
  ok   dependency-index
  ok   policies-resolve
  ok   bodies-rehash
  ok   lineage-c2
  ok   judgement-replay
  ok   conservation-every-judgement
  ok   reply-classification
  ok   expected-outcomes
  ok   baseline-totals
  ok   recorded-dispositions
  ok   comparison-replay
  ok   recovery-receipts
Offline replay establishes consistency with recorded observations and integrity. It does not establish provenance, independent operation, availability or settlement.
Properties (reported separately):
  integrity                    established      bundle root and every file digest, against the supplied root when one is given
  reproducible-execution       established      judgements, comparison, dispositions and recovery verdicts recomputed from recorded inputs
  authenticated-provenance     not-established  no signatures, signer keys or envelopes; provenance is a local revision and dirty-state record
  independent-operation        not-established  one machine, one operator, synthetic observers and providers
  continuous-availability      not-established  observations are point-in-time; recovery is a single authorised fetch
  actual-economic-settlement   not-established  amounts are proposed dispositions in simulated credits; no payment or external ledger
```

With a wrong root (`sha256:` followed by 64 zeros) the same command prints
`INVALID` with `:bundle/untrusted-root` and does not replay anything.

The notebook reads the same bundle (verified first):

```sh
PRF_ESAP_BUNDLE=/tmp/esap-out clojure -M -e \
  "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:port 7777}) (clerk/show! \"notebooks/v2_availability_walkthrough.clj\")"
```

Headless, the notebook group was loaded with the bundle set (verified, no gap),
with the variable unset (visible gap), and with a byte appended to
`judgements.edn` (visible gap naming `bundle/file-mismatch`, no results shown).

### 11. Re-examine at an earlier cutoff

Section 12. `F1-cutoff-8` replays the admitted ruling at cutoff 8 and gives
the same repair as cutoff 9. `F1-cutoff-6` replays the same ruling at cutoff 6,
before the ruling window opens, so the ruling is after the cutoff and is not
admitted: the principal is held and the fee is held. A later cutoff does not
change an earlier recorded answer, and the verifier recomputes both from the
recorded inputs.

## Reproducibility and negative checks

Running the same code twice gives the same bundle root (the test
`esap-bundle-reproducible-execution`). The negative tests in
`test/prf/network/dag/v2/esap_bundle_test.clj` cover a tampered artifact body (raw
and re-sealed), a tampered policy, tampered evidence, a tampered economic outcome,
a wrong external root, reordered equivalent inputs (verify identically), a fresh
process verification (ESAP-30) and a tampered bundle rejected in a fresh process
(ESAP-31). All 11 tests pass.

## What this does not establish

- Authenticated provenance: not established. No signatures or signer keys; the
  provenance record is a local revision and dirty-state record.
- Independent operation: not established. One machine, one operator, synthetic
  observers and providers.
- Continuous availability: not established. Observations are point-in-time and
  recovery is a single authorised fetch.
- Actual economic settlement: not established. Dispositions are proposed amounts
  in simulated credits, with no payment or external ledger.
- The observed behaviour table is a judgement about distinguishability, not a
  payoff model or an incentive-compatibility claim.
