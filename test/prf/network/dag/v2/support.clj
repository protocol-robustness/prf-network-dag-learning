(ns prf.network.dag.v2.support
  "Shared test fixtures: one connected four-stage run, built once, plus
   synthetic observation helpers for pure retention rules."
  (:require [clojure.java.io :as io]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.util :as u]))

(def roots ["r-Q" "r-I" "r-A" "r-C"])

(def raw-policy
  {:schema :prf-learning-retention/v1 :budget 1000 :epochs [1 11] :slots 2 :reward-per-slot-per-epoch 50})

(def topology stages/default-topology)

(defn programme
  ([] (programme raw-policy topology))
  ([policy topo]
   (ret/make-programme (merge topo {:policy-raw policy :programme-id "prog" :funded-set {:root "S" :members roots}
                                    :id->root {:Q "r-Q" :I "r-I" :A "r-A" :C "r-C"}}))))

(defn obs
  "Synthetic observation as the simulator would record it."
  [prov observer epoch ok-fn & [{:keys [received set-root observed-epoch probe-id]}]]
  {:observation-id (str "o-" (name prov) "-" (name observer) "-" epoch)
   :probe-id (or probe-id (str "p-" (name prov) "-" (name observer) "-" epoch))
   :provider prov :observer observer :epoch epoch :observed-epoch (or observed-epoch epoch)
   :set-root (or set-root "S")
   :results (into (sorted-map) (for [x roots] [x (ok-fn x)]))
   :received-at (or received epoch)})

(defn all-ok [_] :ok)

(defn golden-observations []
  (vec (for [e (range 1 11) p [:E :F] o [:obs-1 :obs-2]]
         (obs p o e (fn [x] (if (and (= p :F) (#{3 4} e) (= x "r-C")) :absent :ok))))))

(defn without [observations pred] (vec (remove pred observations)))

;; --------------------------------------------------------------- connected run

(defonce ^:private run-state (atom nil))

(defmacro quiet
  "Demo stages narrate to stdout; keep test output readable."
  [& body] `(binding [*out* (java.io.StringWriter.)] ~@body))

(defn- scenario-path [n] (str "examples/scenarios/" n ".edn"))

(defn connected-run
  "Build bundles 01..04 once (archives as separate JVMs in stage 2, in-process
   afterwards) and return their directories and results."
  []
  (or @run-state
      (let [base (str (u/temp-dir "prf-v2-test-"))
            p (fn [n] (str base "/" n))
            r1 (quiet (stages/artifact-stage! {:out (p "01")}))
            r2 (quiet (stages/replication-stage! {:from (p "01") :out (p "02") :expect-root (:root r1) :mode :process}))
            r3 (quiet (stages/retention-stage! {:from (p "02") :out (p "03") :expect-root (:root r2) :mode :in-process}))
            r4 (quiet (stages/recovery-stage! {:from (p "03") :out (p "04") :expect-root (:root r3) :mode :in-process}))]
        (reset! run-state {:base base :dirs {1 (p "01") 2 (p "02") 3 (p "03") 4 (p "04")} :r1 r1 :r2 r2 :r3 r3 :r4 r4}))))

(defn extra-retention
  "Run stage 3 again from bundle 02, optionally with another scenario."
  [label scenario-name]
  (let [{:keys [base dirs r2]} (connected-run)]
    (quiet (stages/retention-stage! {:from (dirs 2) :out (str base "/" label) :expect-root (:root r2)
                                     :scenario (some-> scenario-name scenario-path) :mode :in-process}))))
