;; # Anatomy of an Over-Withdrawal
;; **PRF Examinable Examples · OW-01 · 1.0.0**
;;
;; Can the arithmetic be correct while the facility pays too much?
;; Follow one recorded teaching case through four cutoffs. Each number is in
;; simulated credits. The payout facility is separate from the funding record.
;; It advances cash and cannot reverse those transfers in the primary branch.
(ns anatomy-of-an-over-withdrawal
  (:require [prf.network.dag.v2.over-withdrawal :as ow]))

;; ## 1 · Establish the evidence
;; Run from the repository root. The case is a fixed, digest-pinned EDN input.
;; A gap suppresses the case results. The pin authenticates no person or event.
(def study (ow/examine))
(def c (:case study))
(def result (:result study))
(if result {:case (:case c) :sha256 ow/external-pin :unit (:unit c)} study)

;; ## 2 · Follow the original reasoning
;; At T1 one observation supports a whole-unit plan. The rule requires
;; proportional shares and enough recognised funding for all commitments.
;; The reviewer objects to relying on a funding observation across domains.
;; The original rule allows activation despite that risk. A later correction
;; was not available at this cutoff.
(when c (select-keys c [:beneficiaries :requests :approval :objection]))
(:d1 result)

;; ## 3 · Follow the money
;; T2 records three concurrent payments with distinct receipt IDs.
;; T3 introduces a correction effective for T1. Compare effective and known
;; ticks. Replaying T1 must never select the later observation.
(when c (select-keys c [:funding :payouts]))
;; Read metrics left to right as aggregate excess, sum of individual excesses,
;; and shortfall including open promises. They overlap. Never add them.
(:timeline result)

;; ## 4 · Stop execution after each payment
;; Counterfactuals below hold revised funding constant. Every row preserves
;; unpaid original promises. Compare Alice alone with Alice plus Bob.
;; A zero aggregate excess may hide a beneficiary already above her new share.
(:branches result)
;; Try another payment order by editing this vector and re-evaluating the cell.
(def hypothetical [:pc :pb])
(when c (ow/exposure c (-> c :funding last :amount) hypothetical))

;; ## 5 · Change what survives
;; In a separate rollback branch both payments and the original approval are
;; void. If only payments reverse and promises survive, use the first prefix
;; above. A rollback of funding alone says nothing about payment survival.
(:reversal result)

;; ## 6 · Reach a conclusion without its objection?
;; At T3 the teaching archive loses the original objection. The local case
;; retains the text so we can simulate the missing remote path. A complete
;; local replay does not imply that another reader can fetch it.
(when c (into {} (for [p [:allocation :reasoning :decision]] [p (ow/reach c p 3)])))

;; ## 7 · Who is responsible for the missing original?
;; The subscriber sees two contractors. Follow paths to the final store.
;; One shared backend fails the two-store requirement even before the outage.
;; The primary remains responsible. T4 models a verified replacement and
;; restoration. These are fixture assumptions, not measured independence.
(:subscription c)
(when c (mapv #(ow/archive c %) [1 3 4]))

;; ## 8 · Inspect the economics separately
;; Optional ESAP evidence comes from a different, independently verified run.
;; Its fee and principal flows never count as withdrawal funding. A gap here
;; must remain visible even if the withdrawal example passes.
(ow/esap-context (System/getenv "PRF_ESAP_BUNDLE") (System/getenv "PRF_ESAP_ROOT"))

;; ## 9 · Reassess without rewriting history
;; The correction alone is enough to reject fresh reliance on the original
;; plan. The reasoning audit remains incomplete until recovery. Restoring
;; dissent does not move money, cancel claims or repair the funding shortfall.
(select-keys result [:d1 :d2])
;; Exercise: compare T1 with T4, then remove the objection from the set of
;; reachable dependencies again. Which verdict changes? Full examination of
;; the original decision changes. Funding sufficiency does not.
