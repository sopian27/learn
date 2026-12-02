# order-service

REST API for customers of an online shop.

| Method | Path | Purpose |
|---|---|---|
| GET | /orders | List my orders |
| GET | /orders/{id} | View one of my orders |
| POST | /orders | Place an order |
| POST | /orders/{id}/cancel | Cancel one of my orders |

Callers authenticate with HTTP Basic. A customer may only see and change their own orders.
Orders contain a shipping address and a phone number.
