# Wallhaven fixtures

Trimmed copies of real responses from the official API (`https://wallhaven.cc/api/v1/`), captured
2026-12-10 anonymously (no API key), all purity `100`.

| File | Origin |
|---|---|
| `search_page1.json` | `GET /search?q=mountains&purity=100&categories=111&sorting=date_added&page=1` (24 items, unmodified) |
| `search_last_page.json` | derived from `search_page1.json`: 5 items, `current_page == last_page` (synthetic) |
| `search_empty.json` | derived from `search_page1.json`: `data = []`, `total = 0` (synthetic) |
| `search_random.json` | `GET /search?sorting=random&purity=100&categories=111`; `meta.seed` is echoed by the API |
| `search_portrait.json` | `GET /search?ratios=portrait&purity=100`; every item is portrait (native orientation evidence) |
| `detail.json` | `GET /w/<id>` of an item of `search_page1.json` (adds `uploader` and `tags`) |
| `error_401.json` | real body of `GET /search` with an invalid key (HTTP 401); the key used was a dummy |
| `error_429.json` | synthetic: the real 429 body is undocumented; only the status matters |

No credentials appear in any fixture.
