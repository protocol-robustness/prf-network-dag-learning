(ns prf.network.dag.v2.over-withdrawal-run
  "Live retrieval for OW-01. The objection is published as an exact artifact to
   two serving providers (loopback HTTP) and to a sealed copy outside every
   serving path. Each probe is a fresh reader asking the providers in order, and
   it records only what the reader could verify at its cutoff. A denial never
   reads as loss. Returns recorded inputs; derives no outcomes."
  (:require [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.over-withdrawal :as o]
            [prf.network.dag.v2.transport :as t]
            [prf.network.dag.v2.util :as u]))

(def closure-evidence
  "Recorded closure attempt. Acceptance is decided by the ledger, not here."
  {:recovery-of :objection :recipient :subscriber :replacement-version 2})

(defn objection-artifact
  "The OW objection as its own artifact. Its identity is distinct from ESAP's C."
  [c]
  (a/build-artifact {:type :objection :subject "OW-01 objection"
                     :bodies {"objection.edn" (u/edn-str {:case (:case c)
                                                          :claim (:objection c)})}}))

(defn successor-artifact
  "A valid artifact with different bytes. It is a wrong successor for the
   objection's identity."
  []
  (a/build-artifact {:type :objection :subject "OW-01 revised objection"
                     :bodies {"objection.edn" (u/edn-str {:case "OW-01"
                                                          :claim "revised objection"
                                                          :revision 2})}}))

(defn- status-of
  "Verified if any provider served the exact bytes. Denial, corruption and
   absence are kept apart. Only absence from every provider is missing."
  [outcomes]
  (cond (some #{:ok} outcomes) :verified
        (some #{:denied} outcomes) :denied
        (some #{:mismatch :malformed :oversized} outcomes) :corrupt
        (every? #{:absent} outcomes) :missing
        :else nil))

(defn- probe!
  "One fresh-reader probe at cutoff `at`. Returns nil when no status can be
   honestly recorded (timeouts or unreachable providers), so the reader stays
   unobserved rather than missing."
  [work providers root member at]
  (let [attempts (loop [ps providers acc []]
                   (if (empty? ps)
                     acc
                     (let [rdr (a/open-store! (u/path work "readers" (str (gensym "reader-"))))
                           rc (t/fetch-artifact! rdr (first ps) root)
                           acc (conj acc rc)]
                       (if (= :ok (:outcome rc)) acc (recur (rest ps) acc)))))
        status (status-of (mapv :outcome attempts))]
    (when status
      (cond-> {:member member :reader o/reader-default :at at :status status
               :attempts (mapv (juxt :provider :outcome) attempts)}
        (= :verified status) (assoc :root root)))))

(defn- variant!
  "One variant of the live run in its own directories. :lose-backup? also
   removes the sealed copy at T3, which makes the loss permanent."
  [c work label {:keys [lose-backup?]}]
  (let [dir #(u/path work (name label) %)
        art (objection-artifact c)
        succ (successor-artifact)
        serve-a (a/open-store! (dir "serve-a"))
        serve-b (a/open-store! (dir "serve-b"))
        backup (a/open-store! (dir "sealed-backup"))
        _ (doseq [s [serve-a serve-b backup]]
            (o/ensure! (#{:created :exists} (:status (a/publish! s art))) :publish))
        pa (t/start-provider! :serve-a serve-a)
        pb (t/start-provider! :serve-b serve-b)
        providers [pa pb]
        probes (atom [])
        steps (atom [])
        observe! (fn [at]
                   (when-let [p (probe! work providers (:root art) :objection at)]
                     (swap! probes conj p)))
        step! (fn [m] (swap! steps conj m))]
    (try
      ;; T1 and T2: served by both providers
      (observe! 1)
      (observe! 2)
      ;; T3: removed from every serving path; the sealed copy stays outside them
      (doseq [s [serve-a serve-b]] (a/remove-artifact! s (:root art)))
      (step! {:at 3 :action :removed-from-serving :stores [:serve-a :serve-b] :root (:root art)})
      (when lose-backup?
        (a/remove-artifact! backup (:root art))
        (step! {:at 3 :action :sealed-copy-lost :root (:root art)}))
      (observe! 3)
      ;; A valid successor is offered under its own identity. It does not restore
      ;; the objection's identity and is recorded as rejected.
      (o/ensure! (#{:created :exists} (:status (a/publish! serve-b succ))) :successor-publish)
      (step! {:at 3 :action :successor-offered :store :serve-b :root (:root succ)
              :restores-original? (= (:root succ) (:root art))})
      (observe! 3)
      ;; T4: exact original bytes from the sealed copy, identity re-verified on load
      (if-let [sealed (a/load-artifact backup (:root art))]
        (do (doseq [s [serve-a serve-b]] (a/publish! s sealed))
            (step! {:at 4 :action :restored :from :sealed-copy :root (:root sealed)}))
        (step! {:at 4 :action :restore-failed :reason :no-verified-sealed-copy}))
      (observe! 4)
      {:objection art :successor succ
       :probes @probes :steps @steps
       :repair-events [{:event :issued :known 3}
                       {:event :closed :known 4 :evidence closure-evidence}]}
      (finally (doseq [p providers] ((:stop! p)))))))

(defn observe!
  "Both variants of the live run. The objection identity must be the same in
   both. Returns the shared artifacts and each variant's recorded inputs."
  [c work]
  (let [main (variant! c work :main {:lose-backup? false})
        ctl (variant! c work :all-copies-lost {:lose-backup? true})]
    (o/ensure! (= (get-in main [:objection :root]) (get-in ctl [:objection :root]))
               :artifact-identity)
    {:objection (:objection main) :successor (:successor main)
     :variants {:main (select-keys main [:probes :steps :repair-events])
                :all-copies-lost (select-keys ctl [:probes :steps :repair-events])}}))
