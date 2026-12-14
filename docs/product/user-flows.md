# User flows and navigation

This document describes the main user journeys and the navigation model of WallHub as product behaviour, with Mermaid diagrams, so that design, Android and Rust work from the same flows. Screen-level layout is owned by [information architecture](../design/information-architecture.md), [screen inventory](../design/screen-inventory.md) and [interactions](../design/interactions.md); where they differ from this document, the design documents win for layout and this document wins for behaviour. All flows are planned for [v0.1.0](../roadmap/v0.1.0.md) unless stated.

## Navigation model

- Top-level navigation is a bottom navigation bar with two destinations, **Explore** and **Library** (colour search is a colour wheel sheet of the search form), see [information architecture](../design/information-architecture.md) and [android-app](../architecture/android-app.md#5-navigation). A navigation rail for medium and wider windows is not implemented in v0.1.0.
- The **provider drawer** (modal navigation drawer) is opened only from Explore (menu button or edge swipe) and switches the one active provider; there is no "All providers" entry ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)). **Settings** (and About / licences) is reached from the drawer footer as a pushed route.
- Switching between Explore and Library does not clear any provider's preserved state.
- Detail, fullscreen, filter sheet, folder sheet and colour picker are pushed routes or sheets above the current destination; back returns to the exact scroll position.
- Routes (Navigation 3 keys in `app/navigation/Routes.kt`): `Explore` and `Library(section)` as tab roots, `Search`, `WallpaperDetail(summary)`, `CollectionDetail`, `Settings`, `ProviderSettings(providerId)`, `Storage`, `About`; the colour wheel is a sheet of the search form. The active provider is state, not a route. See [android-app](../architecture/android-app.md#5-navigation).

```mermaid
flowchart LR
  Nav[Bottom bar or rail] --> Exp[Explore]
  Nav --> Lib[Library]
  Exp -->|menu button| Drawer[Provider drawer]
  Drawer -->|select provider| Exp
  Drawer -->|footer| Set[Settings]
  Drawer -->|row settings action| Prov
  Exp --> Search[Search and filters]
  Exp --> Detail[Detail]
  Search --> Col[Colour wheel sheet]
  Detail --> Full[Fullscreen and zoom]
  Detail --> Folder[Folder sheet]
  Detail --> Rel[Related results]
  Lib --> Fav[Favorites]
  Lib --> Folders[Folders]
  Lib --> Hist[Download history]
  Lib --> Detail
  Set --> Prov[Provider settings and credentials]
  Set --> About[About and licences]
```

## Flow 1: app start to Wallhaven explore (FR-EXPLORE-001, FR-PROVIDER-010)

```mermaid
flowchart TD
  A[Cold start] --> B[Load prefs: default provider, theme, language, density]
  B --> C{Default provider released?}
  C -- yes --> D[Open Explore for default provider, Wallhaven on fresh install]
  C -- no --> D2[Fallback to Wallhaven and note it in settings]
  D --> E[Skeleton grid]
  D2 --> E
  E --> F[Rust: new query generation, request page 1]
  F --> G{Result}
  G -- items --> H[Fade in thumbnails]
  G -- empty --> I[No-results state]
  G -- offline --> J[Offline state, retry]
  G -- 429 --> K[Rate-limited state, retry-after]
  G -- error --> L[Error state, retry]
```

Notes: no permission dialogs and no key prompts on this path. Language and theme are applied before the first frame.

## Flow 2: provider switching (FR-PROVIDER-006..-009)

```mermaid
sequenceDiagram
  actor U as User
  participant D as Provider drawer (from Explore)
  participant S as State store (per provider)
  participant R as Rust core
  U->>D: open drawer from Explore
  D-->>U: providers with selected, configured, auth-needed marks
  U->>D: select provider B
  D->>S: save snapshot of A (query, filters, sort, seed, cursor, scroll, results, load state)
  S-->>D: snapshot of B or none
  alt snapshot exists
    D-->>U: restore B (chips, filters, sorts, results, scroll)
    opt snapshot older than 30 min
      D-->>U: show updated N min ago hint
    end
  else none
    D->>R: start default query for B
    R-->>U: loading then items or typed error
  end
  Note over S,R: B capabilities replace A capabilities, nothing is shared
```

## Flow 3: search with filters (FR-SEARCH-*)

```mermaid
flowchart TD
  S0[Explore with active provider] --> S1[Tap search bar]
  S1 --> S2[History of this provider]
  S2 --> S3[Type text or tag, optional include and exclude]
  S3 --> S4[Open filter sheet built from capabilities]
  S4 --> S5{Capability level}
  S5 -- Native --> S6[Sent to provider API]
  S5 -- LocalRefinement --> S7[Applied to loaded results, labelled]
  S5 -- RequiresAuth --> S8[Disabled with reason]
  S5 -- Unsupported --> S9[Not shown]
  S6 --> S10[New query generation]
  S7 --> S10
  S10 --> S11[Chips row shows active filters]
  S11 --> S12{User action}
  S12 -- remove chip --> S10
  S12 -- reset all --> S0
  S12 -- scroll --> S13[Next page, same generation]
```

## Flow 4: detail, fullscreen, download (FR-DETAIL-*, FR-DOWNLOAD-*)

```mermaid
flowchart TD
  T[Tap tile] --> D[Detail: preview, metadata, origin, fit badge]
  D --> F[Fullscreen with zoom]
  F --> D
  D --> DL{Download}
  DL --> DUP{Already downloaded?}
  DUP -- yes --> DUPD[Dialog: open, download again, cancel]
  DUP -- no --> P[Progress]
  DUPD -- download again --> P
  P --> V{Validate type and size}
  V -- ok --> M[Move temp file to destination, write history]
  V -- fail --> X[Failed state: retry]
  P -- cancel --> C[Cancelled, partial removed]
  P -- no space --> N[Out-of-space message, cleanup]
  M --> OK[Done: open file]
  X --> P
```

## Flow 5: favorite and folders (FR-LIBRARY-*)

```mermaid
flowchart TD
  D[Detail or grid tile] --> H{Heart}
  H -- on --> FAV[Saved to favorites with metadata snapshot and origin]
  H -- off --> UN[Removed from favorites]
  D --> AF[Add to folder]
  AF --> SH[Sheet with folder checkboxes]
  SH --> NF[New folder]
  SH --> SAVE[Item in selected folders]
  LIB[Library] --> LF[Folders list]
  LF --> REN[Rename]
  LF --> DEL[Delete folder, items kept]
  LIB --> QRY[Sort and local filters: origin, folder, downloaded, orientation]
```

## Flow 6: settings and credentials (FR-SETTINGS-002, FR-PROVIDER-003..-005)

```mermaid
flowchart TD
  A[Drawer row settings action or Settings > Providers] --> B[Provider settings]
  B --> C{Credential state}
  C -- none --> D[Enter key]
  C -- present --> E[Masked, replace or remove]
  D --> F[Test against provider]
  F -- ok --> G[Store in Keystore-backed storage, mark configured]
  F -- 401 --> H[Rejected, not marked valid]
  F -- network --> I[Could not verify, save anyway option]
  G --> J[Unlock RequiresAuth controls, drawer shows configured]
  E --> K[Remove: clear storage and memory, controls disabled]
```

## Flow 7: colour search (FR-COLOR-001..-009)

```mermaid
flowchart TD
  C0[Colour control] --> C1[HEX, RGB or visual picker]
  C1 --> C2{Provider colour capability}
  C2 -- closed set, Wallhaven --> C3[Nearest allowed colour by perceptual distance]
  C3 --> C4[Show chosen and mapped colour, note: nearest available]
  C4 --> C5[Query with mapped colour]
  C5 --> C6[Local refinement by distance to item colors, labelled]
  C2 -- unsupported --> C7[Control hidden or local-only when v0.2.0 extraction exists]
  C6 --> C8[Add to recent colours]
```

## Empty, error and offline matrix

| Situation | Explore | Library | Detail |
|---|---|---|---|
| Offline, nothing cached | Offline state + retry | Works (local) | Cached preview if any, else offline state |
| Offline, cached results in memory | Results stay, banner "offline" | Works | Works with cached images |
| 401 invalid key | Unauthorized state, link to provider settings | Works | Explains key problem |
| 429 | Rate-limited state with retry-after, results kept | Works | Retry later |
| Provider down / schema drift | Error state in that provider's context only | Works | Error state |
| No results | No-results + reset all | Empty-library guidance | n/a |

## Related

[User stories](user-stories.md) - [Requirements](requirements.md) - [Design: interactions](../design/interactions.md) - [Architecture overview](../architecture/overview.md)
