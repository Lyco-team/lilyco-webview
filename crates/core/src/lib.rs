pub mod capi;
use serde::{Deserialize, Serialize};
use url::Url;
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Manifest {
    pub id: String,
    pub name: String,
    pub entry: String,
    pub companion: Option<String>,
    #[serde(default)]
    pub allowed_origins: Vec<String>,
    pub width: u32,
    pub height: u32,
}
impl Manifest {
    pub fn parse(s: &str) -> Result<Self, String> {
        let m: Self = toml::from_str(s).map_err(|e| e.to_string())?;
        if m.id.is_empty()
            || m.id.len() > 128
            || !m
                .id
                .bytes()
                .all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
            || m.id == "."
            || m.id == ".."
        {
            return Err("invalid app id".into());
        }
        if m.name.trim().is_empty()
            || !(320..=8192).contains(&m.width)
            || !(240..=8192).contains(&m.height)
        {
            return Err("invalid window".into());
        }
        let u = Url::parse(&m.entry).map_err(|e| e.to_string())?;
        if !u.username().is_empty()
            || u.password().is_some()
            || !matches!(u.scheme(), "http" | "https")
            || u.host().is_none()
        {
            return Err("invalid entry".into());
        }
        if u.scheme() == "http" && !loopback(&u) {
            return Err("HTTP requires loopback".into());
        }
        if let Some(companion) = &m.companion {
            let target = Url::parse(companion).map_err(|e| e.to_string())?;
            if !loopback(&u)
                || !loopback(&target)
                || target.scheme() != "http"
                || !target.username().is_empty()
                || target.password().is_some()
                || target.path() != "/"
                || target.query().is_some()
                || target.fragment().is_some()
                || u.origin() == target.origin()
            {
                return Err("companion must be a distinct loopback HTTP origin".into());
            }
        }
        for origin in &m.allowed_origins {
            let target = Url::parse(origin).map_err(|e| e.to_string())?;
            if target.scheme() != "https"
                || target.host().is_none()
                || !target.username().is_empty()
                || target.password().is_some()
                || !matches!(target.path(), "" | "/")
                || target.query().is_some()
                || target.fragment().is_some()
            {
                return Err("allowed_origins entries must be bare HTTPS origins".into());
            }
        }
        Ok(m)
    }
    pub fn allows_navigation(&self, target: &str) -> bool {
        let Ok(target) = Url::parse(target) else {
            return false;
        };
        if !target.username().is_empty() || target.password().is_some() {
            return false;
        }
        [Some(self.entry.as_str()), self.companion.as_deref()]
            .into_iter()
            .flatten()
            .chain(self.allowed_origins.iter().map(String::as_str))
            .filter_map(|entry| Url::parse(entry).ok())
            .any(|entry| target.origin() == entry.origin())
    }
}

fn loopback(url: &Url) -> bool {
    matches!(url.host_str(), Some("localhost" | "127.0.0.1" | "[::1]"))
}

#[cfg(test)]
mod tests {
    use super::*;
    const YUZU: &str = include_str!("../../../apps/yuzu.toml");
    #[test]
    fn valid() {
        let m = Manifest::parse(YUZU).unwrap();
        assert!(m.allows_navigation("http://127.0.0.1:4302/game"));
        assert!(!m.allows_navigation("https://example.com"));
    }
    #[test]
    fn companion_opens_only_the_explicit_origin() {
        let input = format!("{YUZU}\ncompanion = \"http://127.0.0.1:8446/\"");
        let m = Manifest::parse(&input).unwrap();
        assert!(m.allows_navigation("http://127.0.0.1:8446/player"));
        for denied in [
            "http://127.0.0.1:8447/",
            "http://localhost:8446/",
            "https://127.0.0.1:8446/",
            "http://user@127.0.0.1:8446/",
            "http://127.0.0.1.example.com:8446/",
        ] {
            assert!(!m.allows_navigation(denied), "{denied}");
        }
        for invalid in [
            "https://example.com",
            "http://127.0.0.1:8446/play",
            "http://user@127.0.0.1:8446/",
        ] {
            assert!(Manifest::parse(&input.replace("http://127.0.0.1:8446/", invalid)).is_err());
        }
    }
    #[test]
    fn unsafe_entries() {
        for u in [
            "file:///etc/passwd",
            "http://example.com",
            "https://user@example.com",
        ] {
            assert!(Manifest::parse(&YUZU.replace("http://127.0.0.1:4302", u)).is_err());
        }
    }
    #[test]
    fn traversal() {
        assert!(Manifest::parse(&YUZU.replace("com.lilyco.yuzu", "../bad")).is_err());
    }
    #[test]
    fn allowed_origins_permits_explicit_https_subdomains() {
        let m = Manifest::parse(include_str!("../../../apps/lilyco42.toml")).unwrap();
        assert!(m.allows_navigation("https://lilyco42.top/"));
        assert!(m.allows_navigation("https://moji.lilyco42.top/read/1"));
        assert!(m.allows_navigation("https://2fa.lilyco42.top/authorize"));
        assert!(!m.allows_navigation("https://evil.example.com/"));
        assert!(!m.allows_navigation("http://moji.lilyco42.top/"));
        let bad = format!(
            "{}\nallowed_origins = [\"http://insecure.example.com\"]",
            YUZU
        );
        assert!(Manifest::parse(&bad).is_err());
    }
}
