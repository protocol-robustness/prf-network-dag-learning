(ns prf.network.dag.v2.unit-test
  "Golden vectors and focused unit checks for the V2 teaching fixture."
  (:require [clojure.test :refer [deftest is testing]]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.cli :as cli]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.support :as s]
            [prf.network.dag.v2.util :as u]))

(deftest golden-vectors-for-learning-schemas
  (let [r (fx/build-research) idx (fx/build-index r)]
    (is (= "sha256:b8f7ef85f92becfa50526408f6ec3cbb23002213076fa2f7b957bba7a5c336b2" (:root (r :Q))))
    (is (= "sha256:cc4cebf2b5bec177b5e6aa86a390e1959dae5e95cb4bec336a0373f4e71d5709" (:root (r :D))))
    (is (= "sha256:a6fd88b0db374156a2c5b6c7e299b15fe611ab16a14cd07a12bdb966eaca0f09" (:index/root idx)))
    (is (= "sha256:667425ac0fbb1928c6978270ae6b069896a7bcc31e49c7dcbaf2d143b5017dbc"
           (:policy-root (ret/resolve-policy (u/read-edn (slurp "examples/policies/retention.edn"))))))
    (testing "domain separation: the same value under another domain differs"
      (is (not= (u/domain-root "prf-learning-artifact.v1" {:a 1}) (u/domain-root "prf-learning-other.v1" {:a 1}))))))

(deftest reference-research-arithmetic
  (is (= {:whole? true :allocations [35 21 14] :unmet [15 9 6]}
         (fx/allocate-teaching {:requests [50 30 20] :distributable 70})))
  (let [c (fx/allocate-teaching {:requests [1 1] :distributable 1})]
    (is (false? (:whole? c)))
    (is (= ["1/2" "1/2"] (:exact-shares c))))
  (let [r (fx/build-research) idx (fx/build-index r)]
    (is (= 6 (count (fx/closure idx (:root (r :D))))))
    (is (= 2 (count (fx/closure idx (:root (r :C))))))
    (is (= 4 (count (:members (:funded-set idx)))))
    (is (fx/verify-index idx))
    (is (not (fx/verify-index (assoc-in idx [:artifacts :A] (:root (r :B))))))
    (testing "replay of A says nothing about C"
      (is (= :pass (:status (fx/replay-a (select-keys r [:Q :I :A])))))
      (is (= :teaching-calculation (:label (fx/replay-a r)))))))

(deftest policy-validation
  (is (= 1000 (get-in (ret/resolve-policy s/raw-policy) [:policy :budget])))
  (is (= :simulated-credit (get-in (ret/resolve-policy s/raw-policy) [:policy :unit])) "defaults resolve before the root")
  (doseq [bad [(assoc s/raw-policy :redistribute? true) (assoc s/raw-policy :slashing? true)
               (assoc s/raw-policy :epochs [5 5]) (assoc s/raw-policy :budget 1.5)
               (assoc s/raw-policy :pricing :component :component-prices {:Q 1})]]
    (is (thrown? clojure.lang.ExceptionInfo (ret/resolve-policy bad)) (pr-str bad))))

(deftest half-open-intervals-and-future-boundary-replacement
  (let [p (s/programme s/raw-policy (assoc s/topology :assignments
                                           [{:slot 1 :provider :E :commitment-id "c1" :from 1 :to 6}
                                            {:slot 1 :provider :F :commitment-id "c2" :from 6 :to 11}]))]
    (is (= :E (ret/provider-for p 1 5)))
    (is (= :F (ret/provider-for p 1 6)) "a replacement takes effect at its boundary")
    (is (nil? (ret/provider-for p 1 11)) "intervals are half-open")
    (is (= 500 (ret/max-liability p)) "replacing a provider creates no extra liability")))

(deftest cli-argument-parsing
  (is (= {:from "a" :out "b" :offline true} (cli/parse-args ["--from" "a" "--out" "b" "--offline"])))
  (is (thrown? clojure.lang.ExceptionInfo (cli/parse-args ["--from"])))
  (is (thrown? clojure.lang.ExceptionInfo (cli/parse-args ["stray"])))
  (binding [*out* (java.io.StringWriter.)]
    (is (= 1 (cli/-run-guarded #(cli/run-command "verify-bundle" {}))))))

(deftest strict-edn
  (is (= {:a 1} (u/read-edn "{:a 1}")))
  (is (thrown? Exception (u/read-edn "#foo/bar 1")))
  (is (thrown? Exception (u/read-edn "#=(+ 1 2)"))))
