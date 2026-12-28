(ns prf.network.dag.v2.transport
  "Read-only retrieval: filesystem and loopback-HTTP providers, a fetch that
   verifies in quarantine before promotion, and recursive closure retrieval.

   Routes: GET /artifacts/{root} (manifest) and GET /objects/{digest} (bytes).
   No write API, no peer discovery, no redirects, no custom EDN readers."
  (:require [clojure.string :as str]
            [prf.network.dag.v2.artifact :as a]
            [prf.network.dag.v2.util :as u])
  (:import [com.sun.net.httpserver HttpExchange HttpHandler HttpServer]
           [java.io ByteArrayOutputStream InputStream]
           [java.net InetSocketAddress URI ConnectException]
           [java.net.http HttpClient HttpClient$Redirect HttpRequest HttpResponse$BodyHandlers
            HttpTimeoutException]
           [java.time Duration]
           [java.util.concurrent Executors]))

;; ------------------------------------------------------------------ server

(defn- respond! [^HttpExchange ex status ^bytes body content-type]
  (.set (.getResponseHeaders ex) "Content-Type" content-type)
  (.set (.getResponseHeaders ex) "Cache-Control" "no-store")
  (.sendResponseHeaders ex status (if (zero? (alength body)) -1 (alength body)))
  (when (pos? (alength body))
    (with-open [out (.getResponseBody ex)] (.write out body))))

(defn- error! [ex status kw]
  (respond! ex status (u/utf8 (u/edn-str {:error kw})) "application/edn"))

