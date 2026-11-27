use crate::eq::{builtin_presets, resample_10_to_hardware_bands};
use crate::manifest::is_compatible_bundle;
use jni::objects::{JClass, JFloatArray, JString};
use jni::sys::{jboolean, jshortArray, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

#[no_mangle]
pub extern "system" fn Java_com_example_rust_RustAudioBridge_nativeEngineBanner(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    env.new_string(crate::engine_banner())
        .expect("Failed to allocate JNI string")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_RustAudioBridge_nativeBuiltinPresetsJson(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = serde_json::to_string(&builtin_presets()).unwrap_or_else(|_| "[]".to_string());
    env.new_string(json)
        .expect("Failed to allocate presets JSON")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_RustAudioBridge_nativeResampleEqToHardware(
    env: JNIEnv,
    _class: JClass,
    bands10: JFloatArray,
    hw_centers_hz: JFloatArray,
) -> jshortArray {
    let mut b10 = [0.0_f32; 10];
    let _ = env.get_float_array_region(&bands10, 0, &mut b10);

    let hw_len = env.get_array_length(&hw_centers_hz).unwrap_or(0) as usize;
    let mut centers = vec![0.0_f32; hw_len];
    if hw_len > 0 {
        let _ = env.get_float_array_region(&hw_centers_hz, 0, &mut centers);
    }

    let mapped = resample_10_to_hardware_bands(&b10, &centers);
    let out = env
        .new_short_array(mapped.len() as i32)
        .expect("Failed to allocate short array");
    let _ = env.set_short_array_region(&out, 0, &mapped);
    out.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_RustAudioBridge_nativeVerifyObsidianBundle(
    mut env: JNIEnv,
    _class: JClass,
    manifest_json: JString,
    versions_json: JString,
    app_version: JString,
) -> jboolean {
    let m: String = env.get_string(&manifest_json).map(|s| s.into()).unwrap_or_default();
    let v: String = env.get_string(&versions_json).map(|s| s.into()).unwrap_or_default();
    let a: String = env.get_string(&app_version).map(|s| s.into()).unwrap_or_default();

    match is_compatible_bundle(&m, &v, &a) {
        Ok(true) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}
