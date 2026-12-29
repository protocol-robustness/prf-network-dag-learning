;; # V2 availability walkthrough
;;
;; Reads a saved V2 bundle and shows what can be examined at each recorded
;; cutoff, what each provider earned, and the evidence limits. It never runs a
;; demo and never substitutes fixture results: when the bundle is missing or
;; fails verification you see an explicit gap, not numbers.
;;
;;     PRF_V2_BUNDLE=target/v2/04 clojure -M -e \
;;       "(require '[nextjournal.clerk :as clerk]) (clerk/serve! {:port 7777}) (clerk/show! \"notebooks/v2_availability_walkthrough.clj\")"
;;
;; Every visual below has a plain-text equivalent in the `text-*` vars.
(ns v2-availability-walkthrough
  (:require [nextjournal.clerk :as clerk]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.report :as report]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.verify :as verify]))

;; ## Evidence
(def bundle-path (or (System/getProperty "prf.v2.bundle") (System/getenv "PRF_V2_BUNDLE")))

(def checked
  (cond
    (nil? bundle-path) {:gap "No bundle selected. Set PRF_V2_BUNDLE to a bundle directory."}
    :else (let [res (verify/verify-bundle bundle-path)]
            (if (:valid? res)
              {:run (verify/load-run (bundle/read-bundle bundle-path)) :bundle-root (:bundle-root res)}
              {:gap (str "Bundle failed verification: " (pr-str (remove :ok? (:checks res))))}))))

(def gap (:gap checked))

(clerk/md (if gap
            (str "**Missing evidence.** " gap)
            (str "Verified bundle `" (:bundle-root checked) "`. Offline replay shows consistency with recorded observations, not the truth of a physical network event.")))

;; ## What can I examine at each cutoff?
(def table
  (when-not gap
    (let [{:keys [index graph-probes]} (:run checked)]
      (report/cutoff-table {:index index :graph-probes graph-probes} :D))))

(def text-table
  (if gap gap (clojure.string/join "\n" (for [r table] (pr-str r)))))

(clerk/table (if gap {:head ["status"] :rows [[gap]]}
                 {:head ["cutoff" "verified" "archives serving C" "A replay" "D examinable"]
                  :rows (mapv (juxt :cutoff :verified :serving-with-c :a-replay :d-examinable?) table)}))

;; ## Who earned what? (simulated credits)
(def earned
  (when-not gap
    (let [{:keys [programme evidence]} (:run checked)]
      (report/earned-section programme evidence 11))))

(def text-earned (if gap gap (pr-str (:providers earned))))

(clerk/table (if gap {:head ["status"] :rows [[gap]]}
                 {:head ["provider" "earned" "returned"]
                  :rows (mapv (fn [[p v]] [(name p) (:earned v) (:returned v)]) (:providers earned))}))

;; ## Ledger rows behind the numbers
(clerk/table (if gap {:head ["status"] :rows [[gap]]}
                 {:head ["epoch" "slot" "provider" "state" "earned" "returned" "reason"]
                  :rows (mapv (juxt :epoch :slot (comp name :provider) (comp name :state) :earned :returned (comp name :reason))
                              (:entries earned))}))

;; ## Limits
;; A positive probe means one observer retrieved the funded set during one
;; observation. It does not establish continuous retention, exclusive
;; possession, independent infrastructure or global availability.

;; ## ESAP evidence (optional group)
;;
;; Reads a saved esap-bundle.v1 and shows what its offline verification
;; establishes. Set PRF_ESAP_BUNDLE to a bundle directory written by
;;
;;     clojure -M:esap-demo --out target/esap/01
;;
;; Missing, wrong-schema or invalid evidence is shown as an explicit gap.
;; Nothing is recomputed here: the verifier does the work.

(def esap-bundle-path (or (System/getProperty "prf.esap.bundle") (System/getenv "PRF_ESAP_BUNDLE")))

(def esap-checked
  (cond
    (nil? esap-bundle-path)
    {:gap "No ESAP bundle selected. Set PRF_ESAP_BUNDLE to an esap-bundle.v1 directory."}
    (not= bundle/esap-schema (get-in (bundle/read-bundle esap-bundle-path) [:manifest :schema]))
    {:gap (str "Not an ESAP bundle: " esap-bundle-path)}
    :else
    (let [res (verify/verify-bundle esap-bundle-path)]
      (if (:valid? res)
        {:result res :bundle (bundle/read-bundle esap-bundle-path)}
        {:gap (str "ESAP bundle failed verification: " (pr-str (remove :ok? (:checks res))))}))))

(def esap-gap (:gap esap-checked))

(clerk/md (if esap-gap
            (str "**Missing or invalid ESAP evidence.** " esap-gap)
            (str "Verified ESAP bundle `" (:bundle-root (:result esap-checked)) "`. "
                 "Integrity and reproducible execution are established by replay. "
                 "Provenance, independent operation, availability and settlement are not established.")))

(def text-esap (if esap-gap esap-gap (verify/render-text (:result esap-checked))))

;; ### Checks and properties, as the verifier reports them

(clerk/table (if esap-gap
               {:head ["status"] :rows [[esap-gap]]}
               {:head ["check" "result"]
                :rows (mapv (fn [c] [(name (:check c)) (if (:ok? c) "ok" "FAIL")]) (:checks (:result esap-checked)))}))

(clerk/table (if esap-gap
               {:head ["status"] :rows [[esap-gap]]}
               {:head ["property" "status" "basis"]
                :rows (mapv (fn [[k v]] [(name k) (name (:status v)) (:basis v)])
                            (:properties (:result esap-checked)))}))

;; ### Recorded judgements, in simulated credits

(def esap-judgements
  (when-not esap-gap ((:read-edn (:bundle esap-checked)) "judgements.edn")))

(clerk/table (if esap-gap
               {:head ["status"] :rows [[esap-gap]]}
               {:head ["judgement" "label" "earned" "returned fee" "held fee" "released" "repair" "held principal"]
                :rows (mapv (fn [j]
                              (into [(:id j) (:label j)]
                                    (for [k [:earned :returned-fee :held-fee :released-principal
                                             :repair-principal :held-principal]]
                                      (get-in j [:result :amounts k]))))
                            esap-judgements)}))

;; ### Comparative policies on the same facts

(clerk/table (if esap-gap
               {:head ["status"] :rows [[esap-gap]]}
               {:head ["policy" "earned" "returned fee" "held fee" "released" "repair" "held principal"]
                :rows (mapv (fn [[k v]]
                              (into [(name k)]
                                    (for [kk [:earned :returned-fee :held-fee :released-principal
                                              :repair-principal :held-principal]]
                                      (get-in v [:totals kk]))))
                            (:policies ((:read-edn (:bundle esap-checked)) "comparison.edn")))}))
