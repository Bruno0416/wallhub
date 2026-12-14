# Store readiness

Research for a future public distribution of the app outside Google Play. **Nothing here has been
requested, registered, paid or published.** The repository stays private; no release exists.
Research date: 2026-12-12 (session 10). Every requirement below cites the page it was read on;
anything a page did not state is listed as **not verified**, never assumed.

## Summary

| Store | Cost | Developer verification | Source requirement | Status |
|---|---|---|---|---|
| Orion Store | None stated | None stated by Orion; Android developer verification applies to the APK itself (see below) | Submission is "from its GitHub, GitLab or Codeberg page": a public repository page with releases | Not eligible while the repository is private |
| F-Droid | Free | None | FLOSS licence, built by F-Droid from public source, no proprietary dependencies | GPL-3.0-only public repository since 0.7.0; F-Droid would build from source (not submitted) |
| IzzyOnDroid | Free | None | FLOSS licence, public repository, about 30 MB per app; opposed to apps created in part with generative AI | Public and GPL-3.0-only since 0.7.0; still not eligible: about 30 MB APK and the AI policy |
| Accrescent | Not stated | Not verified (developer console access) | Closed source accepted | Possible later; store not yet stable |
| GitHub Releases (direct) | Free | Android developer verification for users on certified devices from 2027 | A public repository (or a public releases-only repository) for anonymous downloads | Ready once signing and a public home exist |

**Recommendation.** Do not pick a store yet. The three blocking decisions are the same for every
channel: (1) the production signing key with its backup ([android signing](../release/android-signing.md)),
(2) a public home for the APKs (open-source the repository, or a public releases-only repository),
and (3) the Android developer verification account type. With those settled, direct distribution
through GitHub Releases is the simplest first channel, and Orion Store can list it from that public
page. F-Droid and IzzyOnDroid require open-sourcing with a FLOSS licence first; IzzyOnDroid's AI
policy probably excludes this app regardless. Accrescent fits a closed-source app but is not stable
yet.

## Android developer verification

Source: <https://developer.android.com/developer-verification> and its guides and FAQ (read 2026-12-12).

- **What it is.** Apps installed on certified Android devices must come from a verified developer
  who registered the package name. It is separate from publishing on Google Play.
- **Timeline.** Protections began on **2026-09-30** in Brazil, Indonesia, Singapore and Thailand
  for apps installed from participating stores; Google "will continue rolling out user
  protections globally in 2027". No global date is published.
- **Consoles.** Developers who distribute only outside Play use the **Android Developer Console**
  (ADC). Developers already on Play can manage everything from the **Play Console** (apps using
  Play App Signing are registered automatically). Distributing outside Play does **not** need a
  Play Console account.
- **Full distribution account.** One-time **US$25** fee; individuals submit a government photo ID
  and a proof of address, plus an email and a phone number verified by one-time password.
  Organizations also need a D-U-N-S number (free, up to 28 days to obtain).
- **Limited distribution account.** No ID and no fee; apps can be shared with **up to 50
  devices**. Can be upgraded to full distribution later, not the reverse.
- **Package registration.** Enter the package name and the SHA-256 fingerprint of the signing
  certificate; prove ownership by uploading an APK signed with that key and carrying a challenge
  snippet in its assets. Several keys per package are possible. **A lost signing key cannot
  register its packages.**
- **Exemptions.** `adb install` works without registration (development and testing). Users can
  still install apps from unverified developers through a one-time "advanced flow" (developer
  options, anti-coaching check). Alternative app stores keep working; for verified developers users
  see no change.

**What applies to this app.** For the owner and testers (up to 50 devices) a limited distribution
account is enough and free. A public release to more people needs a full distribution account
(US$25, government ID) before the global roll-out reaches the users' regions. The package to
register is the stable application id `io.github.bruno0416.wallhub` with the production key's
SHA-256. The `.review` and `.dev` packages are for the owner's devices only (installed through
`adb`, exempt).

