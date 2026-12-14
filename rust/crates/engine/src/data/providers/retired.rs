//! Providers that were offered in an earlier version and then removed: CalyxOS Wallpapers
//! (v0.4.0, decision D-0401) and NASA SVS, Wallpapers.com, ArtPexels and NexWall (v0.5.0,
//! decision D-0501 in docs/project/decisions.md).
//!
//! A retired provider is never browsable: it is not in the registry, not in the drawer and has
//! no settings. What remains is what the user's own library needs: its display name (origin of
//! saved items) and the image hosts its saved items point to, so library thumbnails and the
//! viewer keep working for favourites and folders. Credentials are never sent to these hosts.
//!
//! A provider whose terms forbid keeping its images once it is no longer used declares no image
//! host: its saved items show the placeholder and the source link only (NexWall, whose licence
//! is display-only through its API and requires withdrawn content to disappear within 7 days).

use url::Url;

/// An https host and the path prefix under which a retired provider published images.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ImageHost {
    pub host: &'static str,
    pub path_prefix: &'static str,
}

#[derive(Debug)]
pub struct RetiredProvider {
    pub id: &'static str,
    pub display_name: &'static str,
    pub website_url: &'static str,
    /// Hosts saved images may still be loaded from. Empty: images are never fetched again.
    pub image_hosts: &'static [ImageHost],
    /// Whether the provider's terms authorised saving originals while it was active. Only then
    /// may a file already received and verified before the retirement still be published
    /// (commit-only retry, no network request). Nothing is ever downloaded again.
    pub downloads_were_authorised: bool,
}

pub static RETIRED: &[RetiredProvider] = &[
    RetiredProvider {
        id: "calyxos",
        downloads_were_authorised: true,
        display_name: "CalyxOS Wallpapers",
        website_url: "https://calyxos.gitlab.io/wallpapers/",
        image_hosts: &[ImageHost {
            host: "calyxos.gitlab.io",
            path_prefix: "/wallpapers/",
        }],
    },
    RetiredProvider {
        id: "nasa-svs",
        downloads_were_authorised: true,
        display_name: "NASA SVS",
        website_url: "https://svs.gsfc.nasa.gov/",
        image_hosts: &[
            ImageHost {
                host: "assets.science.nasa.gov",
                path_prefix: "/content/dam/science/cds/svs/",
            },
            ImageHost {
                host: "svs.gsfc.nasa.gov",
                path_prefix: "/vis/",
            },
        ],
    },
    RetiredProvider {
        id: "wallpapers-com",
        downloads_were_authorised: false,
        display_name: "Wallpapers.com",
        website_url: "https://wallpapers.com",
        image_hosts: &[
            ImageHost {
                host: "wallpapers.com",
                path_prefix: "/images/",
            },
            ImageHost {
                host: "www.wallpapers.com",
                path_prefix: "/images/",
            },
        ],
    },
    RetiredProvider {
        id: "artpexels",
        downloads_were_authorised: false,
        display_name: "ArtPexels",
        website_url: "https://artpexels.com",
        image_hosts: &[
            ImageHost {
                host: "artpexels.com",
                path_prefix: "/thumbnails/",
            },
            ImageHost {
                host: "artpexels.com",
                path_prefix: "/uploads/",
            },
            ImageHost {
                host: "www.artpexels.com",
                path_prefix: "/thumbnails/",
            },
            ImageHost {
                host: "www.artpexels.com",
                path_prefix: "/uploads/",
            },
        ],
    },
    RetiredProvider {
        id: "nexwall",
        downloads_were_authorised: false,
        display_name: "NexWall",
        website_url: "https://nexwall.kodnextech.com",
        // Display-only licence with a 7-day withdrawal rule: no image is fetched any more.
        image_hosts: &[],
    },
];

pub fn retired(id: &str) -> Option<&'static RetiredProvider> {
    RETIRED.iter().find(|r| r.id == id)
}

impl RetiredProvider {
    /// True when `url` is an https image URL of this provider's former hosts.
    pub fn is_image_url(&self, url: &str) -> bool {
        let Ok(u) = Url::parse(url) else {
            return false;
        };
        u.scheme() == "https"
            && u.port().is_none()
            && u.username().is_empty()
            && u.password().is_none()
            && u.host_str().is_some_and(|host| {
                let host = host.to_ascii_lowercase();
                self.image_hosts
                    .iter()
                    .any(|h| h.host == host && u.path().starts_with(h.path_prefix))
            })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn calyxos_is_retired_with_its_image_host() {
        let r = retired("calyxos").expect("calyxos retired");
        assert_eq!(r.display_name, "CalyxOS Wallpapers");
        assert!(r.is_image_url("https://calyxos.gitlab.io/wallpapers/full/a.jpg"));
        assert!(!r.is_image_url("http://calyxos.gitlab.io/wallpapers/full/a.jpg"));
        assert!(!r.is_image_url("https://calyxos.gitlab.io/other/a.jpg"));
        assert!(!r.is_image_url("https://evil.example/wallpapers/a.jpg"));
        assert!(retired("wallhaven").is_none());
        assert!(retired("alpha-coders").is_none());
    }

    #[test]
    fn v0_5_0_providers_are_retired_with_their_names() {
        for (id, name) in [
            ("nasa-svs", "NASA SVS"),
            ("wallpapers-com", "Wallpapers.com"),
            ("artpexels", "ArtPexels"),
            ("nexwall", "NexWall"),
        ] {
            assert_eq!(retired(id).expect(id).display_name, name);
        }
    }

    #[test]
    fn saved_images_of_retired_hosts_keep_loading() {
        let nasa = retired("nasa-svs").unwrap();
        assert!(nasa.is_image_url("https://svs.gsfc.nasa.gov/vis/a000000/a014100/a.jpg"));
        assert!(
            nasa.is_image_url(
                "https://assets.science.nasa.gov/content/dam/science/cds/svs/a/b.png"
            )
        );
        assert!(!nasa.is_image_url("https://svs.gsfc.nasa.gov/api/14146"));
        let wc = retired("wallpapers-com").unwrap();
        assert!(wc.is_image_url("https://wallpapers.com/images/hd/a.jpg"));
        assert!(!wc.is_image_url("https://wallpapers.com/api/v1/random"));
        let ap = retired("artpexels").unwrap();
        assert!(ap.is_image_url("https://artpexels.com/uploads/a.webp"));
        assert!(ap.is_image_url("https://www.artpexels.com/thumbnails/a.webp"));
        assert!(!ap.is_image_url("https://artpexels.com/api/wallpapers"));
        assert!(!ap.is_image_url("https://user:pw@artpexels.com/uploads/a.webp"));
    }

    #[test]
    fn only_providers_that_authorised_downloads_may_commit_retained_files() {
        let authorised: Vec<&str> = RETIRED
            .iter()
            .filter(|r| r.downloads_were_authorised)
            .map(|r| r.id)
            .collect();
        assert_eq!(authorised, ["calyxos", "nasa-svs"]);
    }

    #[test]
    fn nexwall_images_are_never_fetched_again() {
        let nx = retired("nexwall").unwrap();
        assert!(nx.image_hosts.is_empty());
        assert!(!nx.is_image_url("https://img.kodnextech.com/wallpapers/a.jpg"));
        assert!(!nx.is_image_url("https://img.kodnextech.com/thumbnails/a.jpg"));
    }
}
