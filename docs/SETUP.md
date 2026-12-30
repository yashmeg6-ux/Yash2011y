# Trading Scanner Pro AI — Setup, Architecture & Build Documentation

## Overview
Native Android institutional trading signals terminal built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase Auth (Google Sign-In via Credential Manager)**, **Cloud Firestore (Enterprise Edition)**, **Firebase AI Logic (Gemini Vision)**, and the **official Deriv WebSocket API**.

> **Strict Compliance Notice:** This platform provides quantitative trading analysis and signals only. It **never** executes automated orders and **never** fabricates live market prices or guaranteed profits.

## Screens Implemented (20/20 — Ultimate AI Upgrade v2.0)
1. Splash Screen
2. Login (Google Sign-In via Jetpack Credential Manager)
3. Registration & Initial Setup (language + conservative balance)
4. Dashboard (BEST TRADE OF THE DAY, stale-data guard, telemetry, markets carousel, quick actions)
5. Live Charts (interactive candlestick chart, EMA 9/20/50/200, BB, Entry/SL/TP1-3, RSI, MACD)
6. AI Signals (6-TF MTF matrix, Market Conditions, conflict warnings, score breakdown)
7. All-Market Scanner (dynamic symbol discovery, 6-TF sync, stale-data detection, configurable intervals)
8. Screenshot Scanner (zero-permission Photo Picker + Gemini Vision + live comparison)
9. Active Trades Monitor (9-state lifecycle live tick tracking)
10. Signal History (filterable 9-state closed archive + hit rate / average R:R)
11. Performance Analytics (win rate, profit factor, max drawdown, BUY vs SELL, by instrument & TF)
12. Backtesting Engine (walk-forward, 70/30 OOS split, spread/slippage, equity curve, <20 trades warning)
13. Demo Trading Simulator (isolated virtual paper trading using live Deriv prices; zero real execution)
14. Risk Management ($10–$50 reference balance, contract validation, active exposure warning)
15. Smart Notifications & Alerts (sound, vibration, quiet hours, min quality threshold, dedup)
16. Settings (provider health, reconnection, sign out, navigation links)
17. Language Selection (Portuguese default & English)
18. Admin Login (server-verified role gate for `ujualyash@gmail.com`)
19. Super Admin Dashboard (backend API latency/heartbeat/stale feeds, scanner config, markets, audit logs)
20. User Management (inspect users, activate/deactivate accounts)

## Data Providers
- **Deriv WebSocket API:** `wss://ws.derivws.com/websockets/v3?app_id=1089`
  - Uses `active_symbols` for dynamic symbol discovery, `ticks_history` for historical candles, and `ticks` for real-time updates.
  - No private secrets are embedded in the mobile client.
- **XAUUSD Fallback Note:** When Deriv marks `frxXAUUSD` closed or unavailable, the UI clearly reports provider status without fabricating prices. To stream gold prices during Deriv closed windows, integrate an authorized metals feed (e.g., OANDA/Polygon/TwelveData) via a secure backend proxy.

## Firebase Backend & Security
- **Named Firestore Database ID:** configured in `app/src/main/res/values/firebase_applet_config.xml`.
- **Schema Blueprint:** `firebase-blueprint.json`
- **Security Rules:** `firestore.rules` (zero-trust default deny, per-user isolation, terminal state locking on signals, immutable audit logs, verified bootstrap Super Admin `ujualyash@gmail.com` with `email_verified == true`).
- **Gemini Vision:** Powered by Firebase AI Logic (`gemini-4-hydrogen` with automatic split-timeout failover to `gemini-3.5-flash-lite`) protected by Firebase App Check. No `GEMINI_API_KEY` is needed in the APK.

## Push Notifications (Background FCM)
Local high-priority bilingual notifications fire immediately whenever the scanner generates a new BUY/SELL/WAIT signal or an active signal hits Entry, TP1–TP3, SL, or Expiration.

To add **server-side background Firebase Cloud Messaging (FCM)** for closed-app alerts:
1. Enable **Cloud Messaging** in the Firebase Console for project `gen-lang-client-0883099698`.
2. Deploy a scheduled Cloud Function / Cloud Run worker that connects to Deriv WebSocket, evaluates candles using the same indicator weights, writes signals, and sends FCM topic/token notifications.
3. Add `firebase-messaging` and a `FirebaseMessagingService` to the Android project.

## Building & Testing in Android Studio / CLI
```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run local unit tests
./gradlew :app:testDebugUnitTest

# Test Firestore security rules locally (requires Firebase CLI & Node)
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