**What can be prepared now without paying.** Create the production key and its backups; record
its SHA-256; keep the application id unchanged; open a limited distribution account when testers
beyond `adb` are needed.

## Orion Store

Sources: <https://orionstore.io/>, <https://orionstore.io/faq/>,
<https://github.com/RookieEnough/Orion-Store>, <https://github.com/RookieEnough/Orion-Data> (read
2026-12-12).

Verified:

- Free, open-source (GPL-3.0) store client; no user account; the catalogue is public data in the
  Orion-Data repository (`apps.json`, mirrors, release notes); builds and catalogue updates run as
  public GitHub workflows.
- Asking for an app: "Use the Submit app button inside Orion. You can send an app straight from its
  GitHub, GitLab or Codeberg page. You can also open an issue on the Orion-Data repo."
- Apps are approved before they go live ("Once approved and live in the store"), and approved
  developers can get a badge for their README.
- The client resolves downloads from the app's releases and lets users run a VirusTotal check
  before installing. The catalogue includes open-source apps and "exclusive builds".

Not verified (no public page states them; the submission form is inside the client and
`orionstore.io/submit/` returned 404): a developer registration or fee (none is mentioned anywhere),
whether closed-source apps are accepted, licence, screenshot, privacy-policy or changelog
requirements, signing requirements, how the application id is checked, review criteria, and the
content policy. Ask the maintainers through an Orion-Data issue before relying on any of them.

Answers to the session questions, as far as verified:

| Question | Answer |
|---|---|
| Developer registration / Play Console / Android Developer Console | Not required by Orion (none mentioned). Android developer verification still governs installs on certified devices. |
| Cost | None mentioned |
| Public repository | Yes in practice: submission is from a public GitHub, GitLab or Codeberg page |
| Closed source / open-source licence | Not verified |
| APKs from GitHub Releases | Yes: the client resolves releases of the listed repository |
| Stable public release | Not verified; a public release asset is needed for the client to download |
| Screenshots, privacy policy, changelog | Not verified (release notes are part of its data) |
| Production signing | Not verified by Orion; required anyway so updates install over earlier versions |
| Updates | Read from the repository's releases |
| Application id check | Not verified |
| Review / approval | Yes, apps are approved before going live |
| Content policy | Not verified |

### Orion Store listing checklist (session 11, v0.7.0)

Additional facts read on 2026-12-12 from the public catalogue file `apps.json` in
<https://github.com/RookieEnough/Orion-Data>: each entry carries `id`, `name`, `description`,
`icon`, `downloadUrl`, `repoUrl`, `packageName`, `category`, `platform`, `author`, `screenshots`,
`githubRepo`, `version`, `latestVersion`, `size`, `releaseKeyword` and `officialSite`; APK assets
are picked from the repository's GitHub Releases by `releaseKeyword`. Wallpaper apps are already
listed (for example Paperize and Wall You). No licence rule was found. Requests go through an
Orion-Data issue or the in-app "Submit app" form. **Nothing was submitted.**

Checklist before any request (all owner decisions; none is done):

| Item | State for v0.7.0 |
|---|---|
| Public repository (or public releases-only repository) | Missing: `wallhub` and both library repositories are private |
| Licence chosen for the app and for the two libraries | Missing (owner decision) |
| Production signing key + backup, certificate SHA-256 recorded | Missing; the validation APK is debug-signed and must never be distributed |
| GitHub Release with an APK asset whose name matches a stable `releaseKeyword` (e.g. `app-<version>.apk`) | Missing; no release exists |
| Application id `io.github.bruno0416.wallhub` | Ready (stable, never follows the product name) |
| Icon (512 px PNG) and phone screenshots | Assets exist in `design/`; screenshots must avoid people and third-party branding |
| Short description, category (Wallpapers / Personalization), author | Draft text only |
| Privacy statement (no account, no tracking, data on device, provider requests) | Text exists in About; a public page is missing |
| Android developer verification for certified devices | Owner decision (see above) |
| Provider terms reviewed for public distribution (Wallhaven, Alpha Coders API licence) | Re-check before publishing; Alpha Coders key is per user, never bundled |

