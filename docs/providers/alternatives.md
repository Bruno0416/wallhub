# Alternative provider candidates

This document records providers that were evaluated but are not scheduled in any version, with what is verified, why they are not planned and the conditions under which they could be reconsidered. They are not excluded permanently like those in [excluded providers](excluded-providers.md), but nothing here may be implemented without an owner decision and a completed compliance review. Research access date: 2026-12-10.

## ArtPexels and NexWall (moved)

Both were adopted in v0.4.0 (decision D-0403) for viewing with the user's own key, downloads off,
and retired in v0.5.0 (decision D-0501); see [ArtPexels](artpexels.md), [NexWall](nexwall.md) and
the [licence audit](license-audit.md).
The 2026-12-10 evaluation found NexWall only through a third-party listing; the operator's portal,
pricing and licence pages were read on 2026-12-11.

## ArtStation

**Status:** evaluating, not committed to any version (decision D-0405). No official public API was
found and its terms prohibit collecting content "for the purposes of publishing, selling,
distributing or otherwise making the content available to others to use, download or copy"
(see [excluded providers](excluded-providers.md)). Reconsider only if an official, authorised
access mechanism appears; never scraping or private APIs.

## Evaluation criteria for any new candidate

1. Official, documented API or published catalogue; no scraping.
2. Terms allow a third-party personal app and downloads, or the operator confirms it.
3. Keys are per-user or optional; nothing must be embedded in the APK.
4. Per-item licence or credit information is available or the policy is clear.
5. Capabilities add value without breaking ADR-0003 (it adds a provider; it never merges results).

## Related

[Providers overview](overview.md) - [Excluded providers](excluded-providers.md) - [Integration guide](integration-guide.md)
