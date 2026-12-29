(ns prf.network.dag.v2.esap-bundle
  "The ESAP stage. One run publishes C1 and C2, funds the P2 obligations,
   records independent observations, a version substitution, a challenge and
   its determinations, a recovery of C1 from an alternative source, a
   permanent-loss variant, a generic opaque artifact and a re-examination at an
   earlier cutoff. It saves one esap-bundle.v1 directory that holds every input,
   every derived result and the outcomes it was written against.

   verify re-runs the pure judgement path from the recorded inputs. It
   establishes integrity and reproducible execution only. Authenticated
   provenance, independent operation, continuous availability and actual
   economic settlement are reported as not established.

   TEACHING FIXTURE. Simulated credits and synthetic observations."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap :as e]
            [prf.network.dag.v2.esap-fixture :as f]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.transport :as t]
            [prf.network.dag.v2.util :as u]))

(def schema bundle/esap-schema)

(def policy-keys [:p0 :p1 :p2 :p3 :conservative :alt-failure :generic])

(def comparison-keys [:p0 :p1 :p2 :p3 :conservative :alt-failure])

(def expected
  "Declared from the ESAP rules and the P2 policy before the run. Recorded and
   recomputed results are both compared against these values. Vectors are
   [earned returned-fee held-fee released-principal repair-principal held-principal]."
  {:vectors {"E1" [50 0 0 100 0 0]
             "F1" [0 50 0 0 100 0]
             "E2" [50 0 0 100 0 0]
             "F2" [50 0 0 100 0 0]
             "F1-challenge-open" [0 0 50 0 0 100]
             "F1-challenge-upheld" [0 50 0 100 0 0]
             "F1-cutoff-8" [0 50 0 0 100 0]
             "F1-cutoff-6" [0 0 50 0 0 100]
             "F2-permanent-loss" [0 50 0 100 0 0]
             "F1-original" [0 50 0 0 100 0]
             "F1-reassessed" [0 50 0 100 0 0]
             "P3-success" [50 0 0 100 0 0]
             "P3-failure" [0 50 0 0 100 0]
             "generic-exact" [50 0 0 100 0 0]
             "generic-corrupt" [0 50 0 100 0 0]}
   :baseline-ids ["E1" "F1" "E2" "F2"]
   :baseline {:earned 150 :returned-fee 50 :held-fee 0
              :released-principal 300 :repair-principal 100 :held-principal 0}
   :sponsor-funded 200
   :collateral-posted 400
   :recovery-outcomes [:absent :mismatch :ok :ok]})

;; ------------------------------------------------------------- helpers

(defn- check [id ok? & [detail]] {:check id :ok? (boolean ok?) :detail detail})

(defn- fresh [work label] (a/open-store! (u/path work "readers" label)))

(defn- stop-all! [providers] (doseq [p providers] ((:stop! p))))

(defn- pair
  "Two controls X and Y observe the same bytes at one tick."
  [policy slot epoch bx by & [received]]
  (f/pair-rows (f/obligation policy slot epoch) bx by (or received 4)))

(defn- record-for [policy arts]
  (if (= :generic policy) (:generic arts) (:c1 arts)))

(def ^:private vec6 f/vec6)

