(ns prf.network.dag.v2.esap-test
  "Table-driven deterministic tests for ESAP scenarios ESAP-01..ESAP-34 and the
   economic invariants checked over every scenario judgement. ESAP-35..47 cover
   the reviewer decisions: overturned observations and reassessment, same-controller
   policy, unknown control relationships, sponsored principal routing, and simulated
   authority.

   Reused, not duplicated: retention baseline 500/400/100/1000 and the
   fee-only ledger replay are established by acceptance t09 (golden run twice);
   offline bundle replay and tamper detection of a re-sealed bundle are
   established by acceptance t19. ESAP-30 replays the Python vectors from
   in-memory data. ESAP-31 checks pinned-identity tamper only. Bundle-level
   tamper, fresh-process verification and re-sealed tampering of a saved
   esap-bundle.v1 are in prf.network.dag.v2.esap-bundle-test (ESAP-30 and
   ESAP-31 there)."
  (:require [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap :as e]
            [prf.network.dag.v2.esap-fixture :as f]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.support :as s]
            [prf.network.dag.v2.util :as u]))

;; ----------------------------------------------------------------- helpers

(defn- ob [k slot epoch] (f/obligation k slot epoch))
(defn- rows2 [o bx by t] (f/pair-rows o bx by t))
(defn- c1 [] (f/c1-bytes))
(defn- c2 [] (f/c2-bytes))
(defn- bad [] (f/corrupt-bytes))
(defn- v6 [j] (f/vec6 (:result j)))
(defn- thrown-reason [thunk]
  (try (thunk) nil
       (catch clojure.lang.ExceptionInfo ex (:reason (ex-data ex)))))

(def ^:private rooted-keys
  [:earned :returned-fee :held-fee :released-principal :repair-principal :held-principal])

;; ---------------------------------------------------------- scenario table

(defn- rotate-rows [rows n] (vec (concat (drop n rows) (take n rows))))

(def ^:private scenarios
  "Scenario id to a thunk returning the judgements it makes. Scenarios without
   a settlement return no judgements; their checks live in the deftests."
  {"ESAP-01" #(let [o (ob :p2 :E 1)] [(f/judge o (rows2 o (c1) (c1) 4) 9)])
   "ESAP-02" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (c2) (c2) 4) 9)])
   "ESAP-03" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (bad) (bad) 4) 9)])
   "ESAP-04" (constantly [])
   "ESAP-05" #(let [e1 (ob :p2 :E 1) f1 (ob :p2 :F 1)]
                [(f/judge e1 (rows2 e1 (c1) (c1) 4) 9) (f/judge f1 (rows2 f1 (c2) (c2) 4) 9)])
   "ESAP-06" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (f/forged-bytes) (f/forged-bytes) 4) 9)])
   "ESAP-07" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (c2) (c2) 4) 9)])
   "ESAP-08" #(let [o (ob :p2 :F 1)]
                [(f/judge o [(f/observe o :X 4 (c1)) (f/observe o :Y 5 (c1))] 9)])
   "ESAP-09" #(let [o (ob :p2 :E 1)]
                [(f/judge o [(f/observe o :X 4 (c1)) (f/observe o :X 4 (c1))] 9)])
   "ESAP-10" #(let [o (ob :p2 :F 1)]
                [(f/judge o [(f/observe o :X 4 (c2))
                             (f/observe o :X 4 (c2) {:observer :obs-x2})
                             (f/observe o :Y 4 nil)] 9)])
   "ESAP-11" #(let [o (ob :p2 :F 1)] [(f/judge o [(f/observe o :X 4 nil) (f/observe o :Y 4 (c2))] 9)])
   "ESAP-12" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o nil nil 4) 9)])
   "ESAP-13" #(let [o (ob :p2 :F 1)] [(f/judge o [(f/observe o :X 4 (c1)) (f/observe o :Y 4 (c2))] 9)])
   "ESAP-14" #(let [e1 (ob :p2 :E 1) f1 (ob :p2 :F 1)]
                [(f/judge e1 (rows2 e1 (c2) (c2) 4) 9) (f/judge f1 (rows2 f1 (c2) (c2) 4) 9)])
   "ESAP-15" #(let [o (ob :p2 :E 2)] [(f/judge o (rows2 o (c1) (c1) 4) 9)])
   "ESAP-16" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (c2) (c2) 4) 9 {:ruling nil})])
   "ESAP-17" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (c2) (c2) 4) 9)])
   "ESAP-18" #(let [o (ob :p2 :F 1) rows (rows2 o (c2) (c2) 4)]
                [(f/judge o rows 9 {:ruling-overrides {:authority-id "rogue-panel"}})
                 (f/judge o rows 9 {:ruling-overrides {:final? false}})])
   "ESAP-19" #(let [o (ob :p2 :F 1)]
                [(f/judge o (rows2 o (c2) (c2) 4) 9
                          {:ruling-overrides {:evidence-root (str "sha256:" (apply str (repeat 64 "0")))}})])
   "ESAP-20" #(let [f1 (ob :p2 :F 1) f2 (ob :p2 :F 2)
                    j1 (f/judge f1 (rows2 f1 (c2) (c2) 4) 9)
                    rows2' (rows2 f2 (c2) (c2) 4)]
                [j1 (f/judge f2 rows2' 9 {:ruling (:decision j1)})])
   "ESAP-21" #(let [o (ob :p2 :F 1)] [(f/judge o (rows2 o (c2) (c2) 4) 9)])
   "ESAP-22" #(let [o (ob :p2 :F 1)] [(f/judge o [] 9 {:ruling-overrides {:at 9}})])
   "ESAP-23" #(let [o (ob :p2 :F 1)
                    upheld [(f/observe o :X 4 (c2))
                            (f/observe o :Y 4 (c2) {:challenge {:status :upheld :at 6}})]
                    open [(f/observe o :X 4 (c2))
                          (f/observe o :Y 4 (c2) {:challenge {:status :open :at 6}})]]
                [(f/judge o upheld 9) (f/judge o open 7)])
   "ESAP-24" #(let [o (ob :p2 :F 1) rows (rows2 o (c2) (c2) 5)]
                (conj (vec (for [t [6 7 8 9]] (f/judge o rows t)))
                      (f/judge o [(f/observe o :X 4 (c2)) (f/observe o :Y 6 (c2))] 9)))
   "ESAP-25" (constantly [])
   "ESAP-26" #(let [o (ob :p2 :F 2)] [(f/judge o (rows2 o (c1) (c1) 4) 9)])
   "ESAP-27" #(let [o (ob :p2 :F 2)]
                [(f/judge o (rows2 o (c2) (c2) 4) 9 {:ruling nil})
                 (f/judge o (rows2 o (c2) (c2) 4) 9)])
   "ESAP-28" #(let [o (ob :p2 :F 2)]
                [(f/judge o (rows2 o nil nil 4) 9 {:ruling-overrides {}})])
   "ESAP-29" #(let [o (ob :p2 :F 1)
                    settled (f/judge o (rows2 o (c2) (c2) 4) 9)
                    late (f/observe o :X 12 (c1))]
                [settled (f/judge o (conj (:rows settled) late) 9)])
   "ESAP-30" (constantly [])
   "ESAP-31" (constantly [])
   "ESAP-32" #(let [e1 (ob :p2 :E 1) f1 (ob :p2 :F 1)
                    rows (concat (rows2 e1 (c1) (c1) 4) (rows2 f1 (c2) (c2) 4))]
                [(f/judge f1 (reverse rows) 9)
                 (f/judge f1 (rotate-rows rows 1) 9)])
   "ESAP-33" #(let [g (ob :generic :E 1)]
                [(f/judge g (rows2 g (f/generic-bytes) (f/generic-bytes) 4) 9)
                 (f/judge g (rows2 g (f/generic-corrupt-bytes) (f/generic-corrupt-bytes) 4) 9)])
   "ESAP-34" #(let [old (ob :p2 :F 1) rows (rows2 old (c2) (c2) 4)
                    new (ob :conservative :F 1)]
                [(f/judge old rows 8) (f/judge old rows 9)
                 (f/judge new (rows2 new (c2) (c2) 4) 9 {:ruling nil})])})

