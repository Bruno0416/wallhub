# Provider system

How providers are described and called: the typed capability contract, the support levels, a worked
Wallhaven example, and who owns which state. Binding rules:
[`.agents/rules/providers.md`](../../.agents/rules/providers.md). The permanent single-provider rule:
[ADR-0003](decisions/0003-single-active-provider.md). Per-provider facts and compliance records
live in `docs/providers/<id>.md`. Planned for v0.1.0 (Wallhaven); later providers reuse the same contract.

## 1. Contract

Each provider is a Rust module under `engine::data::providers::<id>/` that exposes a static
`ProviderDescriptor` and implements the `Provider` trait. Registration is a static list in
`ProviderRegistry` (no plugin loading).

```rust
// conceptual, not final code
pub struct ProviderDescriptor {
    pub id: ProviderId,                 // "wallhaven": lowercase kebab, stable forever
    pub display_name: &'static str,
    pub homepage: Url,
    pub auth: AuthModel,                // None | OptionalKey | RequiredKey | OAuthPkce (future)
    pub capabilities: ProviderCapabilities,
    pub attribution: AttributionRules,
    pub limits: ProviderLimits,         // rate limit, page size, max page depth, max query length
    pub hosts: &'static [&'static str], // allowed network hosts (API + CDN); anything else is refused
    pub since: &'static str,            // target version, e.g. "0.1.0"
}

// native `async fn` in trait; the registry dispatches through an enum of the known providers
// (`AnyProvider::Wallhaven(..)`), so no `async_trait` dependency and no `dyn`.
pub trait Provider: Send + Sync {
    fn descriptor(&self) -> &'static ProviderDescriptor;
    async fn search(&self, ctx: &CallCtx, req: PageRequest) -> Result<PageResult, ProviderError>;
    async fn detail(&self, ctx: &CallCtx, id: &ExternalId) -> Result<WallpaperDetail, ProviderError>;
    async fn autocomplete(&self, ctx: &CallCtx, prefix: &str) -> Result<Vec<Suggestion>, ProviderError>; // only if capability != Unsupported
    fn download_source(&self, w: &Wallpaper) -> Result<DownloadSource, ProviderError>;
}
// CallCtx = { http: &HttpClient, cancel: CancelToken, credential: Option<&Redacted<String>>, generation }
```

