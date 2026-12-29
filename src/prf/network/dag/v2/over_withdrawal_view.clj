(ns prf.network.dag.v2.over-withdrawal-view
  "Presentation projection of OW-01 for the Clerk notebook.

   Evidence is accepted only through over-withdrawal-bundle/verify against an
   external root. Outcomes come from the verified saved report (equal to the
   replay by the :report-complete check) or from the evaluator run on the
   verified case, records and recorded probes. The notebook displays these
   values and computes none of them.

   States: :valid (verified), :missing (no bundle directory, or PRF_OW_BUNDLE
   unset) and :invalid (bundle present but integrity, root or semantic checks
   fail). Case-derived values are suppressed unless the state is :valid. When
   the bundle is unset, the fixed teaching case is attached as
   :fixed, labelled unverified, and it never counts as evidence."
  (:require [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.over-withdrawal :as o]
            [prf.network.dag.v2.over-withdrawal-bundle :as ob]
            [prf.network.dag.v2.over-withdrawal-replay :as replay]))

(defn env-config
  "Selections from the environment. Nothing here is a default value of evidence."
  []
  {:bundle (System/getenv "PRF_OW_BUNDLE")
   :root (System/getenv "PRF_OW_ROOT")
   :esap-dir (System/getenv "PRF_ESAP_BUNDLE")
   :esap-root (System/getenv "PRF_ESAP_ROOT")})

(defn fixed-case
  "The fixed teaching case, replayed from the repository file. Unverified."
  []
  (o/examine))

(defn- main-inputs
  "Recorded probes, operator steps and repair events of the main variant."
  [rd]
  (let [e (replay/parse-edn-bytes (rd "runs/main/events.edn"))]
    {:probes (replay/parse-edn-bytes (rd "runs/main/probes.edn"))
     :steps (:steps e)
     :repair-events (:repair-events e)}))

(defn- directory? [path]
  (and (string? path) (.isDirectory (java.io.File. ^String path))))

(defn evidence
  "Evidence state for a configuration map from env-config (or the same shape)."
  [{:keys [bundle root esap-dir esap-root]}]
  (cond
    (not (seq bundle))
    {:state :missing :fixed (fixed-case)
     :gap "No saved OW bundle selected. Set PRF_OW_BUNDLE to an ow-bundle.v1 directory and PRF_OW_ROOT to its external root."}

    (not (directory? bundle))
    {:state :missing :fixed (fixed-case)
     :gap (str "No bundle directory at " bundle)}

    :else
    (let [res (ob/verify bundle root {:esap-dir esap-dir :esap-root esap-root})]
      (if-not (:valid? res)
        {:state :invalid :verify res
         :gap (str "Bundle failed verification. Failed checks: "
                   (pr-str (vec (for [c (:checks res) :when (not (:ok? c))] (:check c)))))}
        (let [b (bundle/read-bundle bundle)
              rd (:read b)
              c (replay/parse-case (rd "case/case.edn"))
              recs (replay/parse-edn-bytes (rd "records/records.edn"))
              saved (replay/parse-edn-bytes (rd "report/report.edn"))
              objection-root (get-in saved [:identity :objection-root])]
          {:state :valid :bundle-root (:bundle-root res) :verify res
           :case c :records recs :saved saved :objection-root objection-root
           :recs (replay/assemble recs objection-root (main-inputs rd))})))))

(defn headline
  "One sentence stating what the evidence state does and does not establish."
  [ev]
  (case (:state ev)
    :valid (str "**Verified saved bundle** `" (:bundle-root ev) "`. Replay agrees with every recorded outcome. "
                "Authorship, operational independence, continuous availability and payment are not established.")
    :invalid (str "**Invalid evidence.** " (:gap ev) " Case-derived results are suppressed.")
    :missing (str "**Missing evidence.** " (:gap ev) " Case-derived verified results are suppressed.")))

(defn when-valid
  "Apply f to evidence only in the :valid state. Otherwise return the suppression."
  [ev f]
  (if (= :valid (:state ev))
    (f ev)
    {:suppressed true :state (:state ev) :gap (:gap ev)}))

(defn table-or-gap
  "A Clerk table from f applied to verified evidence, or a one-row gap table that
   names the state. Keeps suppression visible wherever a value would appear."
  [ev f]
  (if (= :valid (:state ev))
    (f ev)
    {:head ["evidence state" "what is suppressed"]
     :rows [[(name (:state ev)) (:gap ev)]]}))

(defn checks
  "Each check of the verifier as a row, in its reported order."
  [ev]
  (when-let [res (:verify ev)]
    (vec (for [c (:checks res)] {:check (name (:check c)) :ok? (:ok? c)}))))

(defn d1
  "D1 at its own cutoff T1, as saved and replayed. Recorded."
  [ev]
  {:basis :recorded :decision (get-in ev [:saved :variants :main :d1])})

(defn d2
  "D2 at T3 under the revised funding, a new record linked to D1. Recorded."
  [ev]
  {:basis :recorded :decision (get-in ev [:saved :variants :main :d2])})

(defn- revised-amount [c] (:amount (second (:funding c))))

(defn subsets
  "Every receipt subset with its exposure at the revised funding. Recorded."
  [ev]
  (let [c (:case ev)
        rows (:rows (o/order-invariance c))]
    {:basis :recorded
     :funding (revised-amount c)
     :verified-table? (get-in ev [:saved :shared :order-invariance :table-matches?])
     :rows (vec (for [[label ids _] o/table-expected
                      :let [[paid open agg indiv committed] (rows label)]]
                  {:subset label :receipts ids :paid paid :open open
                   :aggregate agg :individual indiv :committed committed}))}))

