;; # Anatomy of an Over-Withdrawal
;; **PRF Examinable Examples · OW-01 · 1.0.0**
;;
;; **Question.** How could a correct 70-credit allocation leave a 20-credit
;; shortfall, what could the original approver have known, and which
;; conclusions can a later reader still verify?
;;
;; All amounts are simulated credits. This notebook displays values computed by
;; `prf.network.dag.v2.over-withdrawal-view` from a saved bundle that has passed
;; `over-withdrawal-bundle/verify` against an external root. No cell computes a
;; number. Labels say whether a value is **recorded** (in the verified saved
;; report, or replayed from it) or **reader-selected** (recomputed from the
;; same recorded inputs at a cutoff you chose).
;;
;;     PRF_OW_BUNDLE=/tmp/ow-out PRF_OW_ROOT=<external-root> \
;;       clojure -M -e "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:port 7777 :browse? false}) (clerk/show! \"notebooks/anatomy_of_an_over_withdrawal.clj\")"
;;
;; Unset PRF_OW_BUNDLE shows the fixed teaching case, labelled unverified.
(ns anatomy-of-an-over-withdrawal
  (:require [nextjournal.clerk :as clerk]
            [prf.network.dag.v2.over-withdrawal-view :as v]))

;; ## 0 · Evidence state
;; Three states. Valid: every check passes against the external root. Missing:
;; no bundle selected or directory absent. Invalid: a check fails, for example
;; a raw edit, a resealed edit or a wrong root. Case-derived results appear only
;; when valid.
;; Reads the environment, so the cell is never served from Clerk's cache.
^:nextjournal.clerk/no-cache
(def ev (v/evidence (v/env-config)))

(clerk/md (v/headline ev))

(clerk/table (if-let [cs (v/checks ev)]
               {:head ["verifier check" "result"]
                :rows (mapv (fn [{:keys [check ok?]}] [check (if ok? "ok" "FAIL")]) cs)}
               {:head ["status"] :rows [[(str "state: " (name (:state ev)) ". " (:gap ev))]]}))

;; ### Fixed teaching case
;; Shown only when no verified bundle is selected. These are teaching values
;; from the repository file, not evidence of a run.
(when (= :missing (:state ev))
  (clerk/md "**Unverified fixed case.** Not evidence. Labelled for reading only."))

(when (= :missing (:state ev))
  (clerk/table {:head ["fixed-case timeline entry" "value"]
                :rows (mapv (fn [x] [(pr-str (:cutoff x)) (pr-str (dissoc x :cutoff))])
                            (get-in ev [:fixed :result :timeline]))}))

;; ## 1 · Historical decision D1 at T1 (recorded)
;; At T1 one funding observation recognised 70. The policy approves whole shares
;; when recognised funding covers every commitment. The reviewer's objection
;; was known at T1 and is carried in the reasoning. D1 is replayed at its own
;; cutoff and does not change later.
(clerk/md "**Recorded.** Original approval D1 at its cutoff T1.")
(clerk/code (pr-str (v/when-valid ev v/d1)))

;; ## 2 · Reassessment D2 under F2 (recorded)
;; At T3 a later funding observation recognised 50, effective from T1. D2 is a
;; new record that links to D1 and to the revision it replaces. It denies fresh
;; reliance on the same plan. D1 is not rewritten.
(clerk/md "**Recorded.** Reassessment D2 at T3, linked to D1.")
(clerk/code (pr-str (v/when-valid ev v/d2)))

;; ## 3 · Payment subsets at the revised funding (recorded)
;; Every surviving subset of the three receipts at F2 = 50, plus the void row.
;; Paid and open are the real payments and unpaid promises. The three metrics
;; overlap and are never added together.
(clerk/md "**Recorded.** Order-invariance table at the revised funding. The verified table is the one the evaluator replayed.")
(clerk/table (v/table-or-gap ev
               (fn [e] (let [s (v/subsets e)]
                         {:head ["subset" "receipts" "paid" "open" "aggregate excess" "individual excess" "committed shortfall"]
                          :rows (mapv (juxt (comp name :subset) (comp pr-str :receipts) :paid :open
                                            :aggregate :individual :committed)
                                      (:rows s))}))))

;; ### Select a payment subset
;; Edit `selected-receipts` and `selected-funding` and re-evaluate this cell.
;; `selected-funding` nil means the revised amount F2. A subset in the table at
;; F2 is recorded. Any other subset or funding is hypothetical.
(def selected-receipts [:pa :pc])
(def selected-funding nil)

(clerk/table (v/table-or-gap ev
               (fn [e] (let [s (v/selection e {:receipts selected-receipts :funding selected-funding})]
                         {:head ["basis" "receipts" "funding" "paid" "open" "aggregate excess" "individual excess" "committed shortfall"]
                          :rows [[(name (:basis s)) (pr-str (:receipts s)) (:funding s) (:paid s) (:open s)
                                  (:aggregate-excess s) (:individual-excess s) (:committed-shortfall s)]]}))))

