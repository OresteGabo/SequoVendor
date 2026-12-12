# Merchant write recovery

The API owns product prices, store availability, bargaining agreements, and paid order transitions. Vendor keeps unresolved requests in encrypted device storage scoped to the API target, account, and shop. The app reads the server after restoration or before an explicit retry. The API checks the active merchant role and shop for each request.

| Write | Server safeguard | Vendor recovery |
| --- | --- | --- |
| `POST /api/merchant/catalog/products` | Merchant-scoped create key and payload fingerprint | Restore the saved create and reuse its key. |
| `PATCH /api/merchant/catalog/products/{productId}` | Expected revision and locked product update | Save the proposed edit before sending. Confirm matching fields against the scoped product read and keep differing local edits for review. |
| Catalog activation, availability, and customizations | Expected revisions, with matching status or options recognized on replay | Read the scoped product and use the returned revision and configuration. |
| Catalog gallery, reference selection, and camera uploads | Expected revision and transactional media updates | Verify cover and gallery order on a scoped read after an interrupted response. Recover the camera result from the server on relaunch. Temporary capture bytes belong to the active editor. |
| `PUT /api/merchant/store` | Expected update time and actor-scoped idempotency key with audit history | Keep the exact request and check availability and audit history before offering a retry. |
| Storefront profile and logo or cover writes | Owner scope, profile revision, and image operation identity | Refresh the owner-scoped profile after an interrupted update. The public image changes after a complete replacement. |
| `POST /api/bargaining/threads/{threadId}/offers` | Expected offer ID, author scope, and idempotency key | Reopen the scoped thread and keep an unconfirmed reply until its original key can be resolved. |
| Order acceptance, rejection, preparation, and packing under `/api/merchant/sub-orders/{subOrderId}` | Locked state transitions and matching replay | Save the intended action before sending. Reconcile against a scoped order read and offer retry only while that same action is still eligible. |
| `POST /api/merchant/sub-orders/{subOrderId}/cancellation` | Actor-scoped key and authoritative eligibility and operation history | Restore the original key, check its history, and show the recorded result or the server-permitted next step. Refund confirmation remains a separate provider state. |

The workspace HTTP client revalidates the session after a 401 and replays at most once while the original shop is still active. A 403 rechecks access without replaying the operation. After a 429, subsequent requests return a rate-limit error until the server’s `Retry-After` window ends. Failure messages retain protocol labels for localized recovery. Server diagnostics and response bodies stay out of user-visible errors.

## Verification

The isolated API runs passed 52 tests across eight merchant catalog, media, store, storefront, bargaining, fulfillment, and cancellation controller suites. They exercised scoped owner and staff access, unrelated actors, stale revisions, replay, and truncated or failed image replacement against synthetic data. All 236 Android host tests passed, including lost responses, recovered requests, session refresh, forbidden actions, and the 429 window. The Android fixture APK built and the iOS simulator target compiled. Physical-device process recreation remains a separate check.
