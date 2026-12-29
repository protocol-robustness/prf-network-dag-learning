(ns prf.network.dag.v2.esap-fixture
  "ESAP research versions over the existing research fixture.

   C1 is Carol's objection as built by fixture/build-research. C2 is a legitimate
   successor with explicit lineage and a rounding note. C3 is a conflicting
   parallel successor of C1. The generic case is an opaque byte blob evaluated
   through the same judgement path, with no reference to any research
   participant. Policies are loaded from examples/policies.

   TEACHING FIXTURE. Synthetic observations and synthetic rulings. No real
   dispute procedure, authority, signature or payment."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.esap :as esap]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.util :as u]))

(def programme {:programme-id "esap-learning" :tranche "T1"})
(def logical-id "prf-learning/C")
(def authorised-authors #{"researcher:carol"})
(def controllers {:obs-x :X :obs-y :Y :obs-x2 :X})
(def ^:private observer-of {:X :obs-x :Y :obs-y})

(def policy-files
  {:p0 "examples/policies/esap-p0.edn"
   :p1 "examples/policies/esap-p1.edn"
   :p2 "examples/policies/esap-p2.edn"
   :p3 "examples/policies/esap-p3.edn"
   :conservative "examples/policies/esap-conservative.edn"
   :alt-failure "examples/policies/esap-alt-failure.edn"})

(def research* (delay (fx/build-research)))
(defn research [] @research*)

;; --------------------------------------------------------- research versions

(defn c1-artifact [] (:C (research)))
(defn c1-bytes [] (get-in (c1-artifact) [:bodies "objection.edn"]))
(defn- c1-map [] (u/read-edn (String. ^bytes (c1-bytes) "UTF-8")))

(defn c1-record
  "Publication record for C1: logical id, version, artifact root, exact byte digest and length."
  []
  (let [b (c1-bytes)]
    {:logical-id logical-id :version 1 :root (:root (c1-artifact))
     :digest (u/digest b) :bytes (alength b)}))

(defn- lineage-bytes [pred note author]
  (u/utf8 (u/edn-str (merge (c1-map)
                            {:logical-id (:logical-id pred) :version (inc (:version pred))
                             :previous-root (:root pred) :previous-digest (:digest pred)
                             :author author :note note}))))

(defn c2-bytes []
  (lineage-bytes (c1-record) "An integer settlement needs a rounding rule." "researcher:carol"))

(defn c3-bytes []
  (lineage-bytes (c1-record) "Integer settlement rounds the first request up and the second down." "researcher:carol"))

(defn forged-bytes
  "Claims a successor of C1 under an unauthorised author."
  []
  (lineage-bytes (c1-record) "Unauthorised successor." "researcher:mallory"))

(defn corrupt-bytes
  "C1 with one share altered. Not a lineage-verified successor."
  []
  (u/utf8 (str/replace (String. ^bytes (c1-bytes) "UTF-8") "\"1/2\"" "\"1/3\"")))

(defn successor-artifact
  "C2 or C3 as a publishable artifact with its dependency on Q."
  [bytes]
  (a/build-artifact {:type :objection :subject "C successor with explicit lineage"
                     :dependencies [(:root (:Q (research)))]
                     :bodies {"objection.edn" bytes}}))

(defn verify-lineage
  "Checks an explicit lineage claim against a predecessor record: logical id,
   next version, exact predecessor root and digest, and an authorised author."
  [pred succ-bytes]
  (let [m (try (u/read-edn (String. ^bytes succ-bytes "UTF-8")) (catch Exception _ nil))
        problems (cond-> []
                   (nil? m) (conj :lineage/unparseable)
                   (and m (not= (:logical-id pred) (:logical-id m))) (conj :lineage/logical-id-mismatch)
                   (and m (not= (inc (:version pred)) (:version m))) (conj :lineage/version-step)
                   (and m (not= (:root pred) (:previous-root m))) (conj :lineage/previous-root-mismatch)
                   (and m (not= (:digest pred) (:previous-digest m))) (conj :lineage/previous-digest-mismatch)
                   (and m (not (authorised-authors (:author m)))) (conj :lineage/unauthorised-author))]
    {:ok? (empty? problems) :problems problems}))

(defn classify-reply
  "Exact bytes of the committed version, a verified successor, or otherwise corrupt."
  [pred bytes]
  (cond (= (u/digest bytes) (:digest pred)) :exact
        (:ok? (verify-lineage pred bytes)) :successor
        :else :corrupt))

(defn satisfies-commitment?
  "A reply satisfies a commitment only when its exact bytes match the pinned digest."
  [terms bytes]
  (= (get-in terms [:policy :artifact-digest]) (u/digest bytes)))

;; ----------------------------------------------------------------- policies

(defn generic-bytes [] (u/utf8 "OPAQUE-BUILD-ARCHIVE\u0000\u0001\u00ff"))

(defn generic-corrupt-bytes
  "The opaque blob with one byte altered. Not a lineage-verified successor."
  []
  (u/utf8 "OPAQUE-BUILD-ARCHIVE\u0000\u0001\u00fe"))

(defn- generic-artifact []
  (a/build-artifact {:type :other :subject "opaque build archive"
                     :bodies {"archive.bin" (generic-bytes)}}))

(defn generic-record []
  (let [b (generic-bytes)]
    {:logical-id "opaque/archive" :version 1 :root (:root (generic-artifact))
     :digest (u/digest b) :bytes (alength b)}))

(defn raw-policy
  "Raw EDN policy data. :generic reuses the reference policy shape with the
   opaque blob's own pins and authority; it carries no research identity."
  [k]
  (if (= :generic k)
    (let [r (generic-record)]
      (merge (raw-policy :p2)
             {:artifact-root (:root (generic-artifact)) :artifact-digest (:digest r)
              :artifact-bytes (:bytes r) :authority-id "generic-panel-v1"}))
    (u/read-edn (slurp (get policy-files k)))))

(def policy
  "Resolved and root-pinned policy by key."
  (memoize (fn [k] (esap/resolve-bond-policy (raw-policy k)))))

;; -------------------------------------------------------------- obligations

(defn- record-of [k] (if (= :generic k) (generic-record) (c1-record)))

(defn obligation
  "A bond for (slot, epoch) under a policy key, with its publication record
   used to classify replies."
  [policy-key slot epoch]
  (let [terms (policy policy-key)]
    (assoc (esap/obligation (esap/bond-key programme slot epoch terms) terms)
           :record (record-of policy-key))))

(defn observe
  "One observation: the observer's classification of received bytes (nil for
   no reply)."
  [ob group received bytes & [{:keys [observer challenge]}]]
  (let [reply (if (nil? bytes)
                {:reply-digest nil :reply-class :unavailable}
                {:reply-digest (u/digest bytes)
                 :reply-class (classify-reply (:record ob) bytes)})]
    (merge reply {:bond-key-root (get-in ob [:bond-key :bond-key-root])
                  :observer (or observer (observer-of group))
                  :group group :received received :challenge challenge})))

(defn pair-rows
  "Observations from the two controls X and Y at one tick."
  [ob bx by received]
  [(observe ob :X received bx) (observe ob :Y received by)])

;; ---------------------------------------------------------------- judgement

(defn- ruling-for [ob det]
  {:bond-key-root (get-in ob [:bond-key :bond-key-root])
   :evidence-root (:evidence-root det)
   :authority-id (get-in ob [:terms :policy :authority-id])
   :at 8 :final? true :finding :attributable-wrong-version})

(defn judge
  "Admission, determination, ruling and disposition for one bond at a cutoff.
   :ruling (explicit, or nil for none) replaces the default ruling. :ruling-overrides
   are merged into the default ruling, which is offered when the outcome is a
   corroborated failure or overrides are given."
  [ob rows cutoff & [{:keys [ruling ruling-overrides] :as opts}]]
  (let [adm (esap/admit-observations (get-in ob [:terms :policy]) controllers rows)
        det (esap/evidence-determination ob (:admitted adm) cutoff)
        dec (cond (contains? opts :ruling) ruling
                  (or (= :corroborated-failure (:outcome det)) (some? ruling-overrides))
                  (merge (ruling-for ob det) ruling-overrides)
                  :else nil)]
    {:ob ob :rows rows :cutoff cutoff :admission adm :determination det :decision dec
     :result (esap/persistence-disposition ob det dec cutoff)}))

(def vector-keys [:earned :returned-fee :held-fee :released-principal :repair-principal :held-principal])

(defn vec6
  "Amounts of a result as the reference vector: earned, returned fee, held fee,
   released principal, repair principal, held principal."
  [{:keys [amounts]}]
  (mapv amounts vector-keys))

;; ------------------------------------------------------------------ baseline

(defn baseline
  "The four contributing rows of the two-epoch comparison, each judged at tick 9:
   E1 and E2 serve C1, F1 serves C2 and is adversely ruled, and F2 recovers C1."
  []
  (let [e1 (obligation :p2 :E 1) f1 (obligation :p2 :F 1)
        e2 (obligation :p2 :E 2) f2 (obligation :p2 :F 2)
        c1 (c1-bytes) c2 (c2-bytes)]
    {:E1 (judge e1 (pair-rows e1 c1 c1 4) 9)
     :F1 (judge f1 (pair-rows f1 c2 c2 4) 9)
     :E2 (judge e2 (pair-rows e2 c1 c1 4) 9)
     :F2-recovered (judge f2 (pair-rows f2 c1 c1 4) 9)}))

(defn baseline-totals [b] (reduce #(mapv + %1 (vec6 (:result %2))) [0 0 0 0 0 0] (vals b)))

;; --------------------------------------------------------- loss examination

(defn loss-report
  "Separate answers for a loss of C1 while the supporting inputs remain.
   live: roots served now. reader: roots held by the examiner. historical:
   roots with an earlier successful observation. economic-final?: whether the
   C1 obligation has a final record."
  [{:keys [live reader historical economic-final?]}]
  (let [r (research)
        avail (into (set live) reader)
        root (fn [k] (:root (r k)))
        idx (fx/build-index r)
        d-closure (fx/closure idx (root :D))]
    {:numerical-reproducibility (and (every? avail [(root :I) (root :A)])
                                     (= :pass (:status (fx/replay-a (select-keys r [:Q :I :A])))))
     :supporting-inputs-available? (every? avail (map root [:Q :I :A]))
     :dissent-available? (contains? avail (root :C))
     :complete-conclusion-examinable? (every? avail d-closure)
     :current-availability? (contains? (set live) (root :C))
     :historical-availability? (contains? (set historical) (root :C))
     :economic-obligation-satisfied? (boolean economic-final?)}))
