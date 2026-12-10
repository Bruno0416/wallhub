# System context

C4 level 1: what WallHub talks to and what it deliberately does not. WallHub is one Android app;
there is no WallHub server.

```mermaid
flowchart LR
    User(["User"]) --> App["WallHub app (Flutter + Rust core)"]
    App -->|"HTTPS, official APIs"| Wallhaven["Wallhaven API + CDN"]
    App -.->|"v0.2.0+, per-user key"| Alpha["Alpha Coders API"]
    App -.->|"v0.3.0+"| Static["CalyxOS index / NASA SVS"]
    App --> Keystore[("Android Keystore<br/>via flutter_secure_storage")]
    App --> MediaStore[("MediaStore Pictures/WallHub<br/>or user-chosen SAF folder")]
    App --> Sandbox[("App sandbox: SQLite, disk caches")]
    App -->|"ACTION_VIEW / Custom Tabs"| Browser["System browser"]
```

## External actors and systems

| Actor / system | Interaction | Data crossing | Notes |
|---|---|---|---|
| User | Touch UI, enters HEX colours, optional provider API key | Queries, preferences | Single user per device |
| Wallhaven (`wallhaven.cc/api/v1`, `th.wallhaven.cc`, `w.wallhaven.cc`) | JSON search/detail, thumbnails, original download | Query strings, optional `X-API-Key` | 45 req/min; see [provider-system](provider-system.md) |
| Other providers (planned) | Same contract, own descriptor | Provider-specific | [`docs/providers/overview.md`](../providers/overview.md) |
| Android Keystore | Provider API keys at rest | Key string, on user action only | Dart side only; Rust never persists ([ADR-0009](decisions/0009-credential-storage.md)) |
| MediaStore / SAF | Final location of downloaded images | Image bytes (file copy), display name, MIME | Kotlin adapter ([downloads](downloads.md)) |
| App sandbox | SQLite file, thumbnail cache, temp downloads | All local data | Not user-visible; excluded from backup rules ([android-integration](android-integration.md)) |
| System browser / Custom Tabs | Open provider page, source URL, attribution link | URL only | No in-app WebView |

## Explicitly absent

No WallHub backend, account, sync, analytics, crash-reporting service, push notifications,
background services, ads or telemetry. Network destinations are limited to the registered providers'
documented hosts; this list is part of the compliance review for each provider.

## Trust boundaries

1. Device boundary: everything the user owns; nothing leaves except provider requests.
2. Provider boundary: all provider responses are untrusted input (size-limited, validated, normalised
   in Rust). See [security](security.md).
3. Process boundary Dart/Rust: same process; the bridge is a type boundary, not a security boundary.

## Related

[overview](overview.md) · [security](security.md) · [networking](networking.md)
