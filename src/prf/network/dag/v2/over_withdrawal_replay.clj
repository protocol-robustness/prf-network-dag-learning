(ns prf.network.dag.v2.over-withdrawal-replay
  "Pure replay of a saved OW-01 run. Every derived value comes from the case
   bytes, the committed records, the scenario overlays, the objection artifact
   identity and each variant's recorded probes and operator steps. No file, no
   provider and no repository path is read here, so the run and the offline
   verifier share one code path. Records are assembled per variant: the
   objection keeps its exact artifact root and its probes replace the fixed
   objection probes of records.edn. Other members keep their committed probes."
  (:require [prf.network.dag.v2.over-withdrawal :as o]
            [prf.network.dag.v2.over-withdrawal-records :as rec]
            [prf.network.dag.v2.util :as u]))

(def purposes [:arithmetic :reasoning :historical-decision
               :current-exposure :current-reliance :service-accountability])
(def reader-cutoffs [3 4])
(def decision-pairs [[1 1] [1 3] [1 4] [3 3] [3 4] [4 4]])
(def scenario-names [:funding-51 :funding-51-largest-remainder :reasoning-gated])
(def variant-names [:main :all-copies-lost])

(defn canon
  "Comparable form: sets become sorted vectors, ratios become strings."
  [x] (u/canonical-safe x))

(defn parse-edn-bytes [^bytes bs] (u/read-edn (String. bs "UTF-8")))

(defn parse-case
  "The case as recorded bytes, refused unless it has the case schema."
  [^bytes bs]
  (let [c (parse-edn-bytes bs)]
    (when-not (= :prf-example/over-withdrawal-v1 (:schema c))
      (rec/fail! :schema {:schema (:schema c)}))
    c))

(defn assemble
  "Records as seen by one variant. The objection identity is the exact artifact
   root. Its probes and the repair events are the variant's recorded history."
  [recs objection-root {:keys [probes repair-events]}]
  (-> recs
      (update :probes #(into (vec (remove (fn [p] (= :objection (:member p))) %))
                             probes))
      (assoc :repair-events (vec repair-events))
      (assoc-in [:nodes :objection :root] objection-root)))

(defn- stream
  "Events of one kind, each keeping its position in its own stream."
  [kind xs event-of]
  (map-indexed (fn [i x] (assoc (event-of x) :kind kind :position i)) xs))

(defn history
  "Event history in known-time order: funding, approval, receipts,
   relationship snapshots, probes, repair events and operator steps."
  [c recs {:keys [probes repair-events steps]}]
  (->> (concat
        (stream :funding (:funding c)
                #(select-keys % [:id :known :effective :amount :revises]))
        (stream :approval [(:approval c)]
                #(hash-map :id (:id %) :known (:known %) :funding (:funding %)
                           :approved (:approved %)))
        (stream :receipt (:payouts c)
                #(select-keys % [:id :known :to :amount]))
        (stream :relationship (:relationships recs)
                #(hash-map :known (:known %) :version (:version %)
                           :effective (:effective %)))
        (stream :probe probes
                #(hash-map :known (:at %) :member (:member %)
                           :status (:status %) :reader (:reader %)))
        (stream :repair repair-events
                #(select-keys % [:event :known :evidence]))
        (stream :step steps
                #(assoc (dissoc % :at) :known (:at %))))
       (sort-by (juxt :known :kind :position))
       vec))

(defn- variant-body
  "Everything derived for one variant at the fixed decision and reader cutoffs."
  [c recs variant]
  (let [ctx (o/base-ctx c recs)
        summaries (into {} (for [[t r] decision-pairs]
                             [[t r] (o/summary ctx t r)]))]
    {:d1 (o/original-decision ctx)
     :d2 (o/reassessment ctx 3)
     :summaries summaries
     :reach (into {} (for [p purposes, r reader-cutoffs]
                       [[p r] (o/reach-recorded c p r {:records recs})]))
     :influence (into {} (for [[t r] [[1 4] [3 4]]]
                           [[t r] (o/influence ctx t r)]))
     :exclusions {1 (o/exclusions c 1) 3 (o/exclusions c 3)}
     :service (into {} (for [t [1 3 4]] [t (o/subscription-view c t recs)]))
     :history (history c recs variant)}))

(defn- shared-body
  "Outcomes that do not depend on any variant's probes or steps."
  [c recs scenarios]
  {:order-invariance (select-keys (o/order-invariance c)
                                 [:runs :sets :invariant? :table-matches? :mismatches])
   :rollbacks (into {} (for [s [:none :payments-void :approval-void :both-void]]
                         [s (:metrics (o/rollback c 50 s))]))
   :scenarios (into {} (for [k scenario-names]
                         [k (o/run-scenario c (get scenarios k) :records recs)]))})

(defn report
  "Derived outcomes for a saved run. Inputs: {:case c :records recs :scenarios
   {name overlay} :objection-root root :variants {name {:probes :repair-events
   :steps}}}. Every key is a pure function of these inputs."
  [{:keys [case records scenarios objection-root variants]}]
  {:identity {:case (o/case-identity case)
              :records (rec/record-root :records records)
              :objection-root objection-root
              :policy (into {} (for [[pid p] (:policies records)]
                                 [pid (rec/record-root :policy p)]))}
   :shared (shared-body case records scenarios)
   :variants (into (sorted-map)
                   (for [v variant-names :when (contains? variants v)]
                     [v (variant-body case (assemble records objection-root (variants v))
                                      (variants v))]))})

(defn scenario-overlays
  "Overlay maps keyed by scenario name from their recorded bytes."
  [scenario-bytes]
  (into {} (for [[k bs] scenario-bytes] [k (parse-edn-bytes bs)])))
