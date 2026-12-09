# Entity vs Value Object

Run: `java Demo.java`

What to look for: `BrokenCustomer` hashes a mutable field, so the `HashSet` loses it after an
email change. `Customer` hashes only its id. `Money` is a record, so equality is by value, after
the scale is normalized.

Limits: no JPA here. With database-generated ids, an id-only `hashCode()` changes at persist time;
assign the id in the constructor or return a constant hash.
