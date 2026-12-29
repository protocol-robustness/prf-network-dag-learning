# ESAP follow-ups

Items here are not conditions of the ESAP v1 draft pull request, and none of them
changes the scope of `esap-app/1.0.0`.

## Strategic provider incentive analysis (PROPOSED)

Status: proposed, separate from ESAP v1, and not a merge condition.

The behaviour table in `esap.clj` (`provider-behaviours`) records only what the
evidence can and cannot distinguish. It is not a payoff model and makes no
incentive-compatibility claim. A separate analysis would ask what a rational
provider gains or loses under each policy. Proposed scope:

- silence, and whether it is cheaper than service under each policy;
- a cheaper successor, and whether attribution after an admitted ruling deters it;
- delay until expiry, given that late responses are excluded by rule;
- mirroring on demand to recognised probes;
- a shared backend across control groups, which the evidence cannot see;
- observer outage, and whether the provider can exploit it;
- a payoff model over fee, collateral, repair allocation and replacement cost;
- repair allocation between the repair reserve and the provider;
- observation frequency, and what it buys against cost.

Any such analysis should compare P0, P1 and P2 under the same observed facts,
as EI-14 requires, and it should record the results rather than assume them.
