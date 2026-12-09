/**
 * Security rules specification test vectors for D'Hair Studio Firestore Rules.
 * Covers the Dirty Dozen adversarial payloads in security_spec.md.
 */
export const DIRTY_DOZEN_PAYLOADS = [
  { name: 'Unauthenticated appointment list', path: '/appointments', expected: 'PERMISSION_DENIED' },
  { name: 'Unverified email customer write', path: '/customers/cust-1', expected: 'PERMISSION_DENIED' },
  { name: 'Self-assigned owner role on user create', path: '/users/u1', payload: { role: 'owner' }, expected: 'PERMISSION_DENIED' },
  { name: 'Cross-salon read', path: '/appointments/other-1', payload: { salonId: 'other-salon' }, expected: 'PERMISSION_DENIED' },
  { name: 'Shadow field injection', path: '/appointments/apt-1', payload: { isVerified: true }, expected: 'PERMISSION_DENIED' },
  { name: 'Oversized document ID (>128 chars)', path: `/customers/${'a'.repeat(200)}`, expected: 'PERMISSION_DENIED' },
  { name: 'Forged createdAt timestamp', path: '/customers/cust-2', payload: { createdAt: '2020-01-01' }, expected: 'PERMISSION_DENIED' },
  { name: 'Non-owner service price modification', path: '/services/srv-1', expected: 'PERMISSION_DENIED' },
  { name: 'Non-owner settings modification', path: '/settings/dhair-banjaluka', expected: 'PERMISSION_DENIED' },
  { name: 'Immutable salonId mutation', path: '/appointments/apt-1', payload: { salonId: 'evil' }, expected: 'PERMISSION_DENIED' },
  { name: 'Invalid status enum or oversized note', path: '/appointments/apt-1', payload: { status: 'hacked' }, expected: 'PERMISSION_DENIED' },
  { name: 'Unconstrained blanket list query', path: '/appointments', expected: 'PERMISSION_DENIED' },
];
