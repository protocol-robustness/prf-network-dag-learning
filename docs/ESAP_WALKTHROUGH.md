# ESAP walkthrough (researcher)

This walkthrough runs the ESAP stage from the repository and shows the output it
actually produced. Every amount is a simulated credit. The run is a teaching
fixture: it establishes integrity and reproducible execution of a saved bundle,
and nothing else (see the last section).

## Setup

```sh
cd prf-network-dag-learning
clojure -M:test                 # optional: 116 tests, 1202 assertions, 0 failures in the run used here
```

The ESAP sources are not yet committed, so this run used the working tree rather
than a fresh clone. A fresh clone will need these files committed first; that clone was not tested. The
untracked ESAP sources are `src/prf/network/dag/v2/esap*.clj`, the
`test/prf/network/dag/v2/esap*_test.clj` files, `examples/policies/esap-*.edn` and the
ESAP docs. Output goes to `/tmp/esap-hard`, outside the repository, and the run
refuses to overwrite an existing directory.

## Run the stage

```sh
rm -rf /tmp/esap-hard
clojure -M:esap-demo --out /tmp/esap-hard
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
   P2 policy root sha256:2e75868a7469b8f0b92111b023e08de8b0bbcfd7adbf89b1e6d552d512467e1a
4. Independent observations
  E1 window 1 (C1)                   E1                   [50 0 0 100 0 0]
  E2 window 2 (C1)                   E2                   [50 0 0 100 0 0]
5. Historical version substitution
  F1 serves C2 for C1                F1                   [0 50 0 0 100 0]
6. Challenge and determination
  Y objection open at 6, read at 7   F1-challenge-open    [0 0 50 0 0 100]
  Y objection upheld at 6, read at 9 F1-challenge-upheld  [0 50 0 100 0 0]
6b. Overturned observation: original determination, challenge, reassessment
  F1 at cutoff 9, objection not yet known F1-original          [0 50 0 0 100 0]
  F1 at cutoff 12, objection overturned F1-reassessed        [0 50 0 100 0 0]
   historical evidence root sha256:25b2d17e4da790fd66236e043906cf607c3c1a39c085e9e5a55677250c5d539e
   original inputs 2, reassessed inputs 1, excluded ({:reason :challenge/overturned, :challenge-at 6, :known-at 11})
7. Comparative policies (same facts, see comparison.edn)
   alt-failure   earned 150 returned  50 held   0 released 300 repair 100  [authority simulated]
   conservative  earned 150 returned  50 held   0 released 300 repair 100  [authority simulated]
   p0            earned 150 returned  50 held   0 released   0 repair   0  [authority simulated]
   p1            earned 150 returned  50 held   0 released   0 repair   0  [authority simulated]
   p2            earned 150 returned  50 held   0 released 300 repair 100  [authority simulated]
   p3            earned 150 returned  50 held   0 released 300 repair 100  [authority simulated]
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
8b. Sponsored principal (P3: funder is a third party, not the provider)
  P3 clear success                   P3-success           [50 0 0 100 0 0]
   released principal to {:id "sponsor-guarantor-example", :role :third-party-funder, :reason :principal/released-clear-success}
  P3 admitted failure                P3-failure           [0 50 0 0 100 0]
   repaired principal to {:id :repair-reserve, :role :repair-reserve, :reason :principal/repaired-attributable-final-ruling}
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
Bundle root sha256:bb17a5f682af5356ec5c67d270f3c228ec6ba61d3bb4793b310c9976af9d988f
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
clojure -M -e '(prn (select-keys (read-string (slurp "/tmp/esap-hard/artifacts/index.edn")) [:c1 :c2-lineage]))'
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

Section 6b shows the full decision chain for `F1`. The original determination
at cutoff 9 has two groups that both serve C2. Its objection is raised at tick 6
but is not known to the determination until tick 11, so the adverse finding
stands and the ruling is admitted (`F1-original`, repair 100). The objection is
then upheld. At cutoff 12 it is visible, its row is excluded from the
determination inputs with reason `:challenge/overturned`, and one adverse group
is left, which is not corroborated (`F1-reassessed`). The stale ruling is
offered and refused (`:ruling/evidence-mismatch`). The bundle keeps three sets
apart:

- historical evidence: every observation recorded by the cutoff, overturned or
  not, with its objection as known at that cutoff (`:historical-evidence-root`).
  The objection changes this root once it is known, so the two cutoffs have
  different historical roots;
- admitted evidence at the cutoff: the admitted rows in the window, with the
  objection status visible then (`:admitted-evidence-root`);
- determination inputs: the admitted rows less the objections upheld by the
  cutoff (`:evidence-root`, `:input-ids`). A ruling binds this root, and the
  excluded rows are listed in `:excluded-inputs` with their reasons.

The verifier replays both decisions at their recorded cutoffs and checks that
the reassessment's inputs are the original's inputs less the excluded row
(`overturned-reassessment`).

Section 8b shows the sponsored principal. P3's funder is a third party named in
the committed terms. Released principal goes to that funder, and repaired
principal goes to the repair reserve. The provider receives neither. A policy
that routes third-party principal to the provider is refused when resolved,
unless the committed terms say `:provider-may-receive-principal? true`, which then
enters the policy root.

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

Each disposition gives, for every flow, the recipient identity and role and the
reason, in `:recipients`. Economic disposition is kept apart from who receives
the amount. Released principal goes to the committed refund beneficiary. The
retired sponsor-refund outcome is no longer a separate type.

```sh
clojure -M -e '(prn (read-string (slurp "/tmp/esap-hard/dispositions.edn")))'
```

Output from this run:

```text
{:baseline-ids ["E1" "F1" "E2" "F2"], :per-judgement {"E1" [50 0 0 100 0 0], "F1-challenge-open" [0 0 50 0 0 100], "generic-exact" [50 0 0 100 0 0], "E2" [50 0 0 100 0 0], "F1-original" [0 50 0 0 100 0], "F1" [0 50 0 0 100 0], "P3-failure" [0 50 0 0 100 0], "F1-reassessed" [0 50 0 100 0 0], "P3-success" [50 0 0 100 0 0], "F1-cutoff-8" [0 50 0 0 100 0], "F2-permanent-loss" [0 50 0 100 0 0], "F1-challenge-upheld" [0 50 0 100 0 0], "F2" [50 0 0 100 0 0], "generic-corrupt" [0 50 0 100 0 0], "F1-cutoff-6" [0 0 50 0 0 100]}, :totals {:earned 150, :held-fee 0, :held-principal 0, :released-principal 300, :repair-principal 100, :returned-fee 50}}
```

Sponsor 200 (earned 150, returned 50, held 0). Collateral 400 (released 300,
repair 100, held 0). Each judgement is conserved, checked during verification.

### 9. Recover the original C1

```sh
clojure -M -e '(prn (read-string (slurp "/tmp/esap-hard/recovery/receipts.edn")))'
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
clojure -M:verify-bundle --from /tmp/esap-hard --expect-root sha256:bb17a5f682af5356ec5c67d270f3c228ec6ba61d3bb4793b310c9976af9d988f
```

Output from this run (exit status 0):

```text
Bundle sha256:bb17a5f682af5356ec5c67d270f3c228ec6ba61d3bb4793b310c9976af9d988f: VALID
  ok   bundle-integrity
  ok   dependency-index
  ok   policies-resolve
  ok   bodies-rehash
  ok   lineage-c2
  ok   judgement-replay
  ok   conservation-every-judgement
  ok   reply-classification
  ok   expected-outcomes
  ok   overturned-reassessment
  ok   sponsored-principal-routing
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
  authenticated-authority      not-established  rulings are simulated admissibility (:authority-kind :simulated); no authenticated authority or signer
  actual-economic-settlement   not-established  amounts are proposed dispositions in simulated credits; no payment or external ledger
