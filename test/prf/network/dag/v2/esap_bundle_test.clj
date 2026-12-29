(ns prf.network.dag.v2.esap-bundle-test
  "Saved esap-bundle.v1 tests. One demo run is saved once and then attacked:
   tampered artifact bodies, policies, evidence, economic outcomes and wrong
   roots must all be rejected. Tampering is shown two ways: raw (manifest not
   updated, so integrity fails) and re-sealed (manifest recomputed, so the
   recorded facts must fail on recomputation). Reordered equivalent inputs
   verify identically. ESAP-30 verifies the bundle in a fresh JVM from the
   bundle directory alone. ESAP-31 rejects a tampered bundle, including from
   the fresh process. ESAP-35 checks that a wrong external root exits nonzero
   in a fresh process. ESAP-36..38 attack the overturned-observation and
   sponsored-principal records of the saved bundle."
  (:require [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap-bundle :as eb]
            [prf.network.dag.v2.esap-fixture :as f]
            [prf.network.dag.v2.util :as u]
            [prf.network.dag.v2.verify :as verify])
  (:import [java.nio.file Files OpenOption]))

(defmacro ^:private quiet [& body]
  `(binding [*out* (java.io.StringWriter.)] ~@body))

(defonce ^:private good-state
  (delay
    (let [base (str (u/temp-dir "prf-esap-bundle-test-"))
          out (str base "/good")]
      {:first (quiet (eb/demo! {:out out})) :dir out})))

(defn- good-dir [] (:dir @good-state))
(defn- good-root [] (get-in @good-state [:first :root]))

(defn- files-of [src]
  (let [b (bundle/read-bundle src)]
    (into (sorted-map) (for [p (:paths b)] [p ((:read b) p)]))))

(defn- reseal!
  "Write a new bundle from edited files. The manifest and root are recomputed,
   so only recorded facts can betray the change."
  [label files-fn]
  (let [src (good-dir)
        b (bundle/read-bundle src)
        out (str (u/temp-dir "prf-esap-reseal-") "/" label)]
    (:out (bundle/write-bundle! out {:files (files-fn (files-of src))
                                     :stage (get-in b [:manifest :stage])
                                     :schema-name bundle/esap-schema
                                     :provenance (get-in b [:manifest :provenance])}))))

(defn- raw-copy!
  "Copy every file, byte for byte, with the manifest unchanged. Then optionally
   overwrite one file without updating the manifest."
  [label path bytes]
  (let [src (good-dir)
        out (str (u/temp-dir "prf-esap-raw-") "/" label)]
    (doseq [p (u/list-files src)]
      (u/write-new! (u/path out p) (u/read-bytes (u/path src p))))
    (Files/write (u/path out path) ^bytes bytes (make-array OpenOption 0))
    out))

(defn- edn-of [files path] (u/read-edn (String. ^bytes (get files path) "UTF-8")))
(defn- put-edn [files path value] (assoc files path (u/utf8 (u/edn-str value))))

(defn- check-failed? [res id] (some? (some #(when (and (= id (:check %)) (not (:ok? %))) %) (:checks res))))

(defn- fresh-verify
  "Verify in a new JVM. Sees only the bundle directory, the classpath and the command."
  [dir & [expect-root]]
  (let [java (str (System/getProperty "java.home") "/bin/java")
        cp (System/getProperty "java.class.path")
        args (cond-> ["verify-bundle" "--from" dir] expect-root (into ["--expect-root" expect-root]))
        pb (ProcessBuilder. ^java.util.List (vec (concat [java "-cp" cp "clojure.main" "-m" "prf.network.dag.v2.cli"] args)))
        _ (.redirectErrorStream pb true)
        p (.start pb)
        out (slurp (.getInputStream p))]
    {:exit (.waitFor p) :out out}))

(def ^:private zero-root (str "sha256:" (apply str (repeat 64 "0"))))

;; ----------------------------------------------------------- good bundle

(deftest esap-bundle-demo-expectations-met
  (is (:ok? (:first @good-state)) "every declared expectation met")
  (is (= "esap-bundle.v1" (get-in (bundle/read-bundle (good-dir)) [:manifest :schema])))
  (is (re-matches #"sha256:[0-9a-f]{64}" (good-root))))

(deftest esap-bundle-verifies-in-process-with-root
  (let [res (verify/verify-bundle (good-dir) {:expect-root (good-root)})]
    (is (:valid? res) (pr-str (remove :ok? (:checks res))))
    (is (= :established (get-in res [:properties :integrity :status])))
    (is (= :established (get-in res [:properties :reproducible-execution :status])))
    (testing "properties outside the evidence stay not established"
      (doseq [k [:authenticated-provenance :independent-operation
                 :continuous-availability :actual-economic-settlement]]
        (is (= :not-established (get-in res [:properties k :status])) (str k))))))

(deftest esap-bundle-reproducible-execution
  (let [again (quiet (eb/demo! {:out (str (u/temp-dir "prf-esap-repeat-") "/second")}))]
    (is (= (good-root) (:root again)) "the same code yields the same bundle root")))

;; ------------------------------------------------------------ negatives

(deftest esap-bundle-tampered-artifact-body
  (testing "raw byte change: integrity fails"
    (let [out (raw-copy! "raw-body" "bodies/c1.edn" (u/utf8 "changed"))
          res (verify/verify-bundle out {:expect-root (good-root)})]
      (is (not (:valid? res)))
      (is (check-failed? res :bundle-integrity))))
  (testing "re-sealed body change: the recorded digest fails on recomputation"
    (let [out (reseal! "sealed-body" #(assoc % "bodies/c1.edn" (u/utf8 "changed")))
          res (verify/verify-bundle out)]
      (is (not (:valid? res)))
      (is (check-failed? res :bodies-rehash)))))

(deftest esap-bundle-tampered-policy
  (let [out (reseal! "policy" #(update % "policies/p2.edn"
                                       (fn [bs] (u/utf8 (u/edn-str (assoc-in (u/read-edn (String. ^bytes bs "UTF-8"))
                                                                              [:raw :collateral] 101))))))
        res (verify/verify-bundle out)]
    (is (not (:valid? res)))
    (is (check-failed? res :policies-resolve) "a changed collateral changes the policy root")))

(deftest esap-bundle-tampered-evidence
  (let [out (reseal! "evidence"
                     (fn [files]
                       (put-edn files "judgements.edn"
                                (mapv (fn [j]
                                        (if (= "F1" (:id j))
                                          (update j :rows (fn [rows] (mapv #(if (= :successor (:reply-class %))
                                                                              (assoc % :reply-class :exact) %)
                                                                           rows)))
                                          j))
                                      (edn-of files "judgements.edn")))))
        res (verify/verify-bundle out)]
    (is (not (:valid? res)))
    (is (check-failed? res :judgement-replay) "a changed observation class changes the replayed outcome")
    (is (check-failed? res :reply-classification))))

(deftest esap-bundle-tampered-economic-outcome
  (let [out (reseal! "economic"
                     (fn [files]
                       (put-edn files "judgements.edn"
                                (mapv (fn [j]
                                        (if (= "F1" (:id j))
                                          (update j :result
                                                  (fn [r] (-> r
                                                              (assoc-in [:amounts :repair-principal] 0)
                                                              (assoc-in [:amounts :held-principal] 100))))
                                          j))
                                      (edn-of files "judgements.edn")))))
        res (verify/verify-bundle out)]
    (is (not (:valid? res)))
    (is (check-failed? res :judgement-replay) "the recorded disposition no longer follows from its inputs")
    (is (check-failed? res :recorded-dispositions))))

(deftest esap-bundle-wrong-external-root
  (let [res (verify/verify-bundle (good-dir) {:expect-root zero-root})]
    (is (not (:valid? res)))
    (is (check-failed? res :bundle-integrity))
    (is (some #{:bundle/untrusted-root} (get-in res [:checks 0 :detail :errors])))))

(deftest esap-bundle-reordered-equivalent-inputs-verify-identically
  (let [reordered (reseal! "reordered"
                           (fn [files]
                             (put-edn files "judgements.edn"
                                      (mapv #(update % :rows reverse) (edn-of files "judgements.edn")))))
        base (verify/verify-bundle (good-dir))
        other (verify/verify-bundle reordered)]
    (is (:valid? other) (pr-str (remove :ok? (:checks other))))
    (is (= (map (juxt :check :ok?) (:checks base)) (map (juxt :check :ok?) (:checks other))))
    (is (= (:properties base) (:properties other)))))

;; ------------------------------------------- fresh process: ESAP-30 / ESAP-31

(deftest ESAP-30-fresh-process-offline-verification
  (let [{:keys [exit out]} (fresh-verify (good-dir) (good-root))]
    (is (zero? exit) out)
    (is (re-find #"VALID" out))
    (is (re-find #"authenticated-provenance\s+not-established" out)
        "the fresh process states what is not established")
    (is (re-find #"actual-economic-settlement\s+not-established" out))))

(deftest ESAP-31-tampered-bundle-rejected
  (testing "raw tamper, verified in process: rejected with a nonzero exit"
    (let [out (raw-copy! "fresh-tamper" "judgements.edn" (u/utf8 "[]\n"))
          {:keys [exit out] :as r} (fresh-verify out (good-root))]
      (is (not (zero? exit)) (pr-str r))
      (is (re-find #"INVALID" out))))
  (testing "re-sealed tamper with the right root is still rejected by replay"
    (let [out (reseal! "fresh-reseal" #(assoc % "bodies/c2.edn" (u/utf8 "substituted")))
          {:keys [exit out]} (fresh-verify out)]
      (is (not (zero? exit)) out)
      (is (re-find #"INVALID" out)))))

;; ----------------------------------- reviewer decisions (ESAP-35 onward)

(defn- with-judgement [files id f]
  (put-edn files "judgements.edn"
           (mapv #(if (= id (:id %)) (f %) %) (edn-of files "judgements.edn"))))

(deftest ESAP-35-cli-wrong-external-root-exits-nonzero
  (testing "a fresh process given a wrong external root exits nonzero and prints INVALID"
    (let [{:keys [exit out]} (fresh-verify (good-dir) zero-root)]
      (is (not (zero? exit)) out)
      (is (re-find #"INVALID" out))
      (is (re-find #"bundle/untrusted-root|untrusted-root|bundle-integrity" out)))))

(deftest ESAP-36-resealed-reassessment-tamper-rejected
  (testing "the reassessment hides its excluded objection: replay refuses the recorded result"
    (let [out (reseal! "hidden-exclusion"
                       #(with-judgement % "F1-reassessed"
                          (fn [j] (update j :determination assoc :excluded-inputs []))))
          res (verify/verify-bundle out)]
      (is (not (:valid? res)))
      (is (check-failed? res :judgement-replay))
      (is (check-failed? res :overturned-reassessment))))
  (testing "the original is presented as if the objection had been known at its cutoff"
    (let [out (reseal! "early-objection"
                       #(with-judgement % "F1-original"
                          (fn [j] (update j :rows (fn [rows] (mapv (fn [r] (if (= :Y (:group r))
                                                                             (assoc r :challenge {:status :upheld :at 6 :known-at 6})
                                                                             r))
                                                                   rows))))))
          res (verify/verify-bundle out)]
      (is (not (:valid? res)))
      (is (check-failed? res :judgement-replay)))))

(deftest ESAP-37-resealed-sponsored-principal-tamper-rejected
  (let [out (reseal! "provider-takes-principal"
                     #(with-judgement % "P3-success"
                        (fn [j] (assoc-in j [:result :recipients :released-principal]
                                          {:id :provider :role :provider :reason :principal/released-clear-success}))))
        res (verify/verify-bundle out)]
    (is (not (:valid? res)))
    (is (check-failed? res :judgement-replay) "a provider recipient for third-party principal is not what the committed terms yield")
    (is (check-failed? res :sponsored-principal-routing))))

(deftest ESAP-38-good-bundle-records-both-decisions
  (let [js (edn-of (files-of (good-dir)) "judgements.edn")
        by (into {} (map (juxt :id identity) js))]
    (is (= [0 50 0 0 100 0] (f/vec6 (:result (by "F1-original")))))
    (is (= [0 50 0 100 0 0] (f/vec6 (:result (by "F1-reassessed")))))
    (is (= :challenge/overturned (:reason (first (get-in by ["F1-reassessed" :determination :excluded-inputs])))))
    (is (= :repair-reserve (get-in (by "P3-failure") [:result :recipients :repair-principal :role])))
    (is (re-find #"simulated" (pr-str (get-in (by "F1-reassessed") [:result :reasons]))) "ruling status is named")))
