use image::{ImageFormat, ImageReader};
use jni::objects::{JByteArray, JObject};
use jni::sys::jfloat;
use jni::JNIEnv;
use std::io::Cursor;

/// Conservative local detail enhancement. This is deterministic sharpening/noise
/// handling, not generative AI and does not invent scene content.
#[no_mangle]
pub extern "system" fn Java_com_allingan_pixelcam_MainActivity_enhanceJpeg(
    mut env: JNIEnv,
    _this: JObject,
    input: JByteArray,
    amount: jfloat,
) -> JByteArray {
    let fallback = || env.new_byte_array(0).expect("allocate empty array");
    let bytes = match env.convert_byte_array(&input) {
        Ok(v) if !v.is_empty() => v,
        _ => return fallback(),
    };
    let decoded = match ImageReader::new(Cursor::new(bytes))
        .with_format(ImageFormat::Jpeg)
        .decode() {
        Ok(v) => v,
        Err(_) => return fallback(),
    };
    let radius = 1.2_f32;
    let sigma = amount.clamp(0.0, 1.5);
    let enhanced = image::imageops::unsharpen(&decoded, sigma, 1);
    let mut output = Cursor::new(Vec::new());
    if enhanced.write_to(&mut output, ImageFormat::Jpeg).is_err() {
        return fallback();
    }
    match env.byte_array_from_slice(output.get_ref()) {
        Ok(v) => v,
        Err(_) => fallback(),
    }
}
