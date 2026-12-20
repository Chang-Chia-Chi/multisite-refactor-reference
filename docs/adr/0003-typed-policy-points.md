# 0003 Policy points are typed objects, not KClass lookups

## Context

The spec looks a policy up by interface class (`resolver.policy(site, PriorityRule::class)`) and
asks for startup checks that the point name and the policy type map one to one.

## Decision

A policy interface declares its point as its companion object:
`companion object : PolicyPoint<SequenceRule>("sequence-rule", SequenceRule::class)`.
`PolicyFactory<P, T>` exposes `val point: PolicyPoint<T>`; callers write
`resolver.policy(site, SequenceRule)`. The point name is written once. Startup still rejects two
points sharing a name and one type with two points.

## Consequences

- Deviation from CORE 7 and CORE 9 (KClass lookup). The compiler, not a test, stops a factory from
  naming a point of another type.
- A new point is one interface with a companion object, a core default factory, a line in the
  profile's `default` layer and a contract class (PolicyContractIT fails until all exist).

## Reverse when

Never needed for correctness; reverse only to match a codebase that already uses KClass lookups.