(defn selection
  "Exposure for any receipt subset at any funding. Recorded when the subset is
   one of the eight in the table and funding is the revised amount. Otherwise
   hypothetical: a reader's choice, computed by the evaluator."
  [ev {:keys [receipts funding]}]
  (let [c (:case ev)
        f (or funding (revised-amount c))
        ids (vec receipts)
        recorded-sets (set (for [[_ ids _] o/table-expected :when (vector? ids)] (set ids)))]
    (try
      (let [x (o/exposure c f ids)]
        {:basis (if (and (= f (revised-amount c)) (contains? recorded-sets (set ids)))
                  :recorded :hypothetical)
         :receipts ids :funding f :paid (reduce + (:paid x)) :open (:open x)
         :aggregate-excess (nth (:metrics x) 0)
         :individual-excess (nth (:metrics x) 1)
         :committed-shortfall (nth (:metrics x) 2)})
      (catch clojure.lang.ExceptionInfo e
        {:basis :rejected :reason (:reason (ex-data e)) :receipts ids :funding f}))))

(defn alice-carol
  "The Alice-plus-Carol case: two receipts, revised funding."
  [ev]
  (selection ev {:receipts [:pa :pc]}))

(def ^:private purposes replay/purposes)

(declare cutoff)

(defn grid
  "Rows for the client-side selector: each of the eight receipt subsets at the
   original and revised funding, and decision 1 at reader cutoffs 1 to 4. Every
   row carries its basis (recorded, reader-selected or hypothetical)."
  [ev]
  (let [c (:case ev)]
    {:selections (vec (for [[_ ids _] o/table-expected :when (vector? ids)
                            f [nil (:amount (first (:funding c)))]]
                        (selection ev {:receipts ids :funding f})))
     :cutoffs (vec (for [r [1 2 3 4]]
                     (select-keys (cutoff ev {:decision 1 :reader r})
                                  [:decision-cutoff :reader-cutoff :basis :conclusion :reliance
                                   :reasoning-complete? :arithmetic-complete? :objection-status])))}))

(defn cutoff
  "Decision at cutoff decision-t examined at reader cutoff reader-t. A pair that
   the saved report records is marked :recorded and checked against it. Other
   reader cutoffs are recomputed from the same recorded probes."
  [ev {:keys [decision reader]}]
  (cond
    (not (contains? #{1 2 3 4} decision))
    {:error "decision cutoff must be 1 to 4" :decision decision}

    (not (contains? #{0 1 2 3 4} reader))
    {:error "reader cutoff must be 0 to 4" :reader reader}

    :else
    (let [c (:case ev)
          recs (:recs ev)
          ctx (o/base-ctx c recs)
          s (o/summary ctx decision reader)
          saved (get-in ev [:saved :variants :main :summaries [decision reader]])
          reach (into {} (for [p purposes]
                           [p (o/reach-recorded c p reader {:records recs})]))]
      {:decision-cutoff decision :reader-cutoff reader
       :basis (if (and saved (= (replay/canon s) (replay/canon saved)))
                :recorded :reader-selected)
       :conclusion (:d1 s) :reliance (:reliance s)
       :selected (:selected s) :selected-amount (:selected-amount s)
       :reasoning-complete? (:reasoning-complete? s)
       :arithmetic-complete? (:arithmetic-complete? s)
       :reach (into {} (for [[p r] reach]
                         [p {:complete? (:complete? r) :missing (:missing r)}]))
       :objection-status (get-in reach [:reasoning :members :objection :status])
       :service (o/subscription-view c reader recs)})))

(defn service
  "Subscription accountability at reader cutoff t: diversity, independent
   control, retrieval and repair obligations, each reported separately."
  [ev t]
  (let [v (o/subscription-view (:case ev) t (:recs ev))]
    (select-keys v [:responsible :in-term :terminal-stores :diversity
                    :independent-control :retrieval :trigger :repairs])))

(defn esap
  "The optional ESAP comparison from the verifier. It never supplies OW funding.
   A gap unless PRF_ESAP_BUNDLE and PRF_ESAP_ROOT are set and verified."
  [ev]
  (or (get-in ev [:verify :esap])
      {:status :gap :comparison-only? true
       :reason "No OW verification ran, so there is no OW run to compare against."}))

(defn cutoff-table
  "Decision examined at every reader cutoff 1 to 4. A (decision, reader) pair
   that the saved report records is :recorded. Any other pair is a
   reader-selected recomputation from the same recorded probes."
  [ev decision]
  (vec (for [r [1 2 3 4]
             :let [x (cutoff ev {:decision decision :reader r})]]
         {:reader-cutoff r :basis (:basis x) :objection (:objection-status x)
          :arithmetic (:arithmetic-complete? x) :reasoning (:reasoning-complete? x)
          :historical-decision (get-in x [:reach :historical-decision :complete?])
          :conclusion (:conclusion x)})))

(defn service-table
  "Subscription accountability at T1, T3 and T4, one row each."
  [ev]
  (vec (for [t [1 3 4]
             :let [s (service ev t)]]
         {:cutoff t :in-term (:in-term s)
          :distinct-terminals (get-in s [:diversity :distinct])
          :required (get-in s [:diversity :required])
          :diversity-met? (get-in s [:diversity :met?])
          :independent-control (:independent-control s)
          :original-bytes (get-in s [:retrieval :original-bytes])
          :repair-obligations (count (:repairs s))})))
