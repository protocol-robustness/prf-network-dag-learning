(ns prf.network.dag.v2.bundle
  "Portable evidence bundles. A bundle is a directory with a versioned manifest
   binding every file by digest and length. The bundle root is handed off
   separately; verification fails closed against it.

   Bundles hold no credentials or private keys."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [prf.network.dag.v2.util :as u]))

(def schema "prf-learning-bundle.v1")
(def esap-schema "esap-bundle.v1")
(def supported-schemas #{schema esap-schema "ow-bundle.v1"})
(def manifest-file "manifest.edn")

(defn- safe-path? [p]
  (and (string? p) (not (str/starts-with? p "/")) (not (str/includes? p ".."))
       (not (str/includes? p "\\")) (not= p manifest-file)
       (every? #(re-matches #"[A-Za-z0-9][A-Za-z0-9._-]*" %) (str/split p #"/"))))

(defn- bundle-root [manifest] (u/domain-root (:schema manifest) (dissoc manifest :bundle/root)))

(defn write-bundle!
  "Write a new bundle directory. Refuses to overwrite. `files` maps relative
   paths to strings or bytes. `:schema-name` defaults to the prf learning bundle.
   Returns {:root r :out dir}."
  [out {:keys [files stage predecessor provenance schema-name]}]
  (u/refuse-existing-out! out)
  (doseq [p (keys files)]
    (when-not (safe-path? p) (throw (ex-info "Unsafe bundle path" {:reason :bundle/unsafe-path :path p}))))
  (let [entries (vec (for [[p c] (sort-by key files)
                           :let [b (u/->bytes c)]]
                       {:path p :digest (u/digest b) :length (alength ^bytes b)}))
        manifest (cond-> {:schema (or schema-name schema) :stage stage :files entries :provenance provenance}
                   predecessor (assoc :predecessor predecessor))
        manifest (assoc manifest :bundle/root (bundle-root manifest))]
    (u/mkdirs! out)
    (doseq [[p c] files] (u/write-new! (u/path out p) (u/->bytes c)))
    (u/write-new! (u/path out manifest-file) (u/utf8 (u/edn-str manifest)))
    {:root (:bundle/root manifest) :out (str (u/path out))}))

(defn read-bundle
  "Verify a bundle directory against its own manifest and, when given, a
   separately trusted root. Returns {:valid? :errors :manifest :read}."
  [dir & [{:keys [expect-root]}]]
  (let [mf (u/path dir manifest-file)]
    (if-not (u/exists? mf)
      {:valid? false :errors [:bundle/missing-manifest]}
      (let [manifest (try (u/read-edn (slurp (str mf))) (catch Exception _ nil))
            listed (set (map :path (:files manifest)))
            actual (set (remove #{manifest-file} (u/list-files dir)))
            errors (cond-> []
                     (nil? manifest) (conj :bundle/unreadable-manifest)
                     (and manifest (not (supported-schemas (:schema manifest)))) (conj :bundle/unsupported-schema)
                     (and manifest (not= (:bundle/root manifest) (bundle-root manifest))) (conj :bundle/root-mismatch)
                     (and expect-root manifest (not= expect-root (:bundle/root manifest))) (conj :bundle/untrusted-root)
                     (and manifest (not= listed actual)) (conj :bundle/file-set-mismatch))
            file-errors (when manifest
                          (for [{:keys [path digest length]} (:files manifest)
                                :when (safe-path? path)
                                :let [p (u/path dir path)]
                                :when (or (not (u/exists? p))
                                          (let [b (u/read-bytes p)]
                                            (or (not= digest (u/digest b)) (not= length (alength ^bytes b)))))]
                            {:error :bundle/file-mismatch :path path}))
            errors (into errors (map :error file-errors))]
        {:valid? (empty? errors) :errors (vec (distinct errors)) :bad-files (mapv :path file-errors)
         :manifest manifest :dir (str (u/path dir))
         :read (fn [p] (when (contains? listed p) (u/read-bytes (u/path dir p))))
         :read-edn (fn [p] (when (contains? listed p)
                                     (u/read-edn (String. ^bytes (u/read-bytes (u/path dir p)) "UTF-8"))))
         :paths (vec (sort listed))}))))

(defn carry-forward
  "Files of a verified prior bundle, byte for byte, for a successor bundle."
  [{:keys [paths read]}]
  (into (sorted-map) (map (fn [p] [p (read p)]) paths)))

(defn store-files
  "Bundle files for a store directory, under a prefix (export/ or backup/)."
  [store-dir prefix]
  (into (sorted-map)
        (for [p (u/list-files store-dir)] [(str prefix "/" p) (u/read-bytes (u/path store-dir p))])))
