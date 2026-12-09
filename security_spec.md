# Security Specification — D'Hair Studio Firestore Rules

## 1. Data Invariants
1. Every document in `employees`, `customers`, `appointments`, `services`, `materials`, and `settings` belongs to a `salonId` matching `^[a-zA-Z0-9_\-]+$`.
2. Unauthenticated or unverified-email requests are denied across all collections.
3. Users can only register themselves in `users/{uid}` with `role == 'stylist'` unless they are the bootstrapped owner (`darkomarceta91@gmail.com` with `email_verified == true`).
4. Only verified salon staff (`users/{uid}.active == true && users/{uid}.salonId == doc.salonId`) or the salon owner (`isAdmin()`) can read or manage salon records.
5. `createdAt` and `salonId` are immutable after creation; `createdAt` and `updatedAt` must equal `request.time`.
6. Every string field has strict `.size()` bounds; every `create` validates exact required and allowed keys; every `update` validates `affectedKeys().hasOnly(...)` + full schema blueprint.
7. Terminal appointments (`otkazano`, `nije_dosao`) cannot be modified by non-admin staff.

## 2. The "Dirty Dozen" Adversarial Payloads
1. Unauthenticated read on `/appointments` -> PERMISSION_DENIED.
2. Unverified email write on `/customers/cust-1` -> PERMISSION_DENIED.
3. Self-assigned `role: "owner"` on `/users/{uid}` create -> PERMISSION_DENIED.
4. Cross-salon read (`salonId: "other-salon"`) by a stylist of `dhair-banjaluka` -> PERMISSION_DENIED.
5. Shadow field injection (`isVerified: true`) on `/appointments/apt-1` create -> PERMISSION_DENIED.
6. Oversized 1.5KB document ID on `/customers/{longId}` -> PERMISSION_DENIED (`isValidId`).
7. Client-forged `createdAt` timestamp not equal to `request.time` -> PERMISSION_DENIED.
8. Non-owner stylist trying to update `/services/srv-1` price -> PERMISSION_DENIED.
9. Non-owner stylist trying to update `/settings/dhair-banjaluka` -> PERMISSION_DENIED.
10. Update changing immutable `salonId` on `/appointments/apt-1` -> PERMISSION_DENIED.
11. Invalid `status: "hacked"` or oversized `note` (> 1000 chars) on `/appointments/apt-1` -> PERMISSION_DENIED.
12. Blanket `list` query without `where('salonId', '==', ...)` -> PERMISSION_DENIED (`allow list` checks `resource.data.salonId`).
