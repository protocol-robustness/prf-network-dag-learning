(ns prf.network.dag.test-runner
  (:require [clojure.test :as test]
            [prf.network.dag.learning-test]
            [prf.network.dag.v2.acceptance-test]
            [prf.network.dag.v2.esap-test]
            [prf.network.dag.v2.esap-bundle-test]
            [prf.network.dag.v2.over-withdrawal-test]
            [prf.network.dag.v2.over-withdrawal-bundle-test]
            [prf.network.dag.v2.over-withdrawal-view-test]
            [prf.network.dag.v2.unit-test]))

(defn -main [& _]
  (let [result (test/run-tests 'prf.network.dag.learning-test
                               'prf.network.dag.v2.unit-test
                               'prf.network.dag.v2.acceptance-test
                               'prf.network.dag.v2.esap-test
                               'prf.network.dag.v2.esap-bundle-test
                               'prf.network.dag.v2.over-withdrawal-test
                               'prf.network.dag.v2.over-withdrawal-bundle-test
                               'prf.network.dag.v2.over-withdrawal-view-test)]
    (shutdown-agents)
    (when (pos? (+ (:fail result) (:error result)))
      (System/exit 1))))
