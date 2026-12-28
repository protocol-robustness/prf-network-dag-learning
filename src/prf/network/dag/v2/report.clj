(ns prf.network.dag.v2.report
  "As-of availability reports reconstructed from recorded probes, never from
   whatever files happen to exist now. A stale success is historical evidence
   and cannot satisfy a current probe. A missing index yields unknown
   completeness, never 100%."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.util :as u]))

(def default-freshness-limit 1)

(defn- target-root [index target]
  (cond (u/root? target) target
        (keyword? target) (get-in index [:artifacts target])
        (string? target) (get-in index [:artifacts (keyword target)])))

(defn- paths-to
  "Dependency paths (as artifact ids) from root down to each target root."
  [index root missing]
  (let [deps (fx/dependency-map index)
        idn #(or (some-> (fx/id-of-root index %) name) %)]
    (vec (for [m (sort missing)
               :let [path (loop [queue [[root]] seen #{}]
                            (when-let [p (first queue)]
                              (let [n (peek p)]
                                (cond (= n m) p
                                      (seen n) (recur (rest queue) seen)
                                      :else (recur (into (vec (rest queue)) (map #(conj p %) (sort (get deps n)))) (conj seen n))))))]
               :when path]
           (mapv idn path)))))

(defn coverage
  "Coverage of `target` as of cutoff `as-of`."
  [{:keys [index graph-probes freshness-limit] :or {freshness-limit default-freshness-limit}} target as-of]
  (if-not (and index (fx/verify-index index) (not (fx/cycle? (:edges index))))
    {:target target :as-of as-of :completeness :unknown :coverage nil :fully-examinable? false
     :reason (cond (nil? index) :index/missing (fx/cycle? (:edges index)) :index/cyclic :else :index/invalid)
     :note "Expected closure cannot be established, so completeness is unknown. This is never reported as 100%."}
    (let [root (target-root index target)]
     (if-not (and root (contains? (set (vals (:artifacts index))) root))
      {:target target :as-of as-of :completeness :unknown :coverage nil :fully-examinable? false
       :reason :target/unknown
       :note "The target is not an artifact in the pinned index, so its closure is unknown. It is never reported as covered."}
     (let [expected (vec (sort (fx/closure index root)))
          probe (->> graph-probes (filter #(and (= root (:target %)) (<= (:cutoff %) as-of)))
                     (sort-by :cutoff) last)
          age (when probe (- as-of (:cutoff probe)))
          stale? (and probe (> age freshness-limit))
          cls (fn [r]
                (let [st (get-in probe [:results r :status])]
                  (cond (nil? probe) :unknown
                        (= :verified st) (if stale? :stale :verified)
                        (= :denied st) :denied
                        (#{:absent :failed :cycle :depth-exceeded :node-limit :undeclared-external} st) :incomplete
                        :else :unknown)))
          groups (group-by cls expected)
          verified (vec (sort (:verified groups)))
          missing (into (vec (:incomplete groups)) (:denied groups))]
      {:target target :target-root root :as-of as-of :probe-cutoff (:cutoff probe) :freshness-limit freshness-limit
       :completeness :known :expected expected :expected-count (count expected)
       :verified verified :stale (vec (sort (:stale groups))) :incomplete (vec (sort (:incomplete groups)))
       :denied (vec (sort (:denied groups))) :unknown (vec (sort (:unknown groups)))
       :coverage (str (count verified) "/" (count expected))
       :fully-examinable? (and (= (count verified) (count expected)) (not stale?))
       :a-replay (:replay-a probe)
       :serving-archives-with-c (:serving-archives-with-c probe)
       :missing-paths (paths-to index root missing)
       :affected-conclusions (vec (sort (for [k (keys (:artifacts index))
                                              :let [c (fx/closure index (get-in index [:artifacts k]))]
                                              :when (and (some (set missing) c) (not ((set missing) (get-in index [:artifacts k]))))] (name k))))
       :failed-attempts (vec (for [r (sort missing) a (get-in probe [:results r :attempts])] (assoc a :root r)))
       :publisher-copies (:publisher-copies probe)
       :exclusions ["publisher copies" "retained evidence bundles" "sealed backups"]})))))

(defn cutoff-table
  "One row per recorded graph-probe cutoff for the target (spec section 8)."
  [{:keys [index graph-probes] :as ctx} target]
  (vec (for [c (sort (distinct (map :cutoff graph-probes)))
             :let [cov (coverage ctx target c)]]
         {:cutoff c :verified (:coverage cov) :serving-with-c (:serving-archives-with-c cov)
          :a-replay (get-in cov [:a-replay :status]) :d-examinable? (:fully-examinable? cov)})))

(defn require-complete-failure?
  "--require-complete fails on incomplete or unknown scope."
  [cov]
  (or (= :unknown (:completeness cov)) (not (:fully-examinable? cov))))

(defn earned-section
  "Who earned what, traceable from each number to its evidence."
  [programme evidence cutoff]
  (let [ledger (ret/ledger-at programme evidence cutoff)
        bal (ret/balances programme ledger {} cutoff)]
    {:cutoff cutoff :balances bal :providers (ret/provider-summary ledger)
     :unproven-returned (get (ret/reason-totals ledger) :unproven 0)
     :entries (vec (for [e (sort-by (juxt :epoch :slot) (vals (:latest ledger)))]
                     (select-keys e [:entry-id :slot :epoch :provider :state :earned :returned :held :reason
                                     :commitment :determination-root :observations :closed-at])))
     :rejected-evidence (:prepared-rejections ledger)
     :defective-challenges (:defective-challenges ledger)}))

(defn supplied-section
  "Who supplied it: observed providers and last successful retrieval, with the
   actual local topology kept apart from simulated eligibility."
  [graph-probes observations & [independence]]
  {:topology (:actual-topology independence)
   :simulated-eligibility (:simulated-eligibility independence)
   :providers (into (sorted-map)
                    (for [[p os] (group-by :provider observations)]
                      [p {:observations (count os)
                          :last-complete-epoch (->> os (filter #(every? #{:ok} (vals (:results %)))) (map :epoch) (reduce max 0))}]))
   :recovery-cutoffs (vec (sort (map :cutoff graph-probes)))
   :limitation "A reader success is not any one provider's performance; a fallback helps the reader but earns the failed provider nothing."})

(defn render-text [cov]
  (str/join
   "\n"
   (remove nil?
   (if (= :unknown (:completeness cov))
     [(str "Availability of " (pr-str (:target cov)) " as of " (:as-of cov))
      "  completeness: UNKNOWN"
      (str "  reason: " (:reason cov))
      (str "  " (:note cov))]
     [(str "Availability of " (:target cov) " as of " (:as-of cov))
      (str "  target root: " (:target-root cov))
      (str "  coverage: " (:coverage cov) "  (recorded probe at cutoff " (:probe-cutoff cov)
           ", freshness limit " (:freshness-limit cov) ")")
      (str "  fully examinable: " (if (:fully-examinable? cov) "yes" "NO"))
      (str "  verified " (count (:verified cov)) " | stale " (count (:stale cov)) " | incomplete "
           (count (:incomplete cov)) " | denied " (count (:denied cov)) " | unknown " (count (:unknown cov)))
      (str "  A replay (teaching calculation): " (get-in cov [:a-replay :status]))
      (str "  funded archives serving C: " (:serving-archives-with-c cov))
      (when (seq (:missing-paths cov)) (str "  missing path(s): " (str/join "; " (map #(str/join " -> " %) (:missing-paths cov)))))
      (when (seq (:affected-conclusions cov)) (str "  conclusions affected: " (str/join ", " (:affected-conclusions cov))))
      (when (seq (:failed-attempts cov))
        (str "  failed attempts:\n" (str/join "\n" (map #(str "    " (name (:provider %)) " -> " (name (:outcome %)) " for " (:root %)) (:failed-attempts cov)))))
      (str "  exclusions: " (str/join ", " (:exclusions cov)))]))))

(defn render-answers
  "The three walkthrough questions, answered from recorded evidence."
  [cov supplied earned]
  (str/join
   "\n"
   (remove nil?
           ["== What can I examine? =="
            (render-text cov)
            "== Who supplied it? =="
            (str "  observed providers: " (pr-str (:providers supplied)))
            (if (:topology supplied)
              (str "  actual local topology: " (pr-str (dissoc (:topology supplied) :statement)) "\n    " (:statement (:topology supplied))
                   "\n  simulated eligibility (declared fixture values, not observed): " (pr-str (:simulated-eligibility supplied)))
              "  actual topology: not recorded in this bundle (run replication-demo)")
            (str "  recorded recovery cutoffs: " (pr-str (:recovery-cutoffs supplied)))
            (str "  " (:limitation supplied))
            "== Who earned what? =="
            (if earned
              (str "  as of cutoff " (:cutoff earned) " (simulated credits)\n"
                   (str/join "\n" (for [[p v] (:providers earned)]
                                     (format "  %s: earned %d, returned %d" (name p) (:earned v) (:returned v))))
                   "\n  balances " (pr-str (:balances earned))
                   "\n  returned as unproven (not a provider fault): " (:unproven-returned earned)
                   "\n  trace any number: --trace <entry-id> (entry -> determination -> observations)\n"
                   (str/join "\n" (for [e (take 4 (filter #(pos? (+ (:returned %) (:held %))) (:entries earned)))]
                                     (format "    epoch %d slot %d %s %s returned %d reason %s entry %s"
                                             (:epoch e) (:slot e) (name (:provider e)) (name (:state e)) (:returned e) (name (:reason e)) (:entry-id e)))))
              "  no retention programme recorded in this bundle")])))
