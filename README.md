# Sequo Vendor

Sequo Vendor is the Kotlin Multiplatform app for Sequo shop owners and staff on Android and iOS. It supports seller admission, storefront and catalog publishing, paid order fulfillment, and scoped sales, returns and payout reads. The app uses shared Sequo components, French-first and English resources, and whole CFA amounts from the API.

Use the [readiness matrix](docs/VENDOR_READINESS_MATRIX.md) to trace screens, permissions and verified behavior. The [release handoff](docs/VENDOR_RELEASE_HANDOFF.md) records build and staging requirements, release gates, and setup owners. Active API controllers and the [mobile API guide](../sequo-api/MOBILE_API_GUIDE.md) define the server contract. [Sequo design patterns](../Sequo/UI_PATTERNS.md)

## Sign in and open a shop

Vendor supports Google sign-in and native Sign in with Apple on iOS. Sign-in exchanges use `appSource=SEQUO_HUB`. Apple binds the device ID and nonce from `POST /api/auth/apple/challenge` to `POST /api/auth/social/APPLE`. The challenge expires in five minutes and a successful exchange consumes it once. A linked identity keeps working when a later Apple response omits email. If the API returns `409 account_link_required`, use the method already attached to the account and contact Sequo support about linking.

After sign-in, `GET /api/auth/me` supplies the active shop memberships and roles. A signed-in person with zero shops can submit or resume an application through `GET` and `POST /api/partner-applications/vendor/me`. The API binds the application to that account and its contact. Applicants can see the recorded review status and reference. Applications filed on the partner site use the existing admin queue.

Authorized staff approve and provision the shop in **Sequo Admin → Merchants → Applications**. Approval records the matched account and role grant. If approval invalidates the applicant's session, sign in again with the same account. Vendor opens the approved workspace after `/api/auth/me` confirms access. A newly provisioned owner can continue to **Store** with the approved profile.

Use **Account → Switch shop** when the user has several memberships. Workspace data, drafts, notification links and pending requests use the account, shop and API environment. Owners and staff operate their assigned shop within the server's permissions. Owners request staff changes through Sequo operations, who apply and audit them in Admin. Removed staff must sign in again to check their current access.

Demo and guarded fixture entry have separate controls and data. Release and staging builds use the authorized environment and ordinary merchant-session checks. Local fixture builds require an isolated loopback API and server-enabled capability. [Development mobile access](../sequo-api/docs/DEVELOPMENT_MOBILE_ACCESS.md)

## Storefront and catalog

| Workflow | App and API |
| --- | --- |
| Change public shop details | **Store → Public shop profile** uses `GET` and `PUT /api/merchant/storefront/profile`. Owners can edit the name, area, description, business email and phone, and publish or remove a logo and cover. Staff can open the preview. Use contacts intended for public display. |
| Set hours or pause new orders | **Store** uses `GET` and `PUT /api/merchant/store`. Weekly hours and dated exceptions use the displayed shop time zone. The manual open control and accepting-orders control are independent. Reviews use the saved version, reason and retry key. Checkout rechecks changed availability. Paid orders remain available for fulfillment. |
| Find and edit offers | **Catalog** uses shop-scoped `GET` and `POST /api/merchant/catalog/products` and `PATCH /api/merchant/catalog/products/{productId}`. The editor supports company catalog references, offer-specific titles and descriptions, CFA prices, stock state and delivery attributes. The list includes inactive offers, missing photos and drafts. |
| Configure selling options | **Sizes, amounts & options** or **Food choices and extras** writes through `PUT /api/merchant/catalog/products/{productId}/customizations`. Saved choice IDs stay stable. The server validates choices, quantities and measured increments and calculates price and delivery eligibility. |
| Publish the first offer | The Dashboard checklist uses `GET /api/merchant/catalog/readiness`. Save the seller offer, upload a camera photo when required and choose **Activate**. Use **Public preview** to check the published shop and offer by their public references. |
| Manage stock and visibility | Stock status uses the expected-revision product `PATCH`. The shop uses `POST …/{productId}/activate` and `/deactivate` for publication. A sold-out active offer is visible and unavailable to buy. The contract stores availability flags and choice state. |

