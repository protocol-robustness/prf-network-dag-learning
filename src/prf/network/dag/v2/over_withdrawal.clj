(ns prf.network.dag.v2.over-withdrawal
  "OW-01. Fixed teaching vectors with explicit hypothetical payout prefixes."
  (:require [clojure.edn :as edn]
            [clojure.set :as sets]
            [prf.network.dag.v2.fixture :as f]))

(def external-pin "6f5009e8c11e883d3372d2f1ff476a669070fcef61cac7ed2ff2edb1009f1838")
(def case-path "examples/over-withdrawal/case.edn")
(defn ensure! [ok problem]
  (when-not ok (throw (ex-info (name problem) {:reason problem}))))

(defn read-case [path expected]
  (let [bs (java.nio.file.Files/readAllBytes (.toPath (java.io.File. path)))
        hash (.digest (java.security.MessageDigest/getInstance "SHA-256") bs)]
    (ensure! (= external-pin expected (format "%064x" (java.math.BigInteger. 1 hash))) :pin)
    (edn/read-string (String. bs "UTF-8"))))

(defn shares [c amount]
  (let [r (f/allocate-teaching {:requests (:requests c) :distributable amount})]
    (ensure! (:whole? r) :rounding-policy-required)
    (:allocations r)))

(defn exposure [c funding ids]
  (let [rows (filterv #(contains? (set ids) (:id %)) (:payouts c))
        _ (ensure! (= (count ids) (count (set ids)) (count rows)) :payment-identity)
        approved (get-in c [:approval :approved])
        paid (mapv (fn [b] (reduce + 0 (map :amount (filter #(= b (:to %)) rows))))
                   (:beneficiaries c))
        target (shares c funding)
        positive #(max 0 %)
        excess (mapv #(positive (- %1 %2)) paid target)
        outstanding (reduce + (map positive (map - approved paid)))]
    {:paid paid :target target :individual excess :open outstanding
     :metrics [(positive (- (reduce + paid) funding))
               (reduce + excess)
               (positive (- (+ (reduce + paid) outstanding) funding))]}))

(defn reach [c purpose t]
  (ensure! (#{:allocation :reasoning :decision} purpose) :unknown-purpose)
  (let [required (f/closure c purpose)
        missing (if (and (<= (:lost-at c) t) (< t (:restored-at c))) #{:objection} #{})]
    {:required (sort required) :missing (sort (sets/intersection required missing))
     :complete? (empty? (sets/intersection required missing))}))

(defn archive [c t]
  (let [{:keys [paths replacement repair primary required-stores term]} (:subscription c)
        restored? (>= t (:restored-at c))
        routes (if restored? [(first paths) replacement] paths)
        n (count (set (map last routes)))]
    {:responsible primary :in-term (<= (first term) t (dec (last term)))
     :stores n :diverse? (>= n required-stores)
     :repair (when (>= t (:lost-at c)) [repair (if restored? :closed :open)])}))

(defn as-of [c t]
  (ensure! (#{1 2 3 4} t) :cutoff)
  (let [fund (last (filter #(and (<= (:known %) t) (<= (:effective %) t)) (:funding c)))
        ids (mapv :id (filter #(<= (:known %) t) (:payouts c)))
        x (exposure c (:amount fund) ids)]
    {:tick t :funding (:id fund) :amount (:amount fund) :paid (reduce + (:paid x))
     :metrics (:metrics x) :allocation-visible (:complete? (reach c :allocation t))
     :reasoning-visible (:complete? (reach c :decision t))
     :assessment (if (= :f1 (:id fund)) :d1 :d2)
     :original-plan-covered? (zero? (last (:metrics x))) :archive (archive c t)}))

(defn replay [c]
  (ensure! (= :prf-example/over-withdrawal-v1 (:schema c)) :schema)
  (let [[original correction] (:funding c)
        before (shares c (:amount original))
        after (shares c (:amount correction))
        branches (mapv #(exposure c (:amount correction) %)
                       [[] [:pa] [:pa :pb] [:pa :pb :pc]])
        expected (:expected c)]
    (ensure! (= before (:approved (:approval c)) (:approved expected)) :original)
    (ensure! (= after (:revised expected)) :revision)
    (ensure! (= (mapv :metrics (rest branches)) (mapv expected [:alice :pair :full])) :exposure)
    {:timeline (mapv #(as-of c %) [1 2 3 4]) :branches branches
     :d1 {:premises [:f1 :requests :recipe :policy] :approved before}
     :d2 {:reassesses :d1 :changed [:f1 :f2] :target after :new-reliance :deny}
     :reversal {:assumption :payouts-and-approval-void :paid 0 :open 0 :metrics [0 0 0]}}))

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
