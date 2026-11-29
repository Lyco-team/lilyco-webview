use lilyco_webview_core::Manifest;
use tao::{
    dpi::LogicalSize,
    event::{Event, WindowEvent},
    event_loop::{ControlFlow, EventLoop},
    window::WindowBuilder,
};
use wry::WebViewBuilder;
fn main() -> Result<(), Box<dyn std::error::Error>> {
    let path = std::env::args_os()
        .nth(1)
        .ok_or("usage: lilyco-webview-app MANIFEST")?;
    let m = Manifest::parse(&std::fs::read_to_string(path)?)?;
    let event_loop = EventLoop::new();
    let window = WindowBuilder::new()
        .with_title(&m.name)
        .with_inner_size(LogicalSize::new(m.width, m.height))
        .build(&event_loop)?;
    let policy = m.clone();
    let builder = WebViewBuilder::new()
        .with_url(&m.entry)
        .with_navigation_handler(move |url| policy.allows_navigation(&url))
        .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny);
    #[cfg(target_os = "linux")]
    let _webview = {
        use tao::platform::unix::WindowExtUnix;
        use wry::WebViewBuilderExtUnix;
        builder.build_gtk(window.default_vbox().ok_or("missing GTK container")?)?
    };
    #[cfg(not(target_os = "linux"))]
    let _webview = builder.build(&window)?;
    event_loop.run(move |event, _, flow| {
        *flow = ControlFlow::Wait;
        if let Event::WindowEvent {
            event: WindowEvent::CloseRequested,
            ..
        } = event
        {
            *flow = ControlFlow::Exit;
        }
    });
}
