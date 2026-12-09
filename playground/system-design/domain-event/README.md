# Domain Event demo

Companion for Lesson 5.3.

Run: `java Demo.java`

What to look for:

1. A direct call to loyalty stops the payment when loyalty is down.
2. With an event in an outbox, payment commits anyway and the event waits.
3. Delivering the same event twice does not add points twice.

No Spring, no real database: `Database.commit` stands in for one transaction.
