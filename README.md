# AETHER — Futuristic Liquid Glass E-Wallet (Kotlin · Jetpack Compose)

A minimalist iOS-inspired **Liquid Glass** Android E-Wallet engineered in **Kotlin & Jetpack Compose**, powered by **OrderKuota / OkeConnect Dynamic QRIS API** and hardened with **defense-in-depth mobile cybersecurity**.

---

## Highlights & Standout Features

### 1. Minimalist iOS-Like Liquid Glass Design
- **Dual Adaptive Glass Themes**: **Obsidian Silk** (deep graphite translucent glass) & **Pearl Glass** (iOS frosted light glass) with directional specular hairline borders and subtle slow-breathing ambient aura.
- **Floating Liquid Glass Navigation Capsule**, spring-physics interactions, tabular currency typography (`tnum`), live multi-currency preview (`IDR` / `USD` / `SGD` / `JPY`), and one-tap **Stealth Mode**.

### 2. OrderKuota / OkeConnect QRIS Hub
- **Authentic EMVCo Static-to-Dynamic QRIS Engine**: Parses Tag-Length-Value (TLV) static QRIS strings, flips Tag `01` (`11` → `12`), injects Tag `54` amount + unique 3-digit verification suffix, and recalculates **CRC-16/CCITT-FALSE** (`poly 0x1021`).
- **Auto-Mutasi Deposit Polling**: Supports **OkeConnect Gateway** (`gateway.okeconnect.com/api/mutasi/qris/{merchant}/{apikey}`), **OrderKuota Direct API v2**, and **Custom HTTPS H2H Bridge** (with HMAC-SHA256 + Nonce headers), plus replay-proof `issuer_reff` deduplication and instant **Sandbox Mode** testing.
- **Zero-Play-Services Live QRIS Scanner**: Built with CameraX + ZXing to scan & decode real Indonesian QRIS merchants, verifying CRC-16 and NMID before payment.

### 3. Next-Gen Features
- **Ghost Cards (Disposable Virtual Cards)**: Single-Use Burner cards (auto-destroy after 1 transaction), Merchant-Locked cards, and Budget-Capped cards with Luhn-valid PANs and **HMAC-TOTP Dynamic Rotating CVV** (rotates every 5 minutes).
- **Liquid Vaults & Cryptographic Time-Lock**: Goal pockets with optional time-lock anti-impulsive withdrawal lock + **Smart Auto-Rules** (Auto-Sweep % of every QRIS deposit & Spare Change Roundup Rp 10.000).
- **Smart Split Bill & P2P Escrow (Rekber)**: Split bills with instant settlement tracking, plus conditional P2P Escrow protected by a SHA-256 hashed 6-digit release code.
- **Cashflow Pulse & Subscription Radar**: Cubic-bezier balance analytics and recurring subscription detector.

### 4. Hardened Cybersecurity Architecture
- **Hardware-Backed Encryption at Rest**: Android Keystore **AES-256-GCM** (`AndroidKeyStore`) with AAD binding and randomized 12-byte IVs.
- **Zero-Knowledge Auth & Duress Panic Vault**: 6-digit PIN hashed with **PBKDF2-HMAC-SHA256 (120,000 iterations)** + 32-byte salt + constant-time verification + exponential brute-force lockout + **Duress PIN** that silently opens a plausible low-balance **Decoy Wallet** under coercion.
- **RASP (Runtime Application Self-Protection)**: Live telemetry scanner detecting Root/Magisk, Frida/Xposed/Substrate hooking, JDWP/TracerPid debuggers, emulators, MITM proxies, and APK signing certificate SHA-256 fingerprint.
- **SHA-256 Hash-Chained Ledger**: Every transaction cryptographically chains to the previous block (`prevHash -> entryHash`) to detect local balance/history tampering.
- **Network & UI Hardening**: Strict **TLS 1.3 / Modern TLS 1.2**, `network_security_config.xml` blocking cleartext HTTP & user-installed MITM CAs, optional SPKI SHA-256 Certificate Pinning, `FLAG_SECURE` anti-screenshot, `filterTouchesWhenObscured` anti-tapjacking, 30s clipboard auto-scrub (`EXTRA_IS_SENSITIVE`), and full **R8/ProGuard** obfuscation with log stripping.

---

## Build & Verify

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Download the prebuilt signed `.apk` directly from **GitHub Releases**.
