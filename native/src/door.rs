//! What the app calls: the class `friend.Studio`. Whatever goes wrong in here
//! ends in nothing, and never in the app going down.
use crate::draw::painter::{Doll, Painter};
use crate::draw::picture::{portrait, portrait_falling};
use crate::film::{clip, read, wardrobe, Clip};
use jni_sys::{jboolean, jbyte, jbyteArray, jclass, jfloat, jint, jlong, jobject, JNIEnv};
use std::cell::RefCell;
use std::panic::{catch_unwind, AssertUnwindSafe};

/// One that draws one look, on one thread at a time.
struct Studio {
    painter: Painter,
    doll: Doll,
    fine: f32,
    clip: Option<Clip>,
}

fn safe<T>(or: T, what: impl FnOnce() -> Option<T>) -> T {
    catch_unwind(AssertUnwindSafe(what)).ok().flatten().unwrap_or(or)
}

unsafe fn taken(env: *mut JNIEnv, from: jbyteArray) -> Vec<u8> {
    let long = ((**env).v1_1.GetArrayLength)(env, from).max(0);
    let mut all = vec![0u8; long as usize];
    ((**env).v1_1.GetByteArrayRegion)(env, from, 0, long, all.as_mut_ptr() as *mut jbyte);
    all
}

unsafe fn given(env: *mut JNIEnv, what: &[u8]) -> jbyteArray {
    let to = ((**env).v1_1.NewByteArray)(env, what.len() as jint);
    if !to.is_null() {
        ((**env).v1_1.SetByteArrayRegion)(env, to, 0, what.len() as jint, what.as_ptr() as *const jbyte);
    }
    to
}

/// All there is to wear.
#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_wardrobe(env: *mut JNIEnv, _: jclass) -> jbyteArray {
    safe(std::ptr::null_mut(), || Some(given(env, wardrobe().as_bytes())))
}

/// Standing there, or coming down: red, green, blue and how solid.
#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_portrait(env: *mut JNIEnv, _: jclass, look: jbyteArray, wide: jint, high: jint, falls: jboolean) -> jbyteArray {
    thread_local!(static PAINTER: RefCell<Painter> = RefCell::new(Painter::new()));
    safe(std::ptr::null_mut(), || {
        let look = read(&taken(env, look));
        let (wide, high) = (wide.clamp(8, 2048) as u32, high.clamp(8, 2048) as u32);
        let one = PAINTER.with(|p| {
            let p = &mut *p.borrow_mut();
            if falls { portrait_falling(p, &look, wide, high) } else { portrait(p, &look, wide, high) }
        });
        Some(given(env, &one.ok()?.pixels))
    })
}

/// 0 if it can't be. Every one has to be closed again.
#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_open(env: *mut JNIEnv, _: jclass, look: jbyteArray, fine: jfloat) -> jlong {
    safe(0, || {
        let (look, fine) = (read(&taken(env, look)), fine.clamp(0.3, 6.0));
        Some(Box::into_raw(Box::new(Studio { painter: Painter::new(), doll: Doll::new(&look, fine), fine, clip: None })) as jlong)
    })
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_close(_: *mut JNIEnv, _: jclass, studio: jlong) {
    if studio != 0 {
        safe((), || {
            drop(Box::from_raw(studio as *mut Studio));
            Some(())
        })
    }
}

/// Makes ready for the pictures of one clip, and says what there is to know of it.
#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_clip(env: *mut JNIEnv, _: jclass, studio: jlong, name: jbyteArray) -> jbyteArray {
    safe(std::ptr::null_mut(), || {
        let s = (studio as *mut Studio).as_mut()?;
        s.clip = clip(&s.doll.look, std::str::from_utf8(&taken(env, name)).ok()?);
        Some(given(env, s.clip.as_ref()?.told().as_bytes()))
    })
}

/// One picture of the clip into `room`: first where its left upper corner is
/// from between its feet, how wide and how high it is, then its pixels. How
/// many bytes that is: 0 if it is empty, and less than 0 if there is too little
/// room for so many.
#[no_mangle]
pub unsafe extern "system" fn Java_com_flix_deskmobile_friend_Studio_picture(env: *mut JNIEnv, _: jclass, studio: jlong, n: jint, layer: jint, room: jobject) -> jint {
    safe(0, || {
        let s = (studio as *mut Studio).as_mut()?;
        let (x, y, one) = s.clip.as_ref()?.picture(&mut s.painter, &s.doll, s.fine, n as usize, layer as u8).ok()??;
        let (at, much) = (((**env).v1_4.GetDirectBufferAddress)(env, room) as *mut u8, ((**env).v1_4.GetDirectBufferCapacity)(env, room));
        let need = one.pixels.len() + 16;
        if at.is_null() || (much as usize) < need {
            return Some(-(need as jint));
        }
        let room = std::slice::from_raw_parts_mut(at, need);
        for (i, k) in [x, y, one.width as i32, one.height as i32].into_iter().enumerate() {
            room[i * 4..i * 4 + 4].copy_from_slice(&k.to_ne_bytes());
        }
        room[16..].copy_from_slice(&one.pixels);
        Some(need as jint)
    })
}
