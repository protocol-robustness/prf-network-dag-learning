(ns prf.network.dag.v2.cli
  "Teaching entry points for the V2 walkthrough:

     clojure -M:artifact-demo     --out target/v2/01
     clojure -M:replication-demo  --from target/v2/01 --out target/v2/02
     clojure -M:retention-demo    --from target/v2/02 --out target/v2/03
     clojure -M:recovery-demo     --from target/v2/03 --out target/v2/04
     clojure -M:availability-report --from target/v2/04 --root D --as-of 11
     clojure -M:verify-bundle     --from target/v2/04 --offline
     clojure -M:esap-demo         --out target/esap/01
     clojure -M:verify-bundle     --from target/esap/01 --expect-root <root>

   A correctly demonstrated expected fault exits zero while being reported
   visibly. A failed expected assertion or an invalid bundle exits nonzero."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.esap-bundle :as esap-bundle]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.integration :as integration]
            [prf.network.dag.v2.report :as report]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.util :as u]
            [prf.network.dag.v2.verify :as verify]))

(def ^:private boolean-flags #{"--offline" "--require-complete" "--in-process" "--keep-work" "--no-index" "--edn"})

(defn parse-args [args]
  (loop [args args acc {}]
    (cond (empty? args) acc
          (boolean-flags (first args)) (recur (rest args) (assoc acc (keyword (subs (first args) 2)) true))
          (str/starts-with? (first args) "--")
          (if (empty? (rest args))
            (throw (ex-info (str "Flag needs a value: " (first args)) {:reason :cli/missing-value}))
            (recur (drop 2 args) (assoc acc (keyword (subs (first args) 2)) (second args))))
          :else (throw (ex-info (str "Unexpected argument: " (first args)) {:reason :cli/unexpected})))))

(defn- need [opts k]
  (or (get opts k) (throw (ex-info (str "Missing required --" (name k)) {:reason :cli/missing :flag k}))))

(defn- mode [opts] (if (:in-process opts) :in-process :process))

(defn run-command
  "Returns an exit code. Exposed for tests."
  [command opts]
  (case command
    "artifact-demo"
    (do (stages/artifact-stage! {:out (need opts :out) :export (:export opts) :keep-work? (:keep-work opts)}) 0)

    "replication-demo"
    (do (stages/replication-stage! {:from (need opts :from) :out (need opts :out) :expect-root (:expect-root opts)
                                    :mode (mode opts) :extra-provider (:provider opts) :keep-work? (:keep-work opts)}) 0)

    "retention-demo"
    (let [r (stages/retention-stage! {:from (need opts :from) :out (need opts :out) :expect-root (:expect-root opts)
                                      :policy (:policy opts) :scenario (:scenario opts)
                                      :mode (mode opts) :keep-work? (:keep-work opts)})]
      (if (or (seq (:failures r)) (not (:reconciled? r))) 1 0))

    "recovery-demo"
    (let [r (stages/recovery-stage! {:from (need opts :from) :out (need opts :out) :expect-root (:expect-root opts)
                                     :mode (mode opts) :keep-work? (:keep-work opts)})]
      (if (and (= "5/6" (:coverage (:coverage-11 r))) (= "6/6" (:coverage (:coverage-12 r))) (:same-ledger? r)) 0 1))

    "availability-report"
    (let [b (stages/open-prior! (need opts :from) (:expect-root opts))
          run (verify/load-run b)
          index (when-not (:no-index opts) (:index run))
          as-of (Long/parseLong (str (need opts :as-of)))
          target (let [t (or (:root opts) "D")] (if (u/root? t) t (keyword t)))
          ctx {:index index :graph-probes (:graph-probes run)
               :freshness-limit (if (:freshness opts) (Long/parseLong (:freshness opts)) report/default-freshness-limit)}
          cov (report/coverage ctx target as-of)
          earned (when (:programme run)
                   (report/earned-section (:programme run) (:evidence run) (min as-of 11)))
          supplied (report/supplied-section (:graph-probes run) (:observations (:evidence run)) (:independence run))]
      (println (report/render-answers cov supplied earned))
      (when-let [id (:trace opts)]
        (let [ledger (ret/ledger-at (:programme run) (:evidence run) (min as-of 11))
              traced (ret/trace-entry ledger id (:observations (:evidence run)))]
          (println "TRACE" (if traced (pr-str {:entry (dissoc (:entry traced) :observations)
                                               :observations (mapv #(dissoc % :raw) (:observations traced))})
                               (str "no entry " id)))))
      (println "EDN" (pr-str (cond-> {:coverage cov} earned (assoc :earned (dissoc earned :entries)))))
      (if (and (:require-complete opts) (report/require-complete-failure? cov)) 1 0))

    "esap-demo"
    (let [r (esap-bundle/demo! {:out (need opts :out)})]
      (if (:ok? r) 0 1))

    "integration-check"
    (let [res (integration/integration-report (need opts :from) {:expect-root (:expect-root opts)})]
      (println (integration/render-text res))
      (if (:ok? res) 0 1))

    "verify-bundle"
    (let [res (verify/verify-bundle (need opts :from) {:expect-root (:expect-root opts)})]
      (println (verify/render-text res))
      (if (:valid? res) 0 1))

    (do (println "Unknown command" command) 2)))

(defn -run-guarded
  "Run a thunk returning an exit code; report expected errors and return 1."
  [thunk]
  (try (thunk)
       (catch clojure.lang.ExceptionInfo e
         (println "ERROR:" (ex-message e) (pr-str (ex-data e)))
         1)))

(defn -main [command & args]
  (let [code (-run-guarded #(run-command command (parse-args args)))]
    (shutdown-agents)
    (System/exit code)))