(defn- totals-of [js]
  (zipmap f/vector-keys (reduce #(mapv + %1 (vec6 (:result %2))) [0 0 0 0 0 0] js)))

(defn- baseline-of [ids js] (filter #(contains? (set ids) (:id %)) js))

(defn- funded-of [t] (+ (:earned t) (:returned-fee t) (:held-fee t)))
(defn- posted-of [t] (+ (:released-principal t) (:repair-principal t) (:held-principal t)))

;; ------------------------------------------------------------ 1 publish

(defn- publish! [work]
  (let [store (a/open-store! (u/path work "publisher"))
        c1-art (f/c1-artifact)
        c2-bytes (f/c2-bytes)
        c2-art (f/successor-artifact c2-bytes)
        gen-art (#'f/generic-artifact)
        statuses (into (sorted-map)
                       (for [[k art] [[:C1 c1-art] [:C2 c2-art] [:generic gen-art]]]
                         [k (:status (a/publish! store art))]))
        c1rec (f/c1-record)
        c2rec {:logical-id f/logical-id :version 2 :root (:root c2-art)
               :digest (u/digest c2-bytes) :bytes (alength ^bytes c2-bytes)
               :previous-root (:root c1rec) :previous-digest (:digest c1rec)
               :author "researcher:carol"}]
    {:statuses statuses :c1rec c1rec :c2rec c2rec :genrec (f/generic-record)
     :c2-lineage (f/verify-lineage c1rec c2-bytes)}))

;; ------------------------------------------------ 9 loss and recovery

(defn- recover!
  "C1 is lost from its original archive after the term. A fetch from the
   original is absent. A mirror holding the right manifest but corrupt bytes is
   refused in quarantine. A sealed backup verifies and yields the exact bytes,
   and a replacement provider then serves them to a fresh reader."
  [work]
  (let [c1 (f/c1-artifact)
        root (:root c1)
        mk (fn [label] (a/open-store! (u/path work "recovery" label)))
        origin (mk "origin")
        backup (mk "sealed-backup")
        wrong (mk "mirror-wrong")
        _ (a/publish! origin c1)
        _ (a/publish! backup c1)
        _ (do (u/write-new! (u/path (:dir wrong) "artifacts" (str (u/hex-of root) ".edn"))
                            (a/manifest-bytes (:manifest c1)))
              (doseq [{:keys [digest]} (get-in c1 [:manifest :components])]
                (u/write-new! (u/path (:dir wrong) "objects" (u/hex-of digest)) (f/corrupt-bytes))))
        p-origin (t/start-provider! :origin origin)
        p-wrong (t/start-provider! :mirror-wrong wrong)
        p-backup (t/start-provider! :sealed-backup backup)
        _ (a/remove-artifact! origin root)
        r1 (t/fetch-artifact! (fresh work "reader-1") p-origin root)
        reader2 (fresh work "reader-2")
        r2 (t/fetch-artifact! reader2 p-wrong root {:retain-rejected? true})
        reader3 (fresh work "reader-3")
        r3 (t/fetch-artifact! reader3 p-backup root)
        recovered (a/load-artifact reader3 root)
        replacement (mk "replacement")
        _ (a/publish! replacement recovered)
        p-repl (t/start-provider! :replacement replacement)
        r4 (t/fetch-artifact! (fresh work "reader-4") p-repl root)
        _ (stop-all! [p-origin p-wrong p-backup p-repl])
        steps (vec (for [[label r] [["original-archive" r1] ["mirror-wrong-copy" r2]
                                    ["sealed-backup" r3] ["replacement-provider" r4]]]
                     (cond-> {:source label :provider (:provider r) :outcome (:outcome r)}
                       (:detail r) (assoc :detail (:detail r))
                       (:verified-length r) (assoc :verified-length (:verified-length r)))))]
    {:root root :steps steps
     :recovered-bytes (get (:bodies recovered) "objection.edn")
     :quarantined? (u/exists? (u/path (:dir reader2) "rejected" (u/hex-of root)))}))

;; --------------------------------------------------------- judgements

(defn- judge*
  "One judgement, recorded as its inputs and every derived result. An explicit
   :ruling in opts replays a recorded decision; without it the default ruling
   is offered only for a corroborated failure."
  [id label policy slot epoch cutoff rows opts]
  (let [ob (f/obligation policy slot epoch)
        j (f/judge ob rows cutoff opts)]
    {:id id :label label :policy policy :slot slot :epoch epoch :cutoff cutoff
     :bond-key-root (get-in ob [:bond-key :bond-key-root])
     :rows rows :decision (:decision j)
     :admission (:admission j) :determination (:determination j) :result (:result j)}))

(defn- challenged-f1
  "F1 with a Y objection raised at 6 but known only at tick 11. Its objection is
   upheld. At cutoff 9 it is not yet known; at cutoff 12 it is overturned."
  [c2]
  (let [ob (f/obligation :p2 :F 1)]
    [(f/observe ob :X 4 c2)
     (f/observe ob :Y 4 c2 {:challenge {:status :upheld :at 6 :known-at 11}})]))

(defn- judgements
  [{:keys [c1 c2 recovered gen gen-bad]}]
  (let [j1 (judge* "E1" "C1 served by E, window 1" :p2 :E 1 9 (pair :p2 :E 1 c1 c1) {})
        j2 (judge* "F1" "F serves C2 for C1, adverse, ruled" :p2 :F 1 9 (pair :p2 :F 1 c2 c2) {})
        j3 (judge* "E2" "C1 served by E, window 2" :p2 :E 2 9 (pair :p2 :E 2 c1 c1) {})
        j4 (judge* "F2" "C1 recovered from sealed backup, served by F" :p2 :F 2 9
                   (pair :p2 :F 2 recovered recovered) {})
        ob (f/obligation :p2 :F 1)
        open-rows [(f/observe ob :X 4 c2) (f/observe ob :Y 4 c2 {:challenge {:status :open :at 6}})]
        upheld-rows [(f/observe ob :X 4 c2) (f/observe ob :Y 4 c2 {:challenge {:status :upheld :at 6}})]
        j5 (judge* "F1-challenge-open" "Y objection open at tick 6, read at 7" :p2 :F 1 7 open-rows {})
        j6 (judge* "F1-challenge-upheld" "Y objection upheld at tick 6, read at 9" :p2 :F 1 9 upheld-rows {})
        j7 (judge* "F1-cutoff-8" "F1 re-examined at cutoff 8, same ruling" :p2 :F 1 8
                   (pair :p2 :F 1 c2 c2) {:ruling (:decision j2)})
        j8 (judge* "F1-cutoff-6" "F1 re-examined at cutoff 6, before the ruling" :p2 :F 1 6
                   (pair :p2 :F 1 c2 c2) {:ruling (:decision j2)})
        j9 (judge* "F2-permanent-loss" "C1 permanently lost, both observers unavailable" :p2 :F 2 9
                   (pair :p2 :F 2 nil nil) {})
        g1 (judge* "generic-exact" "opaque archive, exact bytes" :generic :E 1 9
                   (pair :generic :E 1 gen gen) {})
        g2 (judge* "generic-corrupt" "opaque archive, one byte altered" :generic :E 1 9
                   (pair :generic :E 1 gen-bad gen-bad) {})
        ;; Original determination, then a successful objection, then reassessment.
        orig (judge* "F1-original" "F1 adverse at cutoff 9; objection not yet known" :p2 :F 1 9
                     (challenged-f1 c2) {})
        reassessed (judge* "F1-reassessed" "F1 at cutoff 12; objection overturned; stale ruling offered"
                           :p2 :F 1 12 (challenged-f1 c2) {:ruling (:decision orig)})
        ;; Sponsored principal: P3 funder is a third party distinct from the provider.
        p3-ok (judge* "P3-success" "sponsored principal, clear success, released to funder"
                      :p3 :E 1 9 (pair :p3 :E 1 c1 c1) {})
        p3-fail (judge* "P3-failure" "sponsored principal, admitted failure, repair reserve"
                        :p3 :F 1 9 (pair :p3 :F 1 c2 c2) {})]
    [j1 j2 j3 j4 j5 j6 j7 j8 j9 orig reassessed p3-ok p3-fail g1 g2]))

;; --------------------------------------------------------- comparison

(defn- comparison
  "The same baseline facts under each named resolved policy."
  [prog ctl named ids js]
  (let [baseline (baseline-of ids js)
        f1 (first (filter #(= "F1" (:id %)) js))
        facts {:cutoff 9
               :observations (vec (for [j baseline, r (:rows j)]
                                    (assoc r :slot (:slot j) :epoch (:epoch j))))
               :decisions [(assoc (:decision f1) :slot :F :epoch 1)]}]
    (e/compare-policies prog ctl (select-keys named comparison-keys) facts)))

;; ---------------------------------------------------------- the stage

(defn- failures-of [js recovery-outcomes]
  (vec (concat
        (for [j js :let [want (get-in expected [:vectors (:id j)]) got (vec6 (:result j))]
              :when (not= want got)]
          {:judgement (:id j) :expected want :observed got})
        (when (not= (:baseline expected) (totals-of (baseline-of (:baseline-ids expected) js)))
          [{:baseline :mismatch}])
        (when (not= (:recovery-outcomes expected) recovery-outcomes)
          [{:recovery recovery-outcomes}]))))

(defn- money-line [label js]
  (let [t (totals-of js)]
    (format "  %-34s earned %d, returned %d, held %d; released %d, repair %d, held %d"
            label (:earned t) (:returned-fee t) (:held-fee t)
            (:released-principal t) (:repair-principal t) (:held-principal t))))

(defn- report-lines [{:keys [pub rec js cmp failures]}]
  (let [by-id (into {} (map (juxt :id identity) js))
        line (fn [label id] (format "  %-34s %-20s %s" label id (pr-str (vec6 (:result (by-id id))))))
        base (baseline-of (:baseline-ids expected) js)]
    (concat
     ["ESAP stage (teaching fixture; simulated credits)"
      "1. Publish C1 and C2 (lineage shown)"
      (format "   C1 v1 root %s" (get-in pub [:c1rec :root]))
      (format "   C1 digest %s, %d bytes" (get-in pub [:c1rec :digest]) (get-in pub [:c1rec :bytes]))
      (format "   C2 v2 root %s" (get-in pub [:c2rec :root]))
      (format "   C2 previous-root %s (C1 root)" (get-in pub [:c2rec :previous-root]))
      (format "   lineage of C2 against C1: %s" (if (:ok? (:c2-lineage pub)) "verified" "REJECTED"))
      (format "   publication: %s" (pr-str (:statuses pub)))
      "2. Identity and dependency revisions"
      (format "   research dependency index root %s" (:index-root rec))
      "3. Funded obligation under P2 (four windows, bond per window)"
      (format "   P2 policy root %s" (get-in cmp [:policy-root]))
      "4. Independent observations"
      (line "E1 window 1 (C1)" "E1")
      (line "E2 window 2 (C1)" "E2")
      "5. Historical version substitution"
      (line "F1 serves C2 for C1" "F1")
      "6. Challenge and determination"
      (line "Y objection open at 6, read at 7" "F1-challenge-open")
      (line "Y objection upheld at 6, read at 9" "F1-challenge-upheld")
      "6b. Overturned observation: original determination, challenge, reassessment"
      (line "F1 at cutoff 9, objection not yet known" "F1-original")
      (line "F1 at cutoff 12, objection overturned" "F1-reassessed")
      (format "   historical evidence root %s" (get-in (by-id "F1-reassessed") [:determination :historical-evidence-root]))
      (format "   original inputs %d, reassessed inputs %d, excluded %s"
              (get-in (by-id "F1-original") [:determination :considered-count])
              (get-in (by-id "F1-reassessed") [:determination :considered-count])
              (pr-str (map #(select-keys % [:reason :challenge-at :known-at])
                           (get-in (by-id "F1-reassessed") [:determination :excluded-inputs]))))
      "7. Comparative policies (same facts, see comparison.edn)"]
     (for [[k v] (:policies cmp)]
       (format "   %-13s earned %3d returned %3d held %3d released %3d repair %3d  [authority %s]"
               (name k) (get-in v [:totals :earned]) (get-in v [:totals :returned-fee])
               (get-in v [:totals :held-fee]) (get-in v [:totals :released-principal])
               (get-in v [:totals :repair-principal]) (name (:authority-kind v))))
     ["   behaviour table (distinguishable by evidence?)"]
     (for [b e/provider-behaviours]
       (format "   %-24s %s" (name (:behaviour b)) (:distinguishable-by-evidence? b)))
     ["8. Collateral disposition (P2 baseline, simulated credits)"
      (money-line "E1 + F1 + E2 + F2" base)
      (format "   sponsor funded %d; collateral posted %d"
              (funded-of (totals-of base)) (posted-of (totals-of base)))
      "8b. Sponsored principal (P3: funder is a third party, not the provider)"
      (line "P3 clear success" "P3-success")
      (format "   released principal to %s" (pr-str (get-in (by-id "P3-success") [:result :recipients :released-principal])))
      (line "P3 admitted failure" "P3-failure")
      (format "   repaired principal to %s" (pr-str (get-in (by-id "P3-failure") [:result :recipients :repair-principal])))
      "9. Recovery of C1 from an alternative source"]
     (for [s (:steps rec)]
       (format "   %-22s %-22s %s" (:source s) (name (or (:provider s) :none)) (name (:outcome s))))
     [(format "   recovered bytes identical to C1: %s; quarantined wrong copy: %s"
              (if (= (:digest (:c1rec pub)) (u/digest (:recovered-bytes rec))) "yes" "NO")
              (if (:quarantined? rec) "yes" "NO"))
      (format "   F2 window 2 served the recovered bytes: %s" (pr-str (vec6 (:result (by-id "F2")))))
      "10. Permanent-loss variant"
      (line "C1 lost everywhere" "F2-permanent-loss")
      "11. Generic opaque artifact through the same disposition path"
      (line "archive, exact bytes" "generic-exact")
      (line "archive, one byte altered" "generic-corrupt")
      "12. Re-examination at an earlier cutoff"
      (line "F1 at cutoff 8 (ruling admitted)" "F1-cutoff-8")
      (line "F1 at cutoff 6 (ruling after cutoff)" "F1-cutoff-6")
      (if (seq failures)
        (str "EXPECTATION FAILURES " (pr-str failures))
        "All declared expectations met.")])))

(def ^:private verification-text
  (str "Verify offline in a fresh process. Reads only this directory.\n"
       "  clojure -M:verify-bundle --from <this-directory> --expect-root <bundle-root>\n"
       "Exit 0 means every check passed against the supplied root.\n"))

(defn demo!
  "Run the ESAP stage into a new directory. Prints the walkthrough and returns
   {:root :out :ok? :failures}."
  [{:keys [out]}]
  (u/refuse-existing-out! out)
  (let [work (u/temp-dir "prf-esap-work-")
        pub (publish! work)
        rec (recover! work)
        recovered (:recovered-bytes rec)
        c1 (f/c1-bytes) c2 (f/c2-bytes)
        gen (f/generic-bytes) gen-bad (f/generic-corrupt-bytes)
        js (judgements {:c1 c1 :c2 c2 :recovered recovered :gen gen :gen-bad gen-bad})
        named (into {} (for [k policy-keys] [k (f/policy k)]))
        cmp-result (comparison f/programme f/controllers named (:baseline-ids expected) js)
        recovery-outcomes (mapv :outcome (:steps rec))
        failures (failures-of js recovery-outcomes)
        index (fx/build-index (f/research))
        arts {:c1 (:c1rec pub) :c2 (:c2rec pub) :generic (:genrec pub)
              :c2-lineage (:c2-lineage pub) :publication (:statuses pub)}
        policy-files (into {} (for [k policy-keys]
                                [(str "policies/" (name k) ".edn")
                                 (u/edn-str {:raw (f/raw-policy k) :terms (f/policy k)})]))
        cmp {:cutoff 9 :policies cmp-result :behaviours e/provider-behaviours
             :limitations e/limitations :policy-root (:policy-root (f/policy :p2))}
        text (str/join "\n" (report-lines {:pub pub :rec (assoc rec :index-root (:index/root index))
                                          :js js :cmp cmp :failures failures}))
        files (merge policy-files
                     {"bodies/c1.edn" c1 "bodies/c2.edn" c2
                      "bodies/c1-corrupt.edn" (f/corrupt-bytes)
                      "bodies/generic.bin" gen "bodies/generic-corrupt.bin" gen-bad
                      "artifacts/index.edn" (u/edn-str arts)
                      "dependencies/index.edn" (u/edn-str index)
                      "inputs/programme.edn" (u/edn-str f/programme)
                      "inputs/controllers.edn" (u/edn-str f/controllers)
                      "judgements.edn" (u/edn-str js)
                      "dispositions.edn" (u/edn-str {:baseline-ids (:baseline-ids expected)
                                                     :totals (totals-of (baseline-of (:baseline-ids expected) js))
                                                     :per-judgement (into (sorted-map) (for [j js] [(:id j) (vec6 (:result j))]))})
                      "comparison.edn" (u/edn-str cmp)
                      "recovery/receipts.edn" (u/edn-str {:root (:root rec) :steps (:steps rec)
                                                          :recovered-digest (u/digest recovered)})
                      "expected.edn" (u/edn-str expected)
                      "verification.txt" verification-text})
        ok? (empty? failures)
        _ (u/delete-tree! work)
        res (bundle/write-bundle! out {:files (assoc files "report.txt" text) :stage :esap
                                       :schema-name schema :provenance (stages/provenance {:stage :esap})})]
    (println text)
    (println "Bundle root" (:root res))
    {:root (:root res) :out (:out res) :ok? ok? :failures failures}))

;; ---------------------------------------------------------- verification

(defn- resolves? [{:keys [raw terms]}]
  (try (let [r (e/resolve-bond-policy raw)]
         (and (= (:policy-root terms) (:policy-root r)) (= (:policy terms) (:policy r))))
       (catch clojure.lang.ExceptionInfo _ false)))

(defn- replay
  "The judgement path re-run from recorded inputs through the same adjudication
   the fixture uses: bond key, admission, determination, recorded ruling,
   persistence disposition."
  [prog ctl terms {:keys [policy slot epoch cutoff rows decision]}]
  (let [t (terms policy)
        bk (e/bond-key prog slot epoch t)
        ob (e/obligation bk t)]
    (assoc (e/adjudicate ob ctl rows cutoff decision) :bond-key-root (:bond-key-root bk))))

(defn- by-id-of [js id] (first (filter #(= id (:id %)) js)))

(defn- overturn-ok?
  "The original determination and its reassessment differ by the upheld
   objection, which is now part of the recorded history. The reassessment's
   inputs are the original's less the excluded row, and the stale ruling is
   refused."
  [js]
  (let [o (:determination (by-id-of js "F1-original"))
        r (:determination (by-id-of js "F1-reassessed"))
        excluded (:excluded-inputs r)]
    (and (= :corroborated-failure (:outcome o))
         (= :unknown (:outcome r))
         (not= (:historical-evidence-root o) (:historical-evidence-root r))
         (= 1 (count excluded))
         (every? #(= :challenge/overturned (:reason %)) excluded)
         (= (set (:input-ids o)) (conj (set (:input-ids r)) (:observation-id (first excluded))))
         (not= (:evidence-root o) (:evidence-root r))
         (some #{:ruling/evidence-mismatch} (get-in (by-id-of js "F1-reassessed") [:result :reasons])))))

(defn- sponsored-ok?
  "The third-party funder receives released principal; the repair reserve
   receives repaired principal; the provider receives neither."
  [js]
  (let [s (get-in (by-id-of js "P3-success") [:result :recipients :released-principal])
        f (get-in (by-id-of js "P3-failure") [:result :recipients :repair-principal])]
    (and (= {:id "sponsor-guarantor-example" :role :third-party-funder} (select-keys s [:id :role]))
         (= {:id :repair-reserve :role :repair-reserve} (select-keys f [:id :role])))))

(defn- replays-ok? [prog ctl terms j]
  (try (let [r (replay prog ctl terms j)]
         (and (= (:bond-key-root j) (:bond-key-root r))
              (= (select-keys j [:admission :determination :decision :result])
                 (select-keys r [:admission :determination :decision :result]))))
       (catch clojure.lang.ExceptionInfo _ false)))

(defn- conserved? [j terms]
  (let [{:keys [reward collateral]} (:policy (terms (:policy j)))
        am (get-in j [:result :amounts])]
    (and (= reward (+ (:earned am) (:returned-fee am) (:held-fee am)))
         (= collateral (+ (:released-principal am) (:repair-principal am) (:held-principal am))))))

(defn- classified-ok?
  "Every recorded reply class is re-derived from the body bytes it names."
  [j arts bodies]
  (every? (fn [r]
            (if-let [d (:reply-digest r)]
              (if-let [bs (get bodies d)]
                (= (:reply-class r) (f/classify-reply (record-for (:policy j) arts) bs))
                false)
              (= :unavailable (:reply-class r))))
          (:rows j)))

(defn- blen [^bytes b] (alength b))

(defn- properties [valid? replay-ok?]
  {:integrity {:status (if valid? :established :failed)
               :basis "bundle root and every file digest, against the supplied root when one is given"}
   :reproducible-execution {:status (if replay-ok? :established :failed)
                            :basis "judgements, comparison, dispositions and recovery verdicts recomputed from recorded inputs"}
   :authenticated-provenance {:status :not-established
                              :basis "no signatures, signer keys or envelopes; provenance is a local revision and dirty-state record"}
   :independent-operation {:status :not-established
                           :basis "one machine, one operator, synthetic observers and providers"}
   :continuous-availability {:status :not-established
                             :basis "observations are point-in-time; recovery is a single authorised fetch"}
   :authenticated-authority {:status :not-established
                             :basis "rulings are simulated admissibility (:authority-kind :simulated); no authenticated authority or signer"}
   :actual-economic-settlement {:status :not-established
                                :basis "amounts are proposed dispositions in simulated credits; no payment or external ledger"}})

(defn verify
  "Offline verification of an esap-bundle.v1 directory. Reads only the bundle.
   Returns {:valid? :bundle-root :checks :properties}."
  [dir & [{:keys [expect-root]}]]
  (let [b (bundle/read-bundle dir {:expect-root expect-root})
        root (get-in b [:manifest :bundle/root])]
    (if-not (:valid? b)
      {:valid? false :bundle-root root
       :checks [(check :bundle-integrity false {:errors (:errors b) :files (:bad-files b)})]
       :properties (properties false false)}
      (let [rd (:read-edn b) rb (:read b)
            named (into {} (for [p (:paths b) :when (str/starts-with? p "policies/")]
                             [(keyword (str/replace (subs p (count "policies/")) #"\.edn$" ""))
                              (rd p)]))
            terms (fn [k] (get-in named [k :terms]))
            arts (rd "artifacts/index.edn")
            prog (rd "inputs/programme.edn")
            ctl (rd "inputs/controllers.edn")
            js (rd "judgements.edn")
            exp (rd "expected.edn")
            disp (rd "dispositions.edn")
            cmp (rd "comparison.edn")
            rcp (rd "recovery/receipts.edn")
            bodies (into {} (for [p (:paths b) :when (str/starts-with? p "bodies/")]
                              [(u/digest (rb p)) (rb p)]))
            c1 (rb "bodies/c1.edn") c2 (rb "bodies/c2.edn") gen (rb "bodies/generic.bin")
            base (baseline-of (:baseline-ids exp) js)
            replay-checks [(check :judgement-replay (and (seq js) (every? #(replays-ok? prog ctl terms %) js))
                                  {:judgements (count js)})
                           (check :conservation-every-judgement (every? #(conserved? % terms) js))
                           (check :reply-classification (every? #(classified-ok? % arts bodies) js))
                           (check :expected-outcomes
                                  (every? #(= (get-in exp [:vectors (:id %)]) (vec6 (:result %))) js))
                           (check :overturned-reassessment (overturn-ok? js))
                           (check :sponsored-principal-routing (sponsored-ok? js))
                           (check :baseline-totals
                                  (and (= (:baseline exp) (totals-of base))
                                       (= (:sponsor-funded exp) (funded-of (totals-of base)))
                                       (= (:collateral-posted exp) (posted-of (totals-of base)))))
                           (check :recorded-dispositions
                                  (and (= (:totals disp) (totals-of base))
                                       (= (:per-judgement disp) (into (sorted-map) (for [j js] [(:id j) (vec6 (:result j))])))))
                           (check :comparison-replay
                                  (and (= (:policies cmp) (comparison prog ctl
                                                                      (into {} (for [k comparison-keys] [k (terms k)]))
                                                                      (:baseline-ids exp) js)
                                                                      )
                                          (= (:limitations cmp) e/limitations)))]
            recovery-check (let [steps (:steps rcp)
                                 f2 (first (filter #(= "F2" (:id %)) js))
                                 rd-dig (:recovered-digest rcp)]
                             (and (= (:recovery-outcomes exp) (mapv :outcome steps))
                                  (= rd-dig (get-in arts [:c1 :digest]))
                                  (= rd-dig (u/digest (or (rb "bodies/c1.edn") (byte-array 0))))
                                  (= rd-dig (:reply-digest (first (:rows f2))))))
            checks (vec (concat
                         [(check :bundle-integrity true {:root root :trusted? (boolean expect-root)})
                          (check :dependency-index (fx/verify-index (rd "dependencies/index.edn")))
                          (check :policies-resolve (every? resolves? (vals named)))
                          (check :bodies-rehash
                                 (and (= (get-in arts [:c1 :digest]) (u/digest c1))
                                      (= (get-in arts [:c1 :bytes]) (blen c1))
                                      (= (get-in arts [:c2 :digest]) (u/digest c2))
                                      (= (get-in arts [:generic :digest]) (u/digest gen))))
                          (check :lineage-c2 (let [v (f/verify-lineage (:c1 arts) c2)]
                                               (and (:ok? v) (= v (:c2-lineage arts)))))]
                         replay-checks
                         [(check :recovery-receipts recovery-check {:outcomes (mapv :outcome (:steps rcp))})]))]
        {:valid? (every? :ok? checks) :bundle-root root :trusted-root? (boolean expect-root)
         :checks checks :properties (properties true (every? :ok? replay-checks))
         :limitation "Offline replay establishes consistency with recorded observations and integrity. It does not establish provenance, independent operation, availability or settlement."}))))
