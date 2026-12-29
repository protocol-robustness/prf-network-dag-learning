(ns prf.network.dag.v2.over-withdrawal-bundle
  "OW-01 saved run as an ow-bundle.v1 directory, and its offline verifier.

   Write, from a repository root (prints the bundle root; keep it outside the
   directory and hand it over separately):
     clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (prn (b/run! \"/tmp/ow-out\"))'
   Verify, in a fresh process that reads only the directory and the root:
     clojure -M -e '(require (quote [prf.network.dag.v2.over-withdrawal-bundle :as b])) (prn (b/verify \"/tmp/ow-out\" \"<external-root>\"))'

   Checks are separate. :external-root compares the bundle root with the
   supplied root. :bundle-integrity checks file digests against the manifest.
   The semantic checks recompute every derived outcome from the recorded case,
   records, overlays, objection artifact, probes and operator steps. A raw edit
   fails integrity, while a resealed edit fails the root and the semantic
   checks. The recorded result is compared with the replay; it never supplies it.

   Reported separately and not established here: authorship and provenance
   (rulings and relationships are simulated inputs), operational independence,
   continuous availability (point-in-time probes at four cutoffs) and payment
   (simulated credits). The optional ESAP control is comparison only."
  (:refer-clojure :exclude [run!])
  (:require [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.over-withdrawal :as o]
            [prf.network.dag.v2.over-withdrawal-replay :as replay]
            [prf.network.dag.v2.over-withdrawal-run :as run]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.util :as u]))

(declare verify)

(def schema "ow-bundle.v1")
(def semantic-checks
  [:case-pin :records-schema :purpose-index :artifact-identity :decision-replay
   :reach-replay :repair-replay :history-replay :exposure-replay :scenario-replay
   :identity-replay :report-complete])

(def dag-fee-controls
  "Declared expectations from examples/scenarios/golden.edn for the repository
   DAG golden run. Shown beside OW as a comparison only; not re-derived here."
  {:status :declared-comparison-only
   :source "examples/scenarios/golden.edn :expect"
   :providers {:E {:earned 500 :returned 0} :F {:earned 400 :returned 100}}})

(defn- provenance []
  (let [p (stages/provenance {:stage :ow})]
    (assoc p :verifier {:id "prf.network.dag.v2.over-withdrawal-bundle"
                        :revision (:learning-revision p)}
           :case-pin o/external-pin)))

(defn- scenario-files [] (zipmap replay/scenario-names o/scenario-paths))

(defn- run-files
  "Every recorded input and derived report, keyed by bundle path."
  [c recs-bytes recs case-bytes scen-bytes {:keys [objection successor variants]} rep]
  (let [body #(get (:bodies %) "objection.edn")]
    (merge
     {"case/case.edn" case-bytes
      "case/pin.edn" (u/edn-str {:sha256 o/external-pin :file "case/case.edn"})
      "records/records.edn" recs-bytes
      "purposes/index.edn" (u/edn-str {:purposes (:purposes recs)
                                       :case-edges (:edges c)
                                       :records-edges (:edges recs)})
      "evidence/objection/manifest.edn" (u/edn-str (:manifest objection))
      "evidence/objection/bodies/objection.edn" (body objection)
      "evidence/successor/manifest.edn" (u/edn-str (:manifest successor))
      "evidence/successor/bodies/objection.edn" (body successor)
      "report/report.edn" (u/edn-str (replay/canon rep))}
     (into {} (for [[k bs] scen-bytes] [(str "scenarios/" (name k) ".edn") bs]))
     (into {} (for [[v {:keys [probes]}] variants]
                [(str "runs/" (name v) "/probes.edn") (u/edn-str probes)]))
     (into {} (for [[v {:keys [steps repair-events]}] variants]
                [(str "runs/" (name v) "/events.edn")
                 (u/edn-str {:steps steps :repair-events repair-events})])))))

(defn run!
  "Run OW-01 live into a new directory out and write the bundle. Prints the
   bundle root and returns {:root :out :self-check}. The self-check verifies the
   fresh directory against the root just produced; it is not independent."
  [out]
  (u/refuse-existing-out! out)
  (let [work (u/temp-dir "prf-ow-run-")]
    (try
      (let [c (o/read-case o/case-path o/external-pin)
            case-bytes (u/read-bytes o/case-path)
            recs-bytes (u/read-bytes o/records-path)
            recs (o/read-records)
            scen-bytes (into {} (for [[k p] (scenario-files)] [k (u/read-bytes p)]))
            live (run/observe! c work)
            objection (:objection live)
            rep (replay/report {:case c :records recs
                                :scenarios (replay/scenario-overlays scen-bytes)
                                :objection-root (:root objection)
                                :variants (:variants live)})
            files (run-files c recs-bytes recs case-bytes scen-bytes live rep)
            res (bundle/write-bundle! out {:files files :stage :ow :schema-name schema
                                           :provenance (provenance)})]
        (println (str "Bundle root " (:root res)))
        (assoc res :self-check (:valid? (verify (:out res) (:root res)))))
      (finally (u/delete-tree! work)))))

;; --------------------------------------------------------------- verifier

(defn- try-or-nil [f] (try (f) (catch Throwable _ nil)))

(defn- ok? [thunk] (boolean (try (thunk) (catch Throwable _ false))))

(defn- check [id ok-flag & [detail]] {:check id :ok? (boolean ok-flag) :detail detail})

(defn- variant-inputs
  "Recorded probes, steps and repair events of one variant."
  [rd v]
  (let [p (replay/parse-edn-bytes (rd (str "runs/" (name v) "/probes.edn")))
        e (replay/parse-edn-bytes (rd (str "runs/" (name v) "/events.edn")))]
    {:probes p :steps (:steps e) :repair-events (:repair-events e)}))

(defn- artifact-ok?
  "Manifest root is the recorded identity and every body matches its digest."
  [rd prefix manifest]
  (and (some? manifest)
       (every? (fn [{:keys [name digest length]}]
                 (let [body (rd (str prefix "/bodies/" name))]
                   (and body (= digest (u/digest body)) (= length (alength ^bytes body)))))
               (:components manifest))))

(defn- outcome-summary
  "Human-facing projection of the replayed report, shown only after success."
  [rep]
  {:order-invariance (select-keys (get-in rep [:shared :order-invariance])
                                  [:invariant? :table-matches?])
   :rollback-both-void (get-in rep [:shared :rollbacks :both-void])
   :variants (into {}
                   (for [[v body] (:variants rep)]
                     [v {:d1 (get-in body [:d1 :conclusion])
                         :d2 (get-in body [:d2 :conclusion])
                         :reasoning-complete {3 (get-in body [:reach [:reasoning 3] :complete?])
                                              4 (get-in body [:reach [:reasoning 4] :complete?])}
                         :historical-decision-complete
                         {3 (get-in body [:reach [:historical-decision 3] :complete?])
                          4 (get-in body [:reach [:historical-decision 4] :complete?])}
                         :repairs-at-4 (into {} (for [[id s] (get-in body [:service 4 :repairs])]
                                                  [id (:status s)]))}]))})

(defn- esap-control
  "Optional comparison against a separately verified ESAP bundle. Missing,
   invalid, wrong-schema or wrong-root inputs are a visible gap and never
   change the OW results."
  [esap-dir esap-root]
  (let [r (o/esap-context esap-dir esap-root)]
    (cond
      (:gap r) {:status :gap :reason (:gap r) :comparison-only? true}
      (not (:p2 r)) {:status :gap :reason "ESAP comparison has no P2 totals"
                     :comparison-only? true}
      :else {:status :shown :comparison-only? true
             :esap-p2 (select-keys (:p2 r) [:earned :returned-fee :released-principal
                                            :repair-principal])
             :note "ESAP P2 is a separate programme. It is not OW funding or OW retention proof."})))

(defn- properties [by-id expect-root?]
  (let [ok (fn [& ids] (every? #(:ok? (by-id %)) ids))]
    {:integrity {:status (cond (not (ok :bundle-integrity)) :failed
                               (not expect-root?) :not-established
                               (not (ok :external-root)) :failed
                               :else :established)
                 :basis "file digests against the manifest; bundle root against the supplied external root"}
     :replay {:status (if (every? ok semantic-checks) :established :failed)
              :basis "every derived outcome recomputed from recorded inputs and compared with the saved report"}
     :authorship-provenance {:status :not-established
                             :basis "rulings, relationships and receipts are simulated inputs; provenance is a local revision and dirty-state record"}
     :operational-independence {:status :not-established
                                :basis "one machine, one operator, loopback providers"}
     :continuous-availability {:status :not-established
                               :basis "probes are point-in-time at cutoffs 1 to 4"}
     :payment {:status :not-established
               :basis "amounts are simulated credits; no ledger or settlement"}}))

(defn verify
  "Offline verification of an ow-bundle.v1 directory against an external root.
   Reads only the directory. Optional :esap-dir and :esap-root (defaulting to
   PRF_ESAP_BUNDLE and PRF_ESAP_ROOT) add a comparison control only. Returns
   {:valid? :bundle-root :checks :outcomes :esap :dag-fee-controls :properties}.
   Case-derived outcomes are withheld unless every OW check passes."
  ([dir expect-root] (verify dir expect-root {}))
  ([dir expect-root {:keys [esap-dir esap-root]}]
   (let [b (bundle/read-bundle dir)
         mf (:manifest b)
         root (:bundle/root mf)
         rd (fn [p] (try-or-nil #((:read b) p)))
         case-bs (try-or-nil #(rd "case/case.edn"))
         c (try-or-nil #(replay/parse-case case-bs))
         recs (try-or-nil #(replay/parse-edn-bytes (rd "records/records.edn")))
         objm (try-or-nil #(replay/parse-edn-bytes (rd "evidence/objection/manifest.edn")))
         succm (try-or-nil #(replay/parse-edn-bytes (rd "evidence/successor/manifest.edn")))
         saved (try-or-nil #(replay/parse-edn-bytes (rd "report/report.edn")))
         objection-root (try-or-nil #(a/artifact-root objm))
         rep (try-or-nil
              #(replay/report
                {:case c :records recs
                 :scenarios (replay/scenario-overlays
                             (into {} (for [k replay/scenario-names]
                                        [k (rd (str "scenarios/" (name k) ".edn"))])))
                 :objection-root objection-root
                 :variants (into {} (for [v replay/variant-names]
                                      [v (variant-inputs rd v)]))}))
         same? (fn [path]
                 (and rep saved (= (replay/canon (get-in rep path))
                                   (replay/canon (get-in saved path)))))
         variants-same? (fn [& ks]
                          (every? (fn [v] (every? #(same? [:variants v %]) ks))
                                  replay/variant-names))
         identity-ok? (fn [] (and (some? objection-root)
                                  (artifact-ok? rd "evidence/objection" objm)
                                  (artifact-ok? rd "evidence/successor" succm)
                                  (= objection-root (get-in saved [:identity :objection-root]))))
         checks
         [(check :bundle-integrity (empty? (:errors b))
                 {:errors (:errors b) :files (:bad-files b)})
          (check :schema-recognised (= schema (:schema mf)) {:schema (:schema mf)})
          (check :external-root (and (some? expect-root) (= expect-root root))
                 {:supplied? (some? expect-root) :bundle-root root})
          (check :case-pin (and (some? case-bs) (some? c)
                                (= o/external-pin (u/sha256-hex case-bs))))
          (check :records-schema (= :prf-ow-records-v1 (:schema recs)))
          (check :purpose-index
                 (ok? #(= (replay/canon (replay/parse-edn-bytes (rd "purposes/index.edn")))
                          (replay/canon {:purposes (:purposes recs)
                                         :case-edges (:edges c)
                                         :records-edges (:edges recs)}))))
          (check :artifact-identity (ok? identity-ok?))
          (check :decision-replay (ok? #(variants-same? :d1 :d2 :summaries)))
          (check :reach-replay (ok? #(variants-same? :reach :influence :exclusions)))
          (check :repair-replay (ok? #(variants-same? :service)))
          (check :history-replay (ok? #(variants-same? :history)))
          (check :exposure-replay (ok? #(and (same? [:shared :order-invariance])
                                             (same? [:shared :rollbacks]))))
          (check :scenario-replay (ok? #(same? [:shared :scenarios])))
          (check :identity-replay (ok? #(same? [:identity])))
          (check :report-complete (and rep saved (= (replay/canon rep) (replay/canon saved))))]
         by-id (into {} (map (juxt :check identity) checks))
         valid? (every? :ok? checks)]
     {:valid? valid?
      :bundle-root root
      :checks checks
      :outcomes (when (and valid? rep) (outcome-summary rep))
      :esap (esap-control (or esap-dir (System/getenv "PRF_ESAP_BUNDLE"))
                          (or esap-root (System/getenv "PRF_ESAP_ROOT")))
      :dag-fee-controls dag-fee-controls
      :properties (properties by-id (some? expect-root))
      :limitation "Replay establishes consistency with recorded inputs. It does not establish authorship, independent operation, continuous availability or payment."})))

(defn render
  "Plain-text projection of a verify result."
  [{:keys [valid? bundle-root checks outcomes esap properties]}]
  (str "OW bundle " bundle-root ": " (if valid? "VALID" "INVALID") "\n"
       (str/join "\n" (for [{:keys [check ok? detail]} checks]
                        (str "  " (if ok? "ok   " "FAIL ") (name check)
                             (when (and (not ok?) detail) (str "  " (pr-str detail))))))
       "\n"
       (if outcomes
         (str "Outcomes (replayed)\n" (pr-str outcomes) "\n")
         "Outcomes withheld: OW evidence did not verify.\n")
       "ESAP comparison: " (pr-str esap) "\n"
       "Properties (reported separately):\n"
       (str/join "\n" (for [[k {:keys [status basis]}] properties]
                        (format "  %-26s %-16s %s" (name k) (name status) basis)))
       "\n"))
