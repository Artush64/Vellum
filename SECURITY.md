# Security Policy

## Architecture & Privacy Principles

Vellum is designed as an **offline-first** workspace with no cloud lock-in and no telemetry:

- **Local files stay local:** Document parsing, rendering, annotations, measurements, and workspaces operate on-device.
- **No unnecessary network access:** Network access is used only for the optional local-network **Vellum Bridge** helper (`companion/`) and the deferred optional cloud assistant (disabled in the UI).
- **Secure credential storage:** Android Bridge PINs use Android Keystore (`SecureSecretStore`); iPadOS uses transactional Keychain storage (`KeychainStore.swift`).
- **Input & document hardening:**
  - `SafeXml` rejects XXE/external entity expansion in XML-based formats.
  - SVG previews run with JavaScript disabled and CSP hardening on iPadOS.
  - Vellum Bridge enforces local-network PIN auth, CSRF checks, and path-traversal guards.
- **Release signing hygiene:** Keystores and signing properties (`keystore/`, `keystore.properties`, `*.jks`, `*.p12`, `*.pem`, `.env`) are excluded from version control and checked with `.gitleaks.toml`.

## Reporting a Vulnerability

If you discover a security vulnerability in Vellum or Vellum Bridge:

1. **Do not** open a public GitHub issue containing exploit details or sensitive files.
2. Report it privately using GitHub's **Security → Advisories → Report a vulnerability** flow on the repository.
3. Include the affected component (Android, iPadOS, or Vellum Bridge), version/commit, and minimal reproduction steps using non-sensitive sample files.

We will acknowledge reports and work toward a fix as promptly as possible.
