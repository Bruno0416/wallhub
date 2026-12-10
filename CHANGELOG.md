# Changelog

All notable user-facing changes to WallHub are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Sections are generated from
Conventional Commits at release preparation (`scripts/release/changelog.py`); see
[`docs/release/versioning.md`](docs/release/versioning.md).

## [Unreleased]

### Added

- Explore the Wallhaven catalogue with quick filters, infinite scroll and pull to refresh.
- Search with the filters Wallhaven supports (categories, content, sort, order, resolution,
  ratio, orientation) and recent searches.
- Colour search: Wallhaven's 29-colour palette or any HEX colour matched to its nearest filter.
- Wallpaper details with zoom, real metadata, similar wallpapers and a "fit my screen" estimate.
- Downloads to the gallery (`Pictures/<app>`) without storage permissions, with retry and history.
- Library: favourites, collections and downloads, each item showing its provider.
- Settings: theme, grid density, language (English, Spanish), search history, duplicates,
  image cache, and an optional Wallhaven API key validated before it is stored.
