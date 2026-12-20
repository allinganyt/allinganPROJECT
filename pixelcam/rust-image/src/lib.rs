use image::{DynamicImage, ImageFormat, ImageReader};
use jni::objects::{JByteArray, JObject};
use jni::sys::jfloat;
use jni::JNIEnv;
use std::io::Cursor;

fn empty_result<'local>(env: &mut JNIEnv<'local>) -> JByteArray<'local> {
    env.new_byte_array(0).expect("allocate empty result")
}

/// Conservative local sharpening; this is not generative AI.
#[no_mangle]
pub extern "system" fn Java_com_allingan_pixelcam_MainActivity_enhanceJpeg<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    input: JByteArray<'local>,
    amount: jfloat,
) -> JByteArray<'local> {
    let bytes = match env.convert_byte_array(&input) {
        Ok(v) if !v.is_empty() => v,
        _ => return empty_result(&mut env),
    };
    let decoded = match ImageReader::with_format(Cursor::new(bytes), ImageFormat::Jpeg).decode() {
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
