(ns prf.network.dag.v2.over-withdrawal-bundle-test
  "OW-01 saved bundle. One live run is saved once and then examined: retrieval
   outcomes (OW-06), the optional ESAP comparison (OW-10), raw and resealed
   tampering with separate root and semantic checks (OW-11), a fresh JVM that
   verifies from the directory and an external root alone (OW-13), determinism,
   and the refusal by the ordinary PRF verifier."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap-bundle :as eb]
            [prf.network.dag.v2.over-withdrawal-bundle :as ow]
            [prf.network.dag.v2.util :as u]
            [prf.network.dag.v2.verify :as verify])
  (:import [java.nio.file Files OpenOption]))

(defmacro ^:private quiet [& body]
  `(binding [*out* (java.io.StringWriter.)] ~@body))

(defonce ^:private good-state
  (delay
    (let [base (str (u/temp-dir "prf-ow-test-"))
          out (str base "/good")
          res (quiet (ow/run! out))]
      {:dir out :root (:root res) :self-check (:self-check res)})))

(defn- good-dir [] (:dir @good-state))
(defn- good-root [] (:root @good-state))

(defn- bundle-of [dir] (bundle/read-bundle dir))

(defn- files-of [dir]
  (let [b (bundle-of dir)]
    (into (sorted-map) (for [p (:paths b)] [p ((:read b) p)]))))

(defn- manifest-of [dir] (:manifest (bundle-of dir)))

(defn- reseal!
  "A new bundle from edited files. The manifest and root are recomputed, so
   only recorded facts can betray the change. :provenance overrides."
  [src files-fn & [{:keys [provenance]}]]
  (let [mf (manifest-of src)
        out (str (u/temp-dir "prf-ow-reseal-") "/out")]
    (:out (bundle/write-bundle! out {:files (files-fn (files-of src))
                                     :stage (:stage mf)
                                     :schema-name ow/schema
                                     :provenance (or provenance (:provenance mf))}))))

(defn- raw-copy!
  "Every file copied byte for byte with the manifest unchanged, then one file
   overwritten without updating the manifest."
  [src path bytes]
  (let [out (str (u/temp-dir "prf-ow-raw-") "/out")]
    (doseq [p (u/list-files src)]
      (u/write-new! (u/path out p) (u/read-bytes (u/path src p))))
    (Files/write (u/path out path) ^bytes bytes (make-array OpenOption 0))
    out))

(defn- digests [files] (into (sorted-map) (for [[k v] files] [k (u/digest v)])))

(defn- failed [res] (set (map :check (remove :ok? (:checks res)))))

(defn- report [dir] (u/read-edn (String. ^bytes (get (files-of dir) "report/report.edn") "UTF-8")))
(defn- runs-file [dir v f]
  (u/read-edn (String. ^bytes (get (files-of dir) (str "runs/" (name v) "/" f)) "UTF-8")))

;; ------------------------------------------------------------ good bundle

(deftest ow-bundle-verifies-against-external-root
  (let [r (ow/verify (good-dir) (good-root))]
    (is (true? (:valid? r)) (ow/render r))
    (is (true? (:self-check @good-state)))
    (is (empty? (failed r)))
    (is (= {:integrity :established :replay :established
            :authorship-provenance :not-established
            :operational-independence :not-established
            :continuous-availability :not-established
            :payment :not-established}
           (into {} (for [[k v] (:properties r)] [k (:status v)]))))
    (is (= {:invariant? true :table-matches? true} (:order-invariance (:outcomes r))))))

(deftest ow-bundle-without-external-root-fails-closed
  (let [r (ow/verify (good-dir) nil)]
    (is (false? (:valid? r)))
    (is (= #{:external-root} (failed r)))
    (is (= :not-established (get-in r [:properties :integrity :status])))))

;; ------------------------------------------------------------ OW-06

(deftest ow-06-correct-objection-restores-coverage-at-t4
  (let [probes (runs-file (good-dir) :main "probes.edn")
        at (fn [t] (filter #(= t (:at %)) probes))]
    (is (= [:verified] (distinct (map :status (at 1)))))
    (is (= [:missing] (distinct (map :status (at 3)))) "missing at T3")
    (is (= [:verified] (distinct (map :status (at 4)))) "fresh reader verifies at T4")
    (is (= (get-in (report (good-dir)) [:identity :objection-root])
           (:root (last (at 4))))
        "restored bytes are the exact original root")
    (let [rep (report (good-dir))]
      (is (false? (get-in rep [:variants :main :reach [:reasoning 3] :complete?])))
      (is (true? (get-in rep [:variants :main :reach [:reasoning 4] :complete?])))
      (is (= :closed (get-in rep [:variants :main :service 4 :repairs
                                  (first (keys (get-in rep [:variants :main :service 4 :repairs])))
                                  :status]))))))

(deftest ow-06-wrong-successor-does-not-restore-coverage
  (let [steps (:steps (runs-file (good-dir) :main "events.edn"))
        succ (first (filter #(= :successor-offered (:action %)) steps))
        rep (report (good-dir))
        objection (get-in rep [:identity :objection-root])]
    (is (false? (:restores-original? succ)))
    (is (not= objection (:root succ)) "a valid successor has a different identity")
    (is (= [:missing] (distinct (map :status
                                     (filter #(= 3 (:at %))
                                             (runs-file (good-dir) :main "probes.edn"))))))
    (is (false? (get-in rep [:variants :main :reach [:reasoning 3] :complete?]))
        "offering the successor leaves reasoning incomplete at T3")))

(deftest ow-06-missing-copy-is-recovered-only-from-sealed-copy
  (let [probes (runs-file (good-dir) :main "probes.edn")
        t3 (filter #(= 3 (:at %)) probes)
        steps (:steps (runs-file (good-dir) :main "events.edn"))]
    (is (every? (fn [p] (= [[:serve-a :absent] [:serve-b :absent]] (:attempts p))) t3)
        "both serving paths absent at T3")
    (is (some #(and (= :restored (:action %)) (= :sealed-copy (:from %))) steps)
        "the restoration comes from the sealed copy outside serving paths")))

(deftest ow-06-all-copies-lost-stays-visible
  (let [dir (good-dir)
        probes (runs-file dir :all-copies-lost "probes.edn")
        steps (:steps (runs-file dir :all-copies-lost "events.edn"))
        rep (report dir)]
    (is (= :missing (:status (last probes))) "permanent loss at T4")
    (is (some #(= :restore-failed (:action %)) steps))
    (is (= :open (get-in rep [:variants :all-copies-lost :service 4 :repairs
                              (first (keys (get-in rep [:variants :all-copies-lost :service 4 :repairs])))
                              :status])))
    (is (false? (get-in rep [:variants :all-copies-lost :reach [:reasoning 4] :complete?])))
    (testing "the decision is the same in both variants"
      (is (= (get-in rep [:variants :main :d1]) (get-in rep [:variants :all-copies-lost :d1]))))))

;; ------------------------------------------------------------ OW-10

(defonce ^:private esap-state
  (delay (let [out (str (u/temp-dir "prf-ow-esap-") "/esap")
               r (quiet (eb/demo! {:out out}))]
           {:dir out :root (:root r) :ok? (:ok? r)})))

(defn- ow-core [r]
  (select-keys r [:valid? :outcomes :bundle-root]))

(deftest ow-10-missing-esap-is-a-visible-gap
  (let [base (ow/verify (good-dir) (good-root))
        r (ow/verify (good-dir) (good-root) {:esap-dir nil :esap-root nil})]
    (is (= :gap (get-in r [:esap :status])))
    (is (= (ow-core base) (ow-core r)) "OW results unchanged")))

(deftest ow-10-bad-external-esap-root-and-wrong-schema-are-gaps
  (let [base (ow/verify (good-dir) (good-root))
        bad-root (ow/verify (good-dir) (good-root)
                            {:esap-dir (:dir @esap-state) :esap-root (str "sha256:" (apply str (repeat 64 "0")))})
        wrong-schema (ow/verify (good-dir) (good-root)
                                {:esap-dir (good-dir) :esap-root (good-root)})]
    (is (= :gap (get-in bad-root [:esap :status])))
    (is (= :gap (get-in wrong-schema [:esap :status])))
    (is (= (ow-core base) (ow-core bad-root) (ow-core wrong-schema)))))

(deftest ow-10-valid-esap-control-is-comparison-only
  (let [base (ow/verify (good-dir) (good-root))
        r (ow/verify (good-dir) (good-root)
                     {:esap-dir (:dir @esap-state) :esap-root (:root @esap-state)})]
    (is (true? (:ok? @esap-state)))
    (is (= :shown (get-in r [:esap :status])))
    (is (= {:earned 150 :returned-fee 50 :released-principal 300 :repair-principal 100}
           (get-in r [:esap :esap-p2])))
    (is (= {:status :declared-comparison-only
            :source "examples/scenarios/golden.edn :expect"
            :providers {:E {:earned 500 :returned 0} :F {:earned 400 :returned 100}}}
           (:dag-fee-controls r)))
    (is (= (ow-core base) (ow-core r)) "OW numbers unchanged by the ESAP control")))

(deftest ow-10-failed-ow-evidence-withholds-case-results
  (let [src (good-dir)
        bad (raw-copy! src "case/case.edn"
                       (u/utf8 (str/replace (String. ^bytes (get (files-of src) "case/case.edn") "UTF-8")
                                            "[50 30 20]" "[40 40 20]")))
        r (ow/verify bad (good-root)
                     {:esap-dir (:dir @esap-state) :esap-root (:root @esap-state)})]
    (is (false? (:valid? r)))
    (is (nil? (:outcomes r)) "case-derived results are suppressed")
    (is (= :shown (get-in r [:esap :status])) "the comparison is still shown separately")))

;; ------------------------------------------------------------ OW-11

(def ^:private tampers
  "[kind path edit expected-semantic-check]. Each edit changes recorded bytes."
  [[:case "case/case.edn"
    #(str/replace % "[50 30 20]" "[40 40 20]") :case-pin]
   [:receipt "case/case.edn"
    #(str/replace % "{:id :pa :to :alice :amount 35 :known 2}"
                  "{:id :pa :to :alice :amount 36 :known 2}") :history-replay]
   [:report "report/report.edn"
    #(u/edn-str (assoc-in (u/read-edn %) [:variants :main :d1 :conclusion] :deny))
    :report-complete]
   [:obligation "runs/main/events.edn"
    #(u/edn-str (update (u/read-edn %) :repair-events
                        (fn [es] (vec (remove (fn [e] (= :closed (:event e))) es)))))
    :repair-replay]
   [:objection "evidence/objection/bodies/objection.edn"
    #(str/replace % "funding observation" "funding observations") :artifact-identity]])

(deftest ow-11-raw-edits-fail-integrity-only-and-keep-the-root
  (doseq [[kind path edit _] tampers]
    (testing (name kind)
      (let [orig (String. ^bytes (get (files-of (good-dir)) path) "UTF-8")
            new (edit orig)
            _ (is (not= orig new) "the edit changes the recorded bytes")
            dir (raw-copy! (good-dir) path (u/utf8 new))
            r (ow/verify dir (good-root))]
        (is (false? (:valid? r)))
        (is (contains? (failed r) :bundle-integrity))
        (is (not (contains? (failed r) :external-root))
            "the manifest root still matches; only the file bytes do not")))))

(deftest ow-11-resealed-edits-fail-root-and-semantic-checks-independently
  (doseq [[kind path edit expected] tampers]
    (testing (name kind)
      (let [src (good-dir)
            orig (String. ^bytes (get (files-of src) path) "UTF-8")
            new (edit orig)
            _ (is (not= orig new))
            dir (reseal! src #(assoc % path (u/utf8 new)))
            new-root (:bundle/root (manifest-of dir))]
        (testing "against the external root: root mismatch"
          (let [r (ow/verify dir (good-root))]
            (is (false? (:valid? r)))
            (is (contains? (failed r) :external-root))
            (is (not (contains? (failed r) :bundle-integrity)) "resealed is self-consistent")
            (is (contains? (failed r) expected) "the recorded fact is also refuted")))
        (testing "against its own root: the semantic failure remains"
          (let [r (ow/verify dir new-root)]
            (is (false? (:valid? r)))
            (is (not (contains? (failed r) :external-root)))
            (is (contains? (failed r) expected))))))))

(deftest ow-11-consistent-alternate-history-is-a-different-run
  (let [src (good-dir)
        mf (manifest-of src)
        alt-prov (assoc (:provenance mf) :dirty-state :alternate-local-state)
        dir (reseal! src identity {:provenance alt-prov})
        alt-root (:bundle/root (manifest-of dir))]
    (is (not= (good-root) alt-root))
    (let [r (ow/verify dir (good-root))]
      (is (false? (:valid? r)))
      (is (= #{:external-root} (failed r)) "only the root differs; every replay passes"))
    (is (true? (:valid? (ow/verify dir alt-root))) "its own root verifies the alternate run")))

;; ------------------------------------------------------------ OW-13

(defn- fresh-verify
  "Verify in a new JVM from a neutral working directory. The process sees the
   bundle directory, the classpath and the external root only."
  [dir root]
  (let [java (str (System/getProperty "java.home") "/bin/java")
        ;; Relative classpath entries are made absolute before the working
        ;; directory changes, so the child resolves code and nothing else.
        cp (str/join ":" (for [e (str/split (System/getProperty "java.class.path") #":")]
                           (.getAbsolutePath (java.io.File. ^String e))))
        form (format (str "(require 'prf.network.dag.v2.over-withdrawal-bundle) "
                          "(let [r ((resolve 'prf.network.dag.v2.over-withdrawal-bundle/verify) %s %s)] "
                          "(println (:valid? r)) (System/exit (if (:valid? r) 0 1)))")
                     (pr-str dir) (pr-str root))
        neutral (str (u/temp-dir "prf-ow-neutral-"))
        pb (doto (ProcessBuilder. ^java.util.List [java "-cp" cp "clojure.main" "-e" form])
             (.directory (java.io.File. neutral))
             (.redirectErrorStream true))
        p (.start pb)
        out (slurp (.getInputStream p))]
    {:exit (.waitFor p) :out out}))

(deftest ow-13-fresh-process-verifies-with-external-root
  (let [{:keys [exit out]} (fresh-verify (good-dir) (good-root))]
    (is (= 0 exit) out)
    (is (str/includes? out "true"))))

(defn- netless-available? []
  (try (let [p (.start (ProcessBuilder. ^java.util.List ["unshare" "-rn" "true"]))]
         (zero? (.waitFor p)))
       (catch Exception _ false)))

(deftest ow-13-verification-needs-no-network
  (if-not (netless-available?)
    (println "NOT EXERCISED: unshare -rn unavailable, offline verification not tested on this host")
    (let [java (str (System/getProperty "java.home") "/bin/java")
          cp (str/join ":" (for [e (str/split (System/getProperty "java.class.path") #":")]
                             (.getAbsolutePath (java.io.File. ^String e))))
          form (format (str "(require 'prf.network.dag.v2.over-withdrawal-bundle) "
                            "(let [r ((resolve 'prf.network.dag.v2.over-withdrawal-bundle/verify) %s %s)] "
                            "(println (:valid? r)) (System/exit (if (:valid? r) 0 1)))")
                       (pr-str (good-dir)) (pr-str (good-root)))
          pb (doto (ProcessBuilder. ^java.util.List ["unshare" "-rn" java "-cp" cp "clojure.main" "-e" form])
               (.directory (java.io.File. (str (u/temp-dir "prf-ow-netless-"))))
               (.redirectErrorStream true))
          p (.start pb) out (slurp (.getInputStream p))]
      (is (= 0 (.waitFor p)) out)
      (is (str/includes? out "true")))))

(deftest ow-13-fresh-process-wrong-root-exits-nonzero
  (let [{:keys [exit out]} (fresh-verify (good-dir)
                                         (str "sha256:" (apply str (repeat 64 "0"))))]
    (is (= 1 exit) out)
    (is (str/includes? out "false"))))

(deftest ow-13-fresh-process-refuses-tampered-bundle
  (let [dir (raw-copy! (good-dir) "report/report.edn"
                       (u/utf8 (u/edn-str {:forged true})))
        {:keys [exit]} (fresh-verify dir (good-root))]
    (is (= 1 exit))))

;; ------------------------------------------------------------ determinism

(deftest determinism-two-runs-give-identical-semantic-outputs
  (let [base (str (u/temp-dir "prf-ow-det-") "/second")
        _ (quiet (ow/run! base))
        a (files-of (good-dir))
        b (files-of base)
        ma (manifest-of (good-dir))
        mb (manifest-of base)
        changed (vec (for [k (set (concat (keys (:provenance ma)) (keys (:provenance mb))))
                           :when (not= (get-in ma [:provenance k]) (get-in mb [:provenance k]))]
                       k))]
    (is (= (digests a) (digests b))
        "every recorded input and derived file is byte-identical")
    (is (= (:files ma) (:files mb)))
    (is (= (= (:bundle/root ma) (:bundle/root mb)) (empty? changed))
        "roots agree exactly when the provenance agrees")
    (is (empty? changed) (str "provenance fields that changed: " changed))
    (is (true? (:valid? (ow/verify base (:bundle/root mb)))))))

;; ------------------------------------------------------------ refusal

(deftest ordinary-verifier-refuses-an-ow-bundle
  (let [r (verify/verify-bundle (good-dir) (good-root))]
    (is (false? (:valid? r)))
    (is (= [:bundle-integrity] (map :check (remove :ok? (:checks r)))))
    (is (some #{:bundle/not-prf-schema} (get-in r [:checks 0 :detail :errors]))))
  (is (false? (:valid? (verify/verify-bundle (good-dir)))) "no root, no verdict"))
