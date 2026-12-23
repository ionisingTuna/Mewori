# Security Policy

## Supported Versions

Security fixes are provided for the latest released version of Mewori.

| Version | Supported |
| ------- | --------- |
| Latest release (`0.6.x`) | Yes |
| Older releases (`< 0.6.0`) | No |

## Reporting a Vulnerability

Please **do not** open public GitHub issues for security vulnerabilities.

Instead, report security issues privately using one of the following channels:

1. **GitHub Security Advisories (Preferred):** Use the **Security → Advisories → Report a vulnerability** button in this repository.
2. **Direct Contact:** Reach out via the maintainer's contact page at [tempestian.com](https://tempestian.com).

When reporting, please include:
- Affected Mewori version and Android API level.
- Clear reproduction steps or a minimal proof of concept.
- Expected security impact (e.g., `.mewori` backup encryption, App Lock bypass, link preview SSRF, path traversal, or `FileProvider`/IPC exposure).

We aim to acknowledge reports within **72 hours** and coordinate a fix before public disclosure.

## Security Scope

Mewori is a local-first Android application with no backend servers or user accounts. High-priority security areas include:
- `.mewori` backup archive integrity (SHA-256 verification, Zip-Slip prevention, archive size/entry limits) and v2 AES-256-GCM encryption (`PBKDF2WithHmacSHA256`, 600,000 iterations).
- Local App Lock (`BiometricPrompt` / device credential lifecycle and `FLAG_SECURE` recents privacy).
- Optional link preview fetcher (`LinkPreviewFetcher`) SSRF / DNS-rebinding / IPv4-IPv6 filtering and TLS SNI validation.
- Exported Android components, `FileProvider` grants, and local file storage isolation.