(defn- judgements [id] ((scenarios id)))

(defn- one [id] (first (judgements id)))

;; ----------------------------------------------------- ESAP-01 .. ESAP-34

(deftest ESAP-01-correct-historical-version
  (let [j (one "ESAP-01")]
    (is (= [50 0 0 100 0 0] (v6 j)))
    (is (= :release (get-in j [:result :disposition])))
    (is (= (:root (f/c1-artifact)) (get-in j [:ob :record :root])) "C1 is the committed version")))

(deftest ESAP-02-valid-successor-substituted-for-original
  (let [j (one "ESAP-02")
        o (ob :p2 :F 1)]
    (is (= [0 50 0 0 100 0] (v6 j)))
    (is (= :assign-to-repair (get-in j [:result :disposition])))
    (is (:ok? (f/verify-lineage (f/c1-record) (c2))) "C2 is a valid successor of C1")
    (is (not (f/satisfies-commitment? (:terms o) (c2))) "C2 does not satisfy the commitment to C1")))

(deftest ESAP-03-corrupt-body
  (let [j (one "ESAP-03")]
    (is (= [0 50 0 100 0 0] (v6 j)) "a corrupt body is not attributable and does not slash")
    (is (some #{:ruling/finding-not-attributable} (get-in j [:result :reasons])))
    (is (= :timeout-disposition (get-in j [:result :disposition])))
    (is (some? (:cause (:determination j))) "determination records the cause")
    (is (= :corrupt-body (:cause (:determination j))))))

(deftest ESAP-04-missing-required-dependency
  (let [r (f/research)
        idx (fx/build-index r)
        store (a/open-store! (u/temp-dir "esap-04-"))
        c2a (f/successor-artifact (c2))]
    (is (= #{(:root (r :Q)) (:root (r :C))} (fx/closure idx (:root (r :C)))) "C depends on Q")
    (is (= :rejected (:status (a/publish! store c2a {:require-dependencies? true}))))
    (is (some #{:artifact/missing-dependency}
              (:problems (a/publish! store c2a {:require-dependencies? true}))))
    (a/publish! store (r :Q))
    (is (= :created (:status (a/publish! store c2a {:require-dependencies? true}))) "present after Q")))

(deftest ESAP-05-simultaneous-retention-of-two-versions
  (let [store (a/open-store! (u/temp-dir "esap-05-"))
        c1a (f/c1-artifact)
        c2a (f/successor-artifact (c2))]
    (a/publish! store c1a)
    (a/publish! store c2a)
    (is (not= (:root c1a) (:root c2a)))
    (is (some? (a/load-artifact store (:root c1a))))
    (is (some? (a/load-artifact store (:root c2a))))
    (is (= 2 (count (a/artifact-roots store))))
    (testing "C3 is a conflicting parallel successor of C1: it coexists with C2"
      (let [c3a (f/successor-artifact (f/c3-bytes))]
        (is (:ok? (f/verify-lineage (f/c1-record) (f/c3-bytes))))
        (is (not= (:root c2a) (:root c3a)))
        (is (:ok? (f/verify-lineage (f/c1-record) (f/c2-bytes))))
        (a/publish! store c3a)
        (is (= 3 (count (a/artifact-roots store))))))
    (testing "C1 obligations still settle from C1 evidence while C2 is retained"
      (is (= [50 0 0 100 0 0] (v6 (one "ESAP-01")))))))

(deftest ESAP-06-unauthorised-lineage-claim
  (let [j (one "ESAP-06")]
    (is (= [:lineage/unauthorised-author] (:problems (f/verify-lineage (f/c1-record) (f/forged-bytes)))))
    (is (= [0 50 0 100 0 0] (v6 j)) "a forged successor cannot repair")
    (is (= :corrupt-body (:cause (:determination j))))))

(deftest ESAP-07-policy-modification-after-commitment
  (let [old (ob :p2 :F 1)
        j (f/judge old (rows2 old (c2) (c2) 4) 9)
        modified (assoc old :terms (f/policy :conservative))]
    (is (not= (get-in old [:bond-key :bond-key-root])
              (get-in (ob :conservative :F 1) [:bond-key :bond-key-root]))
        "a changed policy root gives a different bond key")
    (is (= :obligation/policy-root-mismatch
           (thrown-reason #(e/persistence-disposition modified (:determination j) (:decision j) 9)))
        "the old obligation does not resolve under the modified terms")))

(deftest ESAP-08-independent-successful-observations
  (let [j (one "ESAP-08")]
    (is (= [50 0 0 100 0 0] (v6 j)))
    (is (= :release (get-in j [:result :disposition])))
    (is (= 2 (count (get-in j [:determination :groups]))) "two independent groups contributed")))

(deftest ESAP-09-duplicate-observer-identities
  (let [o (ob :p2 :E 1)
        j (one "ESAP-09")
        x (f/observe o :X 4 (c1))]
    (is (= 1 (count (get-in j [:admission :rejected]))) "a repeated observer identity is rejected")
    (is (= :admission/duplicate-observer (:reason (first (get-in j [:admission :rejected])))))
    (is (= :esap/duplicate-observer-group
           (thrown-reason #(e/evidence-determination o [x x] 9)))
        "settlement given a duplicate control group refuses to run")))

(deftest ESAP-10-multiple-observers-under-one-controller
  (let [j (one "ESAP-10")]
    (is (= 1 (count (get-in j [:admission :collapsed]))) "the second observer collapses into X")
    (is (= :independence/same-controller-one-witness (:reason (first (get-in j [:admission :collapsed])))))
    (is (= [0 50 0 100 0 0] (v6 j)) "one controller is one witness: no slash")
    (is (= :timeout-disposition (get-in j [:result :disposition])))))

(deftest ESAP-11-observer-outage
  (let [j (one "ESAP-11")]
    (is (= [0 50 0 100 0 0] (v6 j)) "a single adverse observer with a silent peer does not slash")
    (is (some #{:evidence/single-adverse-not-corroborated} (get-in j [:result :reasons])))))

(deftest ESAP-12-provider-outage
  (let [j (one "ESAP-12")]
    (is (= [0 50 0 100 0 0] (v6 j)))
    (is (= :unavailable (:cause (:determination j))))
    (is (some #{:evidence/unavailable-not-failure} (get-in j [:result :reasons])))))

(deftest ESAP-13-conflicting-observations
  (let [j (one "ESAP-13")]
    (is (= [0 50 0 100 0 0] (v6 j)))
    (is (some #{:evidence/conflicting-observations} (get-in j [:result :reasons])))))

(deftest ESAP-14-correlated-provider-failure
  (let [[e-j f-j] (judgements "ESAP-14")
        collateral (get-in e-j [:ob :terms :policy :collateral])]
    (is (= [0 50 0 0 100 0] (v6 e-j)))
    (is (= [0 50 0 0 100 0] (v6 f-j)))
    (is (not= (get-in e-j [:ob :bond-key :bond-key-root]) (get-in f-j [:ob :bond-key :bond-key-root]))
        "two liabilities are never merged")
    (is (= (* 2 collateral) (+ (get-in e-j [:result :amounts :repair-principal])
                               (get-in f-j [:result :amounts :repair-principal])))
        "each liability is repaired once")))

(deftest ESAP-15-success-reward-and-principal-release
  (let [j (one "ESAP-15")]
    (is (= [50 0 0 100 0 0] (v6 j)))
    (is (= :release (get-in j [:result :disposition])))))

(deftest ESAP-16-corroborated-failure-without-final-ruling
  (let [j (one "ESAP-16")]
    (is (= [0 50 0 100 0 0] (v6 j)))
    (is (= :timeout-disposition (get-in j [:result :disposition])))
    (is (some #{:ruling/absent} (get-in j [:result :reasons])))))

(deftest ESAP-17-final-attributable-failure
  (let [j (one "ESAP-17")]
    (is (= [0 50 0 0 100 0] (v6 j)))
    (is (= :assign-to-repair (get-in j [:result :disposition])))
    (is (some #{:ruling/admitted} (get-in j [:result :reasons])))))

(deftest ESAP-18-unauthorised-determination
  (let [[by-authority not-final] (judgements "ESAP-18")]
    (is (= [0 50 0 100 0 0] (v6 by-authority)))
    (is (some #{:ruling/authority-mismatch} (get-in by-authority [:result :reasons])))
    (is (= [0 50 0 100 0 0] (v6 not-final)))
    (is (some #{:ruling/not-final} (get-in not-final [:result :reasons])))))

(deftest ESAP-19-mismatched-evidence-root
  (let [j (one "ESAP-19")]
    (is (= [0 50 0 100 0 0] (v6 j)))
    (is (some #{:ruling/evidence-mismatch} (get-in j [:result :reasons])))))

(deftest ESAP-20-replay-across-obligations
  (let [[j1 j2] (judgements "ESAP-20")]
    (is (= [0 50 0 0 100 0] (v6 j1)))
    (is (= [0 50 0 100 0 0] (v6 j2)) "the F1 ruling does not settle F2")
    (is (some #{:ruling/key-mismatch} (get-in j2 [:result :reasons])))))

(deftest ESAP-21-duplicate-finalisation
  (let [j (one "ESAP-21")
        other (f/judge (:ob j) (rows2 (:ob j) (c1) (c1) 4) 9)
        l1 (e/finalise (ret/empty-ledger) (:ob j) (:result j))
        l2 (e/finalise l1 (:ob j) (:result j))]
    (is (= l1 l2) "an identical retry reads the same ledger")
    (is (= 1 (count (:entries l2))))
    (is (= :ledger/conflicting-entry
           (thrown-reason #(e/finalise l1 (:ob j) (:result other))))
        "a conflicting final write for the same liability is rejected")))

(deftest ESAP-22-resolution-timeout
  (let [j (one "ESAP-22")]
    (is (= [0 50 0 100 0 0] (v6 j)) "no evidence by the deadline returns the fee and releases the bond")
    (is (some #{:ruling/outside-window} (get-in j [:result :reasons])) "a late ruling cannot reopen")))

(deftest ESAP-23-challenged-and-overturned-failure
  (let [[upheld open] (judgements "ESAP-23")]
    (is (= [0 50 0 100 0 0] (v6 upheld)) "an overturned observation is excluded: no slash")
    (is (some #{:challenge/overturned-observation-excluded} (get-in upheld [:result :reasons])))
    (is (= [0 0 50 0 0 100] (v6 open)) "an open objection holds the fee until resolution")
    (is (some #{:challenge/open-objection} (get-in open [:result :reasons])))))

(deftest ESAP-24-exact-deadline-boundary
  (let [[c6 c7 c8 c9 late] (judgements "ESAP-24")]
    (is (= [0 0 50 0 0 100] (v6 c6)) "cutoff 6: nothing settles before the fee close")
    (is (= [0 50 0 0 0 100] (v6 c7)) "cutoff 7: adverse fee returned, ruling at 8 not yet available")
    (is (= [0 50 0 0 100 0] (v6 c8)) "cutoff 8: ruling at 8 repairs; observations at 5 counted")
    (is (= [0 50 0 0 100 0] (v6 c9)))
    (is (= [0 50 0 100 0 0] (v6 late)) "an observation received at 6 is excluded")))

(deftest ESAP-25-insufficient-prefunding
  (let [terms (f/policy :p2)
        collateral (get-in terms [:policy :collateral])]
    (is (= :bond/insufficient-prefunding
           (thrown-reason #(e/bond-key f/programme :F 1 terms {:prefunded (dec collateral)}))))
    (is (some? (e/bond-key f/programme :F 1 terms {:prefunded collateral}))
        "exactly the collateral is accepted")))

(deftest ESAP-26-exact-historical-version-recovered
  (let [j (one "ESAP-26")]
    (is (= [50 0 0 100 0 0] (v6 j)))
    (is (= (get-in (f/policy :p2) [:policy :artifact-digest]) (u/digest (c1)))
        "the recovered bytes are the exact committed version")))

(deftest ESAP-27-successor-incorrectly-offered-as-recovery
  (let [[no-ruling with-ruling] (judgements "ESAP-27")]
    (is (zero? (get-in no-ruling [:result :amounts :earned])) "a successor earns nothing as recovery")
    (is (= [0 50 0 100 0 0] (v6 no-ruling)))
    (is (= [0 50 0 0 100 0] (v6 with-ruling)) "as a breach it is attributable only with a ruling")))

(deftest ESAP-28-permanent-loss
  (let [j (one "ESAP-28")]
    (is (zero? (get-in j [:result :amounts :repair-principal]))
        "no compensation recreates missing bytes")
    (is (= [0 50 0 100 0 0] (v6 j)))
    (is (some #{:ruling/finding-not-attributable} (get-in j [:result :reasons])))))

(deftest ESAP-29-recovery-following-settled-failure
  (let [[settled again] (judgements "ESAP-29")
        ledger (e/finalise (ret/empty-ledger) (:ob settled) (:result settled))
        ledger2 (e/finalise ledger (:ob settled) (:result again))]
    (is (= (:result settled) (:result again)) "a later recovery row does not change the settled breach")
    (is (= [0 50 0 0 100 0] (v6 settled)))
    (is (= :assign-to-repair (get-in (first (:entries ledger2)) [:disposition])) "the failure stays visible")))

(deftest ESAP-30-offline-verification-of-the-baseline
  "In-memory replay of the baseline. The saved bundle is verified in a fresh JVM by
   esap-bundle-test ESAP-30-fresh-process-offline-verification."
  (let [b (f/baseline)
        p (f/policy :p2)]
    (testing "the Python baseline: earned 150, returned 50, released 300, repair 100"
      (is (= [150 50 0 300 100 0] (f/baseline-totals b))))
    (testing "only E1, F1, E2 and F2-recovered contribute"
      (is (= 4 (count b))))
    (testing "four windows: sponsor funds 200 fee credits and providers post 400 bond credits"
      (is (= 200 (* 4 (:reward (:policy p)))))
      (is (= 400 (* 4 (:collateral (:policy p))))))
    (testing "every policy pin equals the fixture's exact C1 identity"
      (doseq [k [:p0 :p1 :p2 :p3 :conservative :alt-failure]]
        (let [{:keys [policy]} (f/policy k)]
          (is (= (:root (f/c1-record)) (:artifact-root policy)))
          (is (= (:digest (f/c1-record)) (:artifact-digest policy)))
          (is (= (:bytes (f/c1-record)) (:artifact-bytes policy))))))
    (is (= (:policy-root p) (:policy-root (f/policy :p2))) "resolution is deterministic")))

(deftest ESAP-31-tamper-of-pinned-identities
  "Pinned-identity and policy-root tamper in memory. Saved-bundle tamper, including
   re-sealed bundles and the fresh-process rejection, is in esap-bundle-test
   ESAP-31-tampered-bundle-rejected."
  (testing "altered exact bytes fail the pinned digest and classify as corrupt"
    (is (not= (:artifact-digest (:policy (f/policy :p2))) (u/digest (bad))))
    (is (= :corrupt (f/classify-reply (f/c1-record) (bad)))))
  (testing "an altered policy changes the root, so earlier obligations do not resolve under it"
    (let [raw (f/raw-policy :p2)
          tampered (e/resolve-bond-policy (assoc raw :collateral 101))]
      (is (not= (:policy-root (f/policy :p2)) (:policy-root tampered))))))

(deftest ESAP-32-reordered-equivalent-inputs
  (let [[reversed rotated] (judgements "ESAP-32")
        base (one "ESAP-32")
        f1 (ob :p2 :F 1)
        rows (concat (rows2 (ob :p2 :E 1) (c1) (c1) 4) (rows2 f1 (c2) (c2) 4))]
    (is (= (:result base) (:result reversed)))
    (is (= (:result base) (:result rotated)))
    (is (= (:determination-root (:determination base)) (:determination-root (:determination reversed))))
    (doseq [n (range (count rows))]
      (is (= (:result base) (:result (f/judge f1 (rotate-rows rows n) 9)))
          (str "rotation " n)))))

(deftest ESAP-33-generic-opaque-byte-artifact
  (let [[ok corrupt] (judgements "ESAP-33")]
    (is (= [50 0 0 100 0 0] (v6 ok)) "the same disposition path for an opaque blob")
    (is (= [0 50 0 100 0 0] (v6 corrupt)) "corrupt blob bytes are not attributable")
    (is (not (re-find #"(?i)carol|alice|allocation" (pr-str (:result ok))))
        "no research participant is referenced")))

(deftest ESAP-34-historical-reexamination-after-policy-change
  (let [[old-8 old-9 new-9] (judgements "ESAP-34")
        old (ob :p2 :F 1)
        recorded (:result old-9)]
    (is (= (v6 old-8) (v6 old-9)) "the earlier cutoff already had the ruling")
    (is (= (:bond-key-root (:bond-key old)) (:bond-key-root (e/bond-key f/programme :F 1 (f/policy :p2))))
        "the old policy root still resolves the old bond key")
    (is (= [0 50 0 0 100 0] (v6 old-9)) "the old result is reproduced from the old policy")
    (is (not= (get-in old [:bond-key :bond-key-root]) (get-in new-9 [:ob :bond-key :bond-key-root]))
        "the changed policy is a different obligation")
    (is (= [0 50 0 0 0 100] (v6 new-9)) "without a ruling the conservative policy holds principal")
    (is (= recorded (:result old-9)))))

;; ------------------------------------------------------------ invariants

(deftest esap-economic-invariants-over-every-scenario
  (doseq [[id thunk] scenarios
          j (thunk)
          :let [{:keys [ob cutoff result rows decision determination]} j
                policy (get-in ob [:terms :policy])
                amounts (:amounts result)]]
    (testing id
      (is (= (:reward policy) (+ (:earned amounts) (:returned-fee amounts) (:held-fee amounts)))
          "fee conservation")
      (is (= (:collateral policy) (+ (:released-principal amounts) (:repair-principal amounts)
                                     (:held-principal amounts)))
          "principal conservation")
      (is (every? #(not (neg? %)) (map amounts rooted-keys)) "non-negative")
      (is (<= (:earned amounts) (:reward policy)) "no double reward")
      (is (= (select-keys amounts [:earned :returned-fee :held-fee])
             (e/fee-only ob determination cutoff))
          "fee outputs equal the fee-only control")
      (is (= result (:result (f/judge ob (reverse rows) cutoff {:ruling decision})))
          "reordered input gives the same result")
      (let [l1 (e/finalise (ret/empty-ledger) ob result)
            l2 (e/finalise l1 ob result)]
        (is (= l1 l2) "idempotent finalisation")
        (is (= 1 (count (:entries l2))) "one disposition per liability"))
      (when (= :assign-to-repair (:disposition result))
        (is (= (get-in ob [:bond-key :bond-key-root]) (get-in decision [:bond-key-root]))
            "a repair is backed by a ruling for this bond only")))))

(deftest esap-policy-root-binds-every-default
  (let [raw (f/raw-policy :p2)
        root (fn [m] (:policy-root (e/resolve-bond-policy m)))]
    (is (= (root raw) (root (assoc raw :unresolved-outcome :release))) "an explicit default equals the default")
    (is (not= (root raw) (root (assoc raw :unresolved-outcome :hold))))
    (is (not= (root raw) (root (assoc raw :observation-close-tick 4))))
    (is (not= (root raw) (root (assoc raw :recovery-beneficiary :other))))
    (is (thrown? clojure.lang.ExceptionInfo (e/resolve-bond-policy (assoc raw :funder-kind :bank))))))

(deftest esap-retention-guard-and-baseline-are-untouched
  (testing "the retention policy still rejects slashing and keeps its fee baseline"
    (is (thrown? clojure.lang.ExceptionInfo
                 (ret/resolve-policy (assoc s/raw-policy :slashing? true))))
    (is (= 1000 (ret/max-liability (s/programme)))))
  (testing "the bond policy does not change retention's root"
    (is (= "sha256:667425ac0fbb1928c6978270ae6b069896a7bcc31e49c7dcbaf2d143b5017dbc"
           (:policy-root (ret/resolve-policy (u/read-edn (slurp "examples/policies/retention.edn"))))))))

(deftest esap-compare-policies-same-observations
  (let [pols (into {} (for [k [:p0 :p1 :p2 :p3 :conservative :alt-failure]] [k (f/policy k)]))
        e1 (ob :p2 :E 1) f1 (ob :p2 :F 1) e2 (ob :p2 :E 2) f2 (ob :p2 :F 2)
        fact (fn [slot epoch row] (assoc row :slot slot :epoch epoch))
        obs (concat (map #(fact :E 1 %) (rows2 e1 (c1) (c1) 4))
                    (map #(fact :F 1 %) (rows2 f1 (c2) (c2) 4))
                    (map #(fact :E 2 %) (rows2 e2 (c1) (c1) 4))
                    (map #(fact :F 2 %) (rows2 f2 (c1) (c1) 4)))
        facts {:cutoff 9 :observations obs
               :decisions [{:slot :F :epoch 1 :at 8 :final? true
                            :finding :attributable-wrong-version :authority-id "fixture-panel-v1"}]}
        result (e/compare-policies f/programme f/controllers pols facts)
        p2 (get-in result [:p2 :totals])]
    (is (= {:earned 150 :returned-fee 50 :held-fee 0 :released-principal 300
            :repair-principal 100 :held-principal 0} p2))
    (is (every? #(get-in result [% :fee-identical?]) (keys result)) "fee totals match the fee-only control")
    (is (= p2 (get-in result [:p3 :totals])) "funder kind alone does not change the outcome")
    (is (= p2 (get-in result [:conservative :totals])) "resolved facts do not depend on the unresolved rule")
    (is (zero? (get-in result [:p1 :totals :repair-principal])) "reward only posts no principal")
    (is (= (get-in result [:p1 :totals :earned]) (get-in result [:p2 :totals :earned]))
        "the fee is identical with and without collateral")
    (testing "at cutoff 7 an unresolved timeout pair separates the alternative failure policy"
      (let [timeouts (concat (map #(fact :E 1 %) (rows2 e1 nil nil 4))
                             (map #(fact :F 1 %) [(f/observe f1 :X 4 (c2)) (f/observe f1 :Y 4 nil)]))
            r (e/compare-policies f/programme f/controllers pols {:cutoff 7 :observations timeouts :decisions []})]
        (is (= 50 (get-in r [:alt-failure :totals :returned-fee])) "two silent groups count as failure")
        (is (= 0 (get-in r [:p2 :totals :returned-fee])) "the default policy holds the fee until resolution")
        (is (= 100 (get-in r [:p2 :totals :held-fee])) "both obligations hold their fee")))))

(deftest esap-provider-behaviour-table-records-distinguishability
  (is (= 6 (count e/provider-behaviours)))
  (doseq [row e/provider-behaviours]
    (is (boolean? (:distinguishable-by-evidence? row)))
    (is (seq (:reason row))))
  (is (re-find #"(?i)not an incentive-compatibility claim" e/limitations)))

(deftest esap-loss-of-c1-while-a-remains
  (let [r (f/research)
        root (fn [k] (:root (r k)))
        live (map root [:Q :I :A :B :D])
        report (f/loss-report {:live live :reader [] :historical [(root :C)] :economic-final? true})]
    (is (= {:numerical-reproducibility true
            :supporting-inputs-available? true
            :dissent-available? false
            :complete-conclusion-examinable? false
            :current-availability? false
            :historical-availability? true
            :economic-obligation-satisfied? true}
           report))
    (is (:dissent-available? (f/loss-report {:live live :reader [(root :C)] :historical [] :economic-final? false}))
        "a reader copy restores dissent without restoring live availability")))

;; -------------------------------------- reviewer decisions (ESAP-35 onward)

(defn- problems-of [thunk]
  (try (thunk) nil
       (catch clojure.lang.ExceptionInfo ex (:problems (ex-data ex)))))

(defn- raw-with [k changes] (merge (f/raw-policy k) changes))

(defn- obligation-of
  "An obligation under a raw policy, for policies not in the named set."
  [raw slot epoch]
  (let [t (e/resolve-bond-policy raw)
        bk (e/bond-key f/programme slot epoch t)]
    (assoc (e/obligation bk t) :record (f/c1-record))))

(deftest ESAP-35-overturned-observation-reassessment
  (let [o (ob :p2 :F 1)
        rows [(f/observe o :X 4 (c2))
              (f/observe o :Y 4 (c2) {:challenge {:status :upheld :at 6 :known-at 11}})]
        orig (f/judge o rows 9)
        reassessed (f/judge o rows 12 {:ruling (:decision orig)})
        od (:determination orig)
        rd (:determination reassessed)
        excluded (first (:excluded-inputs rd))]
    (testing "original determination at cutoff 9: objection not yet known, adverse finding repaired"
      (is (= :corroborated-failure (:outcome od)))
      (is (= [0 50 0 0 100 0] (v6 orig)))
      (is (empty? (:excluded-inputs od)))
      (is (= 2 (:considered-count od)) "both observations are determination inputs"))
    (testing "reassessment at cutoff 12: objection overturned, excluded with its reason"
      (is (= :unknown (:outcome rd)))
      (is (= 1 (count (:excluded-inputs rd))))
      (is (= :challenge/overturned (:reason excluded)))
      (is (= 1 (:considered-count rd)))
      (is (= [0 50 0 100 0 0] (v6 reassessed))))
    (testing "the excluded id is an input of the original and not of the reassessment"
      (is (= (set (:input-ids od)) (conj (set (:input-ids rd)) (:observation-id excluded)))))
    (testing "the historical root binds the objection once it is known, so the two roots differ"
      (is (not= (:historical-evidence-root od) (:historical-evidence-root rd))))
    (testing "the stale ruling is refused against the reassessed inputs, not silently reused"
      (is (some #{:ruling/evidence-mismatch} (get-in reassessed [:result :reasons])))
      (is (not= (:evidence-root od) (:evidence-root rd))))
    (testing "the objection is not visible to the earlier cutoff, whatever its later status"
      (is (= (v6 (f/judge o [(f/observe o :X 4 (c2))
                             (f/observe o :Y 4 (c2) {:challenge {:status :upheld :at 6 :known-at 11}})]
                          9))
             [0 50 0 0 100 0])))))

(deftest ESAP-36-objection-known-only-after-cutoff-is-not-admitted
  (let [o (ob :p2 :F 1)
        late (f/judge o [(f/observe o :X 4 (c2))
                         (f/observe o :Y 4 (c2) {:challenge {:status :upheld :at 6 :known-at 10}})] 9)]
    (is (= :corroborated-failure (get-in late [:determination :outcome])))
    (is (empty? (get-in late [:determination :excluded-inputs])))))

(deftest ESAP-37-same-controller-default-is-collapse-and-bound-into-root
  (let [raw (f/raw-policy :p2)
        root (fn [m] (:policy-root (e/resolve-bond-policy m)))
        resolved (e/resolve-bond-policy raw)]
    (is (= :collapse-by-control-group (get-in resolved [:policy :same-controller])))
    (is (= (root raw) (root (assoc raw :same-controller :collapse-by-control-group)))
        "an explicit default equals the default")
    (is (not= (root raw) (root (assoc raw :same-controller :reject)))
        "a different same-controller rule is a different policy root")
    (is (= :policy/same-controller (first (problems-of #(e/resolve-bond-policy (assoc raw :same-controller :ignore)))))
        "an unknown same-controller rule is refused")))

(deftest ESAP-38-same-controller-reject-mode-and-duplicate-identity
  (let [o (ob :p2 :E 1)
        rejecting (assoc (:policy (f/policy :p2)) :same-controller :reject)
        x1 (f/observe o :X 4 (c1))
        x2 (f/observe o :X 4 (c1) {:observer :obs-x2})
        dup (f/observe o :X 4 (c1))
        collapsed (e/admit-observations (:policy (f/policy :p2)) f/controllers [x1 x2])
        rejected (e/admit-observations rejecting f/controllers [x1 x2])]
    (is (= 1 (count (:collapsed collapsed))) "default: second observer collapses")
    (is (= [:admission/same-controller-rejected] (map :reason (:rejected rejected)))
        "reject mode: the second observer under the same controller is refused")
    (is (= [:admission/duplicate-observer]
           (map :reason (:rejected (e/admit-observations (:policy (f/policy :p2)) f/controllers [x1 dup]))))
        "a repeated observer identity is rejected in every mode")))

(deftest ESAP-39-unknown-control-relationship-never-corroborates
  (let [o (ob :p2 :F 1)
        ctl (assoc f/controllers :obs-u :unknown)
        rows [(f/observe o :X 4 (c2))
              (f/observe o :Y 4 nil)
              (f/observe o :X 4 (c2) {:observer :obs-u})]
        adm (e/admit-observations (get-in o [:terms :policy]) ctl rows)
        det (e/evidence-determination o (:admitted adm) 9)
        j (e/adjudicate o ctl rows 9 nil)]
    (is (= [:admission/control-relationship-unknown] (map :reason (:rejected adm)))
        "the unknown observer is refused with its own reason")
    (is (not= :corroborated-failure (:outcome det)) "one witness of wrong bytes is not corroboration")
    (is (not-any? #(= :obs-u (:observer %)) (:admitted adm)) "no row from the unknown observer enters settlement")
    (is (= [0 50 0 100 0 0] (f/vec6 (:result j))))))

(deftest ESAP-40-unknown-observer-identity-does-not-corroborate
  (let [o (ob :p2 :F 1)
        rows [(f/observe o :X 4 (c2))
              (f/observe o :Y 4 (c2) {:observer :obs-stranger})]
        j (f/judge o rows 9)]
    (is (= :admission/unknown-observer (:reason (first (get-in j [:admission :rejected])))))
    (is (not= :corroborated-failure (get-in j [:determination :outcome]))
        "a row from an observer with no control relationship gives no second group")
    (is (= [0 50 0 100 0 0] (v6 j)))))

(deftest ESAP-41-sponsored-principal-routes-to-third-party-funder
  (let [o (ob :p3 :E 1)
        j (f/judge o (rows2 o (c1) (c1) 4) 9)
        released (get-in j [:result :recipients :released-principal])]
    (is (= [50 0 0 100 0 0] (v6 j)))
    (is (= {:id "sponsor-guarantor-example" :role :third-party-funder :reason :principal/released-clear-success}
           released)
        "success: the principal goes to the funder, not the provider")))

(deftest ESAP-42-sponsored-principal-failure-goes-to-repair-reserve
  (let [o (ob :p3 :F 1)
        j (f/judge o (rows2 o (c2) (c2) 4) 9)]
    (is (= [0 50 0 0 100 0] (v6 j)))
    (is (= :repair-reserve (get-in j [:result :recipients :repair-principal :role])))
    (is (= :principal/repaired-attributable-final-ruling
           (get-in j [:result :recipients :repair-principal :reason])))))

(deftest ESAP-43-provider-cannot-receive-unrelated-principal
  (let [raw (f/raw-policy :p3)
        problems (problems-of #(e/resolve-bond-policy (assoc raw :refund-beneficiary :provider)))]
    (is (= [:policy/principal-to-provider-unauthorised] problems)
        "routing a third-party principal to the provider is refused at resolution")
    (is (= [:policy/funder-kind] (problems-of #(e/resolve-bond-policy (assoc raw :funder-kind :bank)))))
    (is (= [:policy/unresolved-outcome]
           (problems-of #(e/resolve-bond-policy (assoc raw :unresolved-outcome :refund-to-sponsor))))
        "the retired sponsor-refund outcome is no longer a separate type")))

(deftest ESAP-44-explicit-authorisation-permits-and-binds-into-root
  (let [base (f/raw-policy :p3)
        refused (e/resolve-bond-policy base)
        authorised-raw (raw-with :p3 {:refund-beneficiary :provider :provider-may-receive-principal? true})
        authorised (e/resolve-bond-policy authorised-raw)
        o (obligation-of authorised-raw :E 1)
        j (f/judge o (rows2 o (c1) (c1) 4) 9)]
    (is (true? (get-in authorised [:policy :provider-may-receive-principal?])))
    (is (not= (:policy-root refused) (:policy-root authorised))
        "the authorisation is in the policy root")
    (is (= {:id :provider :role :provider}
           (select-keys (get-in j [:result :recipients :released-principal]) [:id :role]))
        "with committed authorisation the provider may receive it")
    (is (not= (get-in (f/obligation :p3 :E 1) [:bond-key :bond-key-root])
              (get-in o [:bond-key :bond-key-root]))
        "authorised terms are a different obligation")))

(deftest ESAP-45-alt-failure-is-simulated-admissibility
  (let [o (ob :alt-failure :F 1)
        j (f/judge o [(f/observe o :X 4 nil) (f/observe o :Y 4 nil)] 9)
        reasons (set (get-in j [:result :reasons]))]
    (is (= :simulated (get-in o [:terms :policy :authority-kind])))
    (is (= [0 50 0 0 100 0] (v6 j)) "the simulated ruling admits repair for two timeouts")
    (is (contains? reasons :authority/simulated-admissibility-not-authenticated)
        "the output says the ruling is not authenticated authority")
    (is (contains? reasons :failure/unavailability-simulated-not-enforceable)
        "the output does not present a timeout as an enforceable breach")
    (is (= {:kind :simulated :id "fixture-panel-v1"} (get-in j [:result :supporting :authority])))))

(deftest ESAP-46-timeouts-never-count-under-default-policy
  (let [o (ob :p2 :F 1)
        j (f/judge o [(f/observe o :X 4 nil) (f/observe o :Y 4 nil)] 9)]
    (is (not= :corroborated-failure (get-in j [:determination :outcome])))
    (is (not (contains? (set (get-in j [:result :reasons])) :failure/unavailability-simulated-not-enforceable)))))

(deftest ESAP-47-historical-determination-reproduces-at-its-cutoff
  (let [o (ob :p2 :F 2)
        rows (rows2 o (c2) (c2) 4)
        late (f/observe o :X 12 (c1))
        at-9 (f/judge o rows 9)
        with-late (f/judge o (conj rows late) 9)]
    (is (= (:result at-9) (:result with-late)) "a row received after the cutoff does not alter the determination")
    (is (= (:historical-evidence-root (:determination at-9))
           (:historical-evidence-root (:determination with-late))))))
