# DeviantArt

DeviantArt has an official OAuth API with browse-by-tag and an artist-controlled download endpoint, but its API licence wording and an unanswered public question leave it unclear whether a consumer wallpaper-browsing app is permitted. This document records the verified API and the unresolved legal points. Status: **conditional, planned for [v0.5.0](../roadmap/v0.5.0.md) only if [R-04](../roadmap/risks.md) is closed**; hidden until then. Not implemented. Research access date: 2026-12-10.

## Verified facts

### General
- Docs `https://deviantart.readme.io/docs/getting-started` (updated 2026-05-11): DeviantArt & Sta.sh API and oEmbed. "API usage is covered by our API License agreement." "All APIs require that your client sends a User Agent and uses HTTP compression. Clients making requests not doing this will be rejected." Registering an app needs a DeviantArt account (`https://www.deviantart.com/developers/register`).
- API base `https://www.deviantart.com/api/v1/oauth2`; optional header `dA-minor-version` (default 20240701).

### Authentication (docs/authentication, updated 2026-05-08)
- Client types: Confidential (client_id + secret) and Public (browser/mobile; only a client_id; relies on PKCE). "All newly registered applications use OAuth 2.1": PKCE required (S256 only; `plain` not permitted), Implicit grant unavailable, exact redirect URI match, bearer tokens only in the Authorization header or POST body (query-string tokens rejected). Legacy OAuth 2.0 apps keep optional PKCE.
- Grants: Authorization Code (+PKCE) and Client Credentials ("public" endpoints without user authorization). Authorize `https://www.deviantart.com/oauth2/authorize`; token `https://www.deviantart.com/oauth2/token`. Token response: `expires_in` 3600, `access_token`, `token_type` Bearer, `refresh_token`, `scope`. Default scope `basic`. Scopes: basic, browse, collection, comment.manage, comment.post, feed, gallery, message, note, publish, stash, user, user.manage. WallHub would request only `browse` (and `basic` if required).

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
