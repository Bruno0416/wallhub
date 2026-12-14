# Glossary

This glossary fixes the meaning of the terms used across WallHub documentation, code and UI so that product, architecture and provider documents use one vocabulary. When a term here conflicts with another document, this glossary or the linked reference document wins and the other document must be corrected.

| Term | Definition |
|---|---|
| Provider | An independent remote wallpaper source with an official API or published catalogue (e.g. Wallhaven). Identified by a stable lowercase kebab id (`wallhaven`, `alpha-coders`). |
| Active provider | The single provider shown in the exploration context ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)). |
| Exploration context | The Explore and Search screens, which always show one remote provider. The library is not an exploration context. |
| Federated search | Querying several providers at once and merging results. Permanently excluded. |
| Provider descriptor | Static Rust declaration of a provider: id, name, auth model, capabilities, sorts, categories, rate limits, attribution rules. See [provider-system](../architecture/provider-system.md). |
| Capability | A feature a provider may offer (text search, exact resolution, colour filter...) declared with a support level. The UI renders controls from capabilities only. |
| Support level | `Native` (provider honours it server-side), `LocalRefinement` (applied by WallHub to already-loaded results only), `RequiresAuth` (available only with credentials), `PerItem` (depends on each item, e.g. licence or downloadability), `Unsupported`. |
| Local refinement | Filtering or re-ranking of results already fetched. Always labelled as refining loaded results; never presented as a whole-catalogue search. |
| Chip | A Material 3 filter/assist chip representing one active filter or option. |
| Query | The normalized combination of text, filters and sort for one provider. |
| Query generation | An id assigned by Rust to each (provider, normalized query) start; responses from older generations are discarded. |
| Pagination model | One of page, offset, cursor, seeded, static, none ([pagination](../architecture/pagination.md), ADR-0017). |
| Seed | Value that makes a "random" sort stable across pages (Wallhaven `seed`). Persisted for the lifetime of the query. |
| Content state / Load state | Content state: initial-empty, items, no-results. Load state: idle, initial loading, loading more, refreshing, error, end reached. Kept separate. |
| External id | The provider's own identifier of a wallpaper. Identity of a remote wallpaper is `(provider_id, external_id)`. |
| Origin | The provider a wallpaper comes from; always displayed. |
| Library | Local, shared collection of favorites, folders and download history across providers, stored in SQLite. |
| Favorite | A wallpaper marked by the user in the library. |
| Folder | A user-created named collection; an item may be in several folders. |
| Original | The full-resolution file as published by the provider (e.g. Wallhaven `path`), as opposed to thumbnails and previews. |
| Thumbnail / preview | Smaller images used for grids and detail, fetched by Rust into the bounded disk cache ([ADR-0018](../architecture/decisions/0018-image-loading-and-thumbnail-cache.md)). |
| Fit my screen | Advisory computation of how well an image matches the device's screen (crop %, upscaling, quality). Never edits files. |
| Crop % | Fraction of the image that is cut when it covers the screen: `1 - min(ai, ad) / max(ai, ad)` ([requirements](requirements.md#fr-device-fit-my-screen)). |
| Upscaling factor | Cover scale `s = max(Wd/Wi, Hd/Hi)`; above 1 the image is enlarged. |
| Nearest allowed colour | For providers with a closed colour set (Wallhaven's 29), the allowed colour with the smallest perceptual distance to the chosen one. |
| Dominant colour | Colour(s) extracted from an image by the Rust colour engine. |
| Classification | Locally computed tag such as AMOLED, dark, light, vibrant, pastel, monochrome, warm, cool, high contrast. Heuristic. |
| Sensitive content | Provider-defined mature categories (Wallhaven purity sketchy/NSFW). Off by default. |
| Credential | A user-supplied API key or token for a provider; stored in Android Keystore-backed secure storage. |
| BYO key | "Bring your own key": the user obtains a personal key from the provider (Alpha Coders). WallHub ships no shared key. |
| Material 3 Expressive | The Material design language, implemented in Jetpack Compose (`androidx.compose.material3`), used for all UI ([android-design-system](../design/android-design-system.md)). |
| JNI bridge | The Kotlin to Rust bridge: four JNI functions exchanging JSON envelopes ([rust-integration](../architecture/rust-integration.md)). |
| MVP functional | The state in which every v0.1.0 exit criterion is met with evidence ([v0.1.0](../roadmap/v0.1.0.md#what-mvp-functional-means)). |
| Foundation | Session 01: governance, documentation and CI skeleton before any app code ([session 01](../roadmap/session-01-foundation.md)). |
| Bootstrap mode / app mode | Project stage in `project.toml`: no app code yet (bootstrap) vs app present (app). |
| Candidate | The permanent integration branch; promoted to `main` automatically when gates pass ([release process](../release/release-process.md)). |
| PASS / FAIL / BLOCKED / NOT APPLICABLE | The only honest statuses for checks and evidence. |

## Related

[Vision](vision.md) - [Requirements](requirements.md) - [Provider overview](../providers/overview.md)
