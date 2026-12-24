# Security policy

Report suspected vulnerabilities privately to info@zyvix.net. Do not send passwords, account tokens or private network captures. Include the version and minimal steps to reproduce using a network you own or have permission to test.

## Security model
- Native Android app. No WebView, external login, analytics SDK, listening service, automatic scan, backend account or stored scan history.
- Only launcher activity exported. No exported provider, receiver or service. Cleartext disabled; HTTPS uses system trust. TLS certificate diagnostics require hostname verification and TLS 1.2/1.3. No certificate bypass or custom permissive trust manager.
- User input limited to a domain. Public-address validation for direct TLS/TCP sockets; DNS is informational. Optional HTTPS speed test uses an explicit hostname and normal Android network stack; preflight address validation is not a DNS-rebinding guarantee. No sensitive payload sent. All results are informational, not safety guarantees.
- Untrusted remote labels bounded and sanitized for display; network operations limited in duration/volume where the Android API permits. No automatic navigation or execution of response content. Some blocking DNS/socket calls may finish after cancellation; queue bounded.
- Local discovery is opt-in, bound to the active non-VPN Wi-Fi network. Short TCP reachability checks (80/443, no application payload) are restricted to at most 253 private IPv4 addresses in one directly attached /24 or smaller subnet; mDNS is limited to ten service types, 80 resolve candidates and on-link addresses, with time/worker limits. Network changes end the scan. Device names, model/vendor TXT attributes and service-category hints are bounded, sanitized untrusted advertisements, never verified identity. Own-device model/vendor are Android data. No MAC lookup or guaranteed complete inventory. Recent-app preview disabled on supported Android versions; users can still intentionally take screenshots.
- Build pipeline uses read-only token permissions, no persisted checkout credentials, pinned action commits and short-lived artifacts. Production signing keys must remain offline or in a properly secured signing service. Debug builds are for testing, not public trust.
- No production backend is installed. Optional test server is a local reference implementation bound to loopback; never expose it without TLS, rate limits, access controls and resource limits.

## Validation
Core JVM assertions and source inspection are not a full security audit. Android lint, compiler, emulator/physical tests, TLS and malicious-input testing, dependency updates, and independent review are required before public release. No claim of being unhackable.
