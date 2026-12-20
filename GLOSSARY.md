# Glossary

Domain terms only. How the code implements them is in the KDoc and the ADRs.

**Site**: one fab that runs the system, identified by a site id (here A, B, C). Data, never a reason
for shared logic to behave differently.
_Avoid_: fab id, plant, tenant

**Line**: the production line a planning run is for. Chosen by whoever starts the run.
_Avoid_: area, bay

**Order**: a production order at one site, with a status, a priority, a due date, a creation date
and a quantity.
_Avoid_: job, lot, work order

**Order status**: where an order is in its life: RELEASED, WIP, REWORK, CLOSED.
_Avoid_: state

**Deleted order**: an order marked deleted. Never planned, at any site.
_Avoid_: cancelled order, soft-deleted row

**Due date**: when the order must be finished, in business time.
_Avoid_: deadline, target date

**Due window**: how many days ahead of now a site looks for orders to plan.
_Avoid_: horizon, lookahead

**Priority**: 0 (lowest) to 10 (highest).
_Avoid_: urgency, rank

**Rush order**: an order at or above a site's rush priority; sequenced before all others at sites
that use rush bands.
_Avoid_: hot lot, expedite

**Qualified tool**: a tool approved to run a product on a line. Only active qualifications count.
_Avoid_: recipe, capable tool

**Planning run**: select the candidate orders of one line, put them in sequence, allocate capacity.
The same three steps at every site.
_Avoid_: dispatch, scheduling run

**Candidate order**: an order the site's selection lets into a planning run.
_Avoid_: eligible order, picked order

**Sequence**: the order in which candidate orders are offered capacity.
_Avoid_: priority order, sort

**Capacity**: the quantity a planning run may allocate.
_Avoid_: load, slots

**Allocation**: giving capacity to whole orders in sequence while it lasts; an order that does not
fit is skipped and later ones may still fit.
_Avoid_: assignment, booking

**Unit of work**: one request or one job iteration for one site. Everything in it sees the same
site and the same now.
_Avoid_: transaction, session

**Business time**: wall-clock time in the zone the site's dates are stored in.
_Avoid_: server time, UTC time

**Variant**: a named piece of behavior a site can select, named by what it does, never by a site.
_Avoid_: plugin, site rule, customization

**Order filter**: a variant that decides which orders a site selects, for example "due within N days".
_Avoid_: condition, criterion, where clause

**Policy**: a variant that makes one decision inside a step, for example "earliest due date first".
_Avoid_: strategy, rule engine

**Variation point**: a decision inside a step that sites make differently (here: the sequence rule).
_Avoid_: hook, extension point

**Site profile**: the reviewed config listing which variants each site uses, with which parameters.
_Avoid_: site config file, settings

**Layer**: `default` (every site) or one site's own entries, which override the default.
_Avoid_: level, scope

**Effective profile**: what one site ends up with after layering, with the layer each value came from.
_Avoid_: resolved config, merged config

**Shadow comparison**: running a site's old selection and the new one on the same data and
explaining every order that differs.
_Avoid_: parallel run, diff test

**Migration change**: a difference the refactor makes on purpose (a bug fixed for all sites,
duplicates removed, one now per unit of work), proved order by order in the shadow comparison.
_Avoid_: expected difference, allowed difference, known diff
