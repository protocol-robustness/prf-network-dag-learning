(ns prf.network.dag.v2.stages
  "The four connected walkthrough stages. Each stage reads the prior immutable
   bundle, reconstructs isolated stores in a new work directory and emits a
   successor bundle. No stage depends on a running process from another."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.report :as report]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.simulate :as sim]
            [prf.network.dag.v2.transport :as t]
            [prf.network.dag.v2.util :as u]))

(def default-policy-path "examples/policies/retention.edn")
(def counterfactual-policy-path "examples/policies/retention-component.edn")
(def default-scenario-path "examples/scenarios/golden.edn")

(def signer-ids {:alice "researcher:alice" :bob "researcher:bob" :carol "researcher:carol" :david "researcher:david"})
(def disclosure {:approved? true :basis "public teaching fixture" :scope :research-export})

(def default-topology
  {:providers {:E {:control-group :group/e} :F {:control-group :group/f}}
   :observers {:obs-1 {:control-group :group/obs-1} :obs-2 {:control-group :group/obs-2}}
   :reviewers #{:reviewer-1}
   :assignments [{:slot 1 :provider :E :commitment-id "commitment-E"}
                 {:slot 2 :provider :F :commitment-id "commitment-F"}]})

;; ------------------------------------------------------------------ plumbing

(defn read-edn-file [path] (u/read-edn (slurp (str path))))

(defn- git [& args]
  (try (let [pb (ProcessBuilder. ^java.util.List (vec (cons "git" args)))
             _ (.redirectErrorStream pb true)
             p (.start pb) out (slurp (.getInputStream p))
             code (.waitFor p)]
         (if (zero? code) (str/trim out) "unknown"))
       (catch Exception _ "unknown")))

(defn dirty-state
  "Working tree state including untracked files (ignored paths such as target/
   are excluded by the repository's own ignore rules). Unknown stays unknown."
  [& [dir]]
  (let [out (if dir (git "-C" (str dir) "status" "--porcelain") (git "status" "--porcelain"))]
    (cond (= "unknown" out) :unknown
          (str/blank? out) :clean
          :else :dirty)))

