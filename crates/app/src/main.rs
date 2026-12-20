use lilyco_webview_core::Manifest;
use std::path::PathBuf;
use tao::{
    dpi::LogicalSize,
    event::{Event, WindowEvent},
    event_loop::{ControlFlow, EventLoopBuilder},
    window::WindowBuilder,
};
use wry::{WebContext, WebViewBuilder};

enum UserEvent {
    Navigate(String),
}

fn profile_dir(app_id: &str) -> Option<PathBuf> {
    let root = std::env::var_os("LILYCO_WEBVIEW_HOME")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME")
                .or_else(|| std::env::var_os("USERPROFILE"))
                .map(|p| PathBuf::from(p).join(".lilyco-webview"))
        })?;
    let dir = root.join("profiles").join(app_id);
    std::fs::create_dir_all(&dir).ok()?;
    Some(dir)
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let path = std::env::args_os()
        .nth(1)
        .ok_or("usage: lilyco-webview-app MANIFEST")?;
    let m = Manifest::parse(&std::fs::read_to_string(path)?)?;
    let event_loop = EventLoopBuilder::<UserEvent>::with_user_event().build();
    let proxy = event_loop.create_proxy();
    let window = WindowBuilder::new()
        .with_title(&m.name)
        .with_inner_size(LogicalSize::new(m.width, m.height))
        .build(&event_loop)?;
    let nav_policy = m.clone();
    let popup_policy = m.clone();
    let mut web_context = WebContext::new(profile_dir(&m.id));
    let builder = WebViewBuilder::new_with_web_context(&mut web_context)
        .with_url(&m.entry)
        .with_navigation_handler(move |url| nav_policy.allows_navigation(&url))
        .with_new_window_req_handler(move |url, _| {
            if popup_policy.allows_navigation(&url) {
                let _ = proxy.send_event(UserEvent::Navigate(url));
            }
            wry::NewWindowResponse::Deny
        });
    #[cfg(target_os = "linux")]
    let webview = {
        use tao::platform::unix::WindowExtUnix;
        use wry::WebViewBuilderExtUnix;
        builder.build_gtk(window.default_vbox().ok_or("missing GTK container")?)?
    };
    #[cfg(not(target_os = "linux"))]
    let webview = builder.build(&window)?;
    event_loop.run(move |event, _, flow| {
        *flow = ControlFlow::Wait;
        match event {
            Event::UserEvent(UserEvent::Navigate(url)) => {
                let _ = webview.load_url(&url);
            }
            Event::WindowEvent {
                event: WindowEvent::CloseRequested,
                ..
            } => {
                *flow = ControlFlow::Exit;
            }
            _ => {}
        }
    });
}
