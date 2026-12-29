(ns prf.network.dag.v2.over-withdrawal-records
  "Committed-record machinery for the over-withdrawal example. Pure functions
   over values: domain-separated identities, retrieval probes, admission of the
   purpose index, relationship snapshots and the append-only repair ledger.
   No I/O and no knowledge of the case arithmetic."
  (:require [clojure.set :as sets]
            [prf.network.dag.v2.fixture :as f]
            [prf.network.dag.v2.util :as u]))

(def probe-statuses #{:verified :missing :denied :corrupt})
(def repair-terms-keys #{:responsible :authority :scope :deadline :beneficiary
                         :subject-root :funding :nonfinancial?})
(def repair-required-keys #{:responsible :authority :scope :deadline :beneficiary
                            :subject-root})

(defn fail!
  "Throw a data-carrying refusal. The message is the reason keyword."
  [reason data]
  (throw (ex-info (name reason) (assoc data :reason reason))))

(defn record-root
  "Stable identity of a committed value. The domain is derived from the kind,
   for example :case gives \"prf-ow-case.v1\"."
  [kind value]
  (u/domain-root (str "prf-ow-" (name kind) ".v1") value))

;; ------------------------------------------------------------------ probes

(defn probe-status
  "Retrieval status of one member for one reader at cutoff t. Only recorded
   probes count: no probe is :unobserved, never verified. The latest probe at or
   before t wins; ties on :at are resolved by committed position. A verified
   probe must carry the expected root or it is :corrupt."
  [probes member reader t expected]
  (doseq [p probes]
    (when-not (contains? probe-statuses (:status p))
      (fail! :unknown-status {:probe p})))
  (let [candidates (->> probes
                        (map-indexed (fn [i p] (assoc p ::seq i)))
                        (filter #(and (= member (:member %))
                                      (= reader (:reader %))
                                      (<= (:at %) t))))
        p (last (sort-by (juxt :at ::seq) candidates))]
    (cond
      (nil? p) {:status :unobserved}
      (not= :verified (:status p)) {:status (:status p) :at (:at p) :seq (::seq p)}
      (= expected (:root p)) {:status :verified :at (:at p) :seq (::seq p)}
      :else {:status :corrupt :at (:at p) :seq (::seq p) :reason :root-mismatch})))

;; ------------------------------------------------------------------- graph

(defn graph-edges
  "Declared edges of the case plus committed extensions. A cycle is refused."
  [case-edges extra]
  (let [edges (vec (concat case-edges extra))]
    (when (f/cycle? edges) (fail! :cycle {:edges edges}))
    edges))

