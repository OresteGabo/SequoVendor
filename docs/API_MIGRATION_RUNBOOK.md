# API migration and recovery

The release API archive contains SQL migrations V1–V94. V93 adds merchant cancellation history and V94 widens the encrypted notification token column. The local rehearsal used Java 21, the candidate’s Flyway runner and PostgreSQL 15.19. It applied and validated all migrations on empty databases, upgraded V78 to V94 with synthetic merchant, order, paid snapshot and notification rows, and restored the pre-upgrade dump into a separate database. A second upgrade preserved the fixture rows. The rollout environment specifies PostgreSQL 16, which still needs its own rehearsal.

## Before rollout

1. The API release owner records the immutable source revision and archive digest. Include all migration files through V94 and verify the archive’s resources against that revision. V79–V94 were present only as untracked files in the release worktree when it was audited.
2. The database owner records the environment’s current Flyway version and copies a restorable database and media backup to an isolated recovery target. Upgrade a representative instance on the intended PostgreSQL 16 image. Confirm Flyway validation, Hibernate schema validation and expected row counts. Use sanitized evidence from the intended client/API combinations.
3. The application and Operations owners check merchant access, a paid order’s accept, refuse and cancel actions, customer tracking, support review, returns and payout visibility before reopening checkout. Keep provider execution within the approved staging or release config. [Cancellation contract](MERCHANT_CANCELLATION_CONTRACT.md) · [Payment readiness](PAYMENT_PROVIDER_READINESS.md)

## If the upgrade fails

1. The release owner pauses new checkout and fulfillment writes with Operations, preserves the failed deployment and its Flyway history for diagnosis, and records the last safe checkpoint.
2. The database owner verifies whether the previous API image runs on the resulting schema in an isolated copy. If the schema or recorded business events no longer match, restore the verified pre-upgrade backup and matching media to a separate database and service. Check the original Flyway checksums and data before changing traffic. Retain the failed database for reconciliation. Keep V93 history and V94 token data available for audit.
3. Before switching traffic, reconcile any payments, refunds, merchant actions and notifications recorded after the backup checkpoint with Finance and Operations. Reopen traffic only after the release owner clears the reconciliation and health checks.
