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

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_lilyco_webview_KernelService_runKernel(
    mut env: JNIEnv,
    _: JClass,
    library: JString,
    data: JString,
    web: JString,
    port: jni::sys::jint,
) -> jni::sys::jint {
    use std::ffi::{c_char, c_void, CString};
    #[link(name = "dl")]
    extern "C" {
        fn dlopen(path: *const c_char, flags: i32) -> *mut c_void;
        fn dlsym(handle: *mut c_void, name: *const c_char) -> *mut c_void;
    }
    let mut convert = |s: &JString| -> Option<CString> {
        CString::new(String::from(env.get_string(s).ok()?)).ok()
    };
    let (Some(lib), Some(data), Some(web)) = (convert(&library), convert(&data), convert(&web))
    else {
        return -1;
    };
    if !(1024..=65535).contains(&port) {
        return -1;
    }
    unsafe {
        let h = dlopen(lib.as_ptr(), 2);
        if h.is_null() {
            return -2;
        }
        let v = dlsym(h, b"lyco_abi_version\0".as_ptr().cast());
        let f = dlsym(h, b"lyco_yuzu_serve\0".as_ptr().cast());
        if v.is_null() || f.is_null() {
            return -3;
        }
        let version: unsafe extern "C" fn() -> u32 = std::mem::transmute(v);
        if version() != 1 {
            return -4;
        }
        let run: unsafe extern "C" fn(*const c_char, *const c_char, u16) -> i32 =
            std::mem::transmute(f);
        run(data.as_ptr(), web.as_ptr(), port as u16)
    }
}

/// ABI2: 加载 RGSS3 原生内核（libyuzu_rgss3_server.so），校验 lyco_abi_version()==2，
/// 然后调用 lyco_rgss3_boot(game_dir, out_json)。返回脚本数（>=0）或负错误码。
/// 与 ABI1 的差异：ABI2 不监听端口、不执行脚本，只解包并写首帧 JSON。
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_lilyco_webview_KernelService_runRgss3Kernel(
    mut env: JNIEnv,
    _: JClass,
    library: JString,
    game_dir: JString,
    out_json: JString,
) -> jni::sys::jint {
    use std::ffi::{c_char, c_void, CString};
    #[link(name = "dl")]
    extern "C" {
        fn dlopen(path: *const c_char, flags: i32) -> *mut c_void;
        fn dlsym(handle: *mut c_void, name: *const c_char) -> *mut c_void;
    }
    let mut convert = |s: &JString| -> Option<CString> {
        CString::new(String::from(env.get_string(s).ok()?)).ok()
    };
    let (Some(lib), Some(game), Some(out)) =
        (convert(&library), convert(&game_dir), convert(&out_json))
    else {
        return -1;
    };
    unsafe {
        let h = dlopen(lib.as_ptr(), 2);
        if h.is_null() {
            return -2;
        }
        let v = dlsym(h, b"lyco_abi_version\0".as_ptr().cast());
        let boot = dlsym(h, b"lyco_rgss3_boot\0".as_ptr().cast());
        if v.is_null() || boot.is_null() {
            return -3;
        }
        let version: unsafe extern "C" fn() -> u32 = std::mem::transmute(v);
        if version() != 2 {
            return -4;
        }
        let run: unsafe extern "C" fn(*const c_char, *const c_char) -> i32 =
            std::mem::transmute(boot);
        run(game.as_ptr(), out.as_ptr())
    }
}
