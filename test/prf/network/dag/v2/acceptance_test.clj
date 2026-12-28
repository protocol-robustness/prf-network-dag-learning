(ns prf.network.dag.v2.acceptance-test
  "Acceptance matrix 01-21 from PRF Network DAG Learning V2 section 10.
   These are teaching-fixture assertions, not a verified researcher
   integration."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.cli :as cli]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.integration :as integration]
            [prf.network.dag.v2.report :as report]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.simulate :as sim]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.support :as s]
            [prf.network.dag.v2.transport :as t]
            [prf.network.dag.v2.util :as u]
            [prf.network.dag.v2.verify :as verify]))

(defn- bedn [dir path] ((:read-edn (bundle/read-bundle dir)) path))
(defn- tmp-store [] (a/open-store! (u/temp-dir "prf-t-")))
(defn- research [] (fx/build-research))
(defn- populated [ids]
  (let [r (research) st (tmp-store)] (sim/populate-store! st r ids) [st r]))

;; ---------------------------------------------------------------- DAG-01

(deftest t01-republish-identical-content
  (let [r1 (research) r2 (research) st (tmp-store)]
    (is (= (into {} (map (fn [[k v]] [k (:root v)]) r1)) (into {} (map (fn [[k v]] [k (:root v)]) r2))))
    (is (= :created (:status (a/publish! st (r1 :Q)))))
    (is (= :exists (:status (a/publish! st (r2 :Q)))))
    (is (= 1 (count (a/artifact-roots st))))
    (is (= 1 (count (filter #(.isFile ^java.io.File %) (file-seq (io/file (:dir st) "objects"))))))
    (testing "no duplicate contribution to economic liability"
      (let [p (s/programme)] (is (= 1000 (ret/max-liability p)))))
    (testing "a different body under an occupied root is rejected"
      (let [bad (assoc-in (r1 :Q) [:bodies "question.edn"] (u/utf8 "{:tampered true}"))]
        (is (= :rejected (:status (a/publish! st bad))))))))

(deftest t02-relocate-mirror-then-edit-evidence
  (let [[st r] (populated fx/funded-ids)
        q (:root (r :Q))
        p1 (t/start-provider! :E st) rd1 (tmp-store)
        _ (is (= :ok (:outcome (t/fetch-artifact! rd1 p1 q))))
        _ ((:stop! p1))
        p2 (t/start-provider! :E st) rd2 (tmp-store)]
    (try
      (is (not= (:base p1) (:base p2)))
      (is (= :ok (:outcome (t/fetch-artifact! rd2 p2 q))))
      (is (java.util.Arrays/equals ^bytes (a/read-manifest-bytes rd1 q) ^bytes (a/read-manifest-bytes rd2 q)))
      (finally ((:stop! p2))))
    (testing "editing evidence changes the root"
      (let [edited (a/build-artifact {:type :question :subject "Q: sponsor question and scope"
                                      :bodies {"question.edn" (str (String. ^bytes (get-in r [:Q :bodies "question.edn"]) "UTF-8") " ")}})]
        (is (not= q (:root edited)))))))

(deftest t03-corrupt-oversized-and-path-escaping
  (let [[st r] (populated [:Q :I])
        q (r :Q)
        qdigest (get-in q [:manifest :components 0 :digest])
        srv (t/start-server! st)
        p (t/http-provider :S (:base srv))]
    (try
      (testing "corrupted bytes are not promoted"
        (a/corrupt-object! st qdigest (u/utf8 "{:corrupt true}"))
        (let [rd (tmp-store) rc (t/fetch-artifact! rd p (:root q))]
          (is (= :mismatch (:outcome rc)))
          (is (not (a/has-artifact? rd (:root q))))
          (is (empty? (a/artifact-roots rd)))))
      (testing "oversized bodies are refused with a specific outcome"
        (a/corrupt-object! st qdigest (byte-array (* 300 1024) (byte 65)))
        (let [rd (tmp-store) rc (t/fetch-artifact! rd p (:root q))]
          (is (= :oversized (:outcome rc)))
          (is (empty? (a/artifact-roots rd)))))
      (testing "path-escaping component names are refused before any write"
        (let [bad {:schema a/schema :type :other :subject "escape"
                   :components [{:name "../escape.edn" :digest (u/digest (u/utf8 "x")) :length 1 :media "application/edn"}]
                   :dependencies []}
              root (a/artifact-root bad)
              rd (tmp-store)]
          (u/write-new! (u/path (:dir st) "artifacts" (str (u/hex-of root) ".edn")) (a/manifest-bytes bad))
          (let [rc (t/fetch-artifact! rd p root)]
            (is (= :malformed (:outcome rc)))
            (is (= :manifest/unsafe-component-name (:detail rc))))
          (is (not (u/exists? (u/path (:dir rd) ".." "escape.edn"))))
          (is (= :rejected (:status (a/publish! rd {:root root :manifest bad :bodies {"../escape.edn" (u/utf8 "x")}}))))))
      (testing "no arbitrary reads over HTTP"
        (let [c (java.net.http.HttpClient/newHttpClient)
              req (-> (java.net.http.HttpRequest/newBuilder (java.net.URI/create (str (:base srv) "/objects/%2e%2e/%2e%2e/etc/passwd"))) .build)
              resp (.send c req (java.net.http.HttpResponse$BodyHandlers/ofString))]
          (is (= 404 (.statusCode resp)))
          (is (not (str/includes? (.body resp) "root:")))))
      (testing "the server is read-only"
        (let [c (java.net.http.HttpClient/newHttpClient)
              req (-> (java.net.http.HttpRequest/newBuilder (java.net.URI/create (str (:base srv) "/objects/" qdigest)))
                      (.POST (java.net.http.HttpRequest$BodyPublishers/ofString "x")) .build)]
          (is (= 405 (.statusCode (.send c req (java.net.http.HttpResponse$BodyHandlers/ofString)))))))
      (finally ((:stop! srv))))))

(deftest t04-admission-denied-even-when-bytes-match
  (let [r (research) st (tmp-store) kp (a/keypair-from-seed "researcher:alice")
        signers {"researcher:alice" (a/public-key-b64 kp)}
        q (:root (r :Q))]
    (a/publish! st (r :Q))
    (is (some? (a/load-artifact st q)) "bytes verify")
    (testing "missing envelope"
      (is (= [:admission/missing-envelope] (:reasons (a/admit st q {:trusted-signers signers})))))
    (testing "missing disclosure"
      (a/store-envelope! st (a/sign-envelope q "researcher:alice" kp {:approved? false}))
      (let [adm (a/admit st q {:trusted-signers signers :required-signer "researcher:alice"})]
        (is (not (:admitted? adm)))
        (is (some #{:admission/missing-disclosure} (:reasons adm)))
        (is (:fixture-only? adm))))
    (testing "wrong required signer"
      (a/remove-envelope! st q)
      (a/store-envelope! st (a/sign-envelope q "researcher:alice" kp {:approved? true}))
      (is (:admitted? (a/admit st q {:trusted-signers signers :required-signer "researcher:alice"})))
      (let [adm (a/admit st q {:trusted-signers signers :required-signer "researcher:bob"})]
        (is (not (:admitted? adm)))
        (is (some #{:admission/wrong-signer} (:reasons adm)))))))

;; ---------------------------------------------------------------- DAG-02

(deftest t05-stop-alice-and-remove-author-access
  (let [{:keys [dirs]} (s/connected-run)
        rc (bedn (dirs 2) "stage-02/receipts.edn")
        ind (bedn (dirs 2) "stage-02/independence.edn")
        a-root (get-in (bedn (dirs 1) "index.edn") [:artifacts :A])]
    (is (:alice-stopped? rc))
    (is (:alice-store-removed? rc))
    (doseq [k [:reader-from-E :reader-from-F]]
      (is (= 3 (get-in rc [k :verified])))
      (is (= (get-in rc [k :expected]) (get-in rc [k :verified])))
      (is (= a-root (get-in rc [k :root]))))
    (is (= [:E] (distinct (map :served-by (vals (get-in rc [:reader-from-E :receipts]))))) "E served its own reader")
    (is (= [:F] (distinct (map :served-by (vals (get-in rc [:reader-from-F :receipts]))))))
    (testing "relocation and one-mirror removal keep serving the same root"
      (is (= 3 (get-in rc [:relocation :verified])))
      (is (= 3 (get-in rc [:one-mirror-removed :verified]))))
    (testing "topology is reported separately from simulated eligibility"
      (is (= :process (get-in ind [:actual-topology :E :mode])))
      (is (= :single (get-in ind [:actual-topology :E :operator])))
      (is (= :group/e (get-in ind [:simulated-eligibility :E :control-group]))))))

(deftest t06-common-controller-is-one-group
  (let [five (for [i (range 5)] {:id (keyword (str "endpoint-" i)) :controller :acme})
        unknown (conj (vec (take 1 five)) {:id :mystery :controller nil})]
    (is (= 1 (:groups (ret/assess-independence five))))
    (is (not (:second-slot-qualifies? (ret/assess-independence five))))
    (is (not (:second-slot-qualifies? (ret/assess-independence unknown))))
    (is (= [:mystery] (:unknown-endpoints (ret/assess-independence unknown))))
    (testing "the second funded slot is denied"
      (let [topo (assoc s/topology :providers {:E {:control-group :acme} :F {:control-group :acme}})
            ex (try (s/programme s/raw-policy topo) (catch clojure.lang.ExceptionInfo e e))]
        (is (some #{:independence/shared-control-group} (:errors (ex-data ex)))))
      (let [topo (assoc s/topology :providers {:E {:control-group :a} :F {:control-group :unknown}})
            ex (try (s/programme s/raw-policy topo) (catch clojure.lang.ExceptionInfo e e))]
        (is (some #{:independence/unknown-relationship} (:errors (ex-data ex))))))))

(deftest t07-remove-shared-input-and-introduce-cycle
  (let [r (research) idx (fx/build-index r)
        store (tmp-store)
        _ (sim/populate-store! store r [:Q :A :B :C :D])         ; I is gone everywhere
        srv (t/start-provider! :S store)
        work (u/temp-dir "prf-t7-")]
    (try
      (let [probe (sim/graph-probe work 1 idx (get-in idx [:artifacts :D]) [srv] {:c-root (get-in idx [:artifacts :C])})
            cov (report/coverage {:index idx :graph-probes [probe]} :D 1)]
        (is (= [(get-in idx [:artifacts :I])] (:incomplete cov)) "I is counted once")
        (is (= "5/6" (:coverage cov)))
        (is (= ["A" "B" "D"] (:affected-conclusions cov)) "impacted descendants")
        (is (= 1 (count (filter #(= (get-in idx [:artifacts :I]) (:root %)) (:failed-attempts cov))))))
      (finally ((:stop! srv))))
    (testing "a cyclic expected graph is rejected, never reported as covered"
      (let [q (get-in idx [:artifacts :Q]) d (get-in idx [:artifacts :D])
            cyc (update idx :edges conj [q d])]
        (is (fx/cycle? (:edges cyc)))
        (is (not (fx/cycle? (:edges idx))))
        (let [cov (report/coverage {:index cyc :graph-probes []} :D 1)]
          (is (= :unknown (:completeness cov)))
          (is (= :index/cyclic (:reason cov))))))))

(deftest t08-remove-c-from-f-only
  (let [r (research)
        e (tmp-store) f (tmp-store)
        _ (sim/populate-store! e r fx/funded-ids)
        _ (sim/populate-store! f r fx/ids)
        c (:root (r :C))
        _ (a/remove-artifact! f c)
        pe (t/start-provider! :E e) pf (t/start-provider! :F f)]
    (try
      (let [res (t/fetch-closure! (tmp-store) [pf pe] c)
            v (get-in res [:results c])]
        (is (= :verified (:status v)))
        (is (= :E (:served-by v)) "reader succeeds via E")
        (is (= [:absent :ok] (map :outcome (:attempts v))) "F's failed attempt is visible"))
      (finally ((:stop! pe)) ((:stop! pf)))))
  (testing "F receives no credit for E's response"
    (let [{:keys [dirs]} (s/connected-run)
          led (bedn (dirs 3) "stage-03/ledger.edn")
          final (last led)
          f3 (some #(when (and (= :F (:provider %)) (= 3 (:epoch %))) %) (:entries final))
          e3 (some #(when (and (= :E (:provider %)) (= 3 (:epoch %))) %) (:entries final))]
      (is (= {:earned 0 :returned 50 :reason :provider-failure} (select-keys f3 [:earned :returned :reason])))
      (is (= 50 (:earned e3))))))

;; ---------------------------------------------------------------- DAG-03

(deftest t09-golden-run-twice
  (let [{:keys [dirs]} (s/connected-run)
        led (bedn (dirs 3) "stage-03/ledger.edn")
        sum (:providers (last led))
        again (s/extra-retention "03-again" nil)
        led2 (bedn (:out again) "stage-03/ledger.edn")]
    (is (= {:earned 500 :returned 0} (select-keys (:E sum) [:earned :returned])))
    (is (= {:earned 400 :returned 100} (select-keys (:F sum) [:earned :returned])))
    (is (= 1000 (+ 500 400 100)))
    (is (empty? (:failures again)))
    (is (= led led2) "same deterministic projection")
    (testing "no duplicate payment"
      (let [programme (bedn (dirs 3) "stage-03/programme.edn")
            evidence {:observations (bedn (dirs 3) "stage-03/observations.edn") :challenges [] :dispositions []}
            ledger (ret/ledger-at programme evidence 11)
            p1 (ret/settle ledger {})
            p2 (ret/settle ledger p1)]
        (is (= p1 p2))
        (is (= 900 (ret/paid-total p2)))
        (is (= 18 (count p2)))
        (is (:reconciled? (ret/balances programme ledger p2 11)))))
    (testing "closing balances"
      (is (= {:future 600 :held 0 :earned-unpaid 300 :paid 0 :returned 100} (select-keys (:balances (nth led 4)) [:future :held :earned-unpaid :paid :returned])))
      (is (= {:provider-failure 100} (:reasons (last led))))
      (is (= 18 (+ (get-in (last led) [:providers :E :earned-slots]) (get-in (last led) [:providers :F :earned-slots]))))
      (is (= 2 (get-in (last led) [:providers :F :failed-slots]))))))

(deftest t10-invalid-evidence-is-rejected-without-disturbing-valid
  (let [p (s/programme)
        good (s/obs :E :obs-1 1 s/all-ok)
        replay (assoc (s/obs :E :obs-2 1 s/all-ok) :probe-id (:probe-id good) :observation-id "o-replay")
        self (s/obs :F :obs-1 1 s/all-ok)
        self (assoc self :observer :F :observation-id "o-self" :probe-id "p-self")
        other-set (assoc (s/obs :E :obs-2 2 s/all-ok {:set-root "OTHER"}) :observation-id "o-set" :probe-id "p-set")
        wrong-epoch (assoc (s/obs :E :obs-2 2 s/all-ok {:observed-epoch 3}) :observation-id "o-epoch" :probe-id "p-epoch")
        same-group (assoc-in (s/obs :E :obs-1 3 s/all-ok) [:observer] :obs-1)
        evidence {:observations [good replay self other-set wrong-epoch]}
        led (ret/ledger-at p evidence 1)
        rej (into {} (map (juxt :observation-id :reasons) (:prepared-rejections led)))]
    (is (some #{:replay} (rej "o-replay")))
    (is (some #{:self-observation} (rej "o-self")))
    (is (some #{:wrong-set} (rej "o-set")))
    (is (some #{:wrong-epoch} (rej (:observation-id wrong-epoch))))
    (testing "the valid observation still earns exactly once"
      (is (= 50 (get-in led [:latest ["prog" "t1" 1 1] :earned]))))
    (testing "absence alone is undetermined, not a failure"
      (is (= :held (get-in led [:latest ["prog" "t1" 2 1] :state])) "slot 2 has no evidence"))
    (testing "a same-control-group observer is a self-observation"
      (let [topo (assoc s/topology :observers {:obs-1 {:control-group :group/e} :obs-2 {:control-group :group/obs-2}})
            p2 (s/programme s/raw-policy topo)
            led2 (ret/ledger-at p2 {:observations [(s/obs :E :obs-1 1 s/all-ok)]} 1)]
        (is (some #{:self-observation} (get-in led2 [:prepared-rejections 0 :reasons])))))))

(deftest t11-omit-observer-then-resolve-or-expire
  (let [outage (s/extra-retention "03-outage" "uncertainty-outage")
        late (s/extra-retention "03-late" "uncertainty-late-success")
        golden (:led (let [{:keys [dirs]} (s/connected-run)] {:led (bedn (dirs 3) "stage-03/ledger.edn")}))
        l (bedn (:out outage) "stage-03/ledger.edn")]
    (testing "expire branch"
      (is (empty? (:failures outage)))
      (is (= {:future 700 :held 50 :earned-unpaid 250 :returned 0} (select-keys (:balances (nth l 3)) [:future :held :earned-unpaid :returned])))
      (is (= {:future 600 :held 0 :earned-unpaid 300 :returned 100} (select-keys (:balances (nth l 4)) [:future :held :earned-unpaid :returned])))
      (is (= {:unproven 50 :provider-failure 50} (:reasons (nth l 4)))))
    (testing "resolve branch"
      (is (empty? (:failures late)))
      (let [l2 (bedn (:out late) "stage-03/ledger.edn")]
        (is (= {:earned 450 :returned 50} (select-keys (get-in (last l2) [:providers :F]) [:earned :returned])))
        (is (= 950 (+ (get-in (last l2) [:providers :E :earned]) (get-in (last l2) [:providers :F :earned]))))))
    (testing "branches never alter the golden run"
      (is (= 400 (get-in (last golden) [:providers :F :earned]))))))

(deftest t12-overbook-or-assign-twice
  (let [p (s/programme) before (ret/balances p (ret/empty-ledger) {} 0)
        attempt (fn [topo policy] (try (s/programme policy topo) :accepted (catch clojure.lang.ExceptionInfo e (:errors (ex-data e)))))]
    (is (some #{:budget/overbooked} (attempt s/topology (assoc s/raw-policy :budget 900))))
    (is (some #{:assignment/overlapping-slot-claim}
              (attempt (update s/topology :assignments conj {:slot 1 :provider :F :commitment-id "dup"}) s/raw-policy)))
    (is (some #{:assignment/duplicate-commitment}
              (attempt (assoc-in s/topology [:assignments 1 :commitment-id] "commitment-E") s/raw-policy)))
    (is (some #{:assignment/slot-out-of-range}
              (attempt (assoc-in s/topology [:assignments 1 :slot] 3) s/raw-policy)))
    (is (= before (ret/balances p (ret/empty-ledger) {} 0)) "no balance changed")
    (is (thrown? clojure.lang.ExceptionInfo (ret/resolve-policy (dissoc s/raw-policy :budget))))))

(deftest t13-retry-interruption-and-duplicate-delivery
  (let [p (s/programme)
        led (ret/ledger-at p {:observations (s/golden-observations)} 11)
        interrupted (try (ret/settle led {} {:fail-after 3}) (catch clojure.lang.ExceptionInfo e (ex-data e)))]
    (is (= :settle/interrupted (:reason interrupted)))
    (is (= 3 (count (:payments interrupted))))
    (testing "conservation holds with recorded eligibility but a partial set of receipts"
      (is (:reconciled? (ret/balances p led (:payments interrupted) 11))))
    (let [done (ret/settle led (:payments interrupted))
          dup (reduce ret/deliver-receipt done (vals done))]
      (is (= 18 (count done)))
      (is (= 900 (ret/paid-total done)))
      (is (= done dup) "duplicate delivery changes nothing")
      (is (= done (ret/settle led done)) "replay of the same keys pays nothing more")
      (doseq [c (range 0 12)]
        (let [lc (ret/ledger-at p {:observations (s/golden-observations)} c)]
          (is (:reconciled? (ret/balances p lc (ret/settle lc {}) c)) (str "cutoff " c)))))
    (testing "conflicting write for an economic key fails with a reference to the original"
      (let [e (get-in led [:latest ["prog" "t1" 1 1]])
            ex (try (ret/post led (assoc e :earned 49 :returned 1)) (catch clojure.lang.ExceptionInfo x x))]
        (is (= :ledger/conflicting-entry (:reason (ex-data ex))))
        (is (= (:entry-id e) (:original (ex-data ex))))
        (is (= led (ret/post led e)) "an exact retry returns the existing result")))))

;; ---------------------------------------------------------------- DAG-04

(defn- challenge-fixture
  "Epoch 5: only one F observation survives, so a challenge decides the slot."
  [& [challenge-extra dispositions]]
  (let [p (s/programme)
        base (s/without (s/golden-observations) #(and (= :F (:provider %)) (= 5 (:epoch %)) (= :obs-2 (:observer %))))
        target "o-F-obs-1-5"
        ch (merge {:challenge-id "ch-1" :target {:observation-id target} :policy-root (:policy-root p)
                   :reason :wrong-bytes-claimed :challenger :E :received-at 5} challenge-extra)]
    {:p p :ch ch :evidence {:observations base :challenges [ch] :dispositions (vec dispositions)}}))

(deftest t14-defective-challenge-and-valid-dispute
  (let [{:keys [p evidence ch]} (challenge-fixture)
        at5 (fn [ev c] (ret/ledger-at p ev c))]
    (testing "a valid unresolved dispute holds only the affected open slot"
      (let [l (at5 evidence 5)]
        (is (= :held (get-in l [:latest ["prog" "t1" 2 5] :state])))
        (is (= 50 (get-in l [:latest ["prog" "t1" 2 5] :held])))
        (is (= :final (get-in l [:latest ["prog" "t1" 1 5] :state])) "the other slot is untouched")
        (is (= 50 (:held (ret/balances p l {} 5))))))
    (testing "defective submissions have no effect"
      (doseq [bad [{:policy-root "sha256:wrong"} {:reason :because} {:target {:observation-id "nope"}} {:challenger :stranger}]]
        (let [{:keys [evidence]} (challenge-fixture bad)
              l (at5 evidence 5)]
          (is (= :final (get-in l [:latest ["prog" "t1" 2 5] :state])) (pr-str bad))
          (is (= 1 (count (:defective-challenges l)))))))))

(deftest t15-uphold-reject-or-conflict
  (let [disp (fn [id reviewer kind at] {:challenge-id id :reviewer reviewer :disposition kind :received-at at :reason :review})
        run (fn [ds c] (let [{:keys [p evidence]} (challenge-fixture nil ds)]
                         (ret/ledger-at p evidence c)))
        entry (fn [l] (select-keys (get-in l [:latest ["prog" "t1" 2 5]]) [:state :earned :returned :held :reason]))]
    (testing "rejected objection: the observation stands and the slot earns"
      (is (= {:state :final :earned 50 :returned 0 :held 0 :reason :complete-retrieval}
             (entry (run [(disp "ch-1" :reviewer-1 :rejected 5)] 6)))))
    (testing "upheld objection: evidence is removed, absence alone is unproven"
      (is (= :unproven (:reason (entry (run [(disp "ch-1" :reviewer-1 :upheld 5)] 6)))))
      (is (= 50 (:returned (entry (run [(disp "ch-1" :reviewer-1 :upheld 5)] 6))))))
    (testing "conflicting valid dispositions stay held until the deadline"
      (let [ds [(disp "ch-1" :reviewer-1 :upheld 5) (disp "ch-1" :reviewer-1 :rejected 5)]]
        (is (= :held (:state (entry (run ds 5)))))
        (is (= {:state :final :returned 50 :reason :unproven} (select-keys (entry (run ds 6)) [:state :returned :reason])))))
    (testing "a disposition is applied once and an affected party cannot review"
      (let [twice [(disp "ch-1" :reviewer-1 :rejected 5) (disp "ch-1" :reviewer-1 :rejected 6)]]
        (is (= 50 (:earned (entry (run twice 6))))))
      (is (= :held (:state (entry (run [(disp "ch-1" :E :rejected 5)] 5)))) "provider-party reviewer is ignored"))))

;; ---------------------------------------------------------------- DAG-05

(deftest t16-lose-c-from-all-serving-sources
  (let [{:keys [dirs]} (s/connected-run)
        rep (bedn (dirs 4) "stage-04/report.edn")
        c11 (:coverage-11 rep)
        idx (bedn (dirs 4) "index.edn")
        d-root (get-in idx [:artifacts :D])
        d-manifest (a/read-manifest (a/open-store! (u/path (str (dirs 4) ".nope"))) d-root)]
    (is (= "5/6" (:coverage c11)))
    (is (= :pass (get-in c11 [:a-replay :status])) "original arithmetic still passes")
    (is (not (:fully-examinable? c11)))
    (is (= [[ "D" "C"]] (:missing-paths c11)))
    (is (= 0 (:serving-archives-with-c c11)))
    (is (some #{d-root} (:verified c11)) "D itself is still retrievable")
    (testing "dissent edge preserved in D's own identity"
      (is (some #{(get-in idx [:artifacts :C])} (map second (filter #(= d-root (first %)) (:edges idx))))))
    (testing "failed attempts are listed for every archive"
      (is (= #{:E :F} (set (map :provider (:failed-attempts c11))))))
    (is (nil? d-manifest))))

(deftest t17-recover-wrong-then-correct-bytes
  (let [{:keys [dirs]} (s/connected-run)
        hist (bedn (dirs 4) "stage-04/recovery.edn")
        wrong (some #(when (= :wrong-copy-attempt (:step %)) %) hist)
        ok (some #(when (= :authorised-recovery (:step %)) %) hist)
        rep (bedn (dirs 4) "stage-04/report.edn")]
    (is (= :mismatch (:outcome wrong)))
    (is (:quarantined? wrong))
    (is (not (:promoted? wrong)))
    (is (= "5/6" (:coverage-after wrong)))
    (is (false? (:same-root-as-c? wrong)) "a legitimate revision gets a new identity")
    (is (= :ok (get-in ok [:receipt :outcome])))
    (is (= 0 (:credit-under-expired-commitment ok)))
    (is (= "6/6" (get-in rep [:coverage-12 :coverage])))
    (is (= 1 (get-in rep [:coverage-12 :serving-archives-with-c])))
    (testing "the same historical ledger and no extra credits"
      (is (= (bedn (dirs 4) "stage-03/ledger.edn") (:ledger (bedn (dirs 4) "projection.edn"))))
      (is (:same-ledger-after-recovery? (bedn (dirs 4) "projection.edn"))))
    (testing "the section 8 table"
      (is (= [["6/6" 2] ["6/6" 1] ["6/6" 2] ["5/6" 0] ["6/6" 1]]
             (map (juxt :verified :serving-with-c) (:table rep))))
      (is (= [2 3 5 11 12] (map :cutoff (:table rep))))
      (is (= [true true true false true] (map :d-examinable? (:table rep)))))))

(deftest t18-reevaluate-identical-observations-by-component
  (let [p (s/programme)
        cf (ret/with-policy p (assoc s/raw-policy :pricing :component :component-prices {:Q 20 :I 10 :A 10 :C 10}))
        evidence {:observations (s/golden-observations)}
        l1 (ret/ledger-at p evidence 11) l2 (ret/ledger-at cf evidence 11)
        s2 (ret/provider-summary l2)
        cmp (ret/compare-policies l1 l2)]
    (is (not= (:policy-root p) (:policy-root cf)))
    (is (= {:earned 500 :returned 0} (select-keys (:E s2) [:earned :returned])))
    (is (= {:earned 480 :returned 20} (select-keys (:F s2) [:earned :returned])))
    (is (= 980 (reduce + (map :earned (vals s2)))))
    (is (= 20 (:returned-b cmp)))
    (is (= 80 (Math/abs (long (:earned-difference cmp)))))
    (is (:counterfactual? cmp))
    (testing "no additional transfer from the counterfactual"
      (is (= 900 (ret/paid-total (ret/settle l1 {}))))
      (is (:counterfactual? cf)))
    (testing "the bundle records the counterfactual with no payments"
      (let [{:keys [dirs]} (s/connected-run)
            c (bedn (dirs 3) "stage-03/counterfactual.edn")]
        (is (= :none (:payments c)))
        (is (= 20 (:returned-b c)))))))

(deftest t19-replay-from-bundle-alone-and-mutation
  (let [{:keys [dirs r4]} (s/connected-run)
        dir (dirs 4)]
    (testing "author and reader work directories are gone; the bundle alone replays"
      (doseq [n [1 2 3 4]] (is (not (u/exists? (str (dirs n) ".work")))))
      (let [res (verify/verify-bundle dir {:expect-root (:root r4)})]
        (is (:valid? res) (pr-str (remove :ok? (:checks res))))
        (is (every? :ok? (:checks res)))))
    (let [copy (str (u/temp-dir "prf-t19-") "/mut")
          b (bundle/read-bundle dir)
          obs-text (String. ^bytes ((:read b) "stage-03/observations.edn") "UTF-8")
          mutated (str/replace-first obs-text ":ok" ":absent")
          files (assoc (bundle/carry-forward b) "stage-03/observations.edn" mutated)]
      (is (not= obs-text mutated))
      (testing "re-sealed mutation fails against the trusted bundle root"
        (let [res2 (bundle/write-bundle! copy {:files files :stage 4 :provenance {:mutated true}})
              v (verify/verify-bundle copy {:expect-root (:root r4)})]
          (is (not= (:root res2) (:root r4)))
          (is (not (:valid? v)))
          (is (some #{:bundle/untrusted-root} (get-in v [:checks 0 :detail :errors])))
          (testing "and the ledger no longer replays even without a trusted root"
            (let [v2 (verify/verify-bundle copy)]
              (is (not (:valid? v2)))
              (is (not (:ok? (some #(when (= :ledger-replay (:check %)) %) (:checks v2)))))))))
      (testing "an in-place edit breaks the bound file digest"
        (let [copy2 (str (u/temp-dir "prf-t19b-") "/mut")]
          (bundle/write-bundle! copy2 {:files (bundle/carry-forward b) :stage 4 :provenance {}})
          (spit (str copy2 "/stage-03/observations.edn") mutated)
          (let [v (verify/verify-bundle copy2)]
            (is (not (:valid? v)))
            (is (some #{:bundle/file-mismatch} (get-in v [:checks 0 :detail :errors])))))))))

(deftest t20-historical-queries-and-missing-index
  (let [{:keys [dirs]} (s/connected-run)
        b (bundle/read-bundle (dirs 4))
        run (verify/load-run b)
        ctx {:index (:index run) :graph-probes (:graph-probes run)}]
    (is (= "5/6" (:coverage (report/coverage ctx :D 11))) "11 is queried again after 12")
    (is (= "6/6" (:coverage (report/coverage ctx :D 12))))
    (testing "the historical answer does not change once 12 is recorded"
      (is (= (report/coverage {:index (:index run) :graph-probes (filter #(<= (:cutoff %) 11) (:graph-probes run))} :D 11)
             (report/coverage ctx :D 11))))
    (testing "a stale success is historical evidence, not a current probe"
      (let [stale (report/coverage ctx :D 9)]
        (is (= 6 (count (:stale stale))))
        (is (= "0/6" (:coverage stale)))
        (is (not (:fully-examinable? stale)))))
    (testing "negative control: no index means unknown, never 100%"
      (let [cov (report/coverage {:index nil :graph-probes (:graph-probes run)} :D 12)]
        (is (= :unknown (:completeness cov)))
        (is (nil? (:coverage cov)))
        (is (not (:fully-examinable? cov)))
        (is (report/require-complete-failure? cov))))
    (testing "require-complete fails on incomplete scope through the CLI"
      (binding [*out* (java.io.StringWriter.)]
        (is (= 1 (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "11" :require-complete true})))
        (is (= 0 (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "12" :require-complete true})))
        (is (= 1 (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "12" :require-complete true :no-index true})))))))

(deftest t21-fresh-checkout-prerequisites
  (let [deps (u/read-edn (slurp "deps.edn"))
        text (slurp "deps.edn")]
    (testing "default pin is the immutable integration-dev commit"
      (is (= "aa46e0297779a37526bb2be69753677cc94ba9c7"
             (get-in deps [:deps 'protocol-robustness/framework :git/sha]))))
    (testing "no implicit local override, moving branch or sibling checkout"
      (is (not (str/includes? text ":local/root")))
      (is (not (str/includes? text ":git/tag")))
      (is (not (str/includes? text "integration-dev"))))
    (testing "all documented aliases exist"
      (doseq [k [:run :test :head-demo :artifact-demo :replication-demo :retention-demo :recovery-demo :availability-report :verify-bundle]]
        (is (contains? (:aliases deps) k) (str k))))
    (testing "no credentials, private keys or live-funds material in bundles"
      (let [{:keys [dirs]} (s/connected-run)]
        (doseq [n [1 2 3 4] p (:paths (bundle/read-bundle (dirs n)))
                :let [txt (String. ^bytes ((:read (bundle/read-bundle (dirs n))) p) "ISO-8859-1")]]
          (is (not (re-find #"(?i)private key|BEGIN PRIVATE|secret" txt)) p))))
    (testing "bundles record the tested revision and the simulated assumptions"
      (let [{:keys [dirs]} (s/connected-run)
            prov (get-in (bundle/read-bundle (dirs 4)) [:manifest :provenance])]
        (is (= "aa46e0297779a37526bb2be69753677cc94ba9c7" (:framework-pin prov)))
        (is (contains? #{:clean :dirty} (:dirty-state prov)))
        (is (= :teaching-fixture (:test-identity-scope prov)))
        (is (false? (get-in prov [:topology :independent-operators?])))
        (is (seq (:simulated-assumptions prov)))))
    (testing "output directories are never overwritten"
      (let [{:keys [dirs]} (s/connected-run)]
        (binding [*out* (java.io.StringWriter.)]
          (is (= 1 (cli/-run-guarded (fn [] (cli/run-command "artifact-demo" {:out (dirs 1)}))))))))))

;; ------------------------------------------------------- flags and reporting

(deftest user-owned-export-and-explicit-provider
  (let [r (research) idx (fx/build-index r)
        base (str (u/temp-dir "prf-export-"))
        export-dir (str base "/my-export")
        ex (a/open-store! export-dir)]
    (doseq [k fx/ids] (a/publish! ex (r k)))
    (u/write-new! (u/path export-dir "index.edn") (u/utf8 (u/edn-str idx)))
    (testing "a disclosure-approved user export publishes with the same identities"
      (let [r1 (s/quiet (stages/artifact-stage! {:out (str base "/01") :export export-dir}))]
        (is (= (:index/root idx) (get-in r1 [:report :index-root])))
        (is (:admission-all? (:report r1)))
        (testing "an explicit provider can serve the reader"
          (let [prov-store (a/open-store! (str base "/prov"))
                _ (sim/populate-store! prov-store r [:Q :I :A])
                srv (t/start-provider! :explicit prov-store)]
            (try
              (let [r2 (s/quiet (stages/replication-stage! {:from (str base "/01") :out (str base "/02") :expect-root (:root r1)
                                                            :mode :in-process :extra-provider (:base srv)}))]
                (is (= 3 (get-in r2 [:receipts :explicit-provider :verified]))))
              (finally ((:stop! srv))))))))
    (testing "an export missing an indexed artifact is refused, never substituted"
      (let [bad (str base "/bad-export") bs (a/open-store! bad)]
        (doseq [k (remove #{:C} fx/ids)] (a/publish! bs (r k)))
        (u/write-new! (u/path bad "index.edn") (u/utf8 (u/edn-str idx)))
        (is (thrown? clojure.lang.ExceptionInfo (s/quiet (stages/artifact-stage! {:out (str base "/bad") :export bad}))))))))

(deftest three-questions-and-number-to-evidence-trace
  (let [{:keys [dirs]} (s/connected-run)
        out (with-out-str (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "11"}))]
    (is (str/includes? out "== What can I examine? =="))
    (is (str/includes? out "== Who supplied it? =="))
    (is (str/includes? out "== Who earned what? =="))
    (is (str/includes? out "coverage: 5/6"))
    (is (str/includes? out "missing path(s): D -> C"))
    (let [id (second (re-find #"entry (sha256:[0-9a-f]{64})" out))
          traced (with-out-str (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "11" :trace id}))]
      (is id)
      (is (str/includes? traced "TRACE {:entry"))
      (is (str/includes? traced ":results") "the trace reaches the raw per-root outcomes")
      (is (not (str/includes? traced ":raw")) "run-specific raw detail stays out of the trace"))))

;; -------------------------------------------------------------- DAG-06

(deftest dag06-upstream-integration-checks
  (let [{:keys [dirs r4]} (s/connected-run)
        res (integration/integration-report (dirs 4) {:expect-root (:root r4)})
        by (into {} (map (juxt :item identity)) (:rows res))]
    (is (:ok? res))
    (is (= "aa46e0297779a37526bb2be69753677cc94ba9c7" (:framework-pin res)))
    (testing "operations verified against the real upstream owner, with negative controls"
      (is (= #{:researcher-export-relations :export-byte-integrity :canonical-store-roundtrip :admission-signature}
             (set (:verified res))))
      (is (= :relation-dangling (get-in by [:researcher-export-relations :observed :without-C :errors 0 :error])))
      (is (= :incomplete-or-modified (get-in by [:export-byte-integrity :observed :tampered :reason])))
      (is (= :hash-content-collision (get-in by [:canonical-store-roundtrip :observed :different-content-under-same-key])))
      (is (false? (get-in by [:admission-signature :observed :wrong-signer-key-accepted?])))
      (is (false? (get-in by [:admission-signature :observed :different-root-accepted?]))))
    (testing "contracts that do not fit are reported as such, never as a pass"
      (is (= :fails-closed (:status (by :researcher-repository-verification))))
      (is (= :not-applicable (:status (by :challenge-integration))))
      (is (= [[:researcher-repository-verification :fails-closed] [:challenge-integration :not-applicable]]
             (:not-verified res))))
    (testing "a bundle that fails verification is refused"
      (is (thrown? clojure.lang.ExceptionInfo (integration/integration-report (dirs 4) {:expect-root "sha256:00"}))))))

(deftest dag06-notebook-reads-saved-bundle-and-shows-gaps
  (let [{:keys [dirs]} (s/connected-run)
        load-nb (fn [path] (let [old (System/getProperty "prf.v2.bundle")]
                             (try (if path (System/setProperty "prf.v2.bundle" path) (System/clearProperty "prf.v2.bundle"))
                                  (remove-ns 'v2-availability-walkthrough)
                                  (binding [*out* (java.io.StringWriter.) *ns* *ns*]
                                    (load-file "notebooks/v2_availability_walkthrough.clj"))
                                  (the-ns 'v2-availability-walkthrough)
                                  (finally (if old (System/setProperty "prf.v2.bundle" old) (System/clearProperty "prf.v2.bundle"))))))
        ns* (load-nb (dirs 4))]
    (is (nil? @(ns-resolve ns* 'gap)))
    (is (= ["5/6" "6/6"] (let [t @(ns-resolve ns* 'table)] [(:verified (nth t 3)) (:verified (nth t 4))])))
    (is (= 500 (get-in @(ns-resolve ns* 'earned) [:providers :E :earned])))
    (is (str/includes? @(ns-resolve ns* 'text-table) "5/6") "plain-text equivalent")
    (testing "no bundle: a visible gap and no substituted numbers"
      (let [n (load-nb nil)]
        (is (str/includes? @(ns-resolve n 'gap) "No bundle selected"))
        (is (nil? @(ns-resolve n 'table)))
        (is (= @(ns-resolve n 'gap) @(ns-resolve n 'text-earned)))))
    (testing "an unverifiable bundle: a visible gap"
      (let [bad (str (u/temp-dir "prf-nb-") "/bad") b (bundle/read-bundle (dirs 4))]
        (bundle/write-bundle! bad {:files (bundle/carry-forward b) :stage 4 :provenance {}})
        (spit (str bad "/stage-03/observations.edn") "[]")
        (let [n (load-nb bad)]
          (is (str/includes? @(ns-resolve n 'gap) "failed verification"))
          (is (nil? @(ns-resolve n 'earned))))))))

;; ------------------------------------------------------------ review fixes

(deftest unknown-target-never-reports-coverage
  (let [{:keys [dirs]} (s/connected-run)
        run (verify/load-run (bundle/read-bundle (dirs 4)))
        ctx {:index (:index run) :graph-probes (:graph-probes run)}]
    (doseq [t [:Z "Z" "sha256:0000000000000000000000000000000000000000000000000000000000000000" nil]]
      (let [cov (report/coverage ctx t 12)]
        (is (= :unknown (:completeness cov)) (pr-str t))
        (is (nil? (:coverage cov)))
        (is (not (:fully-examinable? cov)))
        (is (= :target/unknown (:reason cov)))
        (is (report/require-complete-failure? cov))))
    (binding [*out* (java.io.StringWriter.)]
      (is (= 1 (cli/run-command "availability-report" {:from (dirs 4) :root "Z" :as-of "12" :require-complete true}))))))

(deftest observers-under-one-controller-are-one-witness
  (let [shared (assoc s/topology :observers {:obs-1 {:control-group :group/shared} :obs-2 {:control-group :group/shared}})
        p (s/programme s/raw-policy shared)
        observations (vec (for [e (range 1 11) pv [:E :F] o [:obs-1 :obs-2]]
                            (s/obs pv o e (fn [x] (if (and (= pv :F) (#{3 4} e) (= x "r-C")) :absent :ok)))))
        l (ret/ledger-at p {:observations observations} 11)
        f3 (get-in l [:latest ["prog" "t1" 2 3]])]
    (testing "two observer ids, one controller: failure is not confirmed"
      (is (= :final (:state f3)))
      (is (= :unproven (:reason f3)) "held, then returned unproven at the deadline, never provider-failure")
      (is (zero? (get (ret/reason-totals l) :provider-failure 0))))
    (testing "distinct controllers still confirm"
      (let [l2 (ret/ledger-at (s/programme) {:observations observations} 11)]
        (is (= 100 (get (ret/reason-totals l2) :provider-failure)))))))

(deftest dirty-state-counts-untracked-files
  (let [dir (str (u/temp-dir "prf-git-"))
        sh (fn [& args] (let [pb (ProcessBuilder. ^java.util.List (vec args))]
                          (.directory pb (java.io.File. dir)) (.redirectErrorStream pb true)
                          (.waitFor (.start pb))))]
    (sh "git" "init" "-q")
    (spit (str dir "/a.txt") "a")
    (sh "git" "add" "a.txt")
    (sh "git" "-c" "user.name=t" "-c" "user.email=t@example.invalid" "commit" "-q" "-m" "x")
    (is (= :clean (stages/dirty-state dir)))
    (spit (str dir "/new-untracked.clj") "(ns x)")
    (is (= :dirty (stages/dirty-state dir)) "an untracked source file is dirty")
    (is (= :unknown (stages/dirty-state (str (u/temp-dir "prf-nogit-")))))))

(deftest availability-report-shows-topology-beside-simulated-eligibility
  (let [{:keys [dirs]} (s/connected-run)
        out (with-out-str (cli/run-command "availability-report" {:from (dirs 4) :root "D" :as-of "11"}))]
    (is (str/includes? out "actual local topology:"))
    (is (str/includes? out ":mode :process"))
    (is (str/includes? out "one machine and one operator"))
    (is (str/includes? out "simulated eligibility (declared fixture values, not observed)"))
    (is (str/includes? out ":group/e"))
    (testing "a bundle without stage 2 says the topology is not recorded"
      (is (str/includes? (report/render-answers (report/coverage {:index nil} :D 1)
                                                (report/supplied-section [] [] nil) nil)
                         "actual topology: not recorded")))))
