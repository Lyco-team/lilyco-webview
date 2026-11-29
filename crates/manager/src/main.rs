use lilyco_webview_core::Manifest;
use std::{fs, path::PathBuf, process::Command};
fn main() -> Result<(), Box<dyn std::error::Error>> {
    let mut args = std::env::args().skip(1);
    let root = std::env::var_os("LILYCO_WEBVIEW_HOME")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME")
                .or_else(|| std::env::var_os("USERPROFILE"))
                .map(|p| PathBuf::from(p).join(".lilyco-webview"))
        })
        .ok_or("missing home")?;
    fs::create_dir_all(&root)?;
    match args.next().as_deref() {
        Some("register") => {
            let s = fs::read_to_string(args.next().ok_or("manifest required")?)?;
            let m = Manifest::parse(&s)?;
            let p = root.join(format!("{}.toml", m.id));
            let mut f = fs::OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(p)?;
            use std::io::Write;
            f.write_all(s.as_bytes())?;
            println!("registered {}", m.id);
        }
        Some("list") => {
            for e in fs::read_dir(&root)? {
                let p = e?.path();
                if p.extension().and_then(|s| s.to_str()) == Some("toml") {
                    if let Ok(m) = Manifest::parse(&fs::read_to_string(p)?) {
                        println!("{}\t{}\t{}", m.id, m.name, m.entry);
                    }
                }
            }
        }
        Some("launch") | Some("remove") => {
            let action = std::env::args().nth(1).unwrap();
            let id = args.next().ok_or("id required")?;
            if id.is_empty()
                || !id
                    .bytes()
                    .all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
                || id == "."
                || id == ".."
            {
                return Err("invalid id".into());
            }
            let p = root.join(format!("{id}.toml"));
            let m = Manifest::parse(&fs::read_to_string(&p)?)?;
            if m.id != id {
                return Err("id mismatch".into());
            }
            if action == "remove" {
                fs::remove_file(p)?;
            } else {
                let exe = std::env::current_exe()?.with_file_name(format!(
                    "lilyco-webview-app{}",
                    std::env::consts::EXE_SUFFIX
                ));
                let status = Command::new(exe).arg(p).status()?;
                if !status.success() {
                    return Err("app failed".into());
                }
            }
        }
        _ => {
            return Err(
                "usage: lilyco-webview-manager register FILE | list | launch ID | remove ID".into(),
            )
        }
    }
    Ok(())
}
