(ns prf.network.dag.v2.over-withdrawal
  "OW-01 evaluator. Results are derived from the pinned case, the committed
   records and admissible scenario overlays; no outcome is typed in.

   Three times stay apart. Effective time selects funding by its effective tick.
   Known time (decision cutoff) selects inputs by known tick, with ties broken by
   committed position. Retrieval time (reader cutoff) reads recorded probes.
   The fixed-tick functions reach and archive remain as a regression path."
  (:require [clojure.edn :as edn]
            [clojure.set :as sets]
            [prf.network.dag.v2.fixture :as f]
            [prf.network.dag.v2.over-withdrawal-records :as rec]
            [prf.network.dag.v2.util :as u]))

(def external-pin "6f5009e8c11e883d3372d2f1ff476a669070fcef61cac7ed2ff2edb1009f1838")
(def case-path "examples/over-withdrawal/case.edn")
(def records-path "examples/over-withdrawal/records.edn")
(def scenario-paths
  ["examples/over-withdrawal/scenario-funding-51.edn"
   "examples/over-withdrawal/scenario-funding-51-largest-remainder.edn"
   "examples/over-withdrawal/scenario-reasoning-gated.edn"])
(def reader-default :auditor)
(def node-ids
  [:requests :f1 :f2 :recipe :allocation :objection :policy :approval :decision
   :reasoning :payouts :rollback :exposure :reliance :reliance-requirements
   :terms :relationship-snapshots :repair :accountability])
(def receipt-ids [:pa :pb :pc])
(def rounding-rules #{:none :largest-remainder-v1})
(def overlay-keys #{:schema :version :id :base-root :revision :amount :rounding
                    :policy :purposes})
(def influence-keys [:selected :allocation :d1 :reliance :arithmetic-complete?
                     :reasoning-complete?])

;; Expected assignment table at funding 50: [label surviving-ids-or-:void
;; [paid open aggregate individual committed]].
(def table-expected
  [[:none [] [0 70 0 0 20]]
   [:alice [:pa] [35 35 0 10 20]]
   [:bob [:pb] [21 49 0 6 20]]
   [:carol [:pc] [14 56 0 4 20]]
   [:alice-bob [:pa :pb] [56 14 6 16 20]]
   [:alice-carol [:pa :pc] [49 21 0 14 20]]
   [:bob-carol [:pb :pc] [35 35 0 10 20]]
   [:all [:pa :pb :pc] [70 0 20 20 20]]
   [:void :void [0 0 0 0 0]]])

(defn ensure! [ok problem]
  (when-not ok (throw (ex-info (name problem) {:reason problem}))))

(defn read-case [path expected]
  (let [bs (java.nio.file.Files/readAllBytes (.toPath (java.io.File. path)))
        hash (.digest (java.security.MessageDigest/getInstance "SHA-256") bs)]
    (ensure! (= external-pin expected (format "%064x" (java.math.BigInteger. 1 hash))) :pin)
    (edn/read-string (String. bs "UTF-8"))))

(defn read-records
  ([] (read-records records-path))
  ([path]
   (let [r (u/read-edn (slurp path))]
     (when-not (= :prf-ow-records-v1 (:schema r))
       (rec/fail! :records-schema {:schema (:schema r)}))
     r)))

(defn case-identity [c] (rec/record-root :case c))
(defn policy-identity [policy] (rec/record-root :policy policy))

;; ------------------------------------------------------------ arithmetic