(defn path-to
  "Shortest declared dependency path from root to member, or nil."
  [edges root member]
  (loop [frontier [[root]] seen #{root}]
    (when-let [[p & more] (seq frontier)]
      (let [x (peek p)]
        (if (= x member)
          p
          (let [next (for [[from to] edges
                           :when (and (= from x) (not (seen to)))]
                       (conj p to))]
            (recur (into (vec more) next) (into seen (map peek next)))))))))

(defn check-purpose!
  "Admit a purpose from the explicit index. Refuses unknown purposes, nodes
   outside the graph, nodes with no membership definition, ambiguous
   revisions (a vector of definitions), and required members the root cannot
   reach. Returns the entry with its closure and dependency paths."
  [{:keys [purposes nodes]} edges purpose]
  (let [entry (get purposes purpose)
        _ (when-not entry (fail! :unknown-purpose {:purpose purpose}))
        graph (set (mapcat identity edges))
        members (vec (distinct (conj (:requires entry) (:root entry))))]
    (doseq [m members]
      (when-not (contains? graph m) (fail! :unknown-node {:node m :purpose purpose}))
      (let [definition (get nodes m)]
        (when-not definition (fail! :missing-membership {:node m :purpose purpose}))
        (when (vector? definition) (fail! :ambiguous-revision {:node m}))))
    (let [closure (f/closure {:edges edges} (:root entry))
          unreachable (vec (remove closure members))]
      (when (seq unreachable)
        (fail! :unreachable-member {:members unreachable :purpose purpose}))
      (assoc entry
             :closure closure
             :paths (into {} (for [m members] [m (path-to edges (:root entry) m)]))))))

;; ------------------------------------------------------- relationships

(defn admit-relationship
  "A relationship snapshot is admitted only when versioned, bounded to a
   two-point effective interval, known at a cutoff and acyclic."
  [snap]
  (let [{:keys [schema version effective known edges]} snap]
    (when-not (and (= :prf-ow-relationship-v1 schema) (pos-int? version)
                   (= 2 (count effective)) (pos-int? known) (vector? edges))
      (fail! :bad-snapshot {:version version}))
    (when (f/cycle? edges) (fail! :cyclic-claim {:version version}))
    snap))

(defn effective-snapshot
  "Snapshot in effect at t: its effective interval contains t and it is known
   by t. The latest effective start wins; ties go to committed position."
  [snaps t]
  (->> snaps
       (map-indexed (fn [i s] (assoc s ::seq i)))
       (filter (fn [s] (let [[a b] (:effective s)]
                         (and (<= a t) (< t b) (<= (:known s) t)))))
       (sort-by (juxt (comp first :effective) ::seq))
       last))

(defn terminal-stores
  "Stores reachable from lead that have no outgoing edge. Distinct names are
   counted as distinct stores, never as distinct controllers."
  [edges lead]
  (let [reached (f/closure {:edges edges} lead)
        sources (set (map first edges))]
    (set (remove sources reached))))

(defn control-status
  "Independent control needs recorded controller identities for every terminal
   store. Absent or partial controller records stay :unknown."
  [snap terminals]
  (let [ctrl (:controllers snap)]
    (cond
      (or (empty? terminals) (nil? ctrl)) :unknown
      (not-every? #(contains? ctrl %) terminals) :unknown
      (= (count terminals) (count (set (map ctrl terminals)))) :established
      :else :not-established)))

;; -------------------------------------------------- repair obligations

(defn obligation-id
  "Identity of one obligation: parent, trigger and obligation type only."
  [{:keys [parent trigger type]}]
  (record-root :obligation {:parent parent :trigger trigger :type type}))

(defn validate-terms!
  "Bound terms: authority, scope, deadline, beneficiary, the subject revision
   and an explicit funding source or nonfinancial status. Unknown keys refused."
  [terms]
  (let [unknown (vec (sets/difference (set (keys terms)) repair-terms-keys))
        missing (vec (sets/difference repair-required-keys (set (keys terms))))]
    (when (seq unknown) (fail! :unknown-terms {:keys unknown}))
    (when (seq missing) (fail! :unbound-terms {:missing missing}))
    (when-not (or (:funding terms) (true? (:nonfinancial? terms)))
      (fail! :unbound-funding {}))
    terms))

(defn issue
  "Append an issuance. An identical retry returns the ledger unchanged. Different
   terms under the same identity are a conflict. The ledger is append-only."
  [ledger {:keys [parent trigger type terms known]}]
  (let [id (obligation-id {:parent parent :trigger trigger :type type})
        _ (validate-terms! terms)
        prior (first (filter #(and (= :issued (:event %)) (= id (:id %))) ledger))]
    (cond
      (nil? prior) (conj ledger {:event :issued :id id :terms terms :known known})
      (= (:terms prior) terms) ledger
      :else (fail! :conflicting-terms {:id id}))))

(defn close
  "Append a closure attempt with its evidence. Acceptance is decided at read time."
  [ledger id evidence known]
  (conj ledger {:event :closed :id id :evidence evidence :known known}))

(defn obligation-state
  "Derived state at cutoff t. Events are never removed. A closure counts only if
   it is no later than the deadline and the predicate accepts its evidence.
   Rejected closures stay in the history."
  [ledger t accept-closure?]
  (->> ledger
       (filter #(<= (:known %) t))
       (reduce
        (fn [acc e]
          (let [o (get acc (:id e))]
            (case (:event e)
              :issued (if o
                        acc
                        (assoc acc (:id e) {:id (:id e) :status :open
                                            :terms (:terms e) :events [e]}))
              :closed (cond
                        (nil? o) acc
                        (and (<= (:known e) (get-in o [:terms :deadline]))
                             (accept-closure? o e))
                        (update acc (:id e) #(-> % (assoc :status :closed)
                                                 (update :events conj e)))
                        :else (update acc (:id e) update :events conj
                                      (assoc e :rejected? true))))))
        {})))