```

With a wrong root (`sha256:` followed by 64 zeros) the same command prints
`INVALID` with `:bundle/untrusted-root`, does not replay anything and exits 1.
This is automated in `esap-bundle-test` (ESAP-35), which runs the verifier in a
fresh process:

```text
Bundle sha256:bb17a5f682af5356ec5c67d270f3c228ec6ba61d3bb4793b310c9976af9d988f: INVALID
  FAIL bundle-integrity  {:errors [:bundle/untrusted-root], :files []}
```

The notebook reads the same bundle (verified first):

```sh
PRF_ESAP_BUNDLE=/tmp/esap-hard clojure -M -e \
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
`esap-bundle-reproducible-execution`). The bundle root also records the source
revision and dirty state, so it changes whenever the source tree changes. The root
above is for the working tree this walkthrough was run in; re-running on the
committed tree gives the root for that revision. The negative tests in
`test/prf/network/dag/v2/esap_bundle_test.clj` cover a tampered artifact body (raw
and re-sealed), a tampered policy, tampered evidence, a tampered economic outcome,
a hidden objection exclusion, a provider recipient for third-party principal, a
wrong external root in a fresh process (ESAP-35), reordered equivalent inputs
(verify identically), a fresh process verification (ESAP-30) and a tampered
bundle rejected in a fresh process (ESAP-31).

## What this does not establish

- Authenticated provenance: not established. No signatures or signer keys; the
  provenance record is a local revision and dirty-state record.
- Independent operation: not established. One machine, one operator, synthetic
  observers and providers.
- Continuous availability: not established. Observations are point-in-time and
  recovery is a single authorised fetch.
- Actual economic settlement: not established. Dispositions are proposed amounts
  in simulated credits, with no payment or external ledger.
- Authenticated authority: not established. Rulings are simulated admissibility
  (`:authority-kind :simulated`). A ruling recorded for the alternative failure
  policy, including one for two timeouts, is not an enforceable real-world
  breach.
- The observed behaviour table is a judgement about distinguishability, not a
  payoff model or an incentive-compatibility claim.
