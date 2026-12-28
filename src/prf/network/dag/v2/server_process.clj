(ns prf.network.dag.v2.server-process
  "Run one read-only artifact server in its own JVM over a store directory.
   Prints one EDN line {:ready true :port N} then serves until killed."
  (:require [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.transport :as t]))

(defn -main [store-dir]
  (let [srv (t/start-server! (a/open-store! store-dir))]
    (println (pr-str {:ready true :port (:port srv)}))
    (flush)
    @(promise)))
