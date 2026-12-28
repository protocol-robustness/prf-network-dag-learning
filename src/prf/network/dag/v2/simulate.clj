(ns prf.network.dag.v2.simulate
  "Execute a fault timeline against real stores and loopback HTTP servers.

   Every observation is a fresh, empty-cache reader fetching the full funded set
   from the named provider over HTTP. Observations record per-root outcomes
   only; ports, nonces and timings are kept under :raw and are excluded from
   the deterministic projection."
  (:require [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.transport :as t]
            [prf.network.dag.v2.util :as u])
  (:import [java.security SecureRandom]))

(defn- nonce [] (let [b (byte-array 8)] (.nextBytes (SecureRandom.) b) (u/sha256-hex b)))

;; --------------------------------------------------------------------- stores

(defn populate-store!
  "Publish the named research ids into a store, copying envelopes when given."
  [store research ids & [{:keys [envelopes]}]]
  (doseq [k ids]
    (a/publish! store (research k))
    (when-let [env (get envelopes (:root (research k)))] (a/store-envelope! store env))))

(defn copy-store-contents!
  "Reconstruct a store from a bundle export for the listed roots, verifying
   every identity on the way in."
  [source-store dest-store roots]
  (doseq [r roots]
    (if-let [art (a/load-artifact source-store r)]
      (do (a/publish! dest-store art)
          (when-let [env (a/read-envelope source-store r)] (a/store-envelope! dest-store env)))
      (throw (ex-info "Export is missing a placed artifact" {:reason :export/missing :root r})))))

;; ------------------------------------------------------------------- retrieval

