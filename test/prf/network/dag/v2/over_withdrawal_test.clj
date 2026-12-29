(ns prf.network.dag.v2.over-withdrawal-test
  (:require [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.over-withdrawal :as o]
            [prf.network.dag.v2.over-withdrawal-records :as rec]))
(def c (o/read-case o/case-path o/external-pin))
(def recs (o/read-records))
(def ctx (o/base-ctx c recs))

(deftest historical
  (is (= [70 70 50 50] (mapv :amount (:timeline (o/replay c)))))
  (is (= [0 70 70 70] (mapv :paid (:timeline (o/replay c)))))
  (is (= [:d1 :d1 :d2 :d2] (mapv :assessment (:timeline (o/replay c)))))
  (is (= [true true false false] (mapv :original-plan-covered? (:timeline (o/replay c)))))
  (is (= [0 0 0] (get-in (o/replay c) [:reversal :metrics])))
  (is (= [0 0 20] (get-in (o/replay c) [:branches 0 :metrics])))
  (is (thrown? Exception (o/shares c 51))))

(deftest concurrent
  (doseq [a [:pa :pb :pc] b [:pa :pb :pc] d [:pa :pb :pc] :when (= 3 (count (set [a b d])))]
    (is (= [20 20 20] (:metrics (o/exposure c 50 [a b d]))))
    (doseq [ids [[] [a] [a b] [a b d]]]
      (let [{:keys [paid open metrics]} (o/exposure c 50 ids)]
        (is (= 70 (+ open (reduce + paid))))
        (is (= 20 (last metrics)))
        (is (= (mapv #(get {:pa 10 :pb 6 :pc 4} %) ids)
               (mapv (zipmap [:pa :pb :pc] (:individual (o/exposure c 50 ids))) ids))))))
  (is (thrown? Exception (o/exposure c 50 [:pa :pa])))
  (is (thrown? Exception (o/exposure c 50 [:px]))))

(deftest reachability
  (is (:complete? (o/reach c :allocation 3)))
  (is (= '(:objection) (:missing (o/reach c :decision 3))))
  (is (:complete? (o/reach c :decision 4)))
  (is (= [false false false true] (mapv #(-> (o/archive c %) :diverse?) [1 2 3 4])))
  (is (= [[:repair-1 :open] [:repair-1 :closed]] (mapv #(:repair (o/archive c %)) [3 4])))
  (is (false? (:in-term (o/archive c 5))))
  (is (thrown? Exception (o/reach c :unregistered 3))))

(deftest integrity
  (is (thrown? Exception (o/read-case o/case-path "wrong")))
  (is (thrown? Exception (o/replay (assoc-in c [:approval :approved 0] 36))))
  (is (:gap (o/esap-context nil nil)))
  (let [file (java.io.File/createTempFile "changed" ".edn")]
    (try (spit file (str (slurp o/case-path) " "))
         (is (thrown? Exception (o/read-case (.getPath file) o/external-pin)))
         (finally (.delete file)))))

(def ^:private scenario-dir "examples/over-withdrawal/")
(defn- scenario [name] (o/read-scenario (str scenario-dir name)))

;; ------------------------------------------------------------ OW-01

(deftest ow-01-exact-vectors-and-rounding
  (is (= [35 21 14] (o/shares c 70)))
  (is (= [25 15 10] (o/shares c 50)))
  (is (= 70 (reduce + (o/shares c 70))) "conservation at F1")
  (is (thrown-with-msg? Exception #"rounding-rule-required" (o/shares c 51)))
  (is (= [26 15 10] (o/allocate :largest-remainder-v1 (:requests c) 51)))
  (is (= 51 (reduce + (o/allocate :largest-remainder-v1 (:requests c) 51))))
  (is (thrown-with-msg? Exception #"uncommitted-rounding-rule"
                        (o/allocate :bankers-v9 (:requests c) 51)))
  (is (= {:f1 (o/shares c 70) :f2 (o/shares c 50)} (:results recs))))

(deftest ow-01-scenario-admissibility
  (let [base (scenario "scenario-funding-51.edn")
        refused (fn [m] (:reason (o/run-scenario c (merge base m))))]
    (is (= :rejected (:status (o/run-scenario c base))))
    (is (= :rounding-rule-required (:reason (o/run-scenario c base))))
    (is (not (contains? (o/run-scenario c base) :delta)) "rejected overlays carry no values")
    (is (= :accepted (:status (o/run-scenario c (scenario "scenario-funding-51-largest-remainder.edn")))))
    (is (= :unknown-key (:reason (o/run-scenario c (assoc base :surprise 1)))))
    (is (= :uncommitted-rounding-rule (refused {:rounding :bankers-v9})))
    (is (= :base-mismatch (refused {:base-root "sha256:00"})))
    (is (= :unknown-policy (refused {:policy :nowhere})))
    (is (= :unknown-purpose (refused {:purposes [:nonsense]})))
    (is (= :unknown-revision (refused {:revision :f9})))
    (is (= :scenario-schema (refused {:schema :other})))))

;; ------------------------------------------------------------ OW-02

(deftest ow-02-six-orderings-and-every-prefix
  (let [r (o/order-invariance c)]
    (is (= 24 (:runs r)) "six orderings times four prefixes")
    (is (= 8 (:sets r)) "eight distinct surviving sets")
    (is (:invariant? r))
    (is (:table-matches? r))
    (doseq [[label _ expected] o/table-expected]
      (is (= expected (get-in r [:rows label])) (str "row " label)))))

(deftest ow-02-receipt-identity
  (is (thrown-with-msg? Exception #"duplicate-receipt" (o/exposure c 50 [:pa :pa])))
  (is (thrown-with-msg? Exception #"foreign-receipt" (o/exposure c 50 [:px])))
  (is (thrown-with-msg? Exception #"foreign-receipt" (o/exposure c 50 [:pa :px]))))

;; ------------------------------------------------------------ OW-03

(deftest ow-03-rollback-scopes
  (is (= [0 0 20] (:metrics (o/rollback c 50 :payments-void))) "no payouts, promises survive")
  (is (= 70 (:open (o/rollback c 50 :payments-void))))
  (is (= [20 20 20] (:metrics (o/rollback c 50 :approval-void))))
  (is (= [0 0 0] (:metrics (o/rollback c 50 :both-void))) "voiding both gives zero")
  (is (thrown-with-msg? Exception #"unknown-rollback-scope" (o/rollback c 50 :partial))))

;; ------------------------------------------------------------ OW-04

(deftest ow-04-replay-d1-at-known-cutoff
  (is (= :f1 (:selected (o/summary ctx 1 1))) "F2 is unknown at T1")
  (is (= :f2 (:selected (o/summary ctx 3 3))) "same effective tick: committed position decides")
  (is (= :f1 (:funding (o/as-of c 1 3))) "decision at T1 ignores F2 read at T3")
  (is (= :f2 (:funding (o/as-of c 3 3))))
  (is (some #{{:record :f2 :reason :unknown-at-decision-time}} (o/exclusions c 1)))
  (is (some #{{:record :pa :reason :known-after-decision}} (o/exclusions c 1)))
  (testing "D1 is unchanged by F2 and by later readers"
    (is (= (o/original-decision ctx)
           (o/original-decision (update ctx :funding #(vec (remove (fn [f] (= :f2 (:id f))) %))))))
    (is (= :match (:replay (o/examine-at c 1 3))))
    (is (= :match (:replay (o/examine-at c 1 4)))))
  (testing "D2 links to D1 and F2 to F1 by identity"
    (let [d2 (o/reassessment ctx 3)]
      (is (= :d2 (:id d2)))
      (is (= {:id :d1 :root (rec/record-root :decision (o/original-decision ctx))}
             (:reassesses d2)))
      (is (= {:id :f1 :root (rec/record-root :funding (first (:funding c)))}
             (:revises d2)))
      (is (= :f2 (get-in d2 [:selected :id])))
      (is (= [:f1 :f2] (:changed d2)))
      (is (= :reject-fresh-reliance (:conclusion d2))))))

;; ------------------------------------------------------------ OW-05

(deftest ow-05-remove-only-dissent
  (let [base (o/summary ctx 1 4)
        without (o/summary ctx 1 4 {:without #{:objection}})]
    (is (true? (:arithmetic-complete? without)) "arithmetic survives")
    (is (= (:d1 base) (:d1 without) :approve))
    (is (true? (:reasoning-complete? base)))
    (is (false? (:reasoning-complete? without)) "reasoning through the service fails"))
  (is (true? (:complete? (o/reach-recorded c :arithmetic 4 {:without #{:objection}}))))
  (is (false? (:complete? (o/reach-recorded c :historical-decision 4 {:without #{:objection}}))))
  (let [inf (o/influence ctx 1 4)]
    (is (= [:reasoning-complete?] (get-in inf [:objection :changes])))
    (is (true? (get-in inf [:objection :influential?]))))
  (testing "F2 is influential only when swapped"
    (let [inf (o/influence ctx 3 4)]
      (is (true? (get-in inf [:f2 :influential?])))
      (is (some #{:selected :reliance} (get-in inf [:f2 :changes]))))))

;; ------------------------------------------------------------ OW-07

(deftest ow-07-terminal-diversity-and-independent-control
  (let [v1 (o/subscription-view c 1 recs)
        v4 (o/subscription-view c 4 recs)]
    (is (= {:distinct 1 :required 2 :met? false} (:diversity v1)))
    (is (= {:distinct 2 :required 2 :met? true} (:diversity v4)))
    (is (= [:store-x :store-y] (:terminal-stores v4)))
    (is (= :unknown (:independent-control v1)))
    (is (= :unknown (:independent-control v4)) "distinct names are not distinct controllers")
    (is (= :archive-lead (:responsible v4)))
    (is (= :verified (get-in v1 [:retrieval :original-bytes]))
        "diversity noncompliance does not change retrieval")
    (is (= :missing (get-in (o/subscription-view c 3 recs) [:retrieval :original-bytes])))
    (is (= :missing-original (:trigger (o/subscription-view c 3 recs))))))

(deftest ow-07-control-and-cycle-claims
  (is (= :unknown (rec/control-status {} #{:store-x :store-y})))
  (is (= :established (rec/control-status {:controllers {:store-x :ops-1 :store-y :ops-2}}
                                          #{:store-x :store-y})))
  (is (= :not-established (rec/control-status {:controllers {:store-x :ops-1 :store-y :ops-1}}
                                              #{:store-x :store-y})))
  (let [cyclic {:schema :prf-ow-relationship-v1 :version 3 :effective [1 5] :known 2
                :edges [[:archive-lead :a] [:a :b] [:b :a]]}]
    (is (thrown-with-msg? Exception #"cyclic-claim" (rec/admit-relationship cyclic))))
  (is (thrown-with-msg? Exception #"^cycle$"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (update recs :edges conj [:allocation :reasoning])}))))

;; ------------------------------------------------------------ OW-08

(deftest ow-08-repair-obligation-identity-and-closure
  (let [req (o/repair-request c recs 3)
        led (o/ledger c recs)
        once (rec/issue [] req)]
    (is (= (rec/obligation-id {:parent :s1 :trigger :missing-original :type :restore-original-bytes})
           (:id (first once))))
    (is (= once (rec/issue once req)) "identical retry is idempotent")
    (is (= 1 (count (filter #(= :issued (:event %)) (rec/issue once req)))))
    (is (thrown-with-msg? Exception #"conflicting-terms"
                          (rec/issue once (assoc-in req [:terms :deadline] 9))))
    (is (thrown-with-msg? Exception #"unbound-funding"
                          (rec/issue [] (update req :terms dissoc :funding))))
    (is (= [:open] (map :status (vals (:repairs (o/subscription-view c 3 recs))))))
    (is (= [:closed] (map :status (vals (:repairs (o/subscription-view c 4 recs))))))
    (is (= 2 (count led)) "one issuance and one closure are kept as history")
    (testing "closure needs recipient and replacement evidence"
      (let [no-recipient (assoc-in recs [:repair-events 1 :evidence :recipient] :someone-else)
            no-replacement (assoc-in recs [:repair-events 1 :evidence :replacement-version] 9)
            state (fn [r] (first (vals (:repairs (o/subscription-view c 4 r)))))]
        (is (= :open (:status (state no-recipient))))
        (is (= :open (:status (state no-replacement))))
        (is (some :rejected? (:events (state no-recipient))))))
    (testing "expiry keeps the open obligation"
      (let [open-only (assoc recs :repair-events [{:event :issued :known 3}])
            after (o/subscription-view c 5 open-only)]
        (is (false? (:in-term after)))
        (is (= [:open] (map :status (vals (:repairs after)))))
        (is (= 1 (count (:events (first (vals (:repairs after)))))))))))

;; ------------------------------------------------------------ OW-09

(deftest ow-09-policy-change-identity-and-delta
  (let [overlay (scenario "scenario-reasoning-gated.edn")
        r (o/run-scenario c overlay)
        gated (o/scenario-ctx c recs overlay)]
    (is (= :accepted (:status r)))
    (is (= [{:at [1 3] :key :d1 :baseline :approve :scenario :deny}] (:delta r)))
    (is (not= (:policy-identity r) (:baseline-policy-identity r)))
    (is (= (rec/record-root :policy (get-in recs [:policies :reasoning-gated-v2]))
           (:policy-identity r)))
    (is (not= (:identity r) (:case-identity r)))
    (testing "the historical replay still uses the original policy"
      (is (= :approve (:d1 (o/summary ctx 1 3))))
      (is (= :deny (:d1 (o/summary gated 1 3))))
      (is (= :approve (get-in (o/original-decision ctx) [:conclusion])))
      (is (= (o/policy-identity (get-in recs [:policies :whole-shares-and-full-cover-v1]))
             (get-in (o/original-decision ctx) [:policy :root]))))))

(deftest ow-09-reassessment-policy-change
  (let [overlay (scenario "scenario-reliance-tolerant.edn")
        r (o/run-scenario c overlay)
        tolerant (o/scenario-ctx c recs overlay)]
    (is (= :accepted (:status r)))
    (is (= [{:at [3 4] :key :reliance :baseline :reject-fresh-reliance :scenario :permit}] (:delta r)))
    (is (not= (:policy-identity r) (:baseline-policy-identity r)))
    (testing "D1 and the historical replay are untouched"
      (is (= :approve (:d1 (o/summary tolerant 1 3))))
      (is (= (:conclusion (o/original-decision ctx)) (:conclusion (o/original-decision tolerant))))
      (is (= :reject-fresh-reliance (:reliance (o/summary ctx 3 4)))))))

;; ------------------------------------------------------------ OW-12

(deftest ow-12-decision-1-with-readers-3-and-4
  (let [t3 (o/examine-at c 1 3)
        t4 (o/examine-at c 1 4)]
    (is (= [:f1 :f1] [(:funding (o/as-of c 1 3)) (:funding (o/as-of c 1 4))]))
    (is (= [false true] [(:reasoning-visible (o/as-of c 1 3)) (:reasoning-visible (o/as-of c 1 4))]))
    (is (= (:conclusions t3) (:conclusions t4) {:d1 :approve :reliance :permit}))
    (is (= (select-keys (:premises t3) [:p1 :p2 :p3 :p4])
           (select-keys (:premises t4) [:p1 :p2 :p3 :p4])))
    (is (= [true true false true] (mapv #(:complete? (o/reach-recorded c :reasoning %)) [1 2 3 4])))
    (is (= :missing (get-in (o/reach-recorded c :reasoning 4 {:without #{:objection}})
                            [:members :objection :status]))
        "a withheld member reads as missing")))

;; ------------------------------------------- OW-01/12: unknown never satisfies a gate

(deftest unknown-evidence-cannot-satisfy-a-gate
  (let [r (o/reach-recorded c :arithmetic 4 {:probes []})]
    (is (false? (:complete? r)))
    (is (= :unobserved (get-in r [:members :requests :status]))))
  (let [r (o/reach-recorded c :arithmetic 4 {:probes [{:member :f1 :reader :auditor :at 1 :status :denied}]})]
    (is (= :denied (get-in r [:members :f1 :excluded])))
    (is (false? (:complete? r))))
  (let [probes (conj (:probes recs) {:member :f1 :reader :auditor :at 1 :status :verified
                                     :root "sha256:00"})
        r (o/reach-recorded c :arithmetic 4 {:probes probes})]
    (is (= :corrupt (get-in r [:members :f1 :status])) "later position wins, root mismatch"))
  (is (thrown-with-msg? Exception #"unknown-status"
                        (o/reach-recorded c :arithmetic 4
                                          {:probes [{:member :requests :reader :auditor :at 1
                                                     :status :bogus}]}))))

;; -------------------------------------------- negative controls: purpose index

(deftest purpose-index-negative-controls
  (is (thrown-with-msg? Exception #"unknown-purpose" (o/reach-recorded c :nonsense 4)))
  (is (thrown-with-msg? Exception #"unknown-node"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (assoc-in recs [:purposes :arithmetic :requires]
                                                              [:requests :ghost])})))
  (is (thrown-with-msg? Exception #"missing-membership"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (update recs :nodes dissoc :f1)})))
  (is (thrown-with-msg? Exception #"ambiguous-revision"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (assoc-in recs [:nodes :f1]
                                                              [{:version "1" :root "sha256:00"}
                                                               {:version "2" :root "sha256:01"}])})))
  (is (thrown-with-msg? Exception #"unreachable-member"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (assoc-in recs [:purposes :arithmetic :requires]
                                                              [:objection])})))
  (is (thrown-with-msg? Exception #"^cycle$"
                        (o/reach-recorded c :arithmetic 4
                                          {:records (update recs :edges conj [:allocation :reasoning])})))
  (is (empty? (:missing (o/reach-recorded c :arithmetic 1 {:without #{}})))))

(deftest ow-positive-probe-retrieval-at-reader-cutoffs
  (let [objection (fn [t] (get-in (o/reach-recorded c :reasoning t) [:members :objection :status]))]
    (is (= [:verified :verified :missing :verified] (mapv objection [1 2 3 4])))))
