(ns prf.network.dag.v2.esap
  "Economically Secured Artifact Persistence (ESAP): bond policy, bond keys,
   observation admission, evidence determination, persistence disposition,
   an idempotent finalisation helper and a comparative examination.

   Pure data in, data out. The fee side is the existing retention programme:
   economic keys and the append-only ledger come from
   prf.network.dag.v2.retention, which is not modified and still rejects
   slashing. The bond is a separate policy with its own root.

   Three evidence sets are kept apart. Historical evidence is every observation
   recorded for a bond key by the cutoff, overturned or not. Admitted evidence
   at a cutoff is the admitted rows in the window with the objection status
   visible then.
   Determination inputs are the admitted rows the determination consumed, which
   exclude objections upheld by the cutoff. Excluded inputs are recorded with
   their reasons.

   TEACHING FIXTURE. Simulated credits only. A disposition states what the
   supplied observations and admitted ruling entitle at a cutoff. Every ruling
   is simulated admissibility, not authenticated authority. It does not
   establish continuous custody, live storage, payment, or the physical truth
   of any network event. No Python runs at runtime."
  (:require [prf.network.dag.v2.retention :as ret]
            [prf.network.dag.v2.util :as u]))

(def policy-schema :esap-bond-policy/v1)
(def policy-domain "esap-bond-policy.v1")
(def bond-key-domain "esap-bond-key.v1")
(def evidence-domain "esap-evidence.v1")
(def determination-domain "esap-determination.v1")
(def decision-domain "esap-decision.v1")

;; ------------------------------------------------------------------ policy

(def policy-defaults
  {:schema policy-schema
   :coverage-scope :single-body
   :assigned-provider-count 1
   :independent-observers 2
   :same-controller :collapse-by-control-group
   :authority-kind :simulated
   :observation-close-tick 5
   :challenge-close-tick 6
   :fee-close-tick 7
   :ruling-window [7 8]
   :resolution-tick 9
   :unresolved-outcome :release
   :findings {:successor-substitution :attributable-wrong-version}
   :timeout-counts-as-failure? false
   :timeout-groups-required 2
   :funder-kind :provider
   :funder-id :none
   :recovery-beneficiary :repair-reserve
   :refund-beneficiary :funder
   :provider-may-receive-principal? false})

(def mandatory-policy-keys
  [:observer-groups :authority-id :retention-interval :reward :collateral
   :artifact-root :artifact-digest :artifact-bytes])

(defn- tick-order-ok? [{:keys [observation-close-tick challenge-close-tick fee-close-tick
                               ruling-window resolution-tick]}]
  (and (vector? ruling-window)
       (every? integer? (concat [observation-close-tick challenge-close-tick fee-close-tick
                                 resolution-tick] ruling-window))
       (let [[lo hi] ruling-window]
         (<= observation-close-tick challenge-close-tick fee-close-tick lo hi resolution-tick))))

