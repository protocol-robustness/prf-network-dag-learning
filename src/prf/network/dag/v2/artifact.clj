(ns prf.network.dag.v2.artifact
  "Immutable artifacts, filesystem stores and admission envelopes.

   TEACHING FIXTURE: the `prf-learning-artifact.v1` schema is a learning
   envelope, not an established canonical PRF schema. Structured identities use
   the PRF canonical hash with a learning domain; component bytes use a plain
   sha256 digest over the exact bytes."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [prf.network.dag.v2.util :as u])
  (:import [java.nio.file Files]
           [java.security KeyFactory KeyPair KeyPairGenerator SecureRandom Signature]
           [java.security.spec NamedParameterSpec X509EncodedKeySpec PKCS8EncodedKeySpec]
           [java.util Base64]))

(def schema "prf-learning-artifact.v1")
(def allowed-types #{:question :input :allocation :comparison :objection :conclusion :other})
(def allowed-media #{"application/edn" "text/plain"})
(def max-components 16)
(def default-max-object-bytes (* 256 1024))

;; ---------------------------------------------------------------- identity

(defn artifact-root [manifest] (u/domain-root schema manifest))

(defn build-artifact
  "Build an immutable artifact from named component bodies. Bodies may be
   strings or bytes; the manifest records exact digests and lengths."
  [{:keys [type subject bodies dependencies pins]}]
  (let [bodies (into (sorted-map) (map (fn [[n b]] [n (u/->bytes b)]) bodies))
        components (mapv (fn [[n b]] {:name n :digest (u/digest b) :length (alength ^bytes b)
                                      :media (if (str/ends-with? n ".edn") "application/edn" "text/plain")})
                         bodies)
        manifest (cond-> {:schema schema :type type :subject subject
                          :components components
                          :dependencies (vec (sort (distinct dependencies)))}
                   (seq pins) (assoc :pins pins))]
    {:root (artifact-root manifest) :manifest manifest :bodies bodies}))

(defn validate-manifest
  "Shape checks that need no bodies. Returns a vector of problem keywords."
  [manifest & [{:keys [max-object-bytes] :or {max-object-bytes default-max-object-bytes}}]]
  (let [{:keys [components dependencies]} manifest
        names (map :name components)]
    (cond-> []
      (not (map? manifest)) (conj :manifest/not-a-map)
      (not= schema (:schema manifest)) (conj :manifest/unsupported-schema)
      (not (allowed-types (:type manifest))) (conj :manifest/unapproved-type)
      (not (string? (:subject manifest))) (conj :manifest/missing-subject)
      (or (empty? components) (> (count components) max-components)) (conj :manifest/component-count)
      (not (every? u/safe-name? names)) (conj :manifest/unsafe-component-name)
      (not= (count names) (count (set names))) (conj :manifest/duplicate-component)
      (not (every? #(and (u/root? (:digest %)) (integer? (:length %)) (<= 0 (:length %) max-object-bytes)
                         (allowed-media (:media %))) components))
      (conj :manifest/bad-component)
      (not (and (vector? dependencies) (every? u/root? dependencies)
                (= dependencies (vec (sort (distinct dependencies))))))
      (conj :manifest/bad-dependencies))))

;; ------------------------------------------------------------------- store

(defn open-store!
  "Open (creating if needed) a filesystem store rooted at dir."
  [dir]
  (doseq [d ["objects" "artifacts" "envelopes"]] (u/mkdirs! (u/path dir d)))
  {:dir (str (u/path dir))})

(defn- obj-path [store digest] (u/path (:dir store) "objects" (u/hex-of digest)))
(defn- man-path [store root] (u/path (:dir store) "artifacts" (str (u/hex-of root) ".edn")))
(defn- env-path [store root] (u/path (:dir store) "envelopes" (str (u/hex-of root) ".edn")))

(defn has-artifact? [store root] (and (u/root? root) (u/exists? (man-path store root))))

(defn read-object-bytes [store digest]
  (when (and (u/root? digest) (u/exists? (obj-path store digest)))
    (u/read-bytes (obj-path store digest))))

(defn read-manifest-bytes [store root]
  (when (has-artifact? store root) (u/read-bytes (man-path store root))))

(defn manifest-bytes [manifest] (u/utf8 (u/edn-str manifest)))

(defn read-manifest
  "Read and re-verify a stored manifest against its root."
  [store root]
  (when-let [b (read-manifest-bytes store root)]
    (let [m (u/read-edn (String. ^bytes b "UTF-8"))]
      (when (= root (artifact-root m)) m))))

(defn artifact-roots [store]
  (->> (file-seq (io/file (:dir store) "artifacts"))
       (filter #(.isFile ^java.io.File %))
       (map #(str "sha256:" (str/replace (.getName ^java.io.File %) #"\.edn$" "")))
       sort vec))

(defn put-object!
  "Verified, idempotent object write."
  [store ^bytes data digest]
  (when-not (= digest (u/digest data))
    (throw (ex-info "Object does not match its declared digest"
                    {:reason :object/digest-mismatch :declared digest :observed (u/digest data)})))
  (u/write-new! (obj-path store digest) data))

(defn publish!
  "Stage an artifact into the store. Verifies every declared identity, rejects
   unexpected or missing bodies, unsafe names, unapproved types and (when
   :require-dependencies? is set) absent dependencies. The manifest is exposed
   last and atomically, so a visible root always has its full content.
   Publishing identical content twice leaves one stored object."
  [store {:keys [root manifest bodies]} & [{:keys [require-dependencies?] :as opts}]]
  (let [problems (validate-manifest manifest opts)
        declared (set (map :name (:components manifest)))
        problems (cond-> problems
                   (not= root (artifact-root manifest)) (conj :artifact/root-mismatch)
                   (not= declared (set (keys bodies))) (conj :artifact/unexpected-or-missing-body)
                   (and require-dependencies? (not (every? #(has-artifact? store %) (:dependencies manifest))))
                   (conj :artifact/missing-dependency))
        problems (into problems
                       (for [{:keys [name digest length]} (:components manifest)
                             :let [b (get bodies name)]
                             :when (and b (or (not= digest (u/digest b)) (not= length (alength ^bytes b))))]
                         :artifact/component-mismatch))]
    (if (seq problems)
      {:status :rejected :root root :problems (vec (distinct problems))}
      (let [statuses (doall (for [{:keys [name digest]} (:components manifest)]
                       (put-object! store (get bodies name) digest)))
            m (u/write-new! (man-path store root) (manifest-bytes manifest))]
        {:status (if (and (= :exists m) (every? #{:exists} statuses)) :exists :created) :root root}))))

(defn load-artifact
  "Re-read an artifact from a store, verifying every identity."
  [store root]
  (when-let [m (read-manifest store root)]
    (let [bodies (into (sorted-map)
                       (for [{:keys [name digest]} (:components m)
                             :let [b (read-object-bytes store digest)]]
                         [name b]))]
      (when (and (every? some? (vals bodies))
                 (every? (fn [{:keys [name digest length]}]
                           (let [b (get bodies name)]
                             (and (= digest (u/digest b)) (= length (alength ^bytes b)))))
                         (:components m)))
        {:root root :manifest m :bodies bodies}))))

(defn remove-artifact!
  "Fault injection: remove an artifact's manifest and any component objects
   that no other stored manifest references."
  [store root]
  (when-let [m (read-manifest store root)]
    (Files/deleteIfExists (man-path store root))
    (let [still (set (for [r (artifact-roots store) :let [m2 (read-manifest store r)] c (:components m2)] (:digest c)))]
      (doseq [{:keys [digest]} (:components m)
              :when (not (still digest))]
        (Files/deleteIfExists (obj-path store digest))))
    true))

(defn corrupt-object!
  "Fault injection: overwrite one component object with different bytes."
  [store digest ^bytes data]
  (Files/write (obj-path store digest) data (make-array java.nio.file.OpenOption 0))
  true)

(defn remove-envelope! [store root] (Files/deleteIfExists (env-path store root)))

;; ---------------------------------------------------- admission (fixture)

(defn keypair-from-seed
  "Deterministic Ed25519 key pair for teaching fixtures only."
  ^KeyPair [^String seed]
  (let [sr (SecureRandom/getInstance "SHA1PRNG")]
    (.setSeed sr (u/utf8 (str "prf-learning-key:" seed)))
    (doto (KeyPairGenerator/getInstance "Ed25519")
      (.initialize (NamedParameterSpec. "Ed25519") sr))
    (let [g (KeyPairGenerator/getInstance "Ed25519")]
      (.initialize g (NamedParameterSpec. "Ed25519") sr)
      (.generateKeyPair g))))

(defn public-key-b64 [^KeyPair kp]
  (.encodeToString (Base64/getEncoder) (.getEncoded (.getPublic kp))))

(defn- signing-input [root signer] (u/utf8 (str "prf-learning-envelope.v1:" signer ":" root)))

(defn sign-envelope
  "Detached envelope stored beside, never inside, the artifact."
  [root signer ^KeyPair kp disclosure]
  (let [sig (doto (Signature/getInstance "Ed25519") (.initSign (.getPrivate kp)) (.update (signing-input root signer)))]
    {:schema "prf-learning-envelope.v1" :root root :signer signer
     :signature (.encodeToString (Base64/getEncoder) (.sign sig))
     ;; Plain Ed25519 over the root string, hex encoded, so the upstream signing
     ;; verifier can check it independently (see v2.integration).
     :root-signature-hex (let [s2 (doto (Signature/getInstance "Ed25519") (.initSign (.getPrivate kp)) (.update (u/utf8 root)))]
                           (apply str (map #(format "%02x" (bit-and % 0xff)) (.sign s2))))
     :disclosure disclosure}))

(defn store-envelope! [store envelope]
  (u/write-new! (env-path store (:root envelope)) (u/utf8 (u/edn-str envelope))))

(defn read-envelope [store root]
  (when (u/exists? (env-path store root))
    (u/read-edn (slurp (str (env-path store root))))))

(defn- verify-signature? [{:keys [root signer signature]} pub-b64]
  (try
    (let [pub (.generatePublic (KeyFactory/getInstance "Ed25519")
                               (X509EncodedKeySpec. (.decode (Base64/getDecoder) ^String pub-b64)))
          s (doto (Signature/getInstance "Ed25519") (.initVerify pub) (.update (signing-input root signer)))]
      (.verify s (.decode (Base64/getDecoder) ^String signature)))
    (catch Exception _ false)))

(defn admit
  "Admission is separate from byte integrity. Matching bytes alone never admit.
   `trusted-signers` maps signer id to public key; `required-signer` names who
   must have signed. FIXTURE-ONLY: no upstream admission evidence is consulted."
  [store root {:keys [trusted-signers required-signer require-disclosure?]
               :or {require-disclosure? true}}]
  (let [env (read-envelope store root)
        reasons (cond-> []
                  (nil? env) (conj :admission/missing-envelope)
                  (and env (not= root (:root env))) (conj :admission/envelope-root-mismatch)
                  (and env require-disclosure? (not (get-in env [:disclosure :approved?])))
                  (conj :admission/missing-disclosure)
                  (and env required-signer (not= required-signer (:signer env)))
                  (conj :admission/wrong-signer)
                  (and env (not (when-let [k (get trusted-signers (:signer env))]
                                  (verify-signature? env k))))
                  (conj :admission/signature-invalid-or-untrusted))]
    {:admitted? (empty? reasons) :reasons reasons :root root :fixture-only? true}))