(defn framework-pin []
  (try (get-in (read-edn-file "deps.edn") [:deps 'protocol-robustness/framework :git/sha])
       (catch Exception _ "unknown")))

(defn provenance [{:keys [stage mode]}]
  {:stage stage :framework-pin (framework-pin)
   :learning-revision (git "rev-parse" "HEAD")
   :dirty-state (dirty-state)
   :test-identity-scope :teaching-fixture
   :topology {:host :single-machine :network :loopback :operator :single
              :provider-process-mode (or mode :in-process) :independent-operators? false}
   :simulated-assumptions ["credits are simulated integers" "control groups are declared fixture values"
                           "observers share the local machine" "no live settlement, wallet or blockchain"]
   :claim "A local run establishes behaviour under a declared fixture only."})

(defn- say [& xs] (println (apply str xs)))

(defn- work-dir-for [out] (str (u/path (str out ".work"))))

(defn- finish-work! [work keep?] (when-not keep? (u/delete-tree! work)))

(defn- placement-of [stores]
  (into (sorted-map) (for [[k s] stores] [k (vec (sort (a/artifact-roots s)))])))

(defn- ids-by-root [index placement]
  (into (sorted-map) (for [[k roots] placement] [k (vec (sort (keep #(some-> (fx/id-of-root index %) name) roots)))])))

(defn- load-index [b]
  (let [idx ((:read-edn b) "index.edn")]
    (when-not (fx/verify-index idx) (throw (ex-info "Exercise index does not verify" {:reason :index/invalid})))
    idx))

(defn open-prior!
  "Verify the prior bundle (against a separately trusted root when given)."
  [from expect-root]
  (let [b (bundle/read-bundle from {:expect-root expect-root})]
    (when-not (:valid? b)
      (throw (ex-info "Prior bundle failed verification" {:reason :bundle/invalid :errors (:errors b)})))
    b))

(defn- export-store
  "Reconstruct the bundle export into a scratch store directory."
  [b work]
  (let [dir (u/path work "export-copy")]
    (doseq [p (:paths b) :when (str/starts-with? p "export/")]
      (u/write-new! (u/path dir (subs p (count "export/"))) ((:read b) p)))
    (a/open-store! dir)))

(defn- backup-store [b work]
  (let [dir (u/path work "backup-copy")]
    (doseq [p (:paths b) :when (str/starts-with? p "backup/")]
      (u/write-new! (u/path dir (subs p (count "backup/"))) ((:read b) p)))
    (a/open-store! dir)))

(defn- reconstruct-store! [export index work name roots]
  (let [s (a/open-store! (u/path work "stores" (clojure.core/name name)))]
    (sim/copy-store-contents! export s roots)
    s))

(defn- last-placement [b index]
  (let [f (->> (:paths b) (filter #(re-matches #"stage-\d\d/placement\.edn" %)) sort last)]
    {:file f :roots (:roots ((:read-edn b) f))}))

;; --------------------------------------------------------------------- stage 1

(defn artifact-stage!
  "Stage 1: author export, immutable roots, permitted locators, reader handoff."
  [{:keys [out export keep-work?]}]
  (u/refuse-existing-out! out)
  (let [work (work-dir-for out)
        research (if export
                   (let [src (a/open-store! export)
                         idx (read-edn-file (u/path export "index.edn"))]
                     (into (array-map) (for [k fx/ids]
                                         [k (or (a/load-artifact src (get-in idx [:artifacts k]))
                                                (throw (ex-info "User export is missing an indexed artifact" {:reason :export/missing :id k})))])))
                   (fx/build-research))
        index (if export (read-edn-file (u/path export "index.edn")) (fx/build-index research))
        _ (when-not (fx/verify-index index) (throw (ex-info "Index does not verify" {:reason :index/invalid})))
        keys* (into {} (for [[k s] signer-ids] [k (a/keypair-from-seed s)]))
        signers (into (sorted-map) (for [[k s] signer-ids] [s (a/public-key-b64 (keys* k))]))
        envelopes (into {} (for [id fx/ids :let [au (fx/authors id)]]
                             [(:root (research id)) (a/sign-envelope (:root (research id)) (signer-ids au) (keys* au) disclosure)]))
        author-ids {:alice [:Q :I :A] :bob [:B] :carol [:C] :david [:D]}
        author-stores (into {} (for [[au ids] author-ids]
                                 [au (let [s (a/open-store! (u/path work "stores" (name au)))]
                                       (sim/populate-store! s research ids {:envelopes envelopes}) s)]))
        republish (into {} (for [id fx/ids] [id (:status (a/publish! (author-stores (fx/authors id)) (research id)))]))
        servers (into {} (for [[au s] author-stores] [au (t/start-provider! au s)]))
        reader (a/open-store! (u/path work "readers" "handoff"))
        d-root (get-in index [:artifacts :D])
        fetched (t/fetch-closure! reader (vec (vals servers)) d-root {:expected-closure (fx/closure index d-root)})
        admission (into (sorted-map)
                        (for [r (sort (keys (:results fetched)))]
                          [r (a/admit (author-stores (fx/authors (fx/id-of-root index r))) r
                                      {:trusted-signers signers :required-signer (signer-ids (fx/authors (fx/id-of-root index r)))})]))
        announcements (vec (for [[au ids] (sort-by key author-ids)]
                             (let [roots (vec (sort (map #(:root (research %)) ids)))
                                   body {:provider au :roots roots :locator-kind :http :start 0 :expiry 11}]
                               (assoc body :announcement-id (u/domain-root "prf-learning-announcement.v1" body)))))
        raw-locators (into (sorted-map) (for [[au p] servers] [au (:base p)]))
        backup (a/open-store! (u/path work "backup"))
        _ (do (a/publish! backup (research :C)) (a/store-envelope! backup (envelopes (:root (research :C)))))
        seal {:backup-of (:root (research :C)) :sealed-by "sponsor:learning" :manifest-digest (u/digest (a/read-manifest-bytes backup (:root (research :C))))
              :authorisation :required-before-use}
        placement (placement-of author-stores)
        report-edn {:stage 1 :index-root (:index/root index) :roots (into (sorted-map) (:artifacts index))
                    :republish republish :reader-handoff {:trusted-index-root (:index/root index)
                                                          :closure (into (sorted-map) (map (fn [[r v]] [r {:status (:status v) :served-by (:served-by v)}]) (:results fetched)))}
                    :admission-all? (every? :admitted? (vals admission))}
        text (str (fx/research-manifest-text research index)
                  "Placement after setup:\n" (str/join "\n" (for [[k v] (ids-by-root index placement)] (str "  " (name k) ": " (str/join " " v))))
                  "\nReader handoff (empty store, trusted index root " (:index/root index) "):\n"
                  (str/join "\n" (for [[r v] (:results fetched)] (str "  " (name (fx/id-of-root index r)) " " (name (:status v)) " via " (some-> (:served-by v) name))))
                  "\nAdmission (fixture-only): " (if (:admission-all? report-edn) "all admitted" "DENIED") "\n"
                  "Republishing identical content: " (pr-str republish) "\n")
        files (merge (sorted-map)
                     {"index.edn" (u/edn-str index) "signers.edn" (u/edn-str signers)
                      "backup-seal.edn" (u/edn-str seal)
                      "stage-01/placement.edn" (u/edn-str {:roots placement :ids (ids-by-root index placement)})
                      "stage-01/announcements.edn" (u/edn-str announcements)
                      "stage-01/admission.edn" (u/edn-str admission)
                      "stage-01/report.edn" (u/edn-str report-edn) "stage-01/report.txt" text
                      "stage-01/raw.edn" (u/edn-str {:locators raw-locators :note "run-specific; excluded from projection"})}
                     (bundle/store-files (:dir backup) "backup"))]
    ;; export all six artifacts into one store layout
    (let [ex (a/open-store! (u/path work "export-all"))]
      (doseq [id fx/ids]
        (a/publish! ex (research id)) (a/store-envelope! ex (envelopes (:root (research id)))))
      (let [files (merge files (bundle/store-files (:dir ex) "export"))]
        (doseq [[_ p] servers] ((:stop! p)))
        (let [res (bundle/write-bundle! out {:files files :stage 1 :provenance (provenance {:stage 1})})]
          (finish-work! work keep-work?)
          (say text "bundle root " (:root res))
          (assoc res :report report-edn))))))

;; --------------------------------------------------------------------- stage 2

(defn replication-stage!
  "Stage 2: mirror to two archives, stop Alice, and prove readers recover A."
  [{:keys [from out expect-root mode extra-provider keep-work?] :or {mode :process}}]
  (u/refuse-existing-out! out)
  (let [b (open-prior! from expect-root)
        work (work-dir-for out)
        index (load-index b)
        export (export-store b work)
        placement (:roots ((:read-edn b) "stage-01/placement.edn"))
        author-stores (into {} (for [au [:alice :bob :carol :david]]
                                 [au (reconstruct-store! export index work au (get placement au))]))
        authors (into {} (for [[au s] author-stores] [au (t/start-provider! au s)]))
        e-store (a/open-store! (u/path work "stores" "E"))
        f-store (a/open-store! (u/path work "stores" "F"))
        d-root (get-in index [:artifacts :D])
        funded (set (get-in index [:funded-set :members]))
        author-list (vec (vals authors))
        repl-e (mapv #(t/fetch-closure! e-store author-list % {:expected-closure funded})
                     [(get-in index [:artifacts :A]) (get-in index [:artifacts :C])])
        repl-f (t/fetch-closure! f-store author-list d-root {:expected-closure (fx/closure index d-root)})
        summarize (fn [res] (into (sorted-map) (map (fn [[r v]] [r {:status (:status v) :served-by (:served-by v)}]) (:results res))))
        replication {:E (apply merge (map summarize repl-e)) :F (summarize repl-f)}
        _ (when (not= (set (a/artifact-roots e-store)) funded)
            (throw (ex-info "Archive E does not hold exactly the funded set" {:reason :replication/e-mismatch})))
        ;; stop Alice and isolate her storage: no author access remains
        _ ((:stop! (:alice authors)))
        _ (u/delete-tree! (:dir (:alice author-stores)))
        archives {:E (t/start-provider! :E e-store {:mode mode}) :F (t/start-provider! :F f-store {:mode mode})}
        a-root (get-in index [:artifacts :A])
        read-from (fn [label providers root]
                    (let [reader (a/open-store! (u/path work "readers" (str label "-" (System/nanoTime))))
                          res (t/fetch-closure! reader providers root {:expected-closure (fx/closure index root)})]
                      {:label label :root root :reader-empty-before? true
                       :verified (count (filter #(= :verified (:status %)) (vals (:results res))))
                       :expected (count (fx/closure index root))
                       :receipts (into (sorted-map) (map (fn [[r v]] [r {:status (:status v) :served-by (:served-by v)
                                                                         :attempts (mapv #(select-keys % [:provider :outcome]) (:attempts v))}])
                                                         (:results res)))}))
        from-e (read-from :reader-from-E [(archives :E)] a-root)
        from-f (read-from :reader-from-F [(archives :F)] a-root)
        ;; relocate E: same bytes, different locator, same root
        old-base (:base (archives :E))
        _ ((:stop! (archives :E)))
        e2 (t/start-provider! :E e-store {:mode mode})
        relocated (read-from :reader-after-E-relocation [e2] a-root)
        ;; remove one mirror: the other still serves
        _ ((:stop! (archives :F)))
        one-mirror (read-from :reader-with-F-removed [e2] a-root)
        explicit (when extra-provider
                   (read-from :reader-explicit-provider [(t/http-provider :explicit extra-provider)] a-root))
        _ ((:stop! e2))
        _ (doseq [[au p] authors :when (not= au :alice)] ((:stop! p)))
        placement-after (placement-of {:E e-store :F f-store :alice (a/open-store! (u/path work "alice-isolated"))
                                       :bob (author-stores :bob) :carol (author-stores :carol) :david (author-stores :david)
                                       :reader (a/open-store! (u/path work "reader-empty"))})
        independence {:actual-topology {:E {:mode mode :host :local :operator :single}
                                        :F {:mode mode :host :local :operator :single}
                                        :statement "Separate JVMs and stores on one machine and one operator. Separate retrieval paths, not independent-operator attestation."}
                      :simulated-eligibility {:E {:control-group :group/e :admitted? :simulated}
                                              :F {:control-group :group/f :admitted? :simulated}
                                              :basis "declared fixture values; never inferred from keys, hosts or URLs"}}
        ok? (every? #(= (:expected %) (:verified %)) [from-e from-f relocated one-mirror])
        receipts {:replication replication :reader-from-E from-e :reader-from-F from-f
                  :relocation (assoc relocated :same-root? true) :one-mirror-removed one-mirror :explicit-provider explicit
                  :alice-stopped? true :alice-store-removed? (not (u/exists? (:dir (:alice author-stores))))}
        text (str "Replication to archives (separate " (name mode) " providers)\n"
                  "  E holds " (count (a/artifact-roots e-store)) " roots; F holds " (count (a/artifact-roots f-store)) "\n"
                  "  Alice stopped and her store removed. Fresh reader results:\n"
                  (str/join "\n" (for [r [from-e from-f relocated one-mirror]]
                                   (format "    %-28s %d/%d verified" (name (:label r)) (:verified r) (:expected r))))
                  "\n  locator changed from " old-base " to " (:base e2) " with the same root " a-root "\n"
                  "  " (get-in independence [:actual-topology :statement]) "\n")
        files (merge (bundle/carry-forward b)
                     {"stage-02/placement.edn" (u/edn-str {:roots placement-after :ids (ids-by-root index placement-after)})
                      "stage-02/receipts.edn" (u/edn-str (update receipts :reader-from-E dissoc :nothing))
                      "stage-02/independence.edn" (u/edn-str independence)
                      "stage-02/report.txt" text
                      "stage-02/raw.edn" (u/edn-str {:note "run-specific; excluded from projection" :old-locator old-base :new-locator (:base e2)})})]
    (when-not ok? (throw (ex-info "Reader did not recover A from the archives" {:reason :replication/failed})))
    (let [res (bundle/write-bundle! out {:files files :stage 2 :predecessor (get-in b [:manifest :bundle/root])
                                         :provenance (provenance {:stage 2 :mode mode})})]
      (finish-work! work keep-work?)
      (say text "bundle root " (:root res))
      (assoc res :receipts receipts))))

;; --------------------------------------------------------------------- stage 3

(defn build-programme
  "Resolve the policy, bind it to the funded set and the declared topology."
  [index policy-raw & [{:keys [topology] :or {topology default-topology}}]]
  (ret/make-programme (merge topology
                             {:policy-raw policy-raw :programme-id "prf-learning-programme-1" :tranche "t1"
                              :funded-set (select-keys (:funded-set index) [:root :members])
                              :id->root (into {} (for [k fx/funded-ids] [k (get-in index [:artifacts k])]))})))

(defn ledger-projection
  "Deterministic ledger projection at every cutoff 0..N. No ports, timestamps
   or nonces."
  [programme evidence last-cutoff]
  (vec (for [c (range 0 (inc last-cutoff))
             :let [l (ret/ledger-at programme evidence c)]]
         {:cutoff c :balances (ret/balances programme l {} c) :providers (ret/provider-summary l)
          :reasons (ret/reason-totals l)
          :entries (vec (map #(dissoc % :observations) (sort-by (juxt :epoch :slot) (vals (:latest l)))))})))

(defn strip-raw [observations] (mapv #(dissoc % :raw) observations))

(defn- fill-policy-root [programme xs]
  (mapv #(if (= :auto (:policy-root %)) (assoc % :policy-root (:policy-root programme)) %) xs))

(defn check-expectations
  "Expected assertions embedded in a scenario. Returns a vector of failures."
  [scenario ledger-final projection programme]
  (let [exp (:expect scenario)
        provs (ret/provider-summary ledger-final)]
    (vec (concat
          (for [[p want] (:providers exp)
                [k v] want
                :when (not= v (get-in provs [p k]))]
            {:expected [p k v] :observed (get-in provs [p k])})
          (for [[c want] (:balances exp)
                [k v] want
                :when (not= v (get-in (nth projection c) [:balances k]))]
            {:expected [:balance c k v] :observed (get-in (nth projection c) [:balances k])})
          (when-let [u (:unproven-returned exp)]
            (let [o (get (ret/reason-totals ledger-final) :unproven 0)] (when (not= u o) [{:expected [:unproven u] :observed o}])))))))

(defn retention-stage!
  "Stage 3: ten funded epochs of real fresh-reader probes, determinations and a
   reconciled ledger, plus the counterfactual re-evaluation."
  [{:keys [from out expect-root policy scenario mode keep-work?] :or {mode :process}}]
  (u/refuse-existing-out! out)
  (let [b (open-prior! from expect-root)
        work (work-dir-for out)
        index (load-index b)
        export (export-store b work)
        placement (:roots ((:read-edn b) "stage-02/placement.edn"))
        policy-raw (read-edn-file (or policy default-policy-path))
        scen (read-edn-file (or scenario default-scenario-path))
        cf-raw (read-edn-file counterfactual-policy-path)
        programme (build-programme index policy-raw)
        e-store (reconstruct-store! export index work :E (get placement :E))
        f-store (reconstruct-store! export index work :F (get placement :F))
        providers {:E (t/start-provider! :E e-store {:mode mode}) :F (t/start-provider! :F f-store {:mode mode})}
        world {:stores {:E e-store :F f-store} :providers providers}
        run-id (name (:id scen))
        sim (try (sim/run-epochs! {:world world :index index :scenario scen :programme programme :work-dir work
                                   :from-epoch 1 :to-epoch 10 :run-id run-id :archives [:E :F]})
                 (finally (doseq [[_ p] providers] ((:stop! p)))))
        evidence {:observations (:observations sim)
                  :challenges (fill-policy-root programme (:challenges scen))
                  :dispositions (:dispositions scen)}
        projection (ledger-projection programme (update evidence :observations strip-raw) 11)
        ledger-final (ret/ledger-at programme evidence 11)
        cf-programme (ret/with-policy programme cf-raw)
        cf-ledger (ret/ledger-at cf-programme evidence 11)
        comparison (ret/compare-policies ledger-final cf-ledger)
        failures (check-expectations scen ledger-final projection programme)
        reconciled? (every? #(get-in % [:balances :reconciled?]) projection)
        placement-after (placement-of {:E e-store :F f-store})
        summary (ret/provider-summary ledger-final)
        text (str "Retention run " run-id ": " (:description scen) "\n"
                  "  policy root " (:policy-root programme) "\n"
                  "  set root    " (:set-root programme) "\n"
                  "  observations " (count (:observations sim)) " (each from a fresh empty reader over loopback HTTP)\n"
                  "  settlement-only close at 11 included; recovery cannot prove earlier performance\n"
                  (str/join "\n" (for [[p v] summary]
                                   (format "  %s earned %d returned %d (earned slots %d, failed slots %d)" (name p) (:earned v) (:returned v) (:earned-slots v) (:failed-slots v))))
                  "\n  final balances " (pr-str (get-in (last projection) [:balances]))
                  "\n  reasons for returns " (pr-str (ret/reason-totals ledger-final))
                  "\n  counterfactual (component pricing, same observations, no second payment): "
                  (pr-str (:policy-b comparison)) " -> policies differ by " (Math/abs (long (:earned-difference comparison))) " credits"
                  (when (seq (:prepared-rejections ledger-final)) (str "\n  rejected evidence: " (pr-str (:prepared-rejections ledger-final))))
                  (when (seq (:defective-challenges ledger-final)) (str "\n  defective challenges: " (pr-str (:defective-challenges ledger-final))))
                  "\n  conservation at every cutoff: " (if reconciled? "yes" "NO")
                  (if (seq failures) (str "\n  EXPECTATION FAILURES: " (pr-str failures)) "\n  scenario expectations met") "\n")
        files (merge (bundle/carry-forward b)
                     {"stage-03/policy.edn" (u/edn-str {:resolved (:policy programme) :policy-root (:policy-root programme)})
                      "stage-03/policy-counterfactual.edn" (u/edn-str {:resolved (:policy cf-programme) :policy-root (:policy-root cf-programme)})
                      "stage-03/programme.edn" (u/edn-str programme)
                      "stage-03/counterfactual-programme.edn" (u/edn-str cf-programme)
                      "stage-03/scenario.edn" (u/edn-str scen)
                      "stage-03/timeline.edn" (u/edn-str (:events sim))
                      "stage-03/probes.edn" (u/edn-str (:probes sim))
                      "stage-03/observations.edn" (u/edn-str (:observations sim))
                      "stage-03/challenges.edn" (u/edn-str (:challenges evidence))
                      "stage-03/dispositions.edn" (u/edn-str (vec (:dispositions evidence)))
                      "stage-03/rejected-evidence.edn" (u/edn-str (:prepared-rejections ledger-final))
                      "stage-03/determinations.edn" (u/edn-str (vec (sort-by (juxt :epoch :slot) (vals (:latest ledger-final)))))
                      "stage-03/ledger.edn" (u/edn-str projection)
                      "stage-03/counterfactual.edn" (u/edn-str (assoc comparison :label :counterfactual :payments :none))
                      "stage-03/graph-probes.edn" (u/edn-str (:graph-probes sim))
                      "stage-03/placement.edn" (u/edn-str {:roots placement-after :ids (ids-by-root index placement-after)})
                      "stage-03/report.txt" text})]
    (let [res (bundle/write-bundle! out {:files files :stage 3 :predecessor (get-in b [:manifest :bundle/root])
                                         :provenance (provenance {:stage 3 :mode mode})})]
      (finish-work! work keep-work?)
      (say text "bundle root " (:root res))
      (assoc res :failures failures :summary summary :reconciled? reconciled? :comparison comparison))))

;; --------------------------------------------------------------------- stage 4

(defn recovery-stage!
  "Stage 4: lose the objection from every serving archive after the term, show
   what remains checkable, reject a wrong copy and recover the right bytes."
  [{:keys [from out expect-root mode keep-work?] :or {mode :process}}]
  (u/refuse-existing-out! out)
  (let [b (open-prior! from expect-root)
        work (work-dir-for out)
        index (load-index b)
        export (export-store b work)
        placement (:roots ((:read-edn b) "stage-03/placement.edn"))
        programme ((:read-edn b) "stage-03/programme.edn")
        e-store (reconstruct-store! export index work :E (get placement :E))
        f-store (reconstruct-store! export index work :F (get placement :F))
        backup (backup-store b work)
        c-root (get-in index [:artifacts :C])
        d-root (get-in index [:artifacts :D])
        providers {:E (t/start-provider! :E e-store {:mode mode}) :F (t/start-provider! :F f-store {:mode mode})}
        probe-at (fn [c] (sim/graph-probe work c index d-root [(providers :E) (providers :F)] {:c-root c-root}))
        history (atom [])]
    (try
      ;; epoch 11: Carol is disconnected and C leaves both serving archives
      (a/remove-artifact! e-store c-root)
      (a/remove-artifact! f-store c-root)
      (swap! history conj {:step :loss :epoch 11 :removed-from [:E :F] :publisher :carol-disconnected})
      (let [p11 (probe-at 11)
            cov11 (report/coverage {:index index :graph-probes [p11]} :D 11)
            ;; a revised objection under C's old root is a wrong copy: right manifest, different bytes
            wrong-store (a/open-store! (u/path work "wrong-copy"))
            c-art (a/load-artifact export c-root)
            _ (do (u/write-new! (u/path (:dir wrong-store) "artifacts" (str (u/hex-of c-root) ".edn")) (a/manifest-bytes (:manifest c-art)))
                  (doseq [{:keys [digest]} (get-in c-art [:manifest :components])]
                    (u/write-new! (u/path (:dir wrong-store) "objects" (u/hex-of digest))
                                  (u/utf8 "{:author \"researcher:carol\" :claim \"revised objection with different bytes\"}\n"))))
            quarantine (a/open-store! (u/path work "quarantine-reader"))
            wrong (t/fetch-artifact! quarantine (t/fs-provider :wrong-copy wrong-store) c-root {:retain-rejected? true})
            revised (fx/build-research)
            revised-c (a/build-artifact {:type :objection :subject "C: revised objection"
                                         :dependencies [(get-in index [:artifacts :Q])]
                                         :bodies {"objection.edn" (u/edn-str {:claim "revised objection" :revision 2})}})
            p11b (probe-at 11)
            _ (swap! history conj {:step :wrong-copy-attempt :root c-root :outcome (:outcome wrong) :detail (:detail wrong)
                                   :quarantined? (u/exists? (u/path (:dir quarantine) "rejected" (u/hex-of c-root)))
                                   :promoted? (a/has-artifact? quarantine c-root)
                                   :coverage-after (:coverage (report/coverage {:index index :graph-probes [p11b]} :D 11))
                                   :legitimate-revision-root (:root revised-c) :same-root-as-c? (= (:root revised-c) c-root)})
            ;; explicit authorisation, verification against the trusted root, restore E
            authorisation {:authorised-by "sponsor:learning" :scope [c-root] :source :sealed-backup :cost-credits 0}
            rc (t/fetch-artifact! e-store (t/fs-provider :sealed-backup backup) c-root)
            announcement (let [body {:provider :E :roots [c-root] :locator-kind :http :start 12 :expiry 12 :supersedes-failed-at 11}]
                           (assoc body :announcement-id (u/domain-root "prf-learning-announcement.v1" body)))
            _ (swap! history conj {:step :authorised-recovery :authorisation authorisation :receipt (select-keys rc [:root :provider :outcome])
                                   :verified-against :index-root :announcement announcement :credit-under-expired-commitment 0})
            p12 (probe-at 12)
            graph-probes (vec (concat ((:read-edn b) "stage-03/graph-probes.edn") [p11 p12]))
            ctx {:index index :graph-probes graph-probes}
            table (report/cutoff-table ctx :D)
            cov11b (report/coverage ctx :D 11) cov12 (report/coverage ctx :D 12)
            ;; the historical ledger must be untouched by recovery
            evidence {:observations ((:read-edn b) "stage-03/observations.edn")
                      :challenges ((:read-edn b) "stage-03/challenges.edn")
                      :dispositions ((:read-edn b) "stage-03/dispositions.edn")}
            ledger-before ((:read-edn b) "stage-03/ledger.edn")
            ledger-after (ledger-projection programme evidence 11)
            same-ledger? (= ledger-before ledger-after)
            earned (report/earned-section programme evidence 11)
            text (str "Recovery after the funded term\n"
                      (report/render-text cov11b) "\n"
                      "  wrong copy under C's old root: " (name (:outcome wrong)) " (quarantined, not promoted); coverage stays " (:coverage cov11b) "\n"
                      "  revised objection would receive a new identity: " (:root revised-c) "\n"
                      "  authorised recovery from sealed backup: " (name (:outcome rc)) "; announcement " (:announcement-id announcement) "\n"
                      (report/render-text cov12) "\n"
                      "  historical ledger unchanged by recovery: " (if same-ledger? "yes" "NO") " (recovery earns zero under the expired commitment)\n"
                      "Cutoff table (verified, funded archives serving C, A replay, D examinable)\n"
                      (str/join "\n" (for [r table] (format "  %2d  %s  %s  %s  %s" (:cutoff r) (:verified r) (:serving-with-c r) (name (or (:a-replay r) :none)) (if (:d-examinable? r) "yes" "no")))) "\n")
            projection {:index-root (:index/root index) :artifacts (:artifacts index)
                        :ledger ledger-after :counterfactual ((:read-edn b) "stage-03/counterfactual.edn")
                        :cutoff-table table
                        :recovery (mapv (fn [h] (dissoc h :announcement)) @history) :same-ledger-after-recovery? same-ledger?}
            files (merge (bundle/carry-forward b)
                         {"stage-04/graph-probes.edn" (u/edn-str [p11 p12])
                          "stage-04/recovery.edn" (u/edn-str @history)
                          "stage-04/rejected-recovery.edn" (u/edn-str {:root c-root :outcome (:outcome wrong) :detail (:detail wrong)})
                          "stage-04/placement.edn" (u/edn-str {:roots (placement-of {:E e-store :F f-store}) :ids (ids-by-root index (placement-of {:E e-store :F f-store}))})
                          "stage-04/earned.edn" (u/edn-str earned)
                          "stage-04/report.edn" (u/edn-str {:coverage-11 cov11b :coverage-12 cov12 :table table})
                          "stage-04/report.txt" text
                          "projection.edn" (u/edn-str projection)
                          "projection-root.edn" (u/edn-str {:projection-root (u/domain-root "prf-learning-projection.v1" projection)})})]
        (doseq [[_ p] providers] ((:stop! p)))
        (let [res (bundle/write-bundle! out {:files files :stage 4 :predecessor (get-in b [:manifest :bundle/root])
                                             :provenance (provenance {:stage 4 :mode mode})})]
          (finish-work! work keep-work?)
          (say text "bundle root " (:root res))
          (assoc res :coverage-11 cov11b :coverage-12 cov12 :table table :same-ledger? same-ledger?
                 :wrong-outcome (:outcome wrong) :projection-root (u/domain-root "prf-learning-projection.v1" projection))))
      (catch Throwable e (doseq [[_ p] providers] (try ((:stop! p)) (catch Throwable _))) (throw e)))))
