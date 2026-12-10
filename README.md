# WallHub

WallHub is a private Android app for discovering, searching, organizing and downloading
wallpapers from independent providers, each explored on its own through its official API.
Wallhaven is the default provider.

> **Status: foundation stage.** There is no application code yet. The repository holds
> governance, product and architecture documentation, CI/CD infrastructure and brand
> exploration. The first functional version, `v0.1.0`, is planned but not released.
> Real state: [`docs/project/status.md`](docs/project/status.md).

## Planned stack

| Area | Choice |
|---|---|
| Platform | Android (first and only target for now) |
| UI | Flutter + Dart with the [`morph_expressive`](https://pub.dev/packages/morph_expressive) design system |
| Core | Rust, embedded in the app |
| Bridge | Flutter Rust Bridge |
| Local data | SQLite (owned by the Rust core) |

No WallHub account, no WallHub backend, no cloud sync. Provider credentials are optional and
stay on the device.

## Repository map

| Path | Contents |
|---|---|
| [`AGENTS.md`](AGENTS.md), [`.agents/`](.agents/) | Rules and procedures for coding agents and contributors |
| [`docs/`](docs/README.md) | Product, architecture, data, providers, design, engineering, release, project status |
| [`design/`](design/) | Brand brief and design tooling (logo rounds in progress) |
| [`.github/`](.github/), [`scripts/`](scripts/) | CI/CD workflows, release automation and their tests |
| [`project.toml`](project.toml) | Project stage (`bootstrap` / `app`) read by CI |

## Working on the repository

Read [`AGENTS.md`](AGENTS.md) and [`CONTRIBUTING.md`](CONTRIBUTING.md). Local infrastructure
checks: `scripts/ci/run_infra_checks.sh`.

## Licence

Proprietary. All rights reserved. No open-source licence has been granted.