(defn- largest-remainder
  "Floors, then one extra unit to each largest fractional remainder, ties to
   the earlier beneficiary. Exact integer arithmetic throughout."
  [requests amount]
  (let [total (reduce + requests)
        floors (mapv #(quot (* amount %) total) requests)
        remainders (mapv #(rem (* amount %) total) requests)
        extra (- amount (reduce + floors))
        bump (set (take extra (sort-by (fn [i] [(- (remainders i)) i])
                                       (range (count requests)))))]
    (vec (map-indexed (fn [i x] (if (bump i) (inc x) x)) floors))))

(defn allocate
  "Integer shares under a committed rounding rule. :none is exact proportional
   and must already be whole. Any other rule must be committed."
  [rounding requests amount]
  (case rounding
    :none (let [r (f/allocate-teaching {:requests requests :distributable amount})]
            (when-not (:whole? r) (rec/fail! :rounding-rule-required {:amount amount}))
            (:allocations r))
    :largest-remainder-v1 (largest-remainder requests amount)
    (rec/fail! :uncommitted-rounding-rule {:rounding rounding})))

(defn shares [c amount] (allocate :none (:requests c) amount))

(defn check-receipts!
  "Receipt identities must be distinct and must belong to the case."
  [c ids]
  (let [known (set (map :id (:payouts c)))]
    (when (some #(> % 1) (vals (frequencies ids)))
      (rec/fail! :duplicate-receipt {:ids ids}))
    (when-not (every? known ids)
      (rec/fail! :foreign-receipt {:ids (vec (remove known ids))}))
    ids))

(defn exposure
  "Accounting for surviving receipts at a recognised funding amount.
   Options: :rounding (default :none) and :promises? (default true), which keeps
   the original approval's unpaid promises open."
  ([c funding ids] (exposure c funding ids {}))
  ([c funding ids {:keys [rounding promises?] :or {rounding :none promises? true}}]
   (check-receipts! c ids)
   (let [rows (filterv #(contains? (set ids) (:id %)) (:payouts c))
         approved (get-in c [:approval :approved])
         paid (mapv (fn [b] (reduce + 0 (map :amount (filter #(= b (:to %)) rows))))
                    (:beneficiaries c))
         target (allocate rounding (:requests c) funding)
         positive #(max 0 %)
         excess (mapv #(positive (- %1 %2)) paid target)
         outstanding (if promises? (reduce + (map positive (map - approved paid))) 0)]
     {:paid paid :target target :individual excess :open outstanding
      :metrics [(positive (- (reduce + paid) funding))
                (reduce + excess)
                (positive (- (+ (reduce + paid) outstanding) funding))]})))

(defn rollback
  "Rollback scope variants. :payments-void keeps promises open. :approval-void
   keeps receipts with no open promises. :both-void voids everything."
  [c funding scope]
  (let [all (mapv :id (:payouts c))]
    (case scope
      :none (exposure c funding all)
      :payments-void (exposure c funding [])
      :approval-void (exposure c funding all {:promises? false})
      :both-void (exposure c funding [] {:promises? false})
      (rec/fail! :unknown-rollback-scope {:scope scope}))))

(defn- orderings [xs]
  (for [a xs b (remove #{a} xs) c (remove #{a b} xs)] [a b c]))

(defn order-invariance
  "Every permutation and every prefix. Results must depend only on the surviving
   set. The prefix sets and the void row must match the assignment table."
  ([c] (order-invariance c 50))
  ([c funding]
   (let [runs (for [p (orderings receipt-ids) k (range 4)]
                (let [ids (vec (take k p))]
                  {:order p :ids ids :result (exposure c funding ids)}))
         by-set (reduce (fn [m {:keys [ids result]}]
                          (update m (set ids) (fnil conj #{}) result))
                        {} runs)
         rows (into {} (for [[label ids _] table-expected]
                         [label (let [x (if (= :void ids)
                                          (rollback c funding :both-void)
                                          (exposure c funding ids))]
                                  (into [(reduce + (:paid x)) (:open x)] (:metrics x)))]))
         mismatches (vec (for [[label _ expected] table-expected
                               :when (not= expected (rows label))]
                           label))]
     {:runs (count runs) :sets (count by-set)
      :invariant? (every? #(= 1 (count (val %))) by-set)
      :rows rows :mismatches mismatches :table-matches? (empty? mismatches)})))

;; ----------------------------------------------- fixed-tick regression path

(defn reach
  "Regression path only: fixed-tick outage from :lost-at to :restored-at."
  [c purpose t]
  (ensure! (#{:allocation :reasoning :decision} purpose) :unknown-purpose)
  (let [required (f/closure c purpose)
        missing (if (and (<= (:lost-at c) t) (< t (:restored-at c))) #{:objection} #{})]
    {:required (sort required) :missing (sort (sets/intersection required missing))
     :complete? (empty? (sets/intersection required missing))}))

(defn archive
  "Regression path only: fixed-tick archive view."
  [c t]
  (let [{:keys [paths replacement repair primary required-stores term]} (:subscription c)
        restored? (>= t (:restored-at c))
        routes (if restored? [(first paths) replacement] paths)
        n (count (set (map last routes)))]
    {:responsible primary :in-term (<= (first term) t (dec (last term)))
     :stores n :diverse? (>= n required-stores)
     :repair (when (>= t (:lost-at c)) [repair (if restored? :closed :open)])}))

;; ------------------------------------------------------- recorded reach

(defn node-value
  "The stored value behind each graph node. Its root is domain-separated."
  [c recs id]
  (case id
    (:f1 :f2) (first (filter #(= id (:id %)) (:funding c)))
    :requests (:requests c)
    :recipe (:recipe recs)
    :allocation (:results recs)
    :objection (:objection c)
    :policy (get-in recs [:policies (get-in c [:approval :policy])])
    :approval (:approval c)
    :decision (:decision-time recs)
    :reasoning (:reasoning-rules recs)
    :payouts (:payouts c)
    :rollback (:rollback recs)
    (:exposure :reliance :accountability) (get-in recs [:subjects id])
    :reliance-requirements (:reliance-requirements recs)
    :terms (:subscription c)
    :relationship-snapshots (:relationships recs)
    :repair (:repair recs)))

(defn node-roots
  "Roots of every registered node value. Used to pin the registry."
  [c recs]
  (into (sorted-map)
        (for [id node-ids] [id (rec/record-root :node (node-value c recs id))])))

(defn reach-recorded
  "Reach for one purpose at reader cutoff t. Statuses come only from recorded
   probes, and unknown evidence never satisfies a gate. Options: :reader,
   :records, :probes and :without (members withheld for a comparison)."
  ([c purpose t] (reach-recorded c purpose t {}))
  ([c purpose t {:keys [reader records probes without]
                 :or {reader reader-default without #{}}}]
   (let [recs (or records (read-records))
         edges (rec/graph-edges (:edges c) (:edges recs))
         entry (rec/check-purpose! recs edges purpose)
         probes (or probes (:probes recs))
         status (fn [m]
                  (if (contains? without m)
                    {:status :missing :cause :withheld}
                    (rec/probe-status probes m reader t (get-in recs [:nodes m :root]))))
         members (vec (sort (:closure entry)))
         statuses (into {} (for [m members] [m (:status (status m))]))
         missing (vec (remove #(= :verified (statuses %)) members))]
     {:purpose purpose :version (:version entry) :root (:root entry)
      :reader reader :cutoff t :required members
      :missing missing :complete? (empty? missing)
      :members (into {} (for [m members :let [s (statuses m) ok (= :verified s)]]
                          [m {:declared? (contains? (set (:requires entry)) m)
                              :status s :supplied? ok :consumed? ok
                              :excluded (when-not ok s)}]))
      :paths (:paths entry)})))

;; ---------------------------------------------------- derived decisions

(defn- retrieval [recs m reader t]
  (rec/probe-status (:probes recs) m reader t (get-in recs [:nodes m :root])))

(defn- repair-key [c recs]
  {:parent (get-in c [:subscription :id])
   :trigger (get-in c [:subscription :trigger])
   :type (get-in recs [:repair :type])})

(defn repair-request
  "Repair obligation request bound to the original bytes' root."
  [c recs known]
  {:parent (get-in c [:subscription :id])
   :trigger (get-in c [:subscription :trigger])
   :type (get-in recs [:repair :type])
   :known known
   :terms (assoc (dissoc (:repair recs) :type :trigger)
                 :subject-root (get-in recs [:nodes :objection :root]))})

(defn ledger
  "Repair ledger replayed from committed events. Append-only."
  [c recs]
  (reduce (fn [l e]
            (case (:event e)
              :issued (rec/issue l (repair-request c recs (:known e)))
              :closed (rec/close l (rec/obligation-id (repair-key c recs))
                                 (:evidence e) (:known e))))
          [] (:repair-events recs)))

(defn- closure-accepted?
  "A closure needs verified original bytes at its own knowledge time, the named
   recipient, and a replacement snapshot known by then."
  [recs o e]
  (let [ev (:evidence e) known (:known e)]
    (boolean
     (and (= :objection (:recovery-of ev))
          (= :verified (:status (retrieval recs :objection reader-default known)))
          (= (get-in o [:terms :beneficiary]) (:recipient ev))
          (some #(and (= (:replacement-version ev) (:version %))
                      (<= (:known %) known))
                (:relationships recs))))))

(defn subscription-view
  "Service accountability at reader cutoff t. Terminal diversity, independent
   control, diversity noncompliance and retrieval are separate keys."
  [c t recs]
  (let [sub (:subscription c)
        required (:required-stores sub)
        snap (rec/effective-snapshot (:relationships recs) t)
        terminals (if snap (rec/terminal-stores (:edges snap) (:primary sub)) #{})
        n (count terminals)
        original (:status (retrieval recs :objection reader-default t))
        [a b] (:term sub)]
    {:responsible (:primary sub)
     :in-term (and (<= a t) (< t b))
     :snapshot (select-keys snap [:version :source :effective :known])
     :terminal-stores (vec (sort terminals))
     :diversity {:distinct n :required required :met? (>= n required)}
     :independent-control (rec/control-status snap terminals)
     :retrieval {:original-bytes original}
     :trigger (when (= :missing original) (:trigger sub))
     :repairs (rec/obligation-state (ledger c recs) t
                                    (partial closure-accepted? recs))}))

;; -------------------------------------------------------- decision views

(defn base-ctx
  "The committed world: case funding, the case's policy and its recipe rounding."
  ([c] (base-ctx c (read-records)))
  ([c recs]
   (let [pid (get-in c [:approval :policy])]
     {:case c :records recs :funding (:funding c) :policy-id pid
      :policy (get-in recs [:policies pid])
      :rounding (get-in recs [:recipe :integer-settlement])})))

(defn- visible-fundings
  "Funding known and effective by t, with committed positions as sequence."
  [ctx t without]
  (->> (:funding ctx)
       (map-indexed (fn [i x] (assoc x ::seq i)))
       (remove #(contains? without (:id %)))
       (filter #(and (<= (:known %) t) (<= (:effective %) t)))))

(defn- fund-by [ctx id] (first (filter #(= id (:id %)) (:funding ctx))))

(defn summary
  "Premises and conclusions at decision cutoff t, examined at reader cutoff
   reader-t. Option :without withholds members for comparisons only."
  ([ctx t reader-t] (summary ctx t reader-t {}))
  ([{c :case :as ctx} t reader-t {:keys [without] :or {without #{}}}]
   (let [a (:approval c)
         approved (:approved a)
         cited (fund-by ctx (:funding a))
         sel (last (sort-by (juxt :effective ::seq) (visible-fundings ctx t without)))
         policy (:policy ctx)
         opts {:records (:records ctx) :without without}
         reasoning? (:complete? (reach-recorded c :reasoning reader-t opts))
         arithmetic? (:complete? (reach-recorded c :arithmetic reader-t opts))
         premises {:p1 (if (<= (:known a) t)
                         (= approved (allocate (:rounding ctx) (:requests c) (:amount cited)))
                         :unknown)
                   :p2 (>= (:amount cited) (reduce + approved))
                   :p3 (if (:revision-link-required? policy) true :unsupported)
                   :p4 (boolean (and sel (>= (:amount sel) (reduce + approved))))
                   :p5 reasoning?}
         holds? (fn [rule] (every? #(true? (premises %)) rule))]
     {:decision-cutoff t :reader-cutoff reader-t
      :selected (:id sel) :selected-amount (:amount sel)
      :allocation (when sel (allocate (:rounding ctx) (:requests c) (:amount sel)))
      :premises premises
      :d1 (if (holds? (:approve policy)) :approve :deny)
      :reliance (if (holds? (:reassess policy)) :permit :reject-fresh-reliance)
      :arithmetic-complete? arithmetic?
      :reasoning-complete? reasoning?})))

(defn influence
  "A member is influential only when withholding it, all else fixed, changes a
   derived key. Returns the changed keys for each candidate."
  [ctx t reader-t]
  (let [base (summary ctx t reader-t)]
    (into {}
          (for [m [:objection :f2]
                :let [o (summary ctx t reader-t {:without #{m}})
                      ch (vec (filter #(not= (base %) (o %)) influence-keys))]]
            [m {:changes ch :influential? (boolean (seq ch))}]))))

(defn exclusions
  "Records the decision at cutoff t must not use, each with a reason."
  [c t]
  (vec (concat
        (for [x (:funding c) :when (> (:known x) t)]
          {:record (:id x) :reason :unknown-at-decision-time})
        (for [x (:payouts c) :when (> (:known x) t)]
          {:record (:id x) :reason :known-after-decision})
        (for [x (:funding c) :when (and (:revises x) (<= (:known x) t))]
          {:record (:revises x) :reason :superseded-by :by (:id x)}))))

(defn as-of
  "Decision view at decision cutoff t, examined with reader cutoff reader-t.
   Statuses come from probes, not from fixed ticks."
  ([c t] (as-of c t t))
  ([c decision-t reader-t]
   (ensure! (#{1 2 3 4} decision-t) :cutoff)
   (ensure! (#{0 1 2 3 4} reader-t) :cutoff)
   (let [recs (read-records)
         ctx (base-ctx c recs)
         s (summary ctx decision-t reader-t)
         ids (mapv :id (filter #(<= (:known %) decision-t) (:payouts c)))
         x (exposure c (:selected-amount s) ids {:rounding (:rounding ctx)})]
     {:tick decision-t :reader-tick reader-t
      :funding (:selected s) :amount (:selected-amount s)
      :paid (reduce + (:paid x)) :metrics (:metrics x)
      :allocation-visible (:arithmetic-complete? s)
      :reasoning-visible (:reasoning-complete? s)
      :assessment (if (= :f1 (:selected s)) :d1 :d2)
      :original-plan-covered? (zero? (last (:metrics x)))
      :archive (subscription-view c reader-t recs)})))

(defn- ref-of
  "Identity link to a funding revision as committed in the case."
  [ctx id]
  {:id id :root (rec/record-root :funding (fund-by (:case ctx) id))})

(defn original-decision
  "D1 at its own knowledge cutoff. The body holds decision-time premises only,
   so it is identical when examined later under the same policy."
  [ctx]
  (let [a (get-in ctx [:case :approval])
        t (:known a)
        s (summary ctx t t)
        policy (:policy ctx)
        kept (distinct (concat (:approve policy) (:reassess policy) [:p3]))]
    {:schema :prf-ow-decision-v1 :id (:id a) :cutoff t
     :cited (ref-of ctx (:funding a))
     :policy {:id (:policy-id ctx) :root (policy-identity policy)}
     :premises (select-keys (:premises s) kept)
     :conclusion (:d1 s) :allocation (:allocation s)}))

(defn reassessment
  "D2 at a later knowledge cutoff: a new immutable record linked to D1 and to the
   funding revision it replaces. Nothing is written back to D1."
  [ctx t]
  (let [d1 (original-decision ctx)
        d1-t (get-in ctx [:case :approval :known])
        before (:selected (summary ctx d1-t d1-t))
        s (summary ctx t t)
        revised (fund-by (:case ctx) (:selected s))]
    {:schema :prf-ow-decision-v1 :id :d2 :cutoff t
     :reassesses {:id (:id d1) :root (rec/record-root :decision d1)}
     :selected (ref-of ctx (:selected s))
     :revises (ref-of ctx (:revises revised))
     :changed (vec (distinct [before (:selected s)]))
     :premises (select-keys (:premises s) (get-in ctx [:policy :reassess]))
     :conclusion (:reliance s)}))

(defn examine-at
  "Examination of the decision at cutoff t with reader cutoff r. Reports a replay
   match, availability by purpose, influence and exclusions. Nothing is written."
  [c t r]
  (let [ctx (base-ctx c)
        s (summary ctx t r)]
    {:decision-cutoff t :reader-cutoff r
     :replay (case (get-in s [:premises :p1])
               true :match false :mismatch :unknown)
     :premises (:premises s)
     :conclusions {:d1 (:d1 s) :reliance (:reliance s)}
     :availability {:arithmetic (:arithmetic-complete? s)
                    :reasoning (:reasoning-complete? s)}
     :influence (influence ctx t r)
     :exclusions (exclusions c t)
     :contrary [{:record :objection :bears-on :p3
                 :status (:status (retrieval (read-records) :objection reader-default r))}]}))

(defn replay
  "Historical view of the case: the timeline by decision and reader cutoff, the
   branches, the D1 and D2 derivations, and the rollback scope."
  [c]
  (ensure! (= :prf-example/over-withdrawal-v1 (:schema c)) :schema)
  (let [recs (read-records)
        ctx (base-ctx c recs)
        [original correction] (:funding c)
        before (shares c (:amount original))
        after (shares c (:amount correction))
        branches (mapv #(exposure c (:amount correction) %)
                       [[] [:pa] [:pa :pb] [:pa :pb :pc]])
        expected (:expected c)
        order (order-invariance c)
        d1 (original-decision ctx)
        d2 (reassessment ctx 3)
        rv (rollback c (:amount correction) :both-void)]
    (ensure! (= before (:approved (:approval c)) (:approved expected)) :original)
    (ensure! (= after (:revised expected)) :revision)
    (ensure! (= {:f1 before :f2 after} (:results recs)) :results)
    (ensure! (= (mapv :metrics (rest branches)) (mapv expected [:alice :pair :full])) :exposure)
    (ensure! (:table-matches? order) :table)
    {:timeline (mapv #(as-of c % %) [1 2 3 4])
     :reader-timeline (mapv #(as-of c 1 %) [3 4])
     :branches branches
     :table (select-keys order [:invariant? :table-matches?])
     :d1 (assoc d1 :approved before :record-root (rec/record-root :decision d1))
     :d2 {:reassesses (:id d1) :changed (:changed d2) :target after
          :new-reliance (if (= :reject-fresh-reliance (:conclusion d2)) :deny :permit)
          :record-root (rec/record-root :decision d2)}
     :reversal (let [x rv] {:assumption :payouts-and-approval-void
                            :paid (reduce + (:paid x)) :open (:open x)
                            :metrics (:metrics x)})}))

;; ------------------------------------------------------------ scenarios

(defn validate-scenario
  "Admissible overlays only. Unknown keys, a different base root, an uncommitted
   rounding rule, an unregistered policy or purpose, and an unknown revision are
   all refused before any value is derived."
  [c recs overlay]
  (let [unknown (vec (remove overlay-keys (keys overlay)))]
    (when (seq unknown) (rec/fail! :unknown-key {:keys unknown}))
    (when-not (= :prf-ow-scenario-v1 (:schema overlay))
      (rec/fail! :scenario-schema {:schema (:schema overlay)}))
    (when-not (= (case-identity c) (:base-root overlay))
      (rec/fail! :base-mismatch {}))
    (when (and (contains? overlay :rounding)
               (not (rounding-rules (:rounding overlay))))
      (rec/fail! :uncommitted-rounding-rule {:rounding (:rounding overlay)}))
    (when (and (contains? overlay :policy)
               (not (get-in recs [:policies (:policy overlay)])))
      (rec/fail! :unknown-policy {:policy (:policy overlay)}))
    (doseq [p (:purposes overlay)]
      (when-not (get-in recs [:purposes p]) (rec/fail! :unknown-purpose {:purpose p})))
    (when (and (contains? overlay :revision)
               (not (some #(= (:revision overlay) (:id %)) (:funding c))))
      (rec/fail! :unknown-revision {:revision (:revision overlay)}))
    (when (and (contains? overlay :amount) (not (pos-int? (:amount overlay))))
      (rec/fail! :bad-amount {:amount (:amount overlay)}))
    overlay))

(defn scenario-ctx
  "Context with an admissible overlay applied. The case file is never edited."
  [c recs overlay]
  (let [base (base-ctx c recs)
        rev (:revision overlay)
        pid (get overlay :policy (:policy-id base))]
    (-> base
        (update :funding (fn [fs] (mapv #(if (and rev (= rev (:id %)))
                                           (assoc % :amount (:amount overlay))
                                           %)
                                        fs)))
        (assoc :policy (get-in recs [:policies pid]) :policy-id pid
               :rounding (get overlay :rounding (:rounding base))))))

(defn run-scenario
  "Evaluate an overlay against the baseline at the same decision points. The
   result is accepted with a delta, or rejected with a reason and no values."
  [c overlay & {:keys [records]}]
  (let [recs (or records (read-records))
        base (base-ctx c recs)
        pairs [[1 3] [3 4]]
        keys* [:selected :selected-amount :allocation :d1 :reliance
               :arithmetic-complete? :reasoning-complete?]]
    (try
      (let [ov (validate-scenario c recs overlay)
            ctx (scenario-ctx c recs ov)
            delta (vec (for [[t r] pairs
                             :let [b (summary base t r) s (summary ctx t r)]
                             k keys* :when (not= (b k) (s k))]
                         {:at [t r] :key k :baseline (b k) :scenario (s k)}))]
        {:status :accepted
         :identity (rec/record-root :scenario ov)
         :case-identity (case-identity c)
         :policy-identity (policy-identity (:policy ctx))
         :baseline-policy-identity (policy-identity (:policy base))
         :delta delta
         :reach (into {} (for [p (:purposes ov)]
                           [p (:complete? (reach-recorded c p 4 {:records recs}))]))})
      (catch clojure.lang.ExceptionInfo e
        {:status :rejected :reason (:reason (ex-data e))
         :identity (rec/record-root :scenario overlay)}))))

(defn read-scenario [path]
  (u/read-edn (slurp path)))

;; ------------------------------------------------------------ public entry

(defn examine []
  (try (let [c (read-case case-path external-pin)] {:case c :result (replay c)})
       (catch Exception e {:gap (.getMessage e)})))

(defn esap-context [dir pin]
  (if (and (seq dir) (seq pin))
    (try (let [verify (requiring-resolve 'prf.network.dag.v2.verify/verify-bundle)
               read-bundle (requiring-resolve 'prf.network.dag.v2.bundle/read-bundle)
               schema (var-get (requiring-resolve 'prf.network.dag.v2.bundle/esap-schema))
               b (read-bundle dir {:expect-root pin})]
           (ensure! (= schema (get-in b [:manifest :schema])) :esap-schema)
           (ensure! (:valid? (verify dir {:expect-root pin})) :esap-invalid)
           (into {} (for [[k v] (:policies ((:read-edn b) "comparison.edn"))]
                      [k (:totals v)])))
         (catch Exception e {:gap (.getMessage e)}))
    {:gap "Set PRF_ESAP_BUNDLE and PRF_ESAP_ROOT for independently pinned retention results."}))
