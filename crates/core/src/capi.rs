use crate::Manifest;
use std::ffi::{c_char, CStr};
/// Validate a NUL-terminated UTF-8 manifest. Returns 1 for valid, 0 otherwise.
/// # Safety
/// Pointer must be null or point to a readable NUL-terminated string.
#[no_mangle]
pub unsafe extern "C" fn lilyco_manifest_validate(s: *const c_char) -> i32 {
    if s.is_null() {
        return 0;
    }
    CStr::from_ptr(s)
        .to_str()
        .ok()
        .and_then(|s| Manifest::parse(s).ok())
        .is_some() as i32
}
/// # Safety
/// Both pointers must be null or readable NUL-terminated strings.
#[no_mangle]
pub unsafe extern "C" fn lilyco_manifest_allows(s: *const c_char, u: *const c_char) -> i32 {
    if s.is_null() || u.is_null() {
        return 0;
    }
    let Ok(s) = CStr::from_ptr(s).to_str() else {
        return 0;
    };
    let Ok(u) = CStr::from_ptr(u).to_str() else {
        return 0;
    };
    Manifest::parse(s)
        .map(|m| m.allows_navigation(u))
        .unwrap_or(false) as i32
}
