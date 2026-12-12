# Payment provider readiness

Vendor reads verified checkout, sales, return and payout state from `sequo-api`. The guarded local checkout fixture and the isolated KKiaPay integration tests establish application behavior. A hosted staging transaction and provider confirmation remain rollout checks. [KKiaPay setup](../../sequo-api/docs/KKIAPAY_SETUP.md)

## Checkout and callback

- Sequo opens the hosted KKiaPay wallet flow for the supported Togo Yas/Mixx and Moov/Flooz payment options. The API creates and refreshes the hosted session through `POST /api/orders/checkouts/{checkoutId}/kkiapay-session` and `POST /api/orders/checkouts/{checkoutId}/kkiapay-refresh`.
- Register `POST /api/payments/kkiapay/webhook` with the staged provider. The API checks the `x-kkiapay-secret` header and uses the authenticated provider verification API to confirm the transaction, amount in whole XOF, operator and checkout linkage. A verified payment creates the seller’s order part. Pending and failed attempts stay outside the merchant queue. Callback replay retains the same order and part.
- Check `GET /api/payments/providers` on the intended API and verify the KKiaPay `checkoutConnected` and `sandbox` fields. Legacy direct Yas and Moov adapters remain gated from customer checkout. Keep `TEST_ACCOUNT_LOGIN_ENABLED` and `TEST_ORDER_FLOW_ENABLED` off outside an approved, isolated fixture. The guarded no-funds fixture admits only its configured seeds and excludes those orders from recognized sales and payouts.

## Staging configuration

The API and Payments owners manage these settings in the isolated deployment. Keep checkout disabled until the sandbox keys, callback registration and public staging base URL are ready. Replace the placeholders only in the environment or approved secret store.

```dotenv
KKIAPAY_ENABLED=false
KKIAPAY_SANDBOX=true
KKIAPAY_LIVE_APPROVED=false
KKIAPAY_PUBLIC_BASE_URL=https://staging-api.example.invalid
KKIAPAY_PUBLIC_KEY=<managed-sandbox-public-key>
KKIAPAY_PRIVATE_KEY=<managed-sandbox-private-key>
KKIAPAY_SECRET_KEY=<managed-sandbox-secret-key>
KKIAPAY_WEBHOOK_SECRET=<managed-distinct-webhook-secret>
KKIAPAY_REFUNDS_ENABLED=false
```

The Payments owner enables checkout on the isolated endpoint and uses an approved seeded basket to verify pending, successful, declined and replayed attempts. Export only sanitized order and payment states. Confirm the right shop receives one part after verification. [New-shop fixture evidence](../build/reports/new-shop-journey/verification.md)

## Refunds and payouts

- Merchant cancellation preserves the original verified payment and records `refundExecuted=false`. Operations can find the order under **Orders → Merchant cancellations and reviews**. A pending review retains existing dispatch and settlement records. [Cancellation contract](MERCHANT_CANCELLATION_CONTRACT.md)
- After recorded physical receipt and accepted inspection, authorized Operations can record a single durable refund instruction through `POST /api/returns/{returnId}/refund`. `REQUESTED / NOT_SUBMITTED` in the returns API and `INSTRUCTION_RECORDED` in customer order history mean the instruction is pending execution. A legacy `REFUNDED` order without provider confirmation is shown as `UNCONFIRMED`.
- A gated KKiaPay full-refund adapter exists. Persistent returns and merchant cancellations have no connected provider confirmation or financial posting flow. Finance and Operations own sandbox reconciliation, approval of allocation and evidence for a completed refund. Keep `KKIAPAY_REFUNDS_ENABLED` off until the execution and reconciliation procedure is approved.
- `GET /api/settlements/merchant-payouts` exposes shop-scoped ledger snapshots to active merchant roles. Vendor shows recorded payout stages and adjustments. Finance owns independent transfer proof, payout initiation and reconciliation in the authorized workflow. [Settlements and returns](../../sequo-api/SETTLEMENTS_AND_RETURNS.md)