(defn full-retrieval
  "Fetch every root of the funded set from one provider into a brand-new empty
   reader store. Returns {root outcome} plus raw detail."
  [work-dir provider set-members {:keys [probe-id] :as opts}]
  (let [reader (a/open-store! (u/path work-dir "readers" (str (hash [probe-id (nonce)]) "-" (System/nanoTime))))
        n (nonce)
        t0 (System/nanoTime)
        receipts (mapv #(t/fetch-artifact! reader provider % {:probe probe-id :nonce n}) set-members)]
    {:results (into (sorted-map) (map (fn [r] [(:root r) (:outcome r)]) receipts))
     :raw {:endpoint (:base provider) :nonce n :attempts (count receipts)
           :elapsed-ms (long (/ (- (System/nanoTime) t0) 1e6))}}))

(defn graph-probe
  "Whole-graph probe of `target` for a report cutoff. Each declared archive is
   tried alone from an empty reader, then all archives together as fallbacks.
   Direct publisher copies are reported separately and never count."
  [work-dir cutoff index target-root providers {:keys [c-root]}]
  {:pre [(some? c-root)]}
  (let [expected (fx/closure index target-root)
        alone (into (sorted-map)
                    (for [p providers]
                      (let [reader (a/open-store! (u/path work-dir "readers" (str "g" cutoff "-" (name (:id p)) "-" (System/nanoTime))))
                            res (t/fetch-closure! reader [p] target-root {:expected-closure expected})]
                        [(:id p) {:verified (vec (sort (for [[r v] (:results res) :when (= :verified (:status v))] r)))
                                  :statuses (into (sorted-map) (map (fn [[r v]] [r (:status v)]) (:results res)))}])))
        c-alone (into (sorted-map)
                      (for [p providers]
                        (let [reader (a/open-store! (u/path work-dir "readers" (str "c" cutoff "-" (name (:id p)) "-" (System/nanoTime))))
                              res (t/fetch-closure! reader [p] c-root {:expected-closure (fx/closure index c-root)})]
                          [(:id p) (= :verified (get-in res [:results c-root :status]))])))
        reader (a/open-store! (u/path work-dir "readers" (str "g" cutoff "-all-" (System/nanoTime))))
        combined (t/fetch-closure! reader providers target-root {:expected-closure expected})
        bodies (into {} (for [k fx/ids :let [r (get-in index [:artifacts k])
                                              art (a/load-artifact reader r)] :when art] [k art]))]
    {:cutoff cutoff :target target-root :expected-closure (vec (sort expected))
     :results (into (sorted-map)
                    (for [r (sort expected)]
                      (let [v (get (:results combined) r)]
                        [r {:status (or (:status v) :absent)
                            :served-by (:served-by v)
                            :attempts (mapv #(select-keys % [:provider :outcome :detail]) (:attempts v))}])))
     :per-archive alone
     :c-per-archive c-alone
     :serving-archives-with-c (count (filter true? (vals c-alone)))
     :replay-a (fx/replay-a bodies)
     :publisher-copies {:declared-serving-origins 0
                        :note "Author copies are reported separately and are never declared serving origins."}
     :reader {:fresh? true :shared-cache? false}}))

;; ------------------------------------------------------------------- timeline

(defn- apply-event! [world {:keys [op provider artifact from] :as ev} research index]
  (let [store (get-in world [:stores provider])
        root (get-in index [:artifacts artifact])]
    (case op
      :remove (do (a/remove-artifact! store root) {:applied ev :result :removed})
      :restore (let [src (get-in world [:providers from])
                     rc (t/fetch-artifact! store src root)]
                 {:applied ev :result (:outcome rc)})
      {:applied ev :result :noop})))

(defn run-epochs!
  "Run epochs from..to inclusive. `world` holds :stores, :providers and
   :observers. Returns {:events :observations :probes :graph-probes}."
  [{:keys [world research index scenario programme work-dir from-epoch to-epoch run-id archives]}]
  (let [set-members (:set-members programme)
        events (atom []) obs (atom []) probes (atom []) graph (atom [])
        c-root (get-in index [:artifacts :C])
        graph-at (set (:graph-probes scenario))]
    (doseq [e (range from-epoch (inc to-epoch))]
      (doseq [ev (filter #(and (= e (:epoch %)) (#{:remove :restore} (:op %))) (:events scenario))]
        (swap! events conj (assoc (apply-event! world ev research index) :epoch e)))
      (doseq [slot (range 1 (inc (get-in programme [:policy :slots])))
              :let [provider-id ((requiring-resolve 'prf.network.dag.v2.retention/provider-for) programme slot e)]
              :when provider-id
              observer (sort (keys (:observers programme)))]
        (let [probe-id (str run-id "/e" e "/" (name provider-id) "/" (name observer))
              outage? (some #(and (= e (:epoch %)) (= :observer-outage (:op %))
                                  (= provider-id (:provider %))
                                  (or (nil? (:observer %)) (= observer (:observer %))))
                            (:events scenario))
              delay (or (some #(when (and (= e (:epoch %)) (= :delay-submission (:op %)) (= provider-id (:provider %))) (:delay %))
                              (:events scenario)) 0)
              probe {:probe-id probe-id :run run-id :epoch e :provider provider-id :observer observer
                     :set-root (:set-root programme) :deadline (+ e (get-in programme [:policy :resolution-grace-epochs]))}]
          (swap! probes conj probe)
          (if outage?
            (swap! events conj {:epoch e :applied {:op :observer-outage :provider provider-id :observer observer} :result :no-observation})
            (let [{:keys [results raw]} (full-retrieval work-dir (get-in world [:providers provider-id]) set-members {:probe-id probe-id})]
              (swap! obs conj {:observation-id (str "obs:" probe-id) :probe-id probe-id :provider provider-id
                               :observer observer :epoch e :observed-epoch e :set-root (:set-root programme)
                               :results results :received-at (+ e delay) :raw raw})))))
      (when (graph-at e)
        (swap! graph conj (graph-probe work-dir e index (get-in index [:artifacts :D])
                                       (mapv #(get-in world [:providers %]) archives) {:c-root c-root}))))
    {:events @events :observations @obs :probes @probes :graph-probes @graph}))