(defn start-server!
  "Serve one store read-only on loopback. `faults` is an atom holding
   {:denied #{digest-or-root} :delay-ms n} for scripted faults. Every request is
   appended to the returned :request-log atom (path and probe headers)."
  [store & [{:keys [port faults] :or {port 0}}]]
  (let [faults (or faults (atom {}))
        log (atom [])
        server (HttpServer/create (InetSocketAddress. "127.0.0.1" (int port)) 0)
        executor (Executors/newFixedThreadPool 4)
        handler (reify HttpHandler
                  (handle [_ ex]
                    (try
                      (let [path (.getPath (.getRequestURI ex))
                            hdr #(.getFirst (.getRequestHeaders ex) %)
                            [_ kind id] (re-matches #"/(artifacts|objects)/(sha256:[0-9a-f]{64})" path)]
                        (swap! log conj {:method (.getRequestMethod ex) :path path
                                         :probe (hdr "X-Prf-Probe") :nonce (hdr "X-Prf-Nonce")})
                        (when-let [d (:delay-ms @faults)] (Thread/sleep (long d)))
                        (cond
                          (not= "GET" (.getRequestMethod ex)) (error! ex 405 :http/method-not-allowed)
                          (nil? kind) (error! ex 404 :http/unknown-route)
                          (contains? (:denied @faults #{}) id) (error! ex 403 :http/denied)
                          (= kind "artifacts")
                          (if-let [b (a/read-manifest-bytes store id)]
                            (respond! ex 200 b "application/edn")
                            (error! ex 404 :http/absent))
                          :else
                          (if-let [b (a/read-object-bytes store id)]
                            (respond! ex 200 b "application/octet-stream")
                            (error! ex 404 :http/absent))))
                      (catch Throwable _ (try (error! ex 500 :http/internal) (catch Throwable _))))))]
    (.createContext server "/" handler)
    (.setExecutor server executor)
    (.start server)
    (let [p (.getPort (.getAddress server))]
      {:port p :base (str "http://127.0.0.1:" p) :faults faults :request-log log
       :stop! (fn [] (.stop server 0) (.shutdownNow executor) :stopped)})))

;; ---------------------------------------------------------------- providers

(defn fs-provider [id store] {:id id :kind :fs :store store})
(defn http-provider [id base & [opts]] (merge {:id id :kind :http :base base} opts))

(def ^:private client
  (delay (-> (HttpClient/newBuilder)
             (.followRedirects HttpClient$Redirect/NEVER)
             (.connectTimeout (Duration/ofSeconds 2))
             .build)))

(defn- read-bounded [^InputStream in max-bytes]
  (let [out (ByteArrayOutputStream.) buf (byte-array 8192)]
    (loop [total 0]
      (let [n (.read in buf)]
        (cond (neg? n) {:bytes (.toByteArray out)}
              (> (+ total n) max-bytes) {:oversized true}
              :else (do (.write out buf 0 n) (recur (+ total n))))))))

(defn- http-get [provider path {:keys [max-bytes timeout-ms probe nonce]}]
  (try
    (let [req (cond-> (-> (HttpRequest/newBuilder (URI/create (str (:base provider) path)))
                          (.timeout (Duration/ofMillis (or timeout-ms 3000))) .GET)
                probe (.header "X-Prf-Probe" probe)
                nonce (.header "X-Prf-Nonce" nonce))
          resp (.send ^HttpClient @client (.build req) (HttpResponse$BodyHandlers/ofInputStream))
          status (.statusCode resp)]
      (with-open [in ^InputStream (.body resp)]
        (case (int status)
          200 (let [r (read-bounded in max-bytes)]
                (if (:oversized r) {:outcome :oversized} {:outcome :ok :bytes (:bytes r)}))
          404 {:outcome :absent}
          403 {:outcome :denied}
          {:outcome (if (<= 300 status 399) :redirect-refused :malformed) :status status})))
    (catch HttpTimeoutException _ {:outcome :timeout})
    (catch ConnectException _ {:outcome :unreachable})
    (catch java.io.IOException _ {:outcome :unreachable})))

(defn- fs-get [provider kind id max-bytes]
  (let [store (:store provider)
        b (if (= kind :manifest) (a/read-manifest-bytes store id) (a/read-object-bytes store id))]
    (cond (nil? b) {:outcome :absent}
          (> (alength ^bytes b) max-bytes) {:outcome :oversized}
          :else {:outcome :ok :bytes b})))

(defn get-manifest [provider root opts]
  (if (u/root? root)
    (case (:kind provider)
      :fs (fs-get provider :manifest root (:max-bytes opts))
      :http (http-get provider (str "/artifacts/" root) opts))
    {:outcome :malformed :detail :bad-root}))

(defn get-object [provider digest opts]
  (if (u/root? digest)
    (case (:kind provider)
      :fs (fs-get provider :object digest (:max-bytes opts))
      :http (http-get provider (str "/objects/" digest) opts))
    {:outcome :malformed :detail :bad-digest}))

;; ------------------------------------------------------------------- fetch

(defn fetch-artifact!
  "Fetch one artifact from one provider into the reader store.

   The expected root comes from the caller (index or separately verified
   export), never from the provider. Bytes are verified in a quarantine
   directory and promoted only if every identity and length matches. Returns a
   receipt map with a distinct :outcome (:ok :absent :denied :timeout
   :unreachable :malformed :mismatch :oversized :redirect-refused)."
  [reader provider expected-root & [{:keys [max-object-bytes retain-rejected? probe nonce timeout-ms]
                                     :or {max-object-bytes a/default-max-object-bytes}}]]
  (let [opts {:max-bytes max-object-bytes :probe probe :nonce nonce :timeout-ms timeout-ms}
        receipt (fn [outcome & [detail]]
                  (cond-> {:root expected-root :provider (:id provider) :outcome outcome}
                    detail (assoc :detail detail)))
        m (get-manifest provider expected-root opts)]
    (if-not (= :ok (:outcome m))
      (receipt (:outcome m) (:detail m))
      (let [parsed (try (u/read-edn (String. ^bytes (:bytes m) "UTF-8")) (catch Exception _ nil))]
        (cond
          (not (map? parsed)) (receipt :malformed :manifest-unreadable)
          (not= expected-root (a/artifact-root parsed)) (receipt :mismatch :manifest-root)
          (seq (a/validate-manifest parsed {:max-object-bytes max-object-bytes}))
          (receipt :malformed (first (a/validate-manifest parsed {:max-object-bytes max-object-bytes})))
          :else
          (let [qdir (u/temp-dir "prf-quarantine-")
                fetched (reduce
                         (fn [acc {:keys [name digest length]}]
                           (let [o (get-object provider digest opts)]
                             (cond
                               (not= :ok (:outcome o)) (reduced {:failed (:outcome o) :component name})
                               (not= length (alength ^bytes (:bytes o))) (reduced {:failed :mismatch :component name :detail :length})
                               (not= digest (u/digest (:bytes o))) (reduced {:failed :mismatch :component name :detail :digest})
                               :else (do (u/write-new! (u/path qdir name) (:bytes o))
                                         (assoc-in acc [:bodies name] (:bytes o))))))
                         {:bodies {}} (:components parsed))]
            (try
              (if (:failed fetched)
                (do (when retain-rejected?
                      (u/mkdirs! (u/path (:dir reader) "rejected"))
                      (let [dest (u/path (:dir reader) "rejected" (u/hex-of expected-root))]
                        (when-not (u/exists? dest)
                          (java.nio.file.Files/move (u/path qdir) dest (make-array java.nio.file.CopyOption 0)))))
                    (receipt (:failed fetched) {:component (:component fetched) :detail (:detail fetched)}))
                (let [pub (a/publish! reader {:root expected-root :manifest parsed :bodies (:bodies fetched)})]
                  (if (= :rejected (:status pub))
                    (receipt :mismatch (:problems pub))
                    (assoc (receipt :ok) :promoted (:status pub)
                           :verified-length (reduce + (map :length (:components parsed)))))))
              (finally (u/delete-tree! qdir)))))))))

(defn fetch-closure!
  "Recursively fetch an artifact and its declared dependencies, trying
   providers in order for each root. Each root gets one entry in :results with
   the receipts of every attempt, so a fallback retrieval is visible and cannot
   be attributed to the provider that failed. Cycles and depth overruns are
   refused."
  [reader providers root & [{:keys [max-depth max-nodes expected-closure] :or {max-depth 16 max-nodes 64} :as opts}]]
  (let [results (atom (sorted-map)) path (atom [])]
    (letfn [(visit [r depth]
              (cond
                (contains? @results r) nil
                (some #{r} @path) (swap! results assoc r {:root r :status :cycle})
                (> depth max-depth) (swap! results assoc r {:root r :status :depth-exceeded})
                (> (count @results) max-nodes) (swap! results assoc r {:root r :status :node-limit})
                (and expected-closure (not (contains? (set expected-closure) r)))
                (swap! results assoc r {:root r :status :undeclared-external})
                :else
                (let [attempts (loop [ps providers acc []]
                                 (if (empty? ps) acc
                                     (let [rc (fetch-artifact! reader (first ps) r opts)
                                           acc (conj acc rc)]
                                       (if (= :ok (:outcome rc)) acc (recur (rest ps) acc)))))
                      ok (last (filter #(= :ok (:outcome %)) attempts))]
                  (swap! results assoc r
                         {:root r :attempts attempts
                          :status (if ok :verified (if (some #(= :denied (:outcome %)) attempts) :denied
                                                       (if (every? #(= :absent (:outcome %)) attempts) :absent :failed)))
                          :served-by (:provider ok)})
                  (when ok
                    (swap! path conj r)
                    (doseq [d (:dependencies (a/read-manifest reader r))] (visit d (inc depth)))
                    (swap! path pop)))))]
      (visit root 0))
    {:root root :results @results}))

;; ------------------------------------------------------ provider lifecycle

(defn- start-process-server! [store]
  (let [java (str (System/getProperty "java.home") "/bin/java")
        cp (System/getProperty "java.class.path")
        pb (ProcessBuilder. ^java.util.List [java "-cp" cp "clojure.main" "-m" "prf.network.dag.v2.server-process" (:dir store)])
        _ (.redirectError pb java.lang.ProcessBuilder$Redirect/DISCARD)
        proc (.start pb)
        rdr (java.io.BufferedReader. (java.io.InputStreamReader. (.getInputStream proc)))
        line (.readLine rdr)
        ready (when line (u/read-edn line))]
    (when-not (:ready ready)
      (.destroyForcibly proc)
      (throw (ex-info "Server process failed to start" {:reason :process/not-ready})))
    {:port (:port ready) :base (str "http://127.0.0.1:" (:port ready)) :process proc :pid (.pid proc)
     :stop! (fn [] (.destroy proc) (.waitFor proc) :stopped)}))

(defn start-provider!
  "Start a provider serving `store`. mode is :in-process (default) or
   :process (a separate JVM with no shared memory with the caller). Returns the
   provider map plus :stop!, :mode and :pid when separate."
  [id store & [{:keys [mode faults] :or {mode :in-process}}]]
  (let [srv (if (= mode :process) (start-process-server! store) (start-server! store {:faults faults}))]
    (merge (http-provider id (:base srv))
           (select-keys srv [:port :stop! :faults :request-log :pid])
           {:mode mode :store store})))
