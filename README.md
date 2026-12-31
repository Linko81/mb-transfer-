# MB TRANSFER — Phase 1 (not yet compiled or tested on devices)

## Relay
Needs a public server with HTTPS. `cd server && npm install && npm start`, then put a TLS proxy in front, e.g.
`caddy reverse-proxy --from your.domain --to localhost:8080`

## Build
1. Open this folder in Android Studio (JDK 17), let it sync.
2. Debug APK: Build > Build APK(s) → app/build/outputs/apk/debug/
3. Signed release: Build > Generate Signed App Bundle / APK > APK > create keystore > release. Back up the keystore.

## Two-phone test
1. Phone A: Wi-Fi off, mobile data on. Enter wss://your.domain, pick 100 MB, Start sharing.
2. Phone B (a different network): enter the same relay and A's code, Request.
3. A taps Approve. B taps Test connection: the IP shown must be A's public IP, not B's.
4. Check the MB counter rises; test Disconnect friend and Stop.
Keep the app open on both phones.

## Limits of this phase
- Only HTTPS (port 443) through a local proxy 127.0.0.1:8080. Other apps on B are not routed (no VpnService yet).
- No login, history, database, background service, auto-reconnect or direct P2P.
- All traffic passes the relay (works behind carrier NAT; you pay the bandwidth).
- Data counter covers payload only; the operator will bill somewhat more.
