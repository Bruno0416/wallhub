//! Pure rules of hidden tags (content preferences): normalisation, validation and matching.
//!
//! A hidden tag matches a wallpaper tag only when both normalise to the same text (or carry the
//! same provider tag id): never by substring, so hiding `portrait` does not hide
//! `portrait display`. Design: ADR-0029 (docs/architecture/decisions/0029-hidden-tags.md) and
//! docs/product/hidden-tags.md.

use std::collections::{HashMap, HashSet};

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ErrorKind, HiddenTag, ProviderId, TagRef};

/// Longest hidden tag name, in characters, after normalisation.
pub const MAX_TAG_CHARS: usize = 64;
/// Most hidden tags a user can keep.
pub const MAX_HIDDEN_TAGS: usize = 200;

/// Lower-cased, trimmed, inner whitespace collapsed to one space. Unicode-aware lower-casing; no
/// other folding (accents and punctuation are kept, so distinct tags stay distinct).
pub fn normalize(raw: &str) -> String {
    raw.split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .to_lowercase()
}

/// Validates a display name and returns `(display, normalized)`.
///
/// Errors: `InvalidInput` when the name is empty, longer than [`MAX_TAG_CHARS`], contains a
/// control character or a double quote (no provider can encode it as one term), or starts with
/// `+`, `-` or `@` (search operators: Wallhaven would read them as such, not as part of the tag).
pub fn validate(raw: &str) -> CoreResult<(String, String)> {
    let display = raw.split_whitespace().collect::<Vec<_>>().join(" ");
    let normalized = display.to_lowercase();
    if normalized.is_empty() || normalized.chars().count() > MAX_TAG_CHARS {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "a hidden tag has 1 to 64 characters",
        ));
    }
    if normalized.starts_with(['+', '-', '@']) {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "a hidden tag cannot start with +, - or @",
        ));
    }
    if normalized.chars().any(|c| c.is_control() || c == '"') {
        return Err(CoreError::new(
            ErrorKind::InvalidInput,
            "illegal character in hidden tag",
        ));
    }
    Ok((display, normalized))
}

/// The hidden tags that apply to one provider's feed, ready for matching.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct TagExclusions {
    /// Normalised names, in a stable order (as listed by the user).
    names: Vec<String>,
    name_set: HashSet<String>,
    /// Provider tag ids (only from hidden tags scoped to this provider).
    ids: HashSet<String>,
    /// Normalised name of each id in [`Self::ids`].
    id_names: HashMap<String, String>,
    /// The exact tag the feed searches for: never hides an item, whatever else is hidden.
    exempt_id: Option<String>,
}

impl TagExclusions {
    /// Exclusions of `provider_id` from `tags`: enabled entries that are global or scoped to it.
    pub fn for_provider(tags: &[HiddenTag], provider_id: &str) -> Self {
        let mut out = Self::default();
        for t in tags.iter().filter(|t| t.enabled) {
            let applies = t.provider_id.as_deref().is_none_or(|p| p == provider_id);
            if !applies {
                continue;
            }
            if out.name_set.insert(t.normalized.clone()) {
                out.names.push(t.normalized.clone());
            }
            if t.provider_id.is_some()
                && let Some(id) = t.tag_id.as_ref().filter(|id| !id.is_empty())
            {
                out.ids.insert(id.clone());
                out.id_names.insert(id.clone(), t.normalized.clone());
            }
        }
        out
    }

    pub fn is_empty(&self) -> bool {
        self.names.is_empty() && self.ids.is_empty()
    }

    pub fn len(&self) -> usize {
        self.names.len()
    }

    /// Normalised names in the user's order.
    pub fn names(&self) -> &[String] {
        &self.names
    }

    /// True when any of `tags` is hidden (same normalised name, or same tag id). The searched
    /// exact tag ([`Self::lift_searched`]) is never a reason to hide an item.
    pub fn hides(&self, tags: &[TagRef]) -> bool {
        tags.iter()
            .filter(|t| self.exempt_id.is_none() || t.id != self.exempt_id)
            .any(|t| {
                self.name_set.contains(&normalize(&t.name))
                    || t.id.as_ref().is_some_and(|id| self.ids.contains(id))
            })
    }

    /// Drops the entries the user is explicitly searching for (a hidden tag typed as the search
    /// text, required as a tag, or picked as the exact tag), so that search is not emptied by its
    /// own exclusion. An exact tag id is exempt from matching (its items keep that tag) and lifts
    /// the hidden entry stored with that id. Returns the lifted names (never ids), in order.
    pub fn lift_searched(
        &mut self,
        text: &str,
        required: &[String],
        tag_id: Option<&str>,
        tag_name: Option<&str>,
    ) -> Vec<String> {
        let mut searched: HashSet<String> = required.iter().map(|t| normalize(t)).collect();
        let text = normalize(text);
        if !text.is_empty() {
            searched.insert(text);
        }
        if let Some(name) = tag_name {
            searched.insert(normalize(name));
        }
        if let Some(id) = tag_id {
            if let Some(name) = self.id_names.get(id) {
                searched.insert(name.clone());
            }
            self.ids.remove(id);
            self.exempt_id = Some(id.to_string());
        }
        let mut lifted = Vec::new();
        self.names.retain(|n| {
            if searched.contains(n) {
                lifted.push(n.clone());
                false
            } else {
                true
            }
        });
        for n in &lifted {
            self.name_set.remove(n);
        }
        self.id_names.retain(|_, n| !lifted.contains(n));
        self.ids.retain(|id| self.id_names.contains_key(id));
        lifted
    }
}