;; ### Choose in the page
;; Pick receipts, funding and a reader cutoff. The values are precomputed from the
;; verified case and recorded probes. Each row says whether it is recorded or a
;; hypothetical. Nothing is computed in the browser.
(clerk/with-viewer
  {:transform-fn clerk/mark-presented
   :render-fn
   '(fn [{:keys [selections cutoffs gap]}]
      (if gap
        [:div [:strong "Suppressed: "] gap]
        (reagent.core/with-let [sel (reagent.core/atom 0) cut (reagent.core/atom 0)]
          (let [s (nth selections @sel) c (nth cutoffs @cut)]
            [:div {:id "ow-selector"}
             [:label "Receipts and funding: "]
             [:select {:id "ow-sel" :value @sel :on-change #(reset! sel (js/parseInt (.. % -target -value)))}
              (map-indexed (fn [i x] [:option {:key i :value i}
                                      (str (if (empty? (:receipts x)) "none" (clojure.string/join "+" (map name (:receipts x))))
                                           " @ " (:funding x))])
                           selections)]
             [:label " Reader cutoff: "]
             [:select {:id "ow-cut" :value @cut :on-change #(reset! cut (js/parseInt (.. % -target -value)))}
              (map-indexed (fn [i x] [:option {:key i :value i} (str "T" (:reader-cutoff x))]) cutoffs)]
             [:p {:id "ow-basis"} (str "Receipts: " (name (:basis s)) " · Reader cutoff: " (name (:basis c)))]
             [:pre {:id "ow-out"}
              (pr-str {:paid (:paid s) :open (:open s) :aggregate-excess (:aggregate-excess s)
                       :individual-excess (:individual-excess s) :committed-shortfall (:committed-shortfall s)
                       :d1-conclusion (:conclusion c) :reliance-at-decision-1 (:reliance c)
                       :reasoning-complete? (:reasoning-complete? c) :objection (:objection-status c)})]]))))}
  (v/when-valid ev v/grid))

;; ## 4 · Alice plus Carol (recorded, highlighted)
;; Alice and Carol have surviving receipts. Aggregate excess is zero, but the
;; individual excess is 14 and the committed shortfall is 20. Zero aggregate
;; excess can hide a beneficiary already above her revised share.
(clerk/md "### Alice plus Carol · recorded")
(clerk/table (v/table-or-gap ev
               (fn [e] (let [s (v/alice-carol e)]
                         {:head ["measure" "credits" "reading"]
                          :rows [["aggregate excess" (:aggregate-excess s) "total paid above recognised funding"]
                                 ["individual excess" (:individual-excess s) "sum of payments above each revised share"]
                                 ["committed shortfall" (:committed-shortfall s) "paid plus unpaid promises above funding"]]}))))

;; ## 5 · Examination cutoffs (decision T1, reader cutoffs 1 to 4)
;; `decision-cutoff` fixes the historical decision. `reader-cutoff` is the
;; moment of retrieval. A pair the saved report records is labelled recorded.
;; Any other pair, such as reader cutoff 2, is reader-selected: recomputed by
;; the evaluator from the same recorded probes.
(def decision-cutoff 1)
(def reader-cutoff 4)

(clerk/md "### Selected examination")
(clerk/table (v/table-or-gap ev
               (fn [e] (let [x (v/cutoff e {:decision decision-cutoff :reader reader-cutoff})]
                         (if (:error x)
                           {:head ["error"] :rows [[(:error x)]]}
                           {:head ["field" "value"]
                            :rows [["basis" (name (:basis x))]
                                   ["decision cutoff" (:decision-cutoff x)]
                                   ["reader cutoff" (:reader-cutoff x)]
                                   ["conclusion" (name (:conclusion x))]
                                   ["reliance" (name (:reliance x))]
                                   ["selected funding" (name (:selected x))]
                                   ["arithmetic complete" (:arithmetic-complete? x)]
                                   ["reasoning complete" (:reasoning-complete? x)]
                                   ["objection retrieval" (name (or (:objection-status x) :unobserved))]]})))))

(clerk/md "### D1 examined at every reader cutoff")
(clerk/table (v/table-or-gap ev
               (fn [e] {:head ["reader cutoff" "basis" "objection" "arithmetic" "reasoning" "historical decision" "conclusion"]
                        :rows (mapv (fn [r] [(:reader-cutoff r) (name (:basis r)) (name (or (:objection r) :unobserved))
                                             (:arithmetic r) (:reasoning r) (:historical-decision r)
                                             (name (:conclusion r))])
                                    (v/cutoff-table e 1))})))

;; ## 6 · Reasoning coverage and objection retrieval (recorded)
;; Each purpose is complete only when every member it needs is verified at that
;; reader cutoff. Unknown and missing evidence never satisfies a gate.
(clerk/table (v/table-or-gap ev
               (fn [e] (let [x (v/cutoff e {:decision decision-cutoff :reader reader-cutoff})]
                         {:head ["purpose" "complete" "missing members"]
                          :rows (mapv (fn [[p r]] [(name p) (:complete? r) (pr-str (:missing r))])
                                      (:reach x))}))))

;; ## 7 · Subscription diversity, independent control and repair (recorded)
;; Two distinct terminal stores is not the same as independent control. Control
;; stays unknown until it is established. A repair obligation is one event with
;; its own identity. Closure needs exact-byte retrieval.
(clerk/table (v/table-or-gap ev
               (fn [e] {:head ["cutoff" "in term" "distinct terminal stores" "required" "diversity met" "independent control" "original bytes" "repair obligations"]
                        :rows (mapv (fn [r] [(:cutoff r) (:in-term r) (:distinct-terminals r) (:required r)
                                             (:diversity-met? r) (name (:independent-control r))
                                             (name (:original-bytes r)) (:repair-obligations r)])
                                    (v/service-table e))})))

;; ## 8 · Optional ESAP comparison
;; A separate retention programme. Its amounts are comparison only and never
;; OW funding. A gap here does not change the OW results above.
(let [x (v/esap ev)]
  (clerk/table {:head ["field" "value"]
                :rows (vec (for [[k val] (dissoc x :comparison-only?)] [(name k) (pr-str val)]))}))

;; ## 9 · What can still be verified
;; Verified here: the saved bundle matches its external root and every
;; recorded outcome is reproduced by replay. Not established: who ruled or
;; authored the inputs, operational independence, continuous availability,
;; and payment. Credits are simulated.
;;
;; Routes and the reproduction commands are in the README.
