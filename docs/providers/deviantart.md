# DeviantArt

DeviantArt has an official OAuth API with browse-by-tag and an artist-controlled download endpoint, but its API licence wording and an unanswered public question leave it unclear whether a consumer wallpaper-browsing app is permitted. This document records the verified API and the unresolved legal points. Status: **paused (v0.7.0): content disabled; sign-in testable in debug builds only** — the client is registered (id `86723`), but browsing and downloads stay gated by [R-04](../roadmap/risks.md) (see the [v0.5.0 gate](../roadmap/v0.5.0.md#deviantart-gate)) until the owner opens the gate ([owner configuration](#owner-configuration)). Licence permission: **BLOCKED_PENDING_PERMISSION**. Research access dates: 2026-12-10, re-checked 2026-12-12.

## Implementation (v0.6.0, session 09)

Built and tested against synthetic fixtures only: no client id exists, so no request has ever
reached DeviantArt. Design decision: [ADR-0027](../architecture/decisions/0027-oauth-account-tokens.md).

- **Gate.** `project.toml` `[deviantart]` (`client_id`, `redirect_uri`, `licence_gate_open`) is
  plumbed to `BuildConfig` and the engine `InitConfig`. The engine registers `deviantart` only
  when `client_id` is non-empty AND `licence_gate_open = true`; otherwise it is absent from
  `list_providers` (drawer, Explore, Search, Settings) and the redirect activity is disabled in
  the manifest. The repository ships `client_id = ""` and `licence_gate_open = false`.
- **OAuth.** Authorization Code + PKCE `S256`, public client (no secret), scope `basic browse`
  (`browse` for the endpoints; `basic` for `/user/whoami`, which names the connected account).
  Redirect `io.github.bruno0416.wallhub:/oauth/deviantart` in a Custom Tab. Refresh 60 s before
  expiry, one refresh and one retry on `invalid_token`, revoke on disconnect. Tokens: engine
  memory plus a Keystore-backed copy in Kotlin.
- **Browse.** `/browse/tags`, `offset` = `(page - 1) * 24`, `limit` 24, last page from `has_more`
  and `next_offset` (offset cap 50000, so page cap 2084). Empty text browses the catalogue's
  curated tag (`mobilewallpaper` for Mobile, `wallpaper` for Desktop); typed text becomes one tag
  (lowercase, letters/digits/underscore, at most 50). One sort (newest), hidden in the UI.
- **Autocomplete.** Curated wallpaper tags locally for 0-1 characters, `/browse/tags/search` from
  2 characters.
- **Detail.** `/deviation/{id}` plus best-effort `/deviation/metadata` (tags, plain-text
  description, licence name; CC BY and CC BY-SA recognised, everything else kept as named
  `Unknown`). The `deviationids[]` parameter form is unverified.
- **Content.** Mature deviations are dropped from browse and marked `Restricted` in a detail;
  only the `Safe` rating is declared. Literature, video and Flash have no still image and are
  dropped from browse when no image exists.
- **Capabilities.** Orientation and fit are `LocalRefinement`; minimum resolution, ratios and
  colour are `Unsupported`. Resolution as a local refinement would need a contract change
  (`min_resolution` is a boolean that means "native"); not done.
- **Downloads** (`PerItem`). Each summary carries `download_availability`: `Available`,
  `DisabledByArtist`, `Premium`, `ExternalSource`, `UnsupportedFile` or `Restricted`. The app
  offers saving only for `Available` (unknown, as in a stored favourite, is decided by the
  server). The original is always resolved through `/deviation/download/{id}` at download time;
  the preview is never used as the original, the returned file must be a JPEG/PNG/WebP on a
  DeviantArt image host, and error codes map to typed errors (2 not downloadable, 1/3 not found).
  The bearer token is never sent to image hosts.
- **Limits.** 30 requests/minute local budget; 429 uses the shared bounded backoff (1 s, 2 s) and
  fails fast when `Retry-After` exceeds 30 s; no infinite retry.
- **Tests.** `rust/crates/engine/tests/deviantart_oauth.rs`, `deviantart_client.rs`,
  `deviantart_logs.rs`, PKCE vectors in `deviantart/pkce.rs`, dispatch tests in
  `engine_jni/tests/dispatch.rs`; Kotlin `ProviderAccountViewModelTest`, `AccountPlumbingTest`,
  `ContractFixturesTest`.

## Gates (session 10)

Three independent gates; opening one never opens another.

| Gate | Controlled by | Repository value | Effect |
|---|---|---|---|
| Account sign-in | `client_id` non-empty AND (`licence_gate_open` OR `account_testing`) | `86723`, `account_testing = true` | DeviantArt is registered **account-only**: Settings > Account sign-in tests offers Connect/Disconnect; it is absent from the drawer, Explore, Search and Library filters |
| Content (browse, detail, downloads) | `client_id` non-empty AND `licence_gate_open` | `false` | Every content operation answers `NotFound`; no listing reaches DeviantArt |
| Public distribution | Owner decision outside the code | none | Not requested |

`account_testing` reaches the app only through debug builds. Since v0.7.0 (D-1102)
`BuildConfig.DEVIANTART_ACCOUNT_TESTING` is `false` in every release-type build, the validation
build (`-Preview=true`) included, regardless of `project.toml`, and the OAuth redirect activity is
removed from the manifest of every variant where no sign-in can exist (overlay
`android/app/manifests/oauth-redirect-removed.xml`). OAuth access is not a content licence: a working sign-in says nothing about
whether a wallpaper browser may use the API.

## Session 10: gaps fixed and live checks

The four gaps found by the v0.6.0 review are fixed (engine and app tests listed in the session
record [session-10](../project/session-10-mvp-finalization.md)):

1. **Process death during sign-in** (OAuth-01). The engine exports the pending flow (state,
   verifier, expiry) with `oauth_pending`; the app keeps it in `SecretStore` under
   `oauth.pending.<provider>` and restores it with `oauth_restore_pending` before completing a
   redirect in a fresh process. Expired, malformed, already used or cancelled flows are refused.
   Verified on the emulator: app process killed while the Custom Tab was open, redirect delivered
   to a cold start, flow restored and settled (`access_denied` → "Not connected", redirect
   activity disabled again, the same redirect replayed afterwards is not resolvable).
2. **Task stack** (OAuth-02). The tab is launched from the resumed activity without
   `FLAG_ACTIVITY_NEW_TASK`. Verified: Chrome's activity sits in the app's task above the single
   `MainActivity`; after the redirect the task still holds one `MainActivity`.
3. **Token persistence** (OAuth-03). The engine announces every grant change (connect, refresh,
   refused grant, disconnect) on its event queue as `account_changed`; the app writes the
   Keystore copy at once. `onStop` remains a fallback.
4. **Keystore failure** (OAuth-05). A pending flow that cannot be stored is not started; a grant
   that cannot be stored is revoked and reported as a storage problem, never shown as connected.
5. **Revoke/refresh race** (OAuth-04). Already fixed in v0.6.0: a token response that arrives
   after Disconnect is discarded and revoked.
6. **Several installed variants** (OAuth-06). `OAuthRedirectActivity` is disabled in the manifest
   and enabled at runtime only while that installation has a pending flow, so only the variant
   that started the sign-in receives the redirect. Verified with `pm query-activities` before,
   during and after a flow (`.dev` and `.review` installed together).

Live checks against `www.deviantart.com` with client `86723` (no login; 2026-12-12):

- Authorize with the registered redirect and `S256` → HTTP 302 to the DeviantArt login: the
  client exists and the unpublished app still serves the authorize flow.
- Any other redirect (for example `...wallhub://oauth/deviantart`) → `redirect_error`, "The
  redirect_uri is not valid".
- No `code_challenge` → "The code_challenge parameter is required."; `plain` → "Only S256 is
  supported."; `response_type=token` → implicit grant not supported.
- **DeviantArt sends the user back to `io.github.bruno0416.wallhub://oauth/deviantart?code=…&state=…&iss=https%3A%2F%2Fwww.deviantart.com`**:
  the registered `scheme:/path` re-serialised as `scheme://path`, plus RFC 9207 `iss`. The engine
  and the app treat both spellings as the same URI (any other authority is refused), the token
  request still sends the registered spelling, and `iss`, when present, must be the authorize
  origin.

**Real sign-in, 2026-12-12 (session 10.1, review build on the emulator, owner's account).** The
owner signed in on DeviantArt's own page in Chrome; the redirect (this time in the registered
single-slash spelling) reached `.review`'s `OAuthRedirectActivity`, the code exchange succeeded and
the screen showed "Connected as <account name>" (name from `/user/whoami`, so the access token was
accepted by the API). After a force stop and relaunch the grant was restored from the Keystore and
still connected. Disconnect showed "Not connected", and after another relaunch it stayed
disconnected (stored copy removed). One `MainActivity` in the task throughout; the redirect
receiver was disabled again after the sign-in. The full logcat of the run contains no
authorization code, access or refresh token, `Bearer` header or account name.

Not verified against the real server: a token refresh (the access token lives one hour; the
refresh path is covered by engine tests), the revocation result (sent best effort, not logged;
check the account's authorized applications on DeviantArt), and every content endpoint (gate
closed).

## Owner configuration

Done: a **Public** client registered on 2026-12-12 (id `86723`, no secret, unpublished app) with
exactly the redirect URI `io.github.bruno0416.wallhub:/oauth/deviantart`; `client_id` set in
`project.toml`.

Remaining before content can be enabled:

1. Keep `licence_gate_open = false` until DeviantArt confirms in writing (support reply or an
   answer on issue #388) that a third-party wallpaper browser may use the API, and the owner
   records the decision (R-04). Then set it to `true`.
2. Done 2026-12-12: real sign-in, restore and disconnect verified (see above). Before any
   release, replace the synthetic fixtures with recorded responses and verify a real refresh.
3. Decide whether a public build may ever offer the sign-in without content; today it cannot
   (`account_testing` is ignored by production release builds).

## Re-check 2026-12-12 (session 08)

- Authentication guide: public clients are documented explicitly — "Public clients omit
  `client_secret` and rely on PKCE for proof of possession"; OAuth 2.1 apps must use `S256`.
  The technical blocker for a mobile app without an embedded secret is gone.
- API License Agreement: unchanged, still "solely for the purpose of enabling the Licensee
  Services to access Sta.sh"; Schedule 1 attribution still not published on the page.
- [Issue #388](https://github.com/wix-incubator/DeviantArt-API/issues/388): still open, no reply.
- The owner has not registered an application (no `client_id`, no whitelisted redirect URI).

Result: the gate stays closed; nothing was implemented in 0.5.0 (implemented behind the closed
gate in v0.6.0, see above).

## Verified facts

### General
- Docs `https://deviantart.readme.io/docs/getting-started` (updated 2026-05-11): DeviantArt & Sta.sh API and oEmbed. "API usage is covered by our API License agreement." "All APIs require that your client sends a User Agent and uses HTTP compression. Clients making requests not doing this will be rejected." Registering an app needs a DeviantArt account (`https://www.deviantart.com/developers/register`).
- API base `https://www.deviantart.com/api/v1/oauth2`; optional header `dA-minor-version` (default 20240701).

### Authentication (docs/authentication, updated 2026-05-08)
- Client types: Confidential (client_id + secret) and Public (browser/mobile; only a client_id; relies on PKCE). "All newly registered applications use OAuth 2.1": PKCE required (S256 only; `plain` not permitted), Implicit grant unavailable, exact redirect URI match, bearer tokens only in the Authorization header or POST body (query-string tokens rejected). Legacy OAuth 2.0 apps keep optional PKCE.
- Grants: Authorization Code (+PKCE) and Client Credentials ("public" endpoints without user authorization). Authorize `https://www.deviantart.com/oauth2/authorize`; token `https://www.deviantart.com/oauth2/token`. Token response: `expires_in` 3600, `access_token`, `token_type` Bearer, `refresh_token`, `scope`. Default scope `basic`. Scopes: basic, browse, collection, comment.manage, comment.post, feed, gallery, message, note, publish, stash, user, user.manage. The implementation requests `basic browse` (see above).

### Endpoints relevant to WallHub
| Endpoint | Facts |
|---|---|
| `GET /browse/tags` | Params `tag` (required), `cursor`, `offset` (0-50000, default 0), `limit` (1-50, default 10), `with_session`, `expand` (`user.watch`). Scope `browse`; grants authorizationCode or clientCredentials. Responses use `has_more` with `next_offset` or `cursor`; no total. Deviation objects expose `is_mature`, `is_downloadable`, `thumbs`, `preview`, `content`, `download_filesize` (field names seen in the OpenAPI schema) |
| `GET /deviation/download/{deviationid}` | "Get the original file download (if allowed)". Scope `browse`. Returns `{src, filename, width, height, filesize}`. Error codes: 1 not found, 2 not downloadable, 3 file not found |
| Other browse endpoints (from llms.txt) | dailydeviations, deviantsyouwatch, home, morelikethis_preview, tags, tags search (autocomplete), topic, topics, toptopics; newest/popular referenced in pagination docs; not read individually |
| oEmbed | `https://backend.deviantart.com/oembed?url=<deviation page URL>` (JSON/XML/JSONP); returns thumbnail/preview URL and author; no auth shown; for link embedding |

### Errors and limits
Errors: 200, 400, 429 ("Rate limit reached or service overloaded"), 500, 503; JSON `error, error_description, error_details?, error_code?`. "We do not operate a fixed request limit ... adaptive rate limiting, allowing short bursts"; on 429 use exponential backoff (1 s, 2 s, 4 s...). 401 is not in the HTTP code list (unauthorized appears as an error type).

### API License Agreement (https://www.deviantart.com/about/policy/api/)
- Licence is "solely for the purpose of enabling the Licensee Services to access Sta.sh" and depositing user materials into Sta.sh (Sta.sh-centric, old wording). No redistribution/sublicensing of the API; no benchmarking. DeviantArt may change rate limits at will; may block or suspend. 30-day termination for convenience by either party; "No payment is necessary". Developer indemnifies; "AS IS".
- Attribution: "Licensee will include the attribution identified in Schedule 1 on any page where DeviantArt Content is displayed or used" but **Schedule 1 text is not present on the fetched page**.
- Nothing explicit about caching, downloading, mobile apps or mature content; no per-image licence grant (images remain the artists' copyright; DeviantArt's own ToS not read).

### GitHub issue #388
`https://github.com/wix-incubator/DeviantArt-API/issues/388` (opened 2026-05-28, open, 0 comments): a third-party iOS developer asks (1) whether the agreement covers browsing and displaying public deviations in a consumer app or separate permission is needed, (2) whether `/deviation/download` is the sanctioned way to save to the device for downloadable deviations and whether non-download-enabled ones must not be saved, (3) mature content only for authenticated users per their own settings, (4) current Schedule 1 / "Powered by DeviantArt" attribution. **No official answer exists.**

## Uncertain
- Whether a wallpaper-browsing app is within the licence (issue #388 shows developers are unsure).
- Schedule 1 attribution wording; production approval/app review for public clients.
- Whether a public client (no secret) may use Client Credentials: examples show a `client_secret`; anonymous browsing may require user login (Authorization Code + PKCE) or a confidential app (secret in APK = leak risk).
- Anonymous mature handling and the `mature_content` parameter on tag browse (unconfirmed); thumbnail CDN hotlink rules; refresh-token lifetime.
- The docs link to `deviantART/DeviantArt-API` issues while #388 is in the `wix-incubator` fork, which may not be monitored.
- No wallpaper filtering (resolution, ratio, orientation) in `browse/tags`; must refine locally from `content` dimensions.

## Capability mapping
See [capabilities](capabilities.md): Native tag browse and cursor/offset pagination; LocalRefinement for resolution/ratio/orientation/format/colour; PerItem `is_mature` and `is_downloadable`; RequiresAuth OAuth; download only through `/deviation/download` when allowed.

## Status and reconsideration
Treat as high legal and approval risk. Reconsider when: written clarification from DeviantArt or an answer on #388 covers the four questions, Schedule 1 is published, or the owner accepts the risk in an ADR. Cancel (move to [excluded](excluded-providers.md)) if permission is refused. Even when open, only user-authenticated PKCE, `browse` scope, no embedded secret, download only where `is_downloadable`.

## Sources (2026-12-10)
https://deviantart.readme.io/docs/getting-started - /docs/authentication - /docs/oembed - /docs/errors - /docs/pagination - /docs/changelog - /reference/browse_tags - /reference/deviation_download - /llms.txt - https://www.deviantart.com/about/policy/api/ - https://github.com/wix-incubator/DeviantArt-API/issues/388

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.5.0](../roadmap/v0.5.0.md)