/// True when `provider_id` is the scope of `tag` or the tag is global.
pub fn applies_to(tag: &HiddenTag, provider_id: &ProviderId) -> bool {
    tag.provider_id.as_ref().is_none_or(|p| p == provider_id)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn hidden(name: &str, provider: Option<&str>, id: Option<&str>, enabled: bool) -> HiddenTag {
        HiddenTag {
            id: 1,
            name: name.to_string(),
            normalized: normalize(name),
            provider_id: provider.map(str::to_string),
            tag_id: id.map(str::to_string),
            enabled,
            created_at: 0,
        }
    }

    fn tag(name: &str, id: Option<&str>) -> TagRef {
        TagRef {
            id: id.map(str::to_string),
            name: name.to_string(),
        }
    }

    #[test]
    fn normalisation_is_case_and_space_insensitive_and_unicode_aware() {
        assert_eq!(normalize("  Long   Hair "), "long hair");
        assert_eq!(normalize("ÉTÉ"), "été");
        assert_eq!(normalize("\tfoo\nbar"), "foo bar");
    }

    #[test]
    fn validation_rejects_empty_long_quote_and_control() {
        assert!(validate("   ").is_err());
        assert!(validate(&"a".repeat(65)).is_err());
        assert!(validate("say \"hi\"").is_err());
        assert!(validate("a\u{7}b").is_err());
        assert_eq!(
            validate("  Street  Photography ").unwrap(),
            ("Street Photography".into(), "street photography".into())
        );
        assert_eq!(validate("日本").unwrap().1, "日本");
    }

    #[test]
    fn matching_is_exact_never_by_substring() {
        let ex = TagExclusions::for_provider(&[hidden("Portrait", None, None, true)], "wallhaven");
        assert!(ex.hides(&[tag("portrait", None)]));
        assert!(ex.hides(&[tag("  PORTRAIT ", None)]));
        assert!(!ex.hides(&[tag("portrait display", None)]));
        assert!(!ex.hides(&[tag("portraits", None)]));
        assert!(!ex.hides(&[]));
    }

    #[test]
    fn scope_enabled_flag_and_ids() {
        let tags = [
            hidden("model", None, None, true),
            hidden("fashion", Some("alpha-coders"), Some("42"), true),
            hidden("celebrity", Some("wallhaven"), None, true),
            hidden("photoshoot", None, None, false),
        ];
        let ac = TagExclusions::for_provider(&tags, "alpha-coders");
        assert_eq!(ac.names(), ["model", "fashion"]);
        assert!(ac.hides(&[tag("Different name", Some("42"))]));
        assert!(!ac.hides(&[tag("photoshoot", None)]));
        let wh = TagExclusions::for_provider(&tags, "wallhaven");
        assert_eq!(wh.names(), ["model", "celebrity"]);
        assert!(!wh.hides(&[tag("x", Some("42"))]));
    }

    #[test]
    fn duplicates_collapse() {
        let tags = [
            hidden("Model", None, None, true),
            hidden("model", Some("wallhaven"), None, true),
        ];
        assert_eq!(TagExclusions::for_provider(&tags, "wallhaven").len(), 1);
    }

    #[test]
    fn a_searched_hidden_tag_is_lifted_for_that_search() {
        let tags = [
            hidden("portrait", None, None, true),
            hidden("model", Some("alpha-coders"), Some("7"), true),
        ];
        let mut ex = TagExclusions::for_provider(&tags, "alpha-coders");
        let lifted = ex.lift_searched(" Portrait ", &[], None, None);
        assert_eq!(lifted, ["portrait"]);
        assert_eq!(ex.names(), ["model"]);
        let mut ex = TagExclusions::for_provider(&tags, "alpha-coders");
        let lifted = ex.lift_searched("", &[], Some("7"), Some("Model"));
        assert_eq!(lifted, ["model"]);
        assert!(!ex.hides(&[tag("other", Some("7"))]));
        let mut ex = TagExclusions::for_provider(&tags, "alpha-coders");
        assert!(ex.lift_searched("sunset", &[], None, None).is_empty());
        assert_eq!(ex.len(), 2);
    }

    #[test]
    fn names_starting_with_search_operators_are_refused() {
        for bad in ["-", "@", "+", "--", "-anime", "@artist", "+ tag"] {
            assert!(validate(bad).is_err(), "{bad}");
        }
        assert!(validate("c++").is_ok());
        assert!(validate("e-mail").is_ok());
    }
}
