# Merchant cancellation contract

An authenticated owner or staff member can act on their shop’s order part. The API checks the session’s shop scope and the actor’s current membership. Refusing an incoming order still uses the separate `reject` route.

## Eligibility

| Current state | Merchant action | Effect |
| --- | --- | --- |
| Confirmed, verified-paid fast delivery with one shop part, before preparation, dispatch, custody, or settlement activity | `CANCEL` | Cancels the part and its parent order, restores any eligible referral credit, and records the payment follow-up for Operations. |
| Accepted work that is grouped, uses relay or pickup, has begun preparation, or already has a mission, consolidation, or settlement record | `REQUEST_REVIEW` | Queues an Operations case. Keeps confirmed payment, sibling parts, existing dispatch, and settlement records intact. Blocks new dispatch for the order and pickup or handoff for the reviewed part. |
| Still pending, refused, expired, already cancelled, handed off, delivered, or already in cancellation review | `NONE` | Exposes no new cancellation action. After custody transfers, use the existing Operations support flow. |

The API rechecks eligibility when it writes. A direct cancellation submitted after the order reaches a review-only condition returns a conflict. The caller can then show the review action with the updated state.

## HTTP contract

| Method and path | Request | Result |
| --- | --- | --- |
| `GET /api/merchant/sub-orders/{subOrderId}/cancellation` | `merchantId` query parameter | Current `action` and optional `reasonCode`. |
| `POST /api/merchant/sub-orders/{subOrderId}/cancellation` | JSON with `merchantId`, `action`, `reason`, and `idempotencyKey` | The persisted operation with its reference, `CANCELLED` or `REVIEW_REQUESTED` outcome, and payment snapshot. |
| `GET /api/merchant/sub-orders/{subOrderId}/cancellation/history` | `merchantId` and optional `idempotencyKey` query parameters | Merchant-scoped audit history, optionally filtered to the exact request key. |
| `GET /api/merchant/sub-orders/cancellation-operations` | `page` (default `0`) and `limit` (default `50`, maximum `100`) | Recent cancellation and review references for Operations. The list excludes merchant retry keys and private notes. |

Each order part accepts one cancellation or review operation. Generate a key for each confirmed submission and retain it with the original action and reason. If the response is lost, read the scoped history by key or repeat the exact submission. The API returns the recorded result for an exact retry by the same actor. Reusing the key for a different action, reason, actor, or order part produces a conflict. Refresh eligibility after a `409`. Authentication problems return `401`, and an authenticated caller outside the required role or shop receives `403`.

The audit history identifies the actor, reason, request key, timestamp, and outcome. The response records the payment state and whether a refund was executed as part of this operation. Customer history and notifications show the cancellation or review status without disclosing merchant audit details. A cancellation keeps the verified-payment record, persists `refundExecuted=false`, and queues payment follow-up. This flow has no integrated provider refund confirmation. Catalog availability flags are unaffected because checkout currently has no quantity-reservation ledger.

## Support and Operations

1. In Vendor, open **Account → Help and support** for help or contact. Use the order detail’s reference action to share the public order reference. Keep private customer, payment and pickup details out of the report.
2. In Sequo Admin, use **Orders → Merchant cancellations and reviews** to monitor incoming cases. For a seller report, an administrator or staff manager can paste the seller’s public merchant order reference into **Preparation escalations** to resolve the part and inspect the reason and actor. A support agent can read the queue and escalations by an authorized part ID and escalates public-reference lookup to an administrator. The queue is read-only and excludes retry keys and private notes. [Operations lookup](../../sequo-admin/src/adminControls.ts)
3. For an open review, check associated parts and courier custody before contacting the affected operators. The reviewed part has a handoff hold. Current Admin can read the review, and the API has no review-resolution or hold-release operation. Operations owns the policy and authorized workflow for deciding which grouped parts continue and how to reconcile any assigned courier or transferred package.
4. For a cancelled paid order, record the case with Finance for refund allocation and confirm the provider result before reporting a refund as complete. Keep the original purchase verified and reconcile any settlement adjustment once. The existing return refund action follows a separate receipt and inspection flow. [Payment readiness](PAYMENT_PROVIDER_READINESS.md)
