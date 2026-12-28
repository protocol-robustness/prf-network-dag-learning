(ns prf.network.dag.v2.integration
  "DAG-06: individually gated integration checks against the pinned PRF
   framework. Each check calls a real upstream entry point and reports what was
   observed, the upstream revision and a status. A check that the upstream
   contract cannot support reports :not-applicable or :fails-closed with the
   observed reason, never a substituted pass.

   Nothing here copies an upstream verifier. A passing check is evidence about
   that one operation only; it does not make the teaching fixture an upstream
   receipt."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.bundle :as bundle]
            [prf.network.dag.v2.fixture :as fx]
            [prf.network.dag.v2.stages :as stages]
            [prf.network.dag.v2.util :as u])
  (:import [java.util Base64]))

(defn- up [sym] (requiring-resolve sym))

(defn- row [item owner call status observed & [extra]]
  (merge {:item item :upstream-owner owner :upstream-revision (stages/framework-pin)
          :call call :status status :observed observed}
         extra))

(defn- bundle-index [b] ((:read-edn b) "index.edn"))

(defn- export-store [b]
  (let [dir (u/path (u/temp-dir "prf-integ-") "export")]
    (doseq [p (:paths b) :when (str/starts-with? p "export/")]
      (u/write-new! (u/path dir (subs p (count "export/"))) ((:read b) p)))
    [(a/open-store! dir) dir]))

;; ------------------------------------------------- researcher export relations

