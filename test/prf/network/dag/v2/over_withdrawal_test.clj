(ns prf.network.dag.v2.over-withdrawal-test
  (:require [clojure.test :refer [deftest is]]
            [prf.network.dag.v2.over-withdrawal :as o]))
(def c (o/read-case o/case-path o/external-pin))

(deftest historical
  (is (= [70 70 50 50] (mapv :amount (:timeline (o/replay c)))))
  (is (= [0 70 70 70] (mapv :paid (:timeline (o/replay c)))))
  (is (= [:d1 :d1 :d2 :d2] (mapv :assessment (:timeline (o/replay c)))))
  (is (= [true true false false] (mapv :original-plan-covered? (:timeline (o/replay c)))))
  (is (= [0 0 0] (get-in (o/replay c) [:reversal :metrics])))
  (is (= [0 0 20] (get-in (o/replay c) [:branches 0 :metrics])))
  (is (thrown? Exception (o/shares c 51))))

(deftest concurrent
  (doseq [a [:pa :pb :pc] b [:pa :pb :pc] d [:pa :pb :pc] :when (= 3 (count (set [a b d])))]
    (is (= [20 20 20] (:metrics (o/exposure c 50 [a b d]))))
    (doseq [ids [[] [a] [a b] [a b d]]]
      (let [{:keys [paid open metrics]} (o/exposure c 50 ids)]
        (is (= 70 (+ open (reduce + paid))))
        (is (= 20 (last metrics)))
        (is (= (mapv #(get {:pa 10 :pb 6 :pc 4} %) ids)
               (mapv (zipmap [:pa :pb :pc] (:individual (o/exposure c 50 ids))) ids))))))
  (is (thrown? Exception (o/exposure c 50 [:pa :pa])))
  (is (thrown? Exception (o/exposure c 50 [:px]))))

(deftest reachability
  (is (:complete? (o/reach c :allocation 3)))
  (is (= '(:objection) (:missing (o/reach c :decision 3))))
  (is (:complete? (o/reach c :decision 4)))
  (is (= [false false false true] (mapv #(-> (o/archive c %) :diverse?) [1 2 3 4])))
  (is (= [[:repair-1 :open] [:repair-1 :closed]] (mapv #(:repair (o/archive c %)) [3 4])))
  (is (false? (:in-term (o/archive c 5))))
  (is (thrown? Exception (o/reach c :unregistered 3))))

(deftest integrity
  (is (thrown? Exception (o/read-case o/case-path "wrong")))
  (is (thrown? Exception (o/replay (assoc-in c [:approval :approved 0] 36))))
  (is (:gap (o/esap-context nil nil)))
  (let [file (java.io.File/createTempFile "changed" ".edn")]
    (try (spit file (str (slurp o/case-path) " "))
         (is (thrown? Exception (o/read-case (.getPath file) o/external-pin)))
         (finally (.delete file)))))
