(ns prf.network.dag.v2.util
  "Small shared helpers for the V2 teaching fixture: digests, domain-separated
   roots, strict EDN and refuse-to-overwrite filesystem writes."
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str])
  (:import [java.nio.charset StandardCharsets]
           [java.nio.file Files FileAlreadyExistsException Path StandardCopyOption]
           [java.nio.file.attribute FileAttribute]
           [java.security MessageDigest]))

(defn sha256-hex ^String [^bytes data]
  (let [md (MessageDigest/getInstance "SHA-256")]
    (apply str (map #(format "%02x" (bit-and % 0xff)) (.digest md data)))))

(defn digest
  "Declared digest over exact bytes."
  [^bytes data]
  (str "sha256:" (sha256-hex data)))

(defn utf8 ^bytes [^String s] (.getBytes s StandardCharsets/UTF_8))

(defn ->bytes ^bytes [x]
  (cond (bytes? x) x
        (string? x) (utf8 x)
        :else (throw (ex-info "Unsupported body type" {:type (type x)}))))

(defn canonical-safe
  "Normalise a value so PRF canonical hashing accepts it (sets become sorted
   vectors). Keywords, strings and integers are preserved."
  [value]
  (cond
    (map? value) (into (empty value) (map (fn [[k v]] [k (canonical-safe v)]) value))
    (set? value) (->> value (map canonical-safe) (sort-by pr-str) vec)
    (sequential? value) (mapv canonical-safe value)
    (ratio? value) (str value)
    :else value))

(defn domain-root
  "Domain-separated root of structured data using the PRF canonical hash."
  [domain value]
  ;; Resolved lazily so read-only server processes need not load the framework.
  (str "sha256:" ((requiring-resolve 'resolver-sim.hash.canonical/domain-hash)
                  domain (canonical-safe value))))

(def root-pattern #"^sha256:[0-9a-f]{64}$")

(defn root? [x] (and (string? x) (boolean (re-matches root-pattern x))))

(defn hex-of [root] (subs root (count "sha256:")))

(defn- stable [value]
  (let [cmp #(compare (pr-str %1) (pr-str %2))]
    (cond
      (map? value) (into (sorted-map-by cmp) (map (fn [[k v]] [k (stable v)]) value))
      (set? value) (into (sorted-set-by cmp) (map stable value))
      (vector? value) (mapv stable value)
      (sequential? value) (map stable value)
      :else value)))

(defn edn-str
  "Deterministic EDN text: map keys and set members in a fixed order."
  [value]
  (binding [*print-namespace-maps* false *print-length* nil *print-level* nil]
    (str (pr-str (stable value)) "\n")))

(defn read-edn
  "Strict EDN: no custom tagged readers, no reader evaluation."
  [^String text]
  (edn/read-string {:readers {}
                    :default (fn [tag _] (throw (ex-info "Tagged literal refused" {:tag tag})))}
                   text))

(defn safe-name?
  "A component name is a single plain file name."
  [name]
  (and (string? name)
       (boolean (re-matches #"[A-Za-z0-9][A-Za-z0-9._-]{0,63}" name))
       (not (str/includes? name ".."))))

(defn path ^Path [& parts]
  (.normalize (.toAbsolutePath (.toPath (apply io/file (map str parts))))))

(defn mkdirs! [p]
  (Files/createDirectories (path p) (make-array FileAttribute 0))
  (path p))

(defn exists? [p] (Files/exists (path p) (make-array java.nio.file.LinkOption 0)))

(defn read-bytes ^bytes [p] (Files/readAllBytes (path p)))

(defn write-new!
  "Write bytes to a new file through a temp file; never replace an existing file.
   Returns :created, or :exists when identical bytes are already present.
   Throws on a different occupant."
  [p ^bytes data]
  (let [target (path p)
        parent (.getParent target)]
    (mkdirs! parent)
    (if (exists? target)
      (if (java.util.Arrays/equals (read-bytes target) data)
        :exists
        (throw (ex-info "Occupied by different bytes" {:reason :occupied-mismatch :path (str target)})))
      (let [tmp (Files/createTempFile parent ".tmp-" ".part" (make-array FileAttribute 0))]
        (try
          (Files/write tmp data (make-array java.nio.file.OpenOption 0))
          (try
            (Files/move tmp target (into-array java.nio.file.CopyOption [StandardCopyOption/ATOMIC_MOVE]))
            :created
            (catch FileAlreadyExistsException _
              (Files/deleteIfExists tmp)
              (if (java.util.Arrays/equals (read-bytes target) data)
                :exists
                (throw (ex-info "Occupied by different bytes" {:reason :occupied-mismatch :path (str target)})))))
          (finally (Files/deleteIfExists tmp)))))))

(defn delete-tree! [p]
  (when (exists? p)
    (doseq [f (reverse (file-seq (io/file (str (path p)))))]
      (.delete ^java.io.File f))))

(defn list-files
  "Relative file paths (strings, forward slashes) under dir, sorted."
  [dir]
  (let [root (path dir)]
    (->> (file-seq (io/file (str root)))
         (filter #(.isFile ^java.io.File %))
         (map #(str (.relativize root (path %))))
         sort
         vec)))

(defn temp-dir ^Path [prefix]
  (Files/createTempDirectory prefix (make-array FileAttribute 0)))

(defn refuse-existing-out!
  "Output directories are always new."
  [out]
  (when (exists? out)
    (throw (ex-info "Output directory already exists; refusing to overwrite"
                    {:reason :out/exists :out (str out)}))))
