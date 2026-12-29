(ns prf.network.dag.v2.verify
  "Offline bundle verification and replay. Reads nothing but the bundle: no
   network, no author or reader directories, no moving files. Replay
   establishes consistency with recorded observations, not the truth of a
   physical network event."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap-bundle :as esap-bundle]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.report :as report]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.util :as u]))

(defn load-run
  "Recorded evidence from a verified bundle."
  [b]
  (let [rd (:read-edn b) has? (set (:paths b))
        opt (fn [p] (when (has? p) (rd p)))]
    {:index (opt "index.edn")
     :signers (opt "signers.edn")
     :independence (opt "stage-02/independence.edn")
     :programme (opt "stage-03/programme.edn")
     :cf-programme (opt "stage-03/counterfactual-programme.edn")
     :evidence (when (has? "stage-03/observations.edn")
                 {:observations (rd "stage-03/observations.edn")
                  :challenges (rd "stage-03/challenges.edn")
                  :dispositions (rd "stage-03/dispositions.edn")})
     :graph-probes (vec (mapcat opt (filter #(re-matches #"stage-\d\d/graph-probes\.edn" %) (:paths b))))
     :recorded-ledger (opt "stage-03/ledger.edn")
     :recorded-counterfactual (opt "stage-03/counterfactual.edn")
     :recorded-table (get-in (opt "stage-04/report.edn") [:table])
     :recorded-projection (opt "projection.edn")
     :recorded-projection-root (get (opt "projection-root.edn") :projection-root)
     :rejected (opt "stage-03/rejected-evidence.edn")}))

(defn- check [id ok? & [detail]] {:check id :ok? (boolean ok?) :detail detail})

(defn- export-artifacts-check [b run]
  (let [tmp (u/temp-dir "prf-verify-")
        dir (u/path tmp "export")]
    (try
      (doseq [p (:paths b) :when (str/starts-with? p "export/")]
        (u/write-new! (u/path dir (subs p (count "export/"))) ((:read b) p)))
      (let [store (a/open-store! dir)
            res (for [[k root] (:artifacts (:index run))]
                  [k (some? (a/load-artifact store root))
                   (:admitted? (a/admit store root {:trusted-signers (:signers run)
                                                    :required-signer (stages/signer-ids (fx/authors k))}))])]
        {:missing (vec (for [[k ok _] res :when (not ok)] k))
         :not-admitted (vec (for [[k _ adm] res :when (not adm)] k))})
      (finally (u/delete-tree! tmp)))))

(defn- verify-prf-bundle
  "Verify all bound records, then replay recorded observations. Returns
   {:valid? bool :checks [...]}; never consults anything outside the bundle."
  [dir & [{:keys [expect-root]}]]
  (let [b (bundle/read-bundle dir {:expect-root expect-root})]
    (if-not (and (:valid? b) (= bundle/schema (get-in b [:manifest :schema])))
      {:valid? false :bundle-root (get-in b [:manifest :bundle/root])
       :checks [(check :bundle-integrity false
                       {:errors (cond-> (vec (:errors b))
                                  (not= bundle/schema (get-in b [:manifest :schema]))
                                  (conj :bundle/not-prf-schema))
                        :files (:bad-files b)})]}
      (let [run (load-run b)
            {:keys [index programme cf-programme evidence graph-probes]} run
            checks (atom [(check :bundle-integrity true {:root (get-in b [:manifest :bundle/root]) :trusted? (boolean expect-root)})])
            add! #(swap! checks conj %)]
        (add! (check :index-root (and index (fx/verify-index index)) (:index/root index)))
        (when index
          (add! (check :graph-acyclic (not (fx/cycle? (:edges index)))))
          (add! (check :closure-of-d (= 6 (count (fx/closure index (get-in index [:artifacts :D]))))
                       {:expected 6 :observed (count (fx/closure index (get-in index [:artifacts :D])))}))
          (let [{:keys [missing not-admitted]} (export-artifacts-check b run)]
            (add! (check :export-identities (empty? missing) {:missing missing}))
            (add! (check :admission-fixture-only (empty? not-admitted) {:not-admitted not-admitted}))))
        (when programme
          (add! (check :programme-root (= (:programme-root programme)
                                          (u/domain-root ret/programme-domain (dissoc programme :programme-root)))))
          (add! (check :policy-root (= (:policy-root programme) (:policy-root (ret/resolve-policy (:policy programme))))))
          (let [stripped (update evidence :observations stages/strip-raw)
                recomputed (stages/ledger-projection programme stripped 11)]
            (add! (check :ledger-replay (= recomputed (:recorded-ledger run))
                         {:cutoffs (count recomputed)}))
            (add! (check :conservation-every-cutoff (every? #(get-in % [:balances :reconciled?]) recomputed)))
            (add! (check :rejected-evidence-replay
                         (= (vec (:prepared-rejections (ret/ledger-at programme evidence 11))) (vec (:rejected run)))))
            (when cf-programme
              (let [cmp (assoc (ret/compare-policies (ret/ledger-at programme evidence 11)
                                                     (ret/ledger-at cf-programme evidence 11))
                               :label :counterfactual :payments :none)]
                (add! (check :counterfactual-replay (= cmp (:recorded-counterfactual run))))))))
        (when (and index (seq (:recorded-table run)))
          (add! (check :reports-from-recorded-probes
                       (= (:recorded-table run) (report/cutoff-table {:index index :graph-probes graph-probes} :D)))))
        (when (:recorded-projection run)
          (add! (check :projection-root
                       (= (:recorded-projection-root run)
                          (u/domain-root "prf-learning-projection.v1" (:recorded-projection run))))))
        {:valid? (every? :ok? @checks) :bundle-root (get-in b [:manifest :bundle/root]) :checks @checks
         :limitation "Offline replay establishes consistency with recorded observations, not the truth of a physical network event."}))))

(defn verify-bundle
  "Verify a bundle directory. An esap-bundle.v1 is verified by the ESAP verifier;
   anything else by the prf learning verifier."
  [dir & [{:keys [expect-root] :as opts}]]
  (if (= bundle/esap-schema (get-in (bundle/read-bundle dir {:expect-root expect-root}) [:manifest :schema]))
    (esap-bundle/verify dir opts)
    (verify-prf-bundle dir opts)))

(defn render-text [{:keys [valid? checks bundle-root limitation properties]}]
  (str "Bundle " bundle-root ": " (if valid? "VALID" "INVALID") "\n"
       (str/join "\n" (for [{:keys [check ok? detail]} checks]
                        (str "  " (if ok? "ok   " "FAIL ") (name check) (when (and (not ok?) detail) (str "  " (pr-str detail))))))
       "\n" limitation "\n"
       (when (seq properties)
         (str "Properties (reported separately):\n"
              (str/join "\n" (for [[k {:keys [status basis]}] properties]
                               (format "  %-28s %-16s %s" (name k) (name status) basis)))
              "\n"))))
