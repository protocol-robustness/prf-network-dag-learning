(ns prf.network.dag.v2.fixture
  "The reference research (Q I A B C D), the pinned exercise index, the funded
   set S and the teaching replay of Alice's allocation.

   TEACHING CALCULATION: the allocation below is a labelled teaching
   computation, not an upstream researcher reproduction."
  (:require [clojure.set :as cset]
            [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.util :as u]))

(def index-schema "prf-learning-exercise-index.v1")
(def set-domain "prf-learning-artifact-set.v1")
(def ids [:Q :I :A :B :C :D])
(def funded-ids [:Q :I :A :C])
(def authors {:Q :alice :I :alice :A :alice :B :bob :C :carol :D :david})

;; ------------------------------------------------------- teaching arithmetic

(defn exact-shares
  "Exact proportional shares as ratios [numerator denominator]."
  [requests pool]
  (let [total (reduce + requests)]
    (mapv (fn [r] (let [n (* pool r) g (.gcd (biginteger n) (biginteger total))]
                    [(long (/ n g)) (long (/ total g))]))
          requests)))

(defn whole-units? [shares] (every? #(= 1 (second %)) shares))

(defn allocate-teaching
  "Exact proportional allocation under the stated recipe. Returns integer
   shares and unmet amounts when every share is whole; otherwise reports that an
   additional integer-settlement rule is required."
  [{:keys [requests distributable]}]
  (let [shares (exact-shares requests distributable)]
    (if (whole-units? shares)
      (let [alloc (mapv first shares)]
        {:whole? true :allocations alloc :unmet (mapv - requests alloc)})
      {:whole? false :exact-shares (mapv (fn [[n d]] (str n "/" d)) shares)
       :requires :integer-settlement-rule})))

;; --------------------------------------------------------------- artifacts

(def ^:private snapshot {:requests [50 30 20] :distributable 70 :unit :simulated-unit})
(def ^:private recipe {:rule :exact-proportional :integer-settlement :none :revision "teaching-1"})

(defn build-research
  "Build the six artifacts in dependency order. Deterministic."
  []
  (let [q (a/build-artifact
           {:type :question :subject "Q: sponsor question and scope"
            :bodies {"question.edn"
                     (u/edn-str {:question "Does exact proportional allocation reproduce the stated shares for the protected-withdrawal snapshot?"
                                 :scope :original-snapshot-only :sponsor "sponsor:learning"})}})
        i (a/build-artifact
           {:type :input :subject "I: Alice's input snapshot and execution recipe" :dependencies [(:root q)]
            :bodies {"snapshot.edn" (u/edn-str snapshot) "recipe.edn" (u/edn-str recipe)}})
        al (a/build-artifact
            {:type :allocation :subject "A: Alice's allocation result" :dependencies [(:root i)]
             :bodies {"allocation.edn" (u/edn-str (assoc (allocate-teaching snapshot) :author "researcher:alice"))}})
        b (a/build-artifact
           {:type :comparison :subject "B: Bob's fresh comparison against A"
            :dependencies [(:root al) (:root i)]
            :bodies {"comparison.edn"
                     (u/edn-str {:author "researcher:bob" :recomputed (:allocations (allocate-teaching snapshot))
                                 :matches-a? true :label :teaching-calculation
                                 :allocation-root (:root al) :input-root (:root i)})}})
        c (a/build-artifact
           {:type :objection :subject "C: Carol's objection with a second example" :dependencies [(:root q)]
            :bodies {"objection.edn"
                     (u/edn-str (merge {:author "researcher:carol"
                                        :claim "Exact proportional allocation does not always yield whole units."
                                        :requests [1 1] :distributable 1}
                                       (select-keys (allocate-teaching {:requests [1 1] :distributable 1})
                                                    [:exact-shares :requires])))}})
        d (a/build-artifact
           {:type :conclusion :subject "D: David's scoped conclusion with dissent preserved"
            :dependencies [(:root b) (:root c)]
            :bodies {"conclusion.edn"
                     (u/edn-str {:author "researcher:david" :scope :original-snapshot
                                 :findings [:alice-arithmetic-holds-for-the-snapshot
                                            :objection-limits-generality-to-whole-unit-cases]
                                 :supported-by (:root b) :dissent (:root c)})}})]
    (into (array-map) (map vector ids [q i al b c d]))))

;; ------------------------------------------------------------------- index

(defn funded-set
  "The set S: exact roots and each member's component requirements."
  [research]
  (let [members (vec (sort (map #(:root (research %)) funded-ids)))
        body {:schema set-domain :members members
              :requirements (into (sorted-map)
                                  (for [k funded-ids :let [{:keys [root manifest]} (research k)]]
                                    [root (mapv (juxt :name :digest) (:components manifest))]))}]
    (assoc body :root (u/domain-root set-domain body))))

(defn build-index
  "Pinned, independently available record of the expected graph so a missing
   body cannot remove itself from the denominator."
  [research]
  (let [body {:schema index-schema
              :artifacts (into (sorted-map) (for [k ids] [k (:root (research k))]))
              :edges (vec (sort (for [k ids d (:dependencies (:manifest (research k)))] [(:root (research k)) d])))
              :funded-set (select-keys (funded-set research) [:root :members])}]
    (assoc body :index/root (u/domain-root index-schema body))))

(defn verify-index [index]
  (= (:index/root index) (u/domain-root index-schema (dissoc index :index/root))))

(defn index-edges [index] (:edges index))

(defn dependency-map [index]
  (reduce (fn [m [from to]] (update m from (fnil conj #{}) to)) {} (index-edges index)))

(defn closure
  "Expected closure of root under declared dependencies (root included)."
  [index root]
  (let [deps (dependency-map index)]
    (loop [seen #{} todo [root]]
      (if (empty? todo) seen
          (let [[x & more] todo]
            (if (seen x) (recur seen more)
                (recur (conj seen x) (into more (get deps x))))))))
  )

(defn cycle?
  "True when the declared edges contain a cycle (index negative control)."
  [edges]
  (let [deps (reduce (fn [m [f t]] (update m f (fnil conj #{}) t)) {} edges)
        nodes (set (concat (keys deps) (mapcat identity edges)))
        visit (fn visit [n path done]
                (cond (path n) [true done]
                      (done n) [false done]
                      :else (let [[cyc done'] (reduce (fn [[c d] m]
                                                        (if c [c d] (visit m (conj path n) d)))
                                                      [false done] (get deps n))]
                              [cyc (conj done' n)])))]
    (first (reduce (fn [[c done] n] (if c [c done] (visit n #{} done))) [false #{}] nodes))))

(defn id-of-root [index root]
  (some (fn [[k v]] (when (= v root) k)) (:artifacts index)))

;; ---------------------------------------------------------------- placement

(def starting-placement
  "After setup. The reader starts empty."
  {:alice [:Q :I :A] :bob [:B] :carol [:C] :david [:D]
   :E [:Q :I :A :C] :F [:Q :I :A :B :C :D] :reader []})

;; ------------------------------------------------------------------- replay

(defn replay-a
  "Recompute A with the approved local recipe and I, and compare against A
   under Q. This is a teaching calculation. It says nothing about C, and it is
   not an upstream researcher reproduction."
  [{:keys [Q I A]}]
  (try
    (let [snap (u/read-edn (String. ^bytes (get-in I [:bodies "snapshot.edn"]) "UTF-8"))
          rec (u/read-edn (String. ^bytes (get-in I [:bodies "recipe.edn"]) "UTF-8"))
          stated (u/read-edn (String. ^bytes (get-in A [:bodies "allocation.edn"]) "UTF-8"))
          mine (allocate-teaching snap)]
      {:label :teaching-calculation
       :status (if (and Q (= :exact-proportional (:rule rec))
                        (= (:allocations mine) (:allocations stated))
                        (= (:unmet mine) (:unmet stated)))
                 :pass :fail)
       :allocations (:allocations mine)})
    (catch Exception e {:label :teaching-calculation :status :unavailable :error (.getMessage e)})))

(defn research-manifest-text [research index]
  (str "Reference research\n"
       (str/join "\n" (for [k ids] (format "  %s  %s  (%s)" (name k) (:root (research k)) (name (authors k)))))
       "\n  index root " (:index/root index) "\n"))

(defn funded-roots-set [index] (set (get-in index [:funded-set :members])))
(defn missing-from [index store-roots] (cset/difference (set (vals (:artifacts index))) (set store-roots)))