(defn relation-roundtrip
  "Round-trip the exported graph through upstream relation-integrity checking
   (`researcher.relations/check-relations`): every artifact with its declared
   author, every dependency as a derivation. Negative control: drop one
   artifact and require upstream to report the dangling reference."
  [b]
  (let [index (bundle-index b)
        check (up 'resolver-sim.researcher.relations/check-relations)
        arts (vec (for [[k root] (:artifacts index)] {:artifact/root root :artifact/author (stages/signer-ids (fx/authors k))}))
        derivs (vec (for [[root deps] (fx/dependency-map index)] {:artifact root :derived-from (vec (sort deps))}))
        good (check {:artifacts arts :derivations derivs} {:kinds #{}})
        c-root (get-in index [:artifacts :C])
        bad (check {:artifacts (vec (remove #(= c-root (:artifact/root %)) arts)) :derivations derivs} {:kinds #{}})]
    (row :researcher-export-relations "resolver-sim.researcher.relations/check-relations"
         "check-relations over 6 artifacts and their derivation edges"
         (if (and (:ok? good) (not (:ok? bad)) (some #(= :relation-dangling (:error %)) (:errors bad))) :verified :failed)
         {:intact {:ok? (:ok? good) :errors (:errors good)}
          :without-C {:ok? (:ok? bad) :errors (mapv #(select-keys % [:error :relation]) (:errors bad))}}
         {:scope "relation integrity of the export graph only; not Researcher Repository V1 qualification"})))

;; ----------------------------------------------- upstream byte-level integrity

(defn export-integrity
  "Upstream all-or-nothing set verification (`publish.manifest/verify-set`) over
   the exact exported files, then over a copy with one byte changed."
  [b]
  (let [verify (up 'resolver-sim.publish.manifest/verify-set)
        sha (up 'resolver-sim.publish.manifest/file-sha256)
        dir (u/path (u/temp-dir "prf-integ-v-"))
        paths (filterv #(str/starts-with? % "export/") (:paths b))]
    (doseq [p paths] (u/write-new! (u/path dir p) ((:read b) p)))
    (let [entries (mapv (fn [p] {:path p :sha256 (sha (io/file (str (u/path dir p))))}) paths)
          opts {:root (str dir) :entries entries :required paths}
          intact (verify opts)
          victim (first (filter #(str/includes? % "/objects/") paths))
          _ (spit (str (u/path dir victim)) "tampered")
          tampered (verify opts)]
      (row :export-byte-integrity "resolver-sim.publish.manifest/verify-set"
           (str "verify-set over " (count paths) " exported files")
           (if (and (:ok intact) (false? (:ok tampered))) :verified :failed)
           {:files (count paths) :intact (select-keys intact [:ok]) :tampered (select-keys tampered [:ok :reason])}))))

(defn cas-roundtrip
  "Store every artifact manifest in the upstream content-addressed store keyed
   by its root, resolve it back, and require identical content. Negative
   control: a different manifest under an occupied key must collide."
  [b]
  (let [create (up 'resolver-sim.io.content-addressed-store/create-store)
        put (up 'resolver-sim.io.content-addressed-store/put-if-absent!)
        resolve* (up 'resolver-sim.io.content-addressed-store/resolve-artifact)
        [store _] (export-store b)
        index (bundle-index b)
        cas (create (str (u/path (u/temp-dir "prf-cas-") "cas")))
        results (vec (for [[k root] (:artifacts index)
                      :let [m (a/read-manifest store root)
                            verify #(= root (a/artifact-root %))
                            first-write (put cas {:hash-reference root :artifact m :verify verify})
                            again (put cas {:hash-reference root :artifact m :verify verify})]]
                  {:id k :first (:status first-write) :again (:status again) :round-trip? (= m (resolve* cas root))}))
        q-root (get-in index [:artifacts :Q])
        collision (try (put cas {:hash-reference q-root :artifact (assoc (a/read-manifest store q-root) :subject "x") :verify map?})
                       :accepted
                       (catch clojure.lang.ExceptionInfo e (or (:reason (ex-data e)) :rejected)))]
    (row :canonical-store-roundtrip "resolver-sim.io.content-addressed-store/put-if-absent!"
         "put, re-put and resolve each of 6 artifact manifests"
         (if (and (every? #(and (= :created (:first %)) (= :exists (:again %)) (:round-trip? %)) results)
                  (= :hash-content-collision collision))
           :verified :failed)
         {:artifacts (vec results) :different-content-under-same-key collision}
         {:scope "manifests only; the upstream store holds canonical-EDN maps, not exact-byte components"})))

;; ------------------------------------------------------- upstream admission

(defn- pem-of [pub-b64]
  (let [lines (re-seq #".{1,64}" pub-b64)]
    (str "-----BEGIN PUBLIC KEY-----\n" (str/join "\n" lines) "\n-----END PUBLIC KEY-----\n")))

(defn upstream-admission
  "Admission signature checked by the upstream signing verifier
   (`benchmark.signing/verify-signature-with-public-key-content`) over each
   artifact root. Still not an upstream admission decision: it proves only that
   the declared signer's key signed the root. Negative controls: another
   signer's key, and a different root."
  [b]
  (let [verify (up 'resolver-sim.benchmark.signing/verify-signature-with-public-key-content)
        index (bundle-index b)
        signers ((:read-edn b) "signers.edn")
        [store _] (export-store b)
        checks (for [[k root] (:artifacts index)
                     :let [env (a/read-envelope store root)
                           signer (:signer env)
                           pem (pem-of (get signers signer))]]
                 {:id k :signer signer
                  :verified? (boolean (verify root (:root-signature-hex env) pem))})
        e (a/read-envelope store (get-in index [:artifacts :Q]))
        wrong-key (boolean (try (verify (:root e) (:root-signature-hex e) (pem-of (get signers "researcher:bob"))) (catch Exception _ false)))
        wrong-root (boolean (try (verify (get-in index [:artifacts :I]) (:root-signature-hex e) (pem-of (get signers (:signer e)))) (catch Exception _ false)))]
    (row :admission-signature "resolver-sim.benchmark.signing/verify-signature-with-public-key-content"
         "verify each artifact root's signature with the signer's public key"
         (if (and (every? :verified? checks) (not wrong-key) (not wrong-root)) :verified :failed)
         {:artifacts (vec checks) :wrong-signer-key-accepted? wrong-key :different-root-accepted? wrong-root}
         {:scope "signature authenticity only. Eligibility, disclosure and role admission remain the application's and are fixture-only here."})))

;; --------------------------------------------- contracts that do not fit

(defn repository-verification-attempt
  "Call the upstream repository verifier with an empty repository and report
   the observed fail-closed result. A real round trip needs a research-profile
   manifest, a policy set at or above the floor, pins and simulator-run
   artifacts. The learning artifacts are not simulator runs, so no repository
   pass is claimed."
  []
  (let [verify (up 'resolver-sim.researcher.verify/verify-repository)
        r (verify {})]
    (row :researcher-repository-verification "resolver-sim.researcher.verify/verify-repository"
         "verify-repository on an empty repository map"
         (if (false? (:ok? r)) :fails-closed :unexpected-pass)
         {:ok? (:ok? r) :failed-checks (vec (for [c (:checks r) :when (= :failed (:result c))] (:check c)))}
         {:reason "needs Researcher Repository V1 content (simulator-run artifacts, pinned policy set). Not producible from allocation artifacts."})))

(defn challenge-contract-fit
  "Upstream challenges are adversarial-finding bounties over a subject root,
   revision and reward policy. Retention observation disputes are a different
   domain, so the teaching decision table stays separate and labelled."
  []
  (let [build (up 'resolver-sim.network.researcher-challenges/build-challenge)
        r (try (build {:id :learning/dispute :contribution-type :observation-dispute}) :accepted
               (catch clojure.lang.ExceptionInfo e (:reason (ex-data e))))]
    (row :challenge-integration "resolver-sim.network.researcher-challenges/build-challenge"
         "build-challenge with an observation-dispute contribution"
         (if (not= :accepted r) :not-applicable :unexpected-pass)
         {:upstream-rejection r :accepted-contribution-type :adversarial-finding}
         {:reason "domain mismatch; no upstream retention-dispute contract exists at this pin"})))

;; ------------------------------------------------------------------- report

(defn integration-report
  "Run every DAG-06 check against a verified bundle."
  [dir & [{:keys [expect-root]}]]
  (let [b (bundle/read-bundle dir {:expect-root expect-root})]
    (when-not (:valid? b)
      (throw (ex-info "Bundle failed verification" {:reason :bundle/invalid :errors (:errors b)})))
    (let [rows [(relation-roundtrip b) (export-integrity b) (cas-roundtrip b) (upstream-admission b)
                (repository-verification-attempt) (challenge-contract-fit)]]
      {:framework-pin (stages/framework-pin)
       :rows rows
       :verified (vec (map :item (filter #(= :verified (:status %)) rows)))
       :not-verified (vec (for [r rows :when (not= :verified (:status r))] [(:item r) (:status r)]))
       :ok? (not-any? #(#{:failed :unexpected-pass} (:status %)) rows)
       :limitation "Each row verifies one upstream operation. None qualifies the research or turns the teaching fixture into an upstream receipt."})))

(defn render-text [{:keys [rows framework-pin limitation]}]
  (str "Integration checks against PRF " framework-pin "\n"
       (str/join "\n" (for [{:keys [item status call]} rows]
                        (format "  %-14s %-34s %s" (name status) (name item) call)))
       "\n" limitation "\n"))