**Save draft** keeps a separate local copy, even while the active offer serves customers. Drafts reappear after relaunch when the same account has current access to the shop in the same API environment. **Retry creation** reuses the saved request and creation key. Editing an existing offer checks the reviewed revision. If another device saved first, refresh and review the current offer before saving again. [Write recovery](docs/MERCHANT_WRITE_RECOVERY.md)

Under **Delivery attributes**, record the weight of an item or portion and flag bulky items where appropriate. When the customer selects grams or kilograms, Sequo uses the measured quantity to calculate parcel weight. Food groups support required and optional choices, limits, extra charges and sold-out selections. Saved preparation guidance appears on the public product page. Paid quantities, selections and supported customer notes remain on the packing list after catalog changes.

### Product photos and gallery

Open a saved offer, choose **Take a photo**, and review the preview. Camera uploads use `POST /api/merchant/catalog/products/{productId}/photos/camera` with the original capture time and reviewed revision. The API accepts JPEGs up to 8 MiB and 12 megapixels with captures made within 15 minutes. A different saved revision or fresher photo can require a new capture. The confirmed picture remains visible during a replacement. A recoverable failure retains the pending preview for retry while the editor is open.

**Manage gallery** uses `GET` and `PUT /api/merchant/catalog/products/{productId}/gallery` for eligible cover selection, ordering and removal. Refresh stale gallery revisions. A photo-required active offer keeps an eligible cover. For eligible generic sealed goods, **Choose an approved image** selects a catalog reference through `POST …/{productId}/photos`. Published detail uses the API's trust label and image order. [Readiness and media evidence](docs/VENDOR_READINESS_MATRIX.md#catalog-and-checkout)

### Negotiations

Enable bargaining on the offer and set an optional private floor in whole CFA. The server determines public eligibility from publication, stock and price policy. In **Account → Negotiations**, review the latest offer, remaining attempts, turn and expiry. `GET /api/bargaining/threads` and `GET …/{threadId}` read the authorized thread. `POST …/{threadId}/offers` submits a server-permitted response with the expected offer and a retry key.

A newer offer requires review before replying. Turning bargaining off pauses replies on open threads. Accepted prices remain bound to the server's expiry and checkout rules. The authenticated foreground stream and notification inbox refresh the active shop's negotiations.

## Orders and support

The active queue is populated from verified paid merchant parts. Use **Orders** to find incoming, in-progress, ready, handed-off and closed work by seller part or customer order reference. The API owns payment, seller deadlines, accepted states and order totals. Historical orders can show their saved labels even when a newer paid snapshot has more fields.

| Workflow | App and API |
| --- | --- |
| Read the queue and packing list | Owner or staff uses `GET /api/merchant/sub-orders?merchantId={id}`, optional `history=true`, and `GET …/{subOrderId}` or `/sla`. The detail shows immutable paid amounts and selections, available deadlines and the seller's fulfillment mode. |
| Respond to a new order | **Confirm order** and **Refuse order** use `POST …/{subOrderId}/accept` and `/reject`. The order detail offers the same scoped actions. Refusal collects a reason. The queue rereads the server after a conflict or uncertain request. |
| Prepare and mark ready | `POST …/{subOrderId}/start-preparation` and `/mark-packed` record server-confirmed preparation and a positive package count. The order detail preserves the confirmed count for handoff. |
| Cancel accepted work or ask for review | **Order detail** reads `GET …/{subOrderId}/cancellation` and submits its permitted `CANCEL` or `REQUEST_REVIEW`. Use scoped cancellation history to recover the original operation after a lost response. [Cancellation and Operations policy](docs/MERCHANT_CANCELLATION_CONTRACT.md) |
| Read the handoff | `GET …/{subOrderId}/handoff` shows the supported route, count and reference. The assigned courier or customer records physical custody through their own authorized path. Grouped and relay flows follow the logistics contract. |