`PageRequest`/`PageResult` and cursor types are defined in [pagination](pagination.md#1-common-abstraction).
Provider JSON never leaves the module: normalisation produces `WallpaperSummary`/`WallpaperDetail`
(identity `(provider_id, external_id)`). `CallCtx.http` is the shared client
([networking](networking.md)); a provider cannot build its own.

### Capability support levels

| Level | Meaning | UI rendering |
|---|---|---|
| `Native` | The provider API filters/sorts the whole remote catalogue | Normal control |
| `LocalRefinement` | WallHub filters only the results already fetched for this query | Control in a "Refine loaded results" group; copy says it refines what is loaded; may need look-ahead ([pagination](pagination.md)) |
| `RequiresAuth` | Native, but only with a credential | Shown locked with an "Add API key" action when no key; hidden if provider has no key model |
| `PerItem` | Availability/licence differs per wallpaper | Per-item badge/flag; filtering by it is local |
| `Unsupported` | Not available | Control not rendered |

### Capabilities (all typed, all required in the descriptor)

| Capability | Typed detail (conceptual) |
|---|---|
| `text_search` | `{ max_len, operators: Vec<Operator> }` |
| `tags` | `{ include, exclude, tag_detail_on_item }` |
| `autocomplete` | `{ min_prefix, source: Remote|History }` |
| `colors` | `{ mode: AllowedSet(Vec<Rgb>) | Free, max_selected }` |
| `orientation` | `{ values: Portrait|Landscape|Square }` |
| `resolution` | `{ at_least: bool, exact_list: bool }` |
| `aspect_ratio` | `{ allowed: Vec<Ratio> }` |
| `categories` | `Vec<CategoryDef{id, label_key, default_on}>` |
| `content_rating` | `Vec<RatingDef{id, label_key, default_on, requires_auth}>` (NSFW-like off by default) |
| `sorting` | `Vec<SortDef{id, needs_seed, ranges: Option<Vec<Range>>, orders}>` |
| `random` | `{ seeded: bool }` |
| `related` | `{ by: Item|Tags }` |
| `auth` | `AuthModel` plus what each state unlocks |
| `download` | `{ original: Direct|PerItem|None, bulk: false }`; bulk is never allowed |
| `pagination` | `{ kind: PageKind, page_size, max_depth, total: Known|Unknown|None }` |
| `metadata` | which detail fields exist (uploader, tags, source URL, file size, licence) |
| `attribution` | `{ required: bool, fields, link }` rendered by the detail screen |
| `thumbnails` | `{ variants: Vec<ThumbVariant{name,w,h?}> }` |

Each is `Capability<T> { support: Support, detail: T, notes_key }`. A `SearchQuery` containing a
value for an `Unsupported` capability is rejected at the bridge boundary (`InvalidInput`); a
`LocalRefinement` value is split off into the refinement spec and never sent to the provider.

## 2. Wallhaven descriptor (v0.1.0)

Source: <https://wallhaven.cc/help/api>, accessed 2026-12-10 (details in the provider doc).

| Capability | Level | Mapping |
|---|---|---|
| text_search | Native | `q` with operators `+tag -tag @user id:N type:png|jpg like:ID` |
| tags | Native | via `q`; tag list only in detail (`/w/<id>`) |
| autocomplete | Unsupported | no endpoint documented; history suggestions are local app features |
| colors | Native for the 29 allowed hex values; LocalRefinement for any other colour | `colors=<hex>` (single value); see [color-engine](color-engine.md) |
| orientation | LocalRefinement | from `dimension_x/y` of loaded results |
| resolution | Native | `atleast=WxH`, `resolutions=WxH,..` |
| aspect_ratio | Native for landscape ratios; `LocalRefinement` for portrait ratios until a live contract test verifies the API accepts them | `ratios=16x9,16x10,..` |
| categories | Native | `categories` 3-bit mask general/anime/people |
| content_rating | Native for sfw and sketchy; RequiresAuth for nsfw | `purity` 3-bit mask; default `100` |
| sorting | Native | `date_added, relevance, random, views, favorites, toplist` + `order`; `topRange` only with toplist |
| random | Native, seeded | `sorting=random&seed=<6 alnum>` |
| related | Native | `q=like:<id>` |
| auth | OptionalKey | header `X-API-Key`; invalid key yields 401 even on SFW calls |
| download | Native (direct GET of `path`) | no bulk features (Wallhaven FAQ asks not to mass download) |
| pagination | page, 24 per page, totals known | `page`, `meta.last_page`, `meta.total` |
| metadata | summary in search; uploader, tags in detail | |
| attribution | uploader name (detail) and link to the wallpaper page; rules ask to attribute authors | no licence per item |
| thumbnails | `small`, `large`, `original` | `thumbs{}` URLs |

Limits: 45 requests/minute (429 beyond). WallHub's limiter budget is 40/min sustained
([networking](networking.md#rate-limiting)).

### Example request and response

User state: query text `forest`, categories general+anime, sorting toplist 1 month, at least
2400x1080, ratio 9x16, colour `#0066cc`, page 2, key configured.

Portrait `ratios` values are sent only after the live contract test verifies them
([wallhaven](../providers/wallhaven.md)); otherwise the ratio below is a `LocalRefinement`.

```text
GET https://wallhaven.cc/api/v1/search?q=forest&categories=110&purity=100&sorting=toplist&order=desc&topRange=1M&atleast=2400x1080&ratios=9x16&colors=0066cc&page=2
X-API-Key: ***            (header, never in the URL)
```

Provider response (abridged, as documented):

```json
{ "data": [ { "id": "94x38z", "url": "https://wallhaven.cc/w/94x38z", "purity": "sfw", "category": "anime",
    "dimension_x": 2400, "dimension_y": 4267, "ratio": "0.56", "file_size": 1212416, "file_type": "image/jpeg",
    "created_at": "2018-12-14 13:09:12", "colors": ["#0066cc", "#000000"], "path": "https://w.wallhaven.cc/full/94/wallhaven-94x38z.jpg",
    "thumbs": { "large": "https://th.wallhaven.cc/lg/94/94x38z.jpg", "original": "...", "small": "..." } } ],
  "meta": { "current_page": 2, "last_page": 25, "per_page": 24, "total": 586 } }
```

Normalised `PageResult` (what leaves the module):

```text
items:    [WallpaperSummary{ provider_id:"wallhaven", external_id:"94x38z", width:2400, height:4267, purity:Safe,
            category:"anime", file_size:1212416, mime:"image/jpeg", thumb_small/large URLs, source_page_url, palette_hint:[#0066cc,#000000] }]
raw_count: 24        next: Page{n:3}     has_more: Yes       total: Some(586)    seed: None
```

Notes: `meta.per_page` is trusted only as an upper bound; `path` is treated as an opaque URL.
Where the random seed appears in responses is not fully documented, so the core **generates its own
6-character seed** and sends it from page 1 (docs: `seed` is optional, `[a-zA-Z0-9]{6}`); the first
recorded live fixture confirms that page 1 accepts it (verify at implementation, tracked in
[`docs/project/open-questions.md`](../project/open-questions.md)).

## 3. State ownership

| State | Rust | Kotlin | Persisted |
|---|---|---|---|
| Descriptor, capabilities | static | rendered from DTO | no |
| Credential | in-memory `CredentialStore` (set per session) | `KeystoreSecretStore` | Keystore only |
| Feed per `(provider, query_key)`: items, seen ids, cursor, seed, generation, load state | `FeedSession` | view copy | no (cache only) |
| Draft filters, scroll, selected provider | - | ViewModel state (per-provider retention is a v0.2.0 task) | last query in `provider_preferences` |
| Rate limiter, 429 `blocked_until`, daily quota counters | `RateLimiter` per provider | shown as status | counters in `provider_preferences` |
| Preferences (default filters, thumbnail size) | read on demand | edited | `provider_preferences` |

Providers never share a feed, cache key, limiter or seed. Switching provider swaps which feed Kotlin
displays; the previous provider's session stays alive in the background (bounded) so returning is
instant ([pagination](pagination.md), case "return to explored provider").

### Expiry and memory limits

Product expectations: FR-PROVIDER-008/009 in [requirements](../product/requirements.md#fr-provider)
(5 snapshots per provider, 500 loaded items per snapshot, 30-minute hint).

- Max **5 live `FeedSession`s per provider** (LRU) and **12 in total**; each holds at most **500
  summaries** (about 21 Wallhaven pages) plus its dedup set. Beyond 500 items the **oldest loaded
  pages are dropped from memory** and re-served from the query cache or network on scroll-back
  (product hypothesis); the cursor, seed and query are always kept. Under memory pressure (signal
  from Android `onTrimMemory`) all loaded pages are dropped first, queries are kept.
- Sessions live for the app session; they are not released by an idle timer. A session older than
  **30 minutes** carries `updated_at` so the UI shows "updated N min ago"; it is refreshed on the
  user's pull-to-refresh and never silently replaced. Cached page rows older than the page TTL
  (10 minutes) are `stale` ([cache](cache.md)). Process death restores only query, filters, sort,
  seed and scroll anchor (v0.2.0); results are refetched.
- Summaries are about 1 KB each in Rust, so a full session is about 0.5 MB; 12 sessions bound the
  feed memory below 10 MB.

## 4. Adding a provider

Follow [`.agents/workflows/provider-integration.md`](../../.agents/workflows/provider-integration.md)
and [`checklists/provider-compliance.md`](../../.agents/checklists/provider-compliance.md): provider doc
first, then descriptor, fixtures, normaliser tests, query-builder tests per capability, pagination
tests, fixture-server routes. The generic UI needs no change if the descriptor is expressive enough;
if it is not, extend the capability type (with an ADR if it is a contract change), never add
`if provider == ...` to widgets.

## Related

[pagination](pagination.md) · [networking](networking.md) · [color-engine](color-engine.md) · [module-boundaries](module-boundaries.md)
