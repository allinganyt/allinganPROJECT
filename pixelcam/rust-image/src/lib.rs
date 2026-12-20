use image::{DynamicImage, ImageFormat, ImageReader};
use jni::objects::{JByteArray, JObject};
use jni::sys::jfloat;
use jni::JNIEnv;
use std::io::Cursor;

fn empty_result(env: &mut JNIEnv) -> JByteArray {
    env.new_byte_array(0).expect("allocate empty result")
}

/// Conservative local sharpening. This is image processing, not generative AI:
/// it cannot recover detail that was never captured or invent objects.
#[no_mangle]
pub extern "system" fn Java_com_allingan_pixelcam_MainActivity_enhanceJpeg(
    mut env: JNIEnv,
    _this: JObject,
    input: JByteArray,
    amount: jfloat,
) -> JByteArray {
    let bytes = match env.convert_byte_array(&input) {
        Ok(v) if !v.is_empty() => v,
        _ => return empty_result(&mut env),
    };
    let decoded = match ImageReader::new(Cursor::new(bytes))
        .with_format(ImageFormat::Jpeg)
        .decode() {
        Ok(v) => v,
        Err(_) => return empty_result(&mut env),
    };
    let enhanced: DynamicImage = decoded.unsharpen(amount.clamp(0.0, 1.5), 1);
    let mut output = Cursor::new(Vec::new());
    if enhanced.write_to(&mut output, ImageFormat::Jpeg).is_err() {
        return empty_result(&mut env);
    }
    match env.byte_array_from_slice(output.get_ref()) {
        Ok(v) => v,
        Err(_) => empty_result(&mut env),
    }
}
