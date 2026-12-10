# Provider compliance checklist

Fill in `docs/providers/<id>.md` with the answers and sources (URL + access date).

- [ ] Official, documented public API exists for the needed operations (no scraping, no private API).
- [ ] Terms of service / API policy allow a free third-party mobile client to search, display
      and download images to the user's device.
- [ ] Authentication model understood; no shared key embedded in the APK; user key optional or
      required as documented.
- [ ] Rate limits and quotas documented; limiter configured below them.
- [ ] Attribution requirements documented and implemented (author, source link, licence).
- [ ] Licence per item handled (`PerItem` capability when it varies); downloads only when permitted.
- [ ] Sensitive-content controls documented; default is safe content.
- [ ] Caching/storage of metadata and thumbnails permitted; retention matches terms.
- [ ] Original-file download permitted; differences between API files and originals documented.
- [ ] Branding: provider names/logos used only as allowed.
- [ ] No bulk download or catalogue mirroring required for any feature.
- [ ] Open uncertainties recorded in `docs/project/open-questions.md`; owner decision obtained
      when material.
