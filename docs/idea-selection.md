# Project selection — Credential Verification & Revocation Platform

**Decision:** project #5 selected for this capstone. The security claim is central and directly measurable: an employer can verify that the award file is authentic, detect a changed claim and distinguish a revoked credential from a status-service outage without transmitting the recipient name to the status service.

## Why #5

The project combines a portable, cryptographically signed artifact with a separate online lifecycle assertion. It supports a concise end-to-end defense: issue an award, inspect its signature, alter one claim, check current status, revoke with explicit authority, then inspect a redacted detector case. Ed25519 trust roots, key rotation, transactional audit and privacy-preserving status requests make engineering trade-offs visible.

## Comparison with previous candidate

The repository previously recommended project #2, Multi-School Data Isolation. That project tests tenant-scoped records and access-denial auditing. It is not the selected project: its README, safety model, system design, evaluation examples and tenant fixture have been replaced with credential-specific requirements. Preserve project #2 only as historical context if needed; do not mix its class-group APIs or scope-mismatch detector into this release.

## Portfolio and feasibility

The credential workflow has an observable user outcome and a testable security property. Main risks are issuer-key trust/rotation, database restore before revocation, status-service availability and noisy detector cases. A local Compose path supports reproducibility; the owner reports that the MVP is also deployed on Render with synthetic/test data. Do not claim that a signature identifies the human presenter or that a detector case proves misconduct.

**File context** — Depends on the assignment options and owner decision. Serves PRD, design and capstone narrative.