While the workspace is in the foreground, Vendor polls its queue every five seconds. New paid parts use stored server deadlines. The current defaults allow up to 60 seconds of sound and 15 minutes to respond. Silencing an alert leaves the order in the queue. Stored older timing and untimed records retain their server policy. Server expiry runs independently of the app.

For **Cancellation review**, keep the parcel until Operations resolves the dispatch hold. A recorded cancellation stops eligible fulfillment and keeps the original payment record. Refund instructions and payment confirmation have their own states. In **Account → Help and support**, use the configured help, contact and privacy pages. **Order detail** can copy a public order reference. Provide the public reference and recorded support reference to Operations for a review or disputed handoff. Send account lifecycle questions through the configured support route and follow the audited ownership and access process.

## Notifications, returns and sales

**Notifications** uses `SEQUO_MERCHANT` for inbox, preferences and Firebase installation registration. Configured Android FCM and iOS APNs/FCM builds register and rotate tokens and revoke device registration on logout. Taps carry an opaque inbox ID. Vendor checks recipient and active-shop access after session restore before opening an order or negotiation. Foreground polling and inbox refresh also work when provider delivery is unavailable. Signed physical background and cold-open tests are release gates. [Notification contracts](docs/NOTIFICATION_APP_FAMILY_AUDIT.md)

**Returns** uses `GET /api/returns/merchant?merchantId={id}` and shows only the active shop's affected paid items, eligibility, custody, refund instruction status and holds. The relay and authorized Sequo operations record custody, inspection and refund instructions. Follow the published review process when action is required.

**Dashboard → Sales and payouts** reads delivered paid parts and `GET /api/settlements/merchant-payouts?merchantId={id}`. Frozen order values supply gross sales, commission and seller net. Canceled orders and no-funds tests remain in history and are outside recognized delivered sales. Payout stages, holds and adjustments use server values. Provider-confirmed payout status requires explicit transfer evidence. [Payment and settlement boundaries](docs/PAYMENT_PROVIDER_READINESS.md)

## Build and verification

Use the standard Kotlin and Gradle host checks for the current app sources with the isolated fixture target.

```sh
./gradlew --offline -PsequoEnvironment=LOCAL_FIXTURE \
  -PsequoApiBaseUrl="http://127.0.0.1:${FIXTURE_PORT:?}" -PsequoReleaseId="${FIXTURE_RELEASE_ID:?}" \
  :shared:testAndroidHostTest :androidApp:compileDebugKotlin :shared:compileKotlinIosSimulatorArm64
python3 -m unittest discover -s scripts/tests
```

The acceptance builder packages an explicit isolated target. For a physical Android fixture, use the loopback origin with a task-owned `adb reverse` bridge. For iOS simulator verification, use the `iosApp` scheme, the fixture bundle and the simulator keychain setup recorded in the evidence. Use the original release configuration and the matching signed profile for authorized physical staging verification.

```sh
python3 scripts/build-acceptance.py --platform android --physical-android \
  --environment LOCAL_FIXTURE --api-base-url "http://127.0.0.1:${FIXTURE_PORT:?}" \
  --release-id "${FIXTURE_RELEASE_ID:?}"

python3 scripts/build-acceptance.py --platform ios \
  --environment LOCAL_FIXTURE --api-base-url "http://127.0.0.1:${FIXTURE_PORT:?}" \
  --release-id "${FIXTURE_RELEASE_ID:?}"
```

The release handoff records the approved configuration, build artifacts and release checks. Keep credentials, private signing material and customer data in their authorized environment. The release owner handles distribution. [Release handoff](docs/VENDOR_RELEASE_HANDOFF.md)
