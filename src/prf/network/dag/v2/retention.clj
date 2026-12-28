(ns prf.network.dag.v2.retention
  "Simulated retention incentive: policy, programme, evidence vetting,
   determination, challenge and an append-only integer ledger.

   TEACHING FIXTURE. All values are simulated credits. This namespace owns no
   canonical PRF contract; `prf-learning-*` schemas are versioned and
   domain-separated. A positive result means one observer retrieved the funded
   set during one observation. It does not establish continuous retention,
   exclusive possession, independent infrastructure or global availability."
  (:require [clojure.set :as cset]
            [prf.network.dag.v2.util :as u]))

(def policy-schema :prf-learning-retention/v1)
(def policy-domain "prf-learning-retention-policy.v1")
(def programme-domain "prf-learning-retention-programme.v1")

;; ------------------------------------------------------------------ policy

(def policy-defaults
  {:unit :simulated-credit :coverage :all-required :observation :full-retrieval
   :independence :distinct-admitted-control-groups :resolution-grace-epochs 1
   :unresolved-at-deadline :return :redistribute? false :slashing? false :pricing :flat})

(def mandatory-policy-keys [:schema :budget :epochs :slots :reward-per-slot-per-epoch])

(defn resolve-policy
  "Fill defaults, then validate. Missing mandatory values fail validation.
   Returns {:policy p :policy-root r} or throws."
  [raw]
  (let [missing (remove #(contains? raw %) mandatory-policy-keys)
        p (merge policy-defaults raw)
        [start end] (:epochs p)
        problems (cond-> []
                   (seq missing) (into (map #(keyword "policy" (str "missing-" (name %))) missing))
                   (and (empty? missing) (not= policy-schema (:schema p))) (conj :policy/unsupported-schema)
                   (and (empty? missing) (not (and (integer? start) (integer? end) (< 0 start end)))) (conj :policy/bad-epochs)
                   (and (empty? missing) (not (every? #(and (integer? %) (pos? %)) [(:budget p) (:slots p) (:reward-per-slot-per-epoch p)])))
                   (conj :policy/non-integer-amount)
                   (:redistribute? p) (conj :policy/redistribution-not-supported)
                   (:slashing? p) (conj :policy/slashing-not-supported)
                   (and (= :component (:pricing p))
                        (not= (:reward-per-slot-per-epoch p) (reduce + (vals (:component-prices p)))))
                   (conj :policy/component-prices-must-sum-to-reward))]
    (when (seq problems)
      (throw (ex-info "Invalid retention policy" {:reason :policy/invalid :problems problems})))
    {:policy p :policy-root (u/domain-root policy-domain p)}))

(defn funded-epochs [{:keys [epochs]}] (range (first epochs) (second epochs)))

;; --------------------------------------------------------------- programme

(defn- group-of [programme kind id]
  (let [g (get-in programme [kind id :control-group])]
    (when-not (contains? #{nil :unknown} g) g)))

(defn- overlap? [[f1 t1] [f2 t2]] (and (< f1 t2) (< f2 t1)))

(defn provider-for
  "Beneficiary of a slot at an epoch boundary. Intervals are half-open."
  [programme slot epoch]
  (some (fn [{s :slot f :from t :to p :provider}] (when (and (= s slot) (<= f epoch) (< epoch t)) p))
        (:assignments programme)))

(defn assigned-slot-epochs [programme]
  (let [{:keys [slots epochs]} (:policy programme)]
    (for [s (range 1 (inc slots)) e (funded-epochs (:policy programme)) :when (provider-for programme s e)] [s e])))

(defn max-liability [programme]
  (* (count (assigned-slot-epochs programme)) (get-in programme [:policy :reward-per-slot-per-epoch])))

(defn validate-programme
  "Reject before any commitment: duplicate or overlapping assignments,
   unestablished independence, or maximum liability above the budget."
  [{:keys [policy assignments providers] :as programme}]
  (let [[start end] (:epochs policy)
        assignments (map #(merge {:from start :to end} %) assignments)
        programme (assoc programme :assignments (vec assignments))
        by-slot (group-by :slot assignments)
        overlapping (for [[_ as] by-slot, x as, y as, :when (and (not (identical? x y)) (overlap? [(:from x) (:to x)] [(:from y) (:to y)]))] :overlap)
        dup-commit (let [ids (map :commitment-id assignments)] (not= (count ids) (count (set ids))))
        providers-in-use (distinct (map :provider assignments))
        groups (map #(group-of programme :providers %) providers-in-use)
        errors (cond-> []
                 (some #(not (<= 1 (:slot %) (:slots policy))) assignments) (conj :assignment/slot-out-of-range)
                 (seq overlapping) (conj :assignment/overlapping-slot-claim)
                 dup-commit (conj :assignment/duplicate-commitment)
                 (some #(not (contains? providers (:provider %))) assignments) (conj :assignment/unknown-provider)
                 (some nil? groups) (conj :independence/unknown-relationship)
                 (and (every? some? groups) (not= (count groups) (count (set groups)))
                      (> (count (set (map :slot assignments))) 1))
                 (conj :independence/shared-control-group)
                 (> (max-liability programme) (:budget policy)) (conj :budget/overbooked))]
    {:valid? (empty? errors) :errors errors :programme programme}))

(defn make-programme
  "Build a programme or throw before creating any ledger or balance."
  [{:keys [policy-raw programme-id tranche funded-set providers observers reviewers assignments] :as m}]
  (let [{:keys [policy policy-root]} (resolve-policy policy-raw)
        base {:programme-id programme-id :tranche (or tranche "t1") :policy policy :policy-root policy-root
              :set-root (:root funded-set) :set-members (vec (sort (:members funded-set)))
              :id->root (:id->root m) :providers providers :observers observers
              :reviewers (set reviewers) :assignments (vec assignments)}
        {:keys [valid? errors programme]} (validate-programme base)]
    (when-not valid?
      (throw (ex-info "Programme rejected before commitment" {:reason :programme/rejected :errors errors})))
    (assoc programme :programme-root (u/domain-root programme-domain (dissoc programme :programme-root)))))

(defn with-policy
  "Counterfactual programme: same assignments, set and observations, different
   policy and therefore policy root."
  [programme policy-raw]
  (let [{:keys [policy policy-root]} (resolve-policy policy-raw)
        p (assoc programme :policy policy :policy-root policy-root :counterfactual? true)]
    (assoc p :programme-root (u/domain-root programme-domain (dissoc p :programme-root)))))

(defn assess-independence
  "Group endpoints by disclosed controller. An undisclosed controller stays
   unknown and cannot qualify a second slot. Never inferred from keys or URLs."
  [endpoints]
  (let [known (remove #(contains? #{nil :unknown} (:controller %)) endpoints)
        unknown (filter #(contains? #{nil :unknown} (:controller %)) endpoints)]
    {:groups (count (set (map :controller known)))
     :unknown-endpoints (mapv :id unknown)
     :second-slot-qualifies? (and (empty? unknown) (> (count (set (map :controller known))) 1))}))

;; ------------------------------------------------------------- observations

(defn classify-observation
  "Per-root outcomes to a class the determination rules understand."
  [{:keys [results set-members]}]
  (let [roots (or set-members (keys results))
        out (fn [r] (get results r :absent-from-record))
        missing (set (filter #(= :absent (out %)) roots))
        wrong (set (filter #(contains? #{:mismatch :malformed :oversized} (out %)) roots))
        ok (set (filter #(= :ok (out %)) roots))]
    (cond (and (= (count ok) (count roots)) (seq roots)) {:class :complete :ok ok}
          (or (seq missing) (seq wrong)) {:class :failure :missing missing :wrong wrong :ok ok}
          :else {:class :inconclusive :ok ok})))

(defn- observation-problems [programme o epoch-ok?]
  (let [p (get-in programme [:providers (:provider o)])
        og (group-of programme :observers (:observer o))
        pg (group-of programme :providers (:provider o))
        {:keys [policy]} programme
        deadline (+ (:epoch o 0) (:resolution-grace-epochs policy))]
    (cond-> []
      (not (and (:observation-id o) (:probe-id o) (:provider o) (:observer o) (integer? (:epoch o))
                (integer? (:observed-epoch o)) (:set-root o) (map? (:results o)) (integer? (:received-at o))))
      (conj :malformed)
      (and (:set-root o) (not= (:set-root o) (:set-root programme))) (conj :wrong-set)
      (and (integer? (:epoch o)) (integer? (:observed-epoch o)) (not= (:epoch o) (:observed-epoch o))) (conj :wrong-epoch)
      (not (contains? (:observers programme) (:observer o))) (conj :ineligible-observer)
      (and (:observer o) (= (:observer o) (:provider o))) (conj :self-observation)
      (and (contains? (:observers programme) (:observer o)) (nil? og)) (conj :observer-relationship-unknown)
      (and og pg (= og pg)) (conj :self-observation)
      (and (integer? (:received-at o)) (integer? (:epoch o)) (> (:received-at o) deadline)) (conj :late)
      (and (integer? (:received-at o)) (integer? (:epoch o)) (< (:received-at o) (:epoch o))) (conj :received-before-epoch)
      (not epoch-ok?) (conj :outside-programme)
      (nil? p) (conj :unknown-provider))))

(defn vet-observations
  "Classify every supplied observation once, in input order. The first use of a
   probe id wins; later reuse is a replay. Returns {:valid [...] :rejected [...]}.
   A rejection never disturbs a valid observation."
  [programme observations]
  (let [funded (set (funded-epochs (:policy programme)))]
    (loop [obs observations seen #{} valid [] rejected []]
      (if (empty? obs)
        {:valid valid :rejected rejected}
        (let [o (first obs)
              probs (cond-> (observation-problems programme o (contains? funded (:epoch o)))
                      (contains? seen (:probe-id o)) (conj :replay))]
          (if (seq probs)
            (recur (rest obs) (conj seen (:probe-id o)) valid
                   (conj rejected {:observation-id (:observation-id o) :reasons (vec (distinct probs))
                                   :provider (:provider o) :epoch (:epoch o)}))
            (recur (rest obs) (conj seen (:probe-id o))
                   (conj valid (assoc o :classified (classify-observation (assoc o :set-members (:set-members programme)))))
                   rejected)))))))

;; ---------------------------------------------------------------- challenges

(def challenge-reasons #{:wrong-bytes-claimed :observer-not-independent :wrong-epoch-claimed :other-material})

(defn vet-challenges
  "A challenge must name the exact observation, the programme policy and a
   contested reason. A defective submission has no effect at all."
  [programme valid-observations challenges]
  (let [by-id (into {} (map (juxt :observation-id identity)) valid-observations)
        participants (into (set (keys (:providers programme))) (keys (:observers programme)))]
    (reduce
     (fn [acc c]
       (let [o (get by-id (get-in c [:target :observation-id]))
             probs (cond-> []
                     (not (:challenge-id c)) (conj :missing-id)
                     (nil? (get-in c [:target :observation-id])) (conj :missing-target)
                     (and (get-in c [:target :observation-id]) (nil? o)) (conj :unknown-observation)
                     (not= (:policy-root c) (:policy-root programme)) (conj :wrong-policy)
                     (not (challenge-reasons (:reason c))) (conj :missing-or-unknown-reason)
                     (not (participants (:challenger c))) (conj :ineligible-challenger)
                     (not (integer? (:received-at c))) (conj :malformed)
                     (and o (integer? (:received-at c)) (> (:received-at c) (+ (:epoch o) (get-in programme [:policy :resolution-grace-epochs])))) (conj :out-of-window)
                     (some #(= (:challenge-id c) (:challenge-id %)) (:valid acc)) (conj :duplicate))]
         (if (seq probs)
           (update acc :defective conj {:challenge-id (:challenge-id c) :reasons probs})
           (update acc :valid conj (assoc c :epoch (:epoch o) :provider (:provider o) :observer (:observer o))))))
     {:valid [] :defective []} challenges)))

(defn challenge-status
  "Disposition of one valid challenge at a cutoff: :open :upheld :rejected or
   :conflict. Only reviewers outside the affected parties count, and identical
   dispositions apply once."
  [programme challenge dispositions cutoff]
  (let [ds (filter (fn [d] (and (= (:challenge-id d) (:challenge-id challenge))
                                (integer? (:received-at d)) (<= (:received-at d) cutoff)
                                (contains? (:reviewers programme) (:reviewer d))
                                (not (#{(:provider challenge) (:observer challenge) (:challenger challenge)} (:reviewer d)))
                                (#{:upheld :rejected} (:disposition d))))
                   dispositions)
        kinds (set (map :disposition ds))]
    (cond (empty? kinds) :open
          (= 1 (count kinds)) (first kinds)
          :else :conflict)))

;; ------------------------------------------------------------- determination

(defn- challenge-effects [programme challenges dispositions cutoff o]
  (let [mine (filter #(and (= (get-in % [:target :observation-id]) (:observation-id o))
                           (<= (:received-at %) cutoff))
                     challenges)
        st (map #(challenge-status programme % dispositions cutoff) mine)]
    {:upheld? (boolean (some #{:upheld} st))
     :disputed? (boolean (some #{:open :conflict} st))
     :statuses (vec st)}))

(defn determine
  "Evaluate one funded slot-epoch using only evidence available at `cutoff`."
  [programme {:keys [vetted vetted-challenges dispositions]} slot epoch cutoff]
  (let [provider (provider-for programme slot epoch)
        cands (filter #(and (= provider (:provider %)) (= epoch (:epoch %)) (<= (:received-at %) cutoff)) (:valid vetted))
        fx (map (fn [o] [o (challenge-effects programme (:valid vetted-challenges) dispositions cutoff o)]) cands)
        standing (map first (remove (comp :upheld? second) fx))
        disputed? (boolean (some (comp :disputed? second) fx))
        removed (map (comp :observation-id first) (filter (comp :upheld? second) fx))
        successes (filter #(= :complete (get-in % [:classified :class])) standing)
        failures (filter #(= :failure (get-in % [:classified :class])) standing)
        ;; Corroboration counts distinct observer CONTROL GROUPS, not observer ids:
        ;; two ids under one controller are one witness.
        confirmed (let [kinds (fn [k] (->> failures
                                           (group-by #(group-of programme :observers (:observer %)))
                                           (map (fn [[_ os]] (set (mapcat #(get-in % [:classified k]) os))))
                                           (reduce #(merge-with + %1 (frequencies %2)) {})))
                        miss (kinds :missing) wrong (kinds :wrong)]
                    {:missing (set (keep (fn [[r n]] (when (>= n 2) r)) miss))
                     :wrong (set (keep (fn [[r n]] (when (>= n 2) r)) wrong))})
        failed-roots (cset/union (:missing confirmed) (:wrong confirmed))
        set-roots (set (:set-members programme))
        [outcome reason]
        (cond
          (not (contains? (set (funded-epochs (:policy programme))) epoch)) [:outside-programme :outside-term]
          (nil? provider) [:outside-programme :no-assignment]
          disputed? [:undetermined :disputed]
          (and (seq successes) (seq failures)) [:undetermined :conflicting-outcomes]
          (seq successes) [:eligible :complete-retrieval]
          (seq failed-roots) [:ineligible :provider-failure]
          (seq failures) [:undetermined :unconfirmed-failure]
          (seq standing) [:undetermined :inconclusive-evidence]
          :else [:undetermined :missing-evidence])
        det {:slot slot :epoch epoch :provider provider :cutoff cutoff :outcome outcome :reason reason
             :considered (vec (sort (map :observation-id standing)))
             :removed-by-challenge (vec (sort removed))
             :failed-roots (vec (sort failed-roots))
             :ok-roots (vec (sort (if (= outcome :eligible) set-roots (cset/difference set-roots failed-roots))))
             :policy-root (:policy-root programme)}]
    (assoc det :determination-root (u/domain-root "prf-learning-determination.v1" det))))

(defn- amounts
  "Integer split of the reserved reward for a final determination."
  [programme det]
  (let [reward (get-in programme [:policy :reward-per-slot-per-epoch])]
    (case (:outcome det)
      :eligible {:earned reward :returned 0}
      :ineligible
      (if (= :component (get-in programme [:policy :pricing]))
        (let [price (get-in programme [:policy :component-prices])
              root->id (cset/map-invert (:id->root programme))
              e (reduce + (for [r (:ok-roots det)] (get price (root->id r) 0)))]
          {:earned e :returned (- reward e)})
        {:earned 0 :returned reward})
      {:earned 0 :returned 0})))

;; -------------------------------------------------------------------- ledger

(def ledger-domain "prf-learning-ledger-entry.v1")

(defn empty-ledger [] {:entries [] :latest {} :forensic []})

(defn- entry-id [entry] (u/domain-root ledger-domain (dissoc entry :entry-id)))

(defn post
  "One atomic accounting transition per change. Exact retry returns the same
   ledger; a conflicting write fails with a reference to the original entry. A
   held entry may be superseded once by a final entry."
  [ledger entry]
  (let [e (assoc entry :entry-id (entry-id entry))
        prev (get-in ledger [:latest (:key e)])]
    (cond
      (nil? prev) (-> ledger (update :entries conj e) (assoc-in [:latest (:key e)] e))
      (= (:entry-id prev) (:entry-id e)) ledger
      (= :held (:state prev)) (let [e (assoc e :supersedes (:entry-id prev))
                                    e (assoc e :entry-id (entry-id e))]
                                (-> ledger (update :entries conj e) (assoc-in [:latest (:key e)] e)))
      :else (throw (ex-info "Conflicting ledger write for an economic key"
                            {:reason :ledger/conflicting-entry :key (:key e)
                             :original (:entry-id prev) :attempted (:entry-id e)})))))

(defn economic-key [programme slot epoch]
  [(:programme-id programme) (:tranche programme) slot epoch])

(defn- entry-from [programme det state {:keys [earned returned held] :or {held 0}} reason closed-at]
  {:key (economic-key programme (:slot det) (:epoch det))
   :slot (:slot det) :epoch (:epoch det) :provider (:provider det)
   :state state :earned earned :returned returned :held held :reason reason :closed-at closed-at
   :policy-root (:policy-root programme) :set-root (:set-root programme)
   :commitment (some #(when (and (= (:slot %) (:slot det)) (= (:provider %) (:provider det))) (:commitment-id %)) (:assignments programme))
   :determination-root (:determination-root det)
   :observations (:considered det)})

(defn prepare-evidence
  "Vet once; the result is a pure function of the recorded evidence."
  [programme {:keys [observations challenges dispositions]}]
  (let [vetted (vet-observations programme observations)]
    {:vetted vetted :vetted-challenges (vet-challenges programme (:valid vetted) challenges)
     :dispositions (vec dispositions)}))

(defn- close-held [programme prep ledger c]
  (let [grace (get-in programme [:policy :resolution-grace-epochs])]
    (reduce
     (fn [led [_ h]]
       (let [e (:epoch h)]
         (if (and (= :held (:state h)) (< e c) (<= c (+ e grace)))
           (let [det (determine programme prep (:slot h) e c)
                 reward (get-in programme [:policy :reward-per-slot-per-epoch])]
             (case (:outcome det)
               (:eligible :ineligible)
               (post led (entry-from programme det :final (amounts programme det)
                                     (if (= :eligible (:outcome det)) :complete-retrieval :provider-failure) c))
               (if (= c (+ e grace))
                 (post led (entry-from programme det :final {:earned 0 :returned reward}
                                       :unproven c))
                 led)))
           led)))
     ledger (sort-by key (:latest ledger)))))

(defn- close-epoch [programme prep ledger c]
  (let [reward (get-in programme [:policy :reward-per-slot-per-epoch])
        led (close-held programme prep ledger c)
        {:keys [slots]} (:policy programme)]
    (if-not (contains? (set (funded-epochs (:policy programme))) c)
      led
      (reduce
       (fn [l slot]
         (if-not (provider-for programme slot c)
           l
           (let [det (determine programme prep slot c c)]
             (case (:outcome det)
               :eligible (post l (entry-from programme det :final (amounts programme det) :complete-retrieval c))
               :ineligible (post l (entry-from programme det :final (amounts programme det) :provider-failure c))
               :undetermined (post l (entry-from programme det :held {:earned 0 :returned 0 :held reward} (:reason det) c))
               l))))
       led (range 1 (inc slots))))))

(defn ledger-at
  "Reconstruct the ledger as of a cutoff (the last closed epoch) from recorded
   evidence only. Deterministic: same evidence and policy give the same entries."
  [programme evidence cutoff]
  (let [prep (prepare-evidence programme evidence)]
    (assoc (reduce #(close-epoch programme prep %1 %2) (empty-ledger) (range 1 (inc cutoff)))
           :prepared-rejections (:rejected (:vetted prep))
           :defective-challenges (:defective (:vetted-challenges prep)))))

(defn paid-total [payments] (reduce + 0 (map :amount (vals payments))))

(defn balances
  "Mutually exclusive balances at a cutoff. All terms are non-negative integers."
  [programme ledger payments cutoff]
  (let [reward (get-in programme [:policy :reward-per-slot-per-epoch])
        liability (max-liability programme)
        future (* reward (count (filter (fn [[_ e]] (> e cutoff)) (assigned-slot-epochs programme))))
        latest (vals (:latest ledger))
        s (fn [k] (reduce + 0 (map #(or (k %) 0) latest)))
        paid (paid-total payments)
        b {:prefunded liability :future future :held (s :held) :earned-unpaid (- (s :earned) paid)
           :paid paid :returned (s :returned) :unused-budget (- (get-in programme [:policy :budget]) liability)}]
    (assoc b :reconciled? (and (every? #(>= (b %) 0) [:future :held :earned-unpaid :paid :returned])
                               (= (:prefunded b) (+ future (:held b) (:earned-unpaid b) paid (:returned b)))))))

(defn provider-summary [ledger]
  (let [finals (filter #(= :final (:state %)) (vals (:latest ledger)))]
    (into (sorted-map)
          (for [[p es] (group-by :provider finals)]
            [p {:earned (reduce + (map :earned es)) :returned (reduce + (map :returned es))
                :earned-slots (count (filter #(and (pos? (:earned %)) (zero? (:returned %))) es))
                :failed-slots (count (filter #(pos? (:returned %)) es))}]))))

(defn reason-totals [ledger]
  (reduce (fn [m e] (if (pos? (:returned e)) (update m (:reason e) (fnil + 0) (:returned e)) m))
          (sorted-map) (vals (:latest ledger))))

;; ------------------------------------------------------------------ payments

(defn settle
  "Issue at most one receipt per economic key for earned entries. Retryable
   after interruption: pass the returned/partial payments back in. `fail-after`
   injects a crash after n receipts, leaving recorded eligibility without a
   later receipt."
  [ledger payments & [{:keys [fail-after]}]]
  (loop [todo (sort-by key (filter (fn [[_ e]] (and (= :final (:state e)) (pos? (:earned e)))) (:latest ledger)))
         pay payments n 0]
    (cond
      (empty? todo) pay
      (and fail-after (>= n fail-after)) (throw (ex-info "Interrupted before receipt" {:reason :settle/interrupted :payments pay}))
      :else (let [[k e] (first todo)]
              (if (contains? pay k)
                (recur (rest todo) pay n)
                (recur (rest todo)
                       (assoc pay k {:receipt-id (u/domain-root "prf-learning-receipt.v1" {:key k :amount (:earned e)})
                                     :key k :amount (:earned e) :simulated? true})
                       (inc n)))))))

(defn deliver-receipt
  "Duplicate delivery of the same receipt changes nothing."
  [payments receipt]
  (if (contains? payments (:key receipt)) payments (assoc payments (:key receipt) receipt)))

(defn compare-policies
  "Same observations, two policies. Counterfactual results are labelled and
   never produce a second payment."
  [ledger-a ledger-b]
  (let [a (provider-summary ledger-a) b (provider-summary ledger-b)]
    {:policy-a a :policy-b b :counterfactual? true
     :earned-difference (- (reduce + (map :earned (vals a))) (reduce + (map :earned (vals b))))
     :returned-a (reduce + (map :returned (vals a))) :returned-b (reduce + (map :returned (vals b)))}))

(defn trace-entry
  "Traverse from a number to its raw evidence: entry, determination root and
   the observations considered."
  [ledger entry-id observations]
  (when-let [e (some #(when (= entry-id (:entry-id %)) %) (:entries ledger))]
    {:entry e :observations (filter #((set (:observations e)) (:observation-id %)) observations)}))
