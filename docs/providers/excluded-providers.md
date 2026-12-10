# Excluded providers

This document lists providers that WallHub will not integrate, with the evidence for each exclusion and what, if anything, would change that. Exclusions are based on official guidelines read on 2026-12-10 or on the absence of a permitted access path; they are product constraints, not quality judgements. Providers that are merely unscheduled are in [alternatives](alternatives.md).

| Provider | Exclusion reason | Evidence | Verification level |
|---|---|---|---|
| Unsplash | API guidelines forbid wallpaper apps | "You cannot replicate the core user experience of Unsplash (unofficial clients, wallpaper applications, etc.)". Also requires hotlinked `photo.urls`, calling the download endpoint, attribution, and says applications should not require users to register for a developer account. Demo 50 req/h, production 1000 req/h | Verified |
| Pexels | API guidelines forbid wallpaper apps | "You may not copy or replicate core functionality of Pexels (including making Pexels content available as a wallpaper app)". Help article: "Can I use the API as a wallpaper app? The simple answer is no ... An app in which the user is served images and invited to download them to their device without any other significant features, is a replication of our service. This includes wallpaper and image gallery apps". Default 200/h, 20,000/month; attribution link required | Verified |
| ArtStation | No public API found; terms prohibit scraping | `https://www.artstation.com/api` returned HTTP 403 to automated fetch; search found no official docs (only third-party scrapers). ToS prohibits to "collect, aggregate, mine, scrape, or otherwise use any content uploaded to the Site for the purposes of publishing, selling, distributing or otherwise making the content available to others to use, download or copy" | Scraping prohibition verified; "no public API" is an unverified negative |
| Apple wallpapers | No API; OS assets with no distribution rights | Apple developer documentation fetch returned a stub and web search found no wallpaper API | Unverified negative |
| Any site requiring HTML scraping, private endpoints or bulk catalogue downloads | Violates permanent product rules | [Scope X14-X16](../product/scope.md), [provider rules](../../.agents/rules/providers.md) | Policy |

## Conditions for reconsideration

- Unsplash and Pexels: only if their guidelines change to permit wallpaper applications, in writing.
- ArtStation, Apple: only if an official public API with terms permitting third-party apps is published.
- Any provider: never via scraping or private APIs.

## Related

[Providers overview](overview.md) - [Alternatives](alternatives.md) - [Compliance checklist](../../.agents/checklists/provider-compliance.md)