## F-Droid

Source: <https://f-droid.org/docs/Inclusion_Policy/>. Every app must be FLOSS (GPL, Apache and
other DFSG/FSF/OSI-approved licences), F-Droid builds it from the published source, dependencies
must be built from source or come from trusted Maven repositories, proprietary tracking and
advertising are reviewed as anti-features, and each app needs its own application id. Free; no
developer verification. **Requires** making the repository (including the Rust engine and both
library repositories) public under a FLOSS licence and a reproducible build of the Rust core.

## IzzyOnDroid

Sources: <https://izzyondroid.org/docs/general/AppInclusionPolicy/> (via search summary),
<https://gitlab.com/IzzyOnDroid/repo> (now archived, requests moved to
<https://codeberg.org/IzzyOnDroid/repodata>). Requires a libre licence and public source, rejects
trackers, reserves about 30 MB per app (per-ABI APKs are the usual workaround), and states it is
"strongly opposed to apps which are fully or in part created by generative AI tools". The current
review APK is about 90 MB with two ABIs (debug); even a split release is likely near the limit.
Free.

## Accrescent

Sources: <https://accrescent.app/faq>, <https://accrescent.app/docs/guide/appendix/requirements/>.
Apps do **not** need to be open source. Developers upload built and signed apps through the
Accrescent Developer Console; Accrescent never signs or builds them. Requirements include APK
signature scheme v2 or later, Google Play's target SDK rules (apps are removed, not hidden, when
they fall behind) and an APK set of at most 1 GiB. There is no ETA for a stable release. Console
access conditions and cost: not verified.

## GitHub Releases (direct)

Distribution as APK assets on GitHub Releases is the channel used since 0.7.0
([release process](../release/release-process.md)): the repository is public, so release assets
download anonymously, with notes, checksums and the certificate SHA-256. Updates
are manual unless a store client (Orion Store, Obtainium) tracks the releases. Android developer
verification applies to users on certified devices as above.

## Signing

The plan in [android signing](../release/android-signing.md) and
[ADR-0020](../architecture/decisions/0020-release-signing.md) stands: one permanent RSA-4096 key,
generated offline by the owner, two encrypted offline backups plus the passwords in a password
manager, the SHA-256 pinned, review builds signed with the debug key and never distributed. Do not
create the key until the backup plan is in place; the same key's SHA-256 is what Android developer
verification registers, and a lost key cannot be recovered there either. The `.review` package and
the debug key stay separate from production.

## Listing draft

| Field | Value |
|---|---|
| App name | WallHub (`project.toml` `[product] name`) |
| Package id | `io.github.bruno0416.wallhub` |
| Short description | Discover, search and collect wallpapers from independent sources — private by design. |
| Full description | WallHub brings wallpapers from Wallhaven and Alpha Coders into one calm, expressive app. Explore each source on its own terms with its real filters, find walls that fit your screen, search by colour, and keep favourites, collections and downloads in one local library that always shows where each image came from. No account, no tracking, no ads: everything stays on your device. |
| Category | Personalization / Wallpapers |
| Icon, brand | The approved P3 logo and palette ([brand](../design/brand.md)); no other branding |
| Screenshots | From the review QA sets (`build/qa/`), retaken on the release build |
| Feature graphic | Only where a store asks for one; derived from the brand assets |
| Changelog | [CHANGELOG.md](../../CHANGELOG.md) |
| Privacy policy | Needed by most stores; to write (no data leaves the device except requests to the chosen provider) |
| Attribution | Per-provider credits and licences shown in the app ([licence audit](../providers/license-audit.md)) |
| Source URL / Download URL | To decide (repository is private) |
| Minimum Android | Android 10 (API 29) |
| ABIs | `arm64-v8a`, `x86_64` |
| Version | From `project.toml` at release time |

DeviantArt must not appear in any listing while its licence gate is closed
([DeviantArt](../providers/deviantart.md)).
