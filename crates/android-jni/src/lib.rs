use jni::{
    objects::{JClass, JString},
    sys::jboolean,
    JNIEnv,
};
use lilyco_webview_core::Manifest;
#[no_mangle]
pub extern "system" fn Java_org_lilyco_webview_MainActivity_validate(
    mut env: JNIEnv,
    _: JClass,
    manifest: JString,
) -> jboolean {
    let Ok(s) = env.get_string(&manifest) else {
        return 0;
    };
    Manifest::parse(&String::from(s)).is_ok() as jboolean
}
#[no_mangle]
pub extern "system" fn Java_org_lilyco_webview_MainActivity_allows(
    mut env: JNIEnv,
    _: JClass,
    manifest: JString,
    target: JString,
) -> jboolean {
    let Ok(s) = env.get_string(&manifest) else {
        return 0;
    };
    let s = String::from(s);
    let Ok(t) = env.get_string(&target) else {
        return 0;
    };
    Manifest::parse(&s)
        .map(|m| m.allows_navigation(&String::from(t)))
        .unwrap_or(false) as jboolean
}
