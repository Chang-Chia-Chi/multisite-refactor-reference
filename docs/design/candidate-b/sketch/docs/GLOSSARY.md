# GLOSSARY.md (draft for the repo root)

Domain terms only. How the code implements them is in the KDoc and ADRs, not here.

- **Site**: one fab that runs the system. Identified by a site id (here A, B, C). Data, never a reason
  for the core to behave differently.
- **Order**: a production order at one site, with a status, a due date, a priority and a quantity.
- **Order line**: one product line of an order; carries the product family.
- **Product family**: a group of products (MEM, LOGIC) a site may restrict planning to.
- **Area**: the part of the fab a planning run is for. Chosen by whoever starts the run.
- **Priority**: 1 (lowest) to 9 (highest); may be empty.
- **Hot order**: an order at or above a site's hot priority; planned before everything else.
- **Deleted order**: an order marked deleted. Never planned, at any site.
- **Planning run**: select the orders of one area, put them in priority order, give each whole order
  capacity while capacity lasts. The same three steps at every site.
- **Capacity**: the quantity a planning run may allocate.
- **Unit of work**: one request or one job iteration for one site. Everything in it sees the same site
  and the same "now".
- **Now**: the business time of a unit of work, in the zone the fab's dates are stored in.
- **Order filter**: a named condition that decides which orders a site selects, e.g. "due within N days".
- **Policy**: a named way of making one decision inside a step, e.g. "earliest due first".
- **Variation point**: a decision inside a step that sites make differently (here: priority rule).
- **Variant**: an order filter or a policy, named by what it does, never by a site.
- **Site profile**: the reviewed config listing which variants each site uses, with which parameters.
- **Layer**: `default` (every site) or one site's own entries, which override the default.
- **Capability**: a variant any site may use.
- **Island**: a variant only one site will ever use. Not used in this repo.
- **Shadow comparison**: running a site's old selection and the new one on the same data and
  comparing which orders each returns.
- **Migration change**: a difference the refactor makes on purpose (a bug fixed for all sites,
  duplicates removed, one "now" per unit of work), proved order by order in the shadow comparison.
