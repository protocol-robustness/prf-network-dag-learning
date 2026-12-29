(ns prf.network.dag.v2.over-withdrawal-view-test
  "Evidence states behind the OW notebook. A saved run is examined as valid,
   tampered (raw edit), under a wrong root, under no root, and missing. Verified
   case-derived values appear only in the valid state. The Alice-plus-Carol
   figures are the recorded ones."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.over-withdrawal-bundle :as ob]
            [prf.network.dag.v2.over-withdrawal-view :as v]
            [prf.network.dag.v2.util :as u]))

(defonce ^:private saved
  (delay
    (let [out (str (u/temp-dir "prf-ow-view-") "/good")
          res (binding [*out* (java.io.StringWriter.)] (ob/run! out))]
      {:dir out :root (:root res)})))

(defn- good [] @saved)

(defn- copy-dir! [src]
  (let [out (str (u/temp-dir "prf-ow-view-copy-") "/out")]
    (doseq [p (u/list-files src)]
      (u/write-new! (u/path out p) (u/read-bytes (u/path src p))))
    out))

(deftest valid-state-projects-recorded-values
  (let [{:keys [dir root]} (good)
        ev (v/evidence {:bundle dir :root root})]
    (testing "a saved bundle with the external root is valid"
      (is (= :valid (:state ev)))
      (is (= root (:bundle-root ev))))
    (testing "Alice plus Carol: 0 aggregate, 14 individual, 20 shortfall"
      (let [ac (v/alice-carol ev)]
        (is (= [49 21 0 14 20]
               [(:paid ac) (:open ac) (:aggregate-excess ac)
                (:individual-excess ac) (:committed-shortfall ac)]))
        (is (= :recorded (:basis ac)))))
    (testing "D1 approves at T1 and D2 rejects fresh reliance"
      (is (= :approve (get-in (v/d1 ev) [:decision :conclusion])))
      (is (= :reject-fresh-reliance (get-in (v/d2 ev) [:decision :conclusion]))))
    (testing "pairs the saved report records are recorded; the others are reader-selected"
      (is (= :recorded (:basis (v/cutoff ev {:decision 1 :reader 4}))))
      (is (= :recorded (:basis (v/cutoff ev {:decision 1 :reader 1}))))
      (is (= :reader-selected (:basis (v/cutoff ev {:decision 1 :reader 2})))))
    (testing "ESAP is a gap unless independently pinned"
      (is (= :gap (:status (v/esap ev)))))))

(deftest tampered-copy-is-invalid-and-suppressed
  (let [{:keys [dir root]} (good)
        bad (copy-dir! dir)
        case-file (str bad "/case/case.edn")]
    (spit case-file (str/replace (slurp case-file) ":amount 35" ":amount 36"))
    (let [ev (v/evidence {:bundle bad :root root})]
      (is (= :invalid (:state ev)))
      (is (some #{:bundle-integrity} (map :check (remove :ok? (:checks (:verify ev))))))
      (is (true? (:suppressed (v/when-valid ev v/alice-carol))))
      (is (= "invalid" (ffirst (:rows (v/table-or-gap ev (constantly {}))))))
      (is (= {:head ["x"] :rows []} (v/table-or-gap {:state :valid} (constantly {:head ["x"] :rows []})))))))

(deftest wrong-or-absent-root-is-invalid
  (let [{:keys [dir root]} (good)]
    (testing "a different root fails the external-root check only"
      (let [ev (v/evidence {:bundle dir :root (str root "0")})]
        (is (= :invalid (:state ev)))
        (is (= [:external-root]
               (vec (for [c (:checks (:verify ev)) :when (not (:ok? c))] (:check c)))))))
    (testing "no root is never verification"
      (is (= :invalid (:state (v/evidence {:bundle dir :root nil})))))))

(deftest missing-state-shows-fixed-case-as-unverified
  (testing "no bundle selected"
    (let [ev (v/evidence {:bundle nil :root nil})]
      (is (= :missing (:state ev)))
      (is (some? (:fixed ev)))
      (is (true? (:suppressed (v/when-valid ev v/d1))))))
  (testing "a directory that does not exist"
    (let [ev (v/evidence {:bundle "/nonexistent/prf-ow-bundle" :root "sha256:x"})]
      (is (= :missing (:state ev)))
      (is (str/includes? (:gap ev) "No bundle directory")))))
