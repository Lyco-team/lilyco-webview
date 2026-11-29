pub mod capi;
use serde::{Deserialize, Serialize};
use url::Url;
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Manifest {
    pub id: String,
    pub name: String,
    pub entry: String,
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
        if u.scheme() == "http"
            && !matches!(u.host_str(), Some("localhost" | "127.0.0.1" | "[::1]"))
        {
            return Err("HTTP requires loopback".into());
        }
        Ok(m)
    }
    pub fn allows_navigation(&self, target: &str) -> bool {
        match (Url::parse(&self.entry), Url::parse(target)) {
            (Ok(a), Ok(b)) => {
                a.origin() == b.origin() && b.username().is_empty() && b.password().is_none()
            }
            _ => false,
        }
    }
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
}