(defn- policy-problems [{:keys [schema observer-groups independent-observers retention-interval
                                reward collateral funder-kind funder-id unresolved-outcome findings
                                artifact-root artifact-digest artifact-bytes authority-id
                                authority-kind same-controller refund-beneficiary
                                provider-may-receive-principal?] :as p}]
  (let [[from to] retention-interval]
    (cond-> []
      (not= policy-schema schema) (conj :policy/unsupported-schema)
      (not (and (u/root? artifact-root) (u/root? artifact-digest))) (conj :policy/bad-artifact-identity)
      (not (and (integer? artifact-bytes) (pos? artifact-bytes))) (conj :policy/bad-artifact-length)
      (not (and (integer? reward) (not (neg? reward)) (integer? collateral) (not (neg? collateral))))
      (conj :policy/non-integer-amount)
      (not (and (vector? observer-groups) (seq observer-groups)
                (= (count observer-groups) (count (set observer-groups)))
                (>= (count observer-groups) independent-observers)))
      (conj :policy/observer-groups)
      (not (contains? #{:collapse-by-control-group :reject} same-controller)) (conj :policy/same-controller)
      (not= :simulated authority-kind) (conj :policy/authority-kind)
      (not (string? authority-id)) (conj :policy/authority-id)
      (not (contains? #{:provider :third-party :none} funder-kind)) (conj :policy/funder-kind)
      (and (= :third-party funder-kind) (not (and (string? funder-id) (seq funder-id))))
      (conj :policy/funder-id)
      (not (contains? #{:release :hold} unresolved-outcome)) (conj :policy/unresolved-outcome)
      (not (contains? #{:funder :provider} refund-beneficiary)) (conj :policy/refund-beneficiary)
      (not (boolean? provider-may-receive-principal?)) (conj :policy/provider-principal-flag)
      ;; Principal owned by an unrelated funder never reaches the provider unless committed.
      (and (= :third-party funder-kind) (= :provider refund-beneficiary)
           (not (true? provider-may-receive-principal?)))
      (conj :policy/principal-to-provider-unauthorised)
      (not (map? findings)) (conj :policy/findings)
      (not (and (integer? from) (integer? to) (< from to))) (conj :policy/retention-interval)
      (not (tick-order-ok? p)) (conj :policy/tick-order))))

(defn resolve-bond-policy
  "Fill explicit defaults before hashing, then validate. Returns
   {:policy p :policy-root r} or throws with the problem list. Any changed
   default, including a pinned artifact identity or a same-controller rule,
   changes the root."
  [raw]
  (let [missing (remove #(contains? raw %) mandatory-policy-keys)
        p (merge policy-defaults raw)
        problems (into (vec (for [k missing] (keyword "policy" (str "missing-" (name k)))))
                       (when (empty? missing) (policy-problems p)))]
    (when (seq problems)
      (throw (ex-info "Invalid bond policy" {:reason :policy/invalid :problems problems})))
    {:policy p :policy-root (u/domain-root policy-domain p)}))

;; -------------------------------------------------------------- bond keys

(defn bond-key
  "Binds one bond to a retention economic key (programme id, tranche, slot,
   epoch) and the bond-policy root. Refuses epochs outside the policy's
   retention interval, and prefunding below the collateral, before any
   commitment."
  [programme slot epoch {:keys [policy policy-root]} & [{:keys [prefunded]}]]
  (let [[from to] (:retention-interval policy)
        body {:liability-key (ret/economic-key programme slot epoch) :policy-root policy-root}]
    (when-not (and (<= from epoch) (< epoch to))
      (throw (ex-info "Epoch outside the bond retention interval"
                      {:reason :bond/outside-retention-interval :epoch epoch :interval [from to]})))
    (when (and (some? prefunded) (< prefunded (:collateral policy)))
      (throw (ex-info "Insufficient prefunding for the bond"
                      {:reason :bond/insufficient-prefunding
                       :prefunded prefunded :collateral (:collateral policy)})))
    (assoc body :slot slot :epoch epoch
           :bond-key-root (u/domain-root bond-key-domain body))))

(defn obligation
  "One bond bound to its terms. The terms carry the resolved policy and root."
  [bk terms]
  {:bond-key bk :terms terms})

;; -------------------------------------------------------------- admission

(defn- rejected [acc o reason] (update acc :rejected conj {:observer o :reason reason}))

(defn admit-observations
  "Maps observer identities to control groups before settlement. An observer
   with no control relationship, or an unknown one, is rejected and never
   corroborates. A control group outside the policy is rejected. A repeated
   observer identity for the same bond key is rejected. A second observer under
   a control group already admitted for the bond key collapses to one witness
   under :collapse-by-control-group, or is rejected under :reject."
  [{:keys [observer-groups same-controller]} observer-controllers rows]
  (reduce
   (fn [acc r]
     (let [o (:observer r)
           k (:bond-key-root r)
           g (get observer-controllers o)
           same-key (filter #(= k (:bond-key-root %)) (:admitted acc))]
       (cond
         (nil? g) (rejected acc o :admission/unknown-observer)
         (= :unknown g) (rejected acc o :admission/control-relationship-unknown)
         (not (some #{g} observer-groups)) (rejected acc o :admission/unknown-control-group)
         (some #(= o (:observer %)) same-key) (rejected acc o :admission/duplicate-observer)
         (and (some #(= g (:group %)) same-key) (= :reject same-controller))
         (rejected acc o :admission/same-controller-rejected)
         (some #(= g (:group %)) same-key)
         (update acc :collapsed conj {:observer o :group g :reason :independence/same-controller-one-witness})
         :else (update acc :admitted conj (assoc r :group g)))))
   {:admitted [] :rejected [] :collapsed []}
   ;; Canonical order, so the kept witness does not depend on input order.
   (sort-by (juxt :bond-key-root :received (comp pr-str :observer)) rows)))

;; ------------------------------------------------------------- evidence

(defn- row-state
  "[kind cause] for one considered observation. Unavailable replies are not
   failures. Wrong bytes are attributable only when they are a lineage-verified
   successor; anything else is a corrupt body."
  [policy {:keys [reply-digest reply-class]}]
  (cond (nil? reply-digest) [:unknown :unavailable]
        (= reply-digest (:artifact-digest policy)) [:ok :exact]
        (= :successor reply-class) [:wrong :successor-substitution]
        :else [:wrong :corrupt-body]))

(defn- observation-id
  "Identity of one recorded observation under the evidence domain: bond key,
   observer, received tick and reply digest. The objection is not part of the
   identity, so a later challenge does not renumber the observation."
  [r]
  (u/domain-root evidence-domain [:observation (:bond-key-root r) (:observer r)
                                  (:received r) (or (:reply-digest r) :unavailable)]))

(defn- visible-challenge
  "The objection on a row as known at a cutoff: raised by the challenge close
   and known to the determination by the cutoff. An objection learnt later is
   invisible at the earlier cutoff. Without :known-at it is known when raised."
  [{:keys [challenge]} challenge-close cutoff]
  (when (and challenge
             (<= (:at challenge) challenge-close)
             (<= (:known-at challenge (:at challenge)) cutoff))
    challenge))

(defn evidence-determination
  "Closed evidence for one bond at a cutoff. `admitted` are the rows that
   passed admission; `recorded` is every row recorded for the bond key and
   defaults to `admitted`. Three sets are distinguished:
     :historical-evidence-root  every row recorded by the cutoff, overturned or
                                not, with its objection as visible at the cutoff;
     :admitted-evidence-root    admitted rows in the window with the objection
                                status visible at the cutoff;
     :evidence-root             determination inputs: admitted rows less those
                                whose objection is upheld by the cutoff. The
                                excluded rows are listed with their reasons.
   Identical rows in any order give an identical root."
  ([ob admitted cutoff] (evidence-determination ob admitted cutoff admitted))
  ([{:keys [bond-key terms]} admitted cutoff recorded]
   (let [{:keys [observer-groups observation-close-tick challenge-close-tick]} (:policy terms)
         bkr (:bond-key-root bond-key)
         mine? #(= bkr (:bond-key-root %))
         window (filter #(and (mine? %) (<= (:received %) (min observation-close-tick cutoff))) admitted)
         status (fn [r] (:status (visible-challenge r challenge-close-tick cutoff)))
         overturned (vec (filter #(= :upheld (status %)) window))
         considered (vec (remove #(= :upheld (status %)) window))
         disputed (filter #(= :open (status %)) considered)
         groups (map :group considered)
         historical (vec (sort-by pr-str
                                  (for [r recorded :when (and (mine? r) (<= (:received r) cutoff))]
                                    [(observation-id r) (visible-challenge r challenge-close-tick cutoff)])))
         admitted-root (u/domain-root evidence-domain
                                      [:admitted-at-cutoff
                                       (vec (sort-by pr-str (for [r window] [(observation-id r) (status r)])))])
         excluded (vec (sort-by :observation-id
                                (for [r overturned]
                                  {:observation-id (observation-id r) :observer (:observer r)
                                   :reason :challenge/overturned
                                   :challenge-at (get-in r [:challenge :at])
                                   :known-at (get-in r [:challenge :known-at]
                                                     (get-in r [:challenge :at]))})))]
     (when-not (= (count groups) (count (set groups)))
       (throw (ex-info "Duplicate observer group in settlement input"
                       {:reason :esap/duplicate-observer-group :groups (vec (sort groups))})))
     (when-let [unknown (seq (remove (set observer-groups) groups))]
       (throw (ex-info "Observer group outside the policy" {:reason :esap/unknown-observer-group
                                                             :groups (vec unknown)})))
     (let [policy (:policy terms)
           kinds (map #(row-state policy %) considered)
           ok (filter #(= :ok (first %)) kinds)
           wrong (filter #(= :wrong (first %)) kinds)
           unknown (filter #(= :unknown (first %)) kinds)
           wrong-causes (set (map second wrong))
           corroborated-wrong? (and (empty? ok) (>= (count wrong) (:independent-observers policy)))
           corroborated-timeout? (and (:timeout-counts-as-failure? policy) (empty? ok) (empty? wrong)
                                      (>= (count unknown) (:timeout-groups-required policy)))
           outcome (cond (seq disputed) :disputed
                         corroborated-wrong? :corroborated-failure
                         corroborated-timeout? :corroborated-failure
                         (and (seq ok) (empty? wrong)) :clear-success
                         :else :unknown)
           cause (cond corroborated-wrong? (if (= 1 (count wrong-causes)) (first wrong-causes) :conflicting)
                       corroborated-timeout? :unavailable
                       (and (seq ok) (seq wrong)) :conflicting
                       (seq wrong) :uncorroborated-adverse
                       (seq unknown) :unavailable
                       :else :none)
           reasons (cond-> []
                     (seq overturned) (conj :challenge/overturned-observation-excluded)
                     (seq disputed) (conj :challenge/open-objection)
                     :always (conj (case outcome
                                     :disputed :evidence/disputed-pending-challenge
                                     :corroborated-failure (if corroborated-wrong?
                                                             :evidence/corroborated-wrong-bytes
                                                             :evidence/corroborated-timeouts)
                                     :clear-success :evidence/clear-success
                                     :unknown (cond (and (seq ok) (seq wrong)) :evidence/conflicting-observations
                                                    (seq wrong) :evidence/single-adverse-not-corroborated
                                                    (seq unknown) :evidence/unavailable-not-failure
                                                    :else :evidence/no-observations-in-window))))
           evidence-root (u/domain-root evidence-domain
                                        (vec (sort-by pr-str (map (fn [r] [(:group r) (:received r)
                                                                           (or (:reply-digest r) :unavailable)])
                                                                  considered))))
           det {:bond-key-root bkr :cutoff cutoff :outcome outcome :cause cause
                :evidence-root evidence-root
                :historical-evidence-root (u/domain-root evidence-domain [:historical historical])
                :admitted-evidence-root admitted-root
                :input-ids (vec (sort (map observation-id considered)))
                :excluded-inputs excluded
                :groups (vec (sort groups))
                :considered-count (count considered) :overturned-count (count overturned)
                :reasons reasons}]
       (assoc det :determination-root (u/domain-root determination-domain det))))))

;; ------------------------------------------------------------------ ruling

(defn- ruling-problems
  "Why an admitted ruling does not attribute this determination. Empty means
   admitted. Requires the same bond key, the same evidence root, the committed
   authority, finality, a time within the ruling window and no later than the
   cutoff, and a finding attributable to the determined cause."
  [bond-key policy det decision cutoff]
  (let [[lo hi] (:ruling-window policy)
        expected (get (:findings policy) (:cause det))
        at (:at decision)
        in-window? (and (integer? at) (<= lo at hi) (<= at cutoff))]
    (cond-> (if (nil? decision)
              [:ruling/absent]
              (cond-> []
                (not= (:bond-key-root bond-key) (:bond-key-root decision)) (conj :ruling/key-mismatch)
                (not= (:evidence-root det) (:evidence-root decision)) (conj :ruling/evidence-mismatch)
                (not= (:authority-id policy) (:authority-id decision)) (conj :ruling/authority-mismatch)
                (not (true? (:final? decision))) (conj :ruling/not-final)
                (and (integer? at) (> at cutoff)) (conj :ruling/after-cutoff)
                (and (not in-window?) (not (and (integer? at) (> at cutoff)))) (conj :ruling/outside-window)
                (or (nil? expected) (not= expected (:finding decision))) (conj :ruling/finding-not-attributable)))
      (not= :corroborated-failure (:outcome det)) (conj :ruling/no-corroborated-failure))))

;; ------------------------------------------------------------ amounts

(defn- fee-amounts
  "Fee outcome. Shared by the bond projection and the fee-only control, so
   the fee fields cannot differ between the two."
  [policy {:keys [outcome]} cutoff]
  (let [fee (:reward policy)
        held {:earned 0 :returned-fee 0 :held-fee fee}
        returned {:earned 0 :returned-fee fee :held-fee 0}]
    (cond
      (= :clear-success outcome) (if (< cutoff (:fee-close-tick policy))
                                   held
                                   {:earned fee :returned-fee 0 :held-fee 0})
      (= :corroborated-failure outcome) (if (< cutoff (:fee-close-tick policy)) held returned)
      (< cutoff (:resolution-tick policy)) held
      (= :hold (:unresolved-outcome policy)) held
      :else returned)))

(defn fee-only
  "Control projection: the fee part of the disposition with no bond. Equal to
   the fee fields of persistence-disposition for the same determination and
   cutoff, whatever the bond terms or ruling."
  [{:keys [terms]} det cutoff]
  (fee-amounts (:policy terms) det cutoff))

;; ------------------------------------------------------------ recipients

(defn- funder-party
  "The party that owns the posted principal, by committed funder kind."
  [{:keys [funder-kind funder-id]}]
  (case funder-kind
    :provider {:id :provider :role :provider}
    :third-party {:id funder-id :role :third-party-funder}
    {:id :none :role :none}))

(defn- refund-party
  "The committed refund beneficiary for released principal. A provider is named
   here only when the policy authorises it (see resolve-bond-policy)."
  [policy]
  (if (= :provider (:refund-beneficiary policy))
    {:id :provider :role :provider}
    (funder-party policy)))

;; ------------------------------------------------------------ disposition

(defn persistence-disposition
  "Projects one bond obligation, its evidence determination, an optional
   ruling and a cutoff into a proposed disposition. Pure. Throws if the bond
   key, the policy root or the cutoff do not belong together. `:recipients`
   gives, for each flow, the recipient identity and role and the reason."
  [{:keys [bond-key terms]} det decision cutoff]
  (let [policy (get-in terms [:policy])
        {:keys [collateral fee-close-tick resolution-tick unresolved-outcome]} policy
        outcome (:outcome det)]
    (when-not (= (:policy-root terms) (:policy-root bond-key))
      (throw (ex-info "Obligation terms differ from the bond policy root"
                      {:reason :obligation/policy-root-mismatch
                       :bond-policy-root (:policy-root bond-key)
                       :terms-policy-root (:policy-root terms)})))
    (when-not (= (:bond-key-root det) (:bond-key-root bond-key))
      (throw (ex-info "Determination belongs to another bond" {:reason :esap/determination-mismatch})))
    (when-not (= cutoff (:cutoff det))
      (throw (ex-info "Cutoff differs from the determination" {:reason :esap/cutoff-mismatch})))
    (let [rprobs (ruling-problems bond-key policy det decision cutoff)
          admitted? (and (= :corroborated-failure outcome) (empty? rprobs))
          released-unresolved? (and (>= cutoff resolution-tick) (not= :hold unresolved-outcome))
          clear-release? (and (= :clear-success outcome) (>= cutoff fee-close-tick))
          fee (fee-amounts policy det cutoff)
          repair (if admitted? collateral 0)
          released (if (and (not admitted?) (or clear-release? released-unresolved?)) collateral 0)
          held-principal (- collateral repair released)
          amounts (merge fee {:released-principal released :repair-principal repair
                              :held-principal held-principal})
          disposition (cond admitted? :assign-to-repair
                            clear-release? :release
                            released-unresolved? :timeout-disposition
                            :else :hold)
          fee-reason (cond (pos? (:earned fee)) :fee/earned-at-close
                           (and (pos? (:returned-fee fee)) (= :corroborated-failure outcome)) :fee/returned-corroborated-failure
                           (pos? (:returned-fee fee)) :fee/returned-unresolved-at-resolution
                           (< cutoff fee-close-tick) :fee/held-before-close
                           :else :fee/held-pending-resolution)
          principal-reason (cond admitted? :principal/repaired-attributable-final-ruling
                                 clear-release? :principal/released-clear-success
                                 released-unresolved? :principal/released-unresolved-at-resolution
                                 (and (= :hold unresolved-outcome) (>= cutoff resolution-tick))
                                 :principal/held-unresolved-for-refund
                                 :else :principal/held-pending-ruling-or-close)
          recipients {:earned (assoc {:id :provider :role :provider} :reason fee-reason)
                      :returned-fee (assoc {:id :sponsor :role :sponsor} :reason fee-reason)
                      :released-principal (assoc (refund-party policy) :reason principal-reason)
                      :repair-principal (assoc {:id (:recovery-beneficiary policy) :role :repair-reserve}
                                               :reason principal-reason)}
          ruling-reasons (cond admitted? [:ruling/admitted]
                               (or (= :corroborated-failure outcome) (some? decision)) rprobs
                               :else [])
          authority-reasons (cond-> []
                              (some? decision) (conj :authority/simulated-admissibility-not-authenticated)
                              (and admitted? (= :unavailable (:cause det)))
                              (conj :failure/unavailability-simulated-not-enforceable))
          conservation-ok? (and (= (:reward policy) (+ (:earned fee) (:returned-fee fee) (:held-fee fee)))
                                (= collateral (+ released repair held-principal))
                                (every? #(not (neg? %)) (vals amounts)))]
      (when-not conservation-ok?
        (throw (ex-info "Conservation violated" {:reason :esap/conservation-violated :amounts amounts})))
      {:disposition disposition
       :cutoff cutoff
       :outcome outcome
       :amounts amounts
       :recipients recipients
       :supporting {:bond-key-root (:bond-key-root bond-key)
                    :liability-key (:liability-key bond-key)
                    :policy-root (:policy-root bond-key)
                    :determination-root (:determination-root det)
                    :evidence-root (:evidence-root det)
                    :historical-evidence-root (:historical-evidence-root det)
                    :authority {:kind (:authority-kind policy) :id (:authority-id policy)}
                    :decision-root (if decision (u/domain-root decision-domain decision) :none)}
       :reasons (vec (concat (:reasons det) [fee-reason principal-reason] ruling-reasons authority-reasons))})))

(defn adjudicate
  "One obligation at one cutoff, pure: admission over the recorded rows, the
   determination, and the disposition under a ruling. `decision` is a ruling,
   nil, or a function of the determination returning the ruling to apply. The
   fixture judge and the bundle replay both run this path."
  [ob controllers recorded cutoff decision]
  (let [adm (admit-observations (get-in ob [:terms :policy]) controllers recorded)
        det (evidence-determination ob (:admitted adm) cutoff recorded)
        dec (if (fn? decision) (decision det) decision)]
    {:admission adm :determination det :decision dec
     :result (persistence-disposition ob det dec cutoff)}))

;; ------------------------------------------------------------- finalise

(defn finalise
  "Records the disposition under its liability key in the retention ledger.
   An identical retry returns the same ledger. A second, different final write
   for the same liability key is rejected by the ledger's conflict check. A
   held record may be superseded once by a final record."
  [ledger {:keys [bond-key]} {:keys [disposition amounts supporting reasons]}]
  (ret/post ledger {:key (:liability-key bond-key)
                    :state (if (= :hold disposition) :held :final)
                    :disposition disposition
                    :amounts amounts
                    :supporting supporting
                    :reasons reasons}))

;; ------------------------------------------------------------- comparison

(def limitations
  "Not an incentive-compatibility claim. The comparison shows how the same
   observed facts settle under each policy; it does not show that a rational
   provider prefers to serve. Outage, collusion, shared backends and
   replacement costs are not modelled, and the behaviour table below records
   distinguishability by evidence, not payoff. Rulings are simulated admissibility,
   not authenticated authority, so a timeout is not an enforceable breach.")

(def provider-behaviours
  "Judgements about what the evidence can tell apart. Not a payoff model."
  [{:behaviour :remain-silent
    :distinguishable-by-evidence? false
    :reason "Silence matches observer outage or network loss. Timeouts never count under the default policy."}
   {:behaviour :serve-cheaper-successor
    :distinguishable-by-evidence? true
    :reason "Two groups receiving a lineage-verified successor for a committed original can be attributed, but only after an admitted final ruling. Without it the result stays unresolved."}
   {:behaviour :delay-until-expiry
    :distinguishable-by-evidence? false
    :reason "Responses after the observation close are excluded by rule, so a late good response looks like no response."}
   {:behaviour :mirror-on-demand
    :distinguishable-by-evidence? false
    :reason "Bytes served to a recognised probe match the bytes an honest provider serves. The evidence has no probe-versus-user field."}
   {:behaviour :shared-backend
    :distinguishable-by-evidence? false
    :reason "Two groups receiving the same correct bytes from one backend look like independent successes. Correlation is not recorded."}
   {:behaviour :exploit-observer-outage
    :distinguishable-by-evidence? false
    :reason "One adverse group without a second corroborating group is not a failure. The evidence cannot separate this from an honest provider whose other observer failed."}])

(defn- totals [results]
  (reduce (partial merge-with +) {} (map :amounts results)))

(defn compare-policies
  "The same observed facts under each named resolved policy. Facts carry slot
   and epoch. Each policy binds them to its own bond keys, so roots differ but
   counts are comparable. Facts: {:cutoff n :observations [...] :decisions [...]}
   where a decision names its slot, epoch, finality, finding, tick and authority.
   Returns, per policy, totals, disposition counts, the authority kind, and
   whether the fee totals equal the fee-only control."
  [programme observer-controllers named-policies {:keys [cutoff observations decisions]}]
  (into (sorted-map)
        (for [[policy-name resolved] named-policies]
          (let [pairs (distinct (map (juxt :slot :epoch) observations))
                results
                (vec
                 (for [[s e] pairs]
                   (let [bk (bond-key programme s e resolved)
                         ob (obligation bk resolved)
                         rows (vec (for [o observations :when (and (= s (:slot o)) (= e (:epoch o)))]
                                     (assoc o :bond-key-root (:bond-key-root bk))))
                         decide (fn [det]
                                  (some (fn [d] (when (and (= s (:slot d)) (= e (:epoch d)))
                                                  (assoc d :bond-key-root (:bond-key-root bk)
                                                         :evidence-root (:evidence-root det))))
                                        decisions))
                         {:keys [determination result]} (adjudicate ob observer-controllers rows cutoff decide)]
                     {:slot s :epoch e :det determination :fee (fee-only ob determination cutoff)
                      :disposition (:disposition result) :amounts (:amounts result)})))
                t (totals results)]
            [policy-name {:totals (select-keys t [:earned :returned-fee :held-fee
                                                  :released-principal :repair-principal :held-principal])
                          :dispositions (frequencies (map :disposition results))
                          :authority-kind (get-in resolved [:policy :authority-kind])
                          :fee-identical? (every? (fn [{:keys [fee amounts]}]
                                                    (= fee (select-keys amounts [:earned :returned-fee :held-fee])))
                                                  results)
                          :obligations (count results)}]))))
