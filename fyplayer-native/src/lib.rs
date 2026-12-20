use jni::objects::{JClass, JIntArray, JObjectArray, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;

/// Fast FNV-1a 64-bit fingerprint for incremental SMB/WebDAV/FTP/Subsonic library diffing.
#[inline]
pub fn fnv1a_fingerprint(server_id: &str, path: &str, size: i64) -> i64 {
    const OFFSET_BASIS: u64 = 0xcbf29ce484222325;
    const PRIME: u64 = 0x100000001b3;
    let mut hash = OFFSET_BASIS;
    for b in server_id.as_bytes() {
        hash ^= *b as u64;
        hash = hash.wrapping_mul(PRIME);
    }
    hash ^= b':' as u64;
    hash = hash.wrapping_mul(PRIME);
    for b in path.as_bytes() {
        hash ^= *b as u64;
        hash = hash.wrapping_mul(PRIME);
    }
    hash ^= b':' as u64;
    hash = hash.wrapping_mul(PRIME);
    for b in size.to_le_bytes() {
        hash ^= b as u64;
        hash = hash.wrapping_mul(PRIME);
    }
    hash as i64
}

/// Fast zero-allocation dominant vibrant color extraction over an ARGB pixel buffer.
/// Designed to run smoothly on low-power Android TV CPUs without GC pressure.
pub fn dominant_color_argb(pixels: &[i32], step: usize) -> i32 {
    if pixels.is_empty() {
        return 0xFF1A1A1Au32 as i32;
    }
    // 4x4x4 RGB quantization histogram (64 buckets) weighting moderate-to-high saturation.
    let mut counts = [0u32; 64];
    let mut r_sum = [0u64; 64];
    let mut g_sum = [0u64; 64];
    let mut b_sum = [0u64; 64];

    let stride = step.max(1);
    let mut idx = 0usize;
    while idx < pixels.len() {
        let argb = pixels[idx] as u32;
        let a = (argb >> 24) & 0xFF;
        if a >= 180 {
            let r = (argb >> 16) & 0xFF;
            let g = (argb >> 8) & 0xFF;
            let b = argb & 0xFF;
            let max_c = r.max(g).max(b);
            let min_c = r.min(g).min(b);
            // Ignore near-black / near-white washes so hero cards get tasteful album tinting.
            if max_c > 24 && min_c < 238 {
                let sat = max_c - min_c;
                let weight = 1u32 + (sat >> 4);
                let bucket = (((r >> 6) << 4) | ((g >> 6) << 2) | (b >> 6)) as usize;
                counts[bucket] = counts[bucket].saturating_add(weight);
                r_sum[bucket] += (r * weight) as u64;
                g_sum[bucket] += (g * weight) as u64;
                b_sum[bucket] += (b * weight) as u64;
            }
        }
        idx += stride;
    }

    let mut best = 0usize;
    let mut best_weight = 0u32;
    for b in 0..64 {
        if counts[b] > best_weight {
            best_weight = counts[b];
            best = b;
        }
    }
    if best_weight == 0 {
        return 0xFF1F1F23u32 as i32;
    }
    let w = best_weight as u64;
    let r = ((r_sum[best] / w).min(255)) as u32;
    let g = ((g_sum[best] / w).min(255)) as u32;
    let b = ((b_sum[best] / w).min(255)) as u32;
    (0xFF000000u32 | (r << 16) | (g << 8) | b) as i32
}

/// Fast ASCII/UTF-8 lowercase fuzzy match score for instant multi-server TV search.
/// Returns 0 for no match, higher positive score for tighter prefix/word-boundary matches.
pub fn fuzzy_score(query: &str, candidate: &str) -> i32 {
    let q = query.trim().to_lowercase();
    if q.is_empty() {
        return 1;
    }
    let c = candidate.to_lowercase();
    if c == q {
        return 10_000;
    }
    if c.starts_with(&q) {
        return 8_000 - (c.len().saturating_sub(q.len())).min(1_000) as i32;
    }
    if let Some(pos) = c.find(&q) {
        let boundary_bonus = if pos == 0 {
            1_000
        } else {
            let prev = c.as_bytes()[pos - 1];
            if prev == b' ' || prev == b'-' || prev == b'_' || prev == b'/' {
                800
            } else {
                0
            }
        };
        return 5_000 + boundary_bonus - pos.min(2_000) as i32;
    }
    // Token-based subsequence match
    let mut score = 0i32;
    let mut c_chars = c.chars();
    let mut prev_matched = false;
    let mut matched = 0usize;
    for qc in q.chars() {
        if qc.is_whitespace() {
            prev_matched = false;
            continue;
        }
        let mut found = false;
        for cc in c_chars.by_ref() {
            if cc == qc {
                score += if prev_matched { 15 } else { 8 };
                prev_matched = true;
                matched += 1;
                found = true;
                break;
            }
            prev_matched = false;
        }
        if !found {
            return 0;
        }
    }
    if matched == 0 { 0 } else { score.max(1) }
}

/// Parses an audio filename stem like `"01 - Artist - Title"` or `"Artist - Title"`
/// into `"artist\ttitle"` (empty artist when absent).
pub fn parse_track_stem(stem: &str) -> (String, String) {
    let trimmed = stem.trim();
    if let Some((left, right)) = trimmed.split_once(" - ") {
        let left_t = left.trim();
        let right_t = right.trim();
        if !left_t.is_empty() && left_t.chars().all(|ch| ch.is_ascii_digit()) {
            // Leading track number, recurse once on remainder
            return parse_track_stem(right_t);
        }
        if !left_t.is_empty() && !right_t.is_empty() {
            return (left_t.to_string(), right_t.to_string());
        }
    }
    (String::new(), trimmed.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_convx_music_native_FyNativeAccelerator_nativeFingerprint(
    mut env: JNIEnv,
    _class: JClass,
    server_id: JString,
    path: JString,
    size: jlong,
) -> jlong {
    let sid: String = env.get_string(&server_id).map(Into::into).unwrap_or_default();
    let p: String = env.get_string(&path).map(Into::into).unwrap_or_default();
    fnv1a_fingerprint(&sid, &p, size)
}

#[no_mangle]
pub extern "system" fn Java_com_convx_music_native_FyNativeAccelerator_nativeDominantColor(
    env: JNIEnv,
    _class: JClass,
    pixels: JIntArray,
    step: jint,
) -> jint {
    let len = match env.get_array_length(&pixels) {
        Ok(l) if l > 0 => l as usize,
        _ => return 0xFF1A1A1Au32 as i32,
    };
    let mut buf = vec![0i32; len];
    if env.get_int_array_region(&pixels, 0, &mut buf).is_err() {
        return 0xFF1A1A1Au32 as i32;
    }
    dominant_color_argb(&buf, step.max(1) as usize)
}

#[no_mangle]
pub extern "system" fn Java_com_convx_music_native_FyNativeAccelerator_nativeScoreBatch(
    mut env: JNIEnv,
    _class: JClass,
    query: JString,
    candidates: JObjectArray,
) -> jni::sys::jintArray {
    let q: String = env.get_string(&query).map(Into::into).unwrap_or_default();
    let len = env.get_array_length(&candidates).unwrap_or(0).max(0) as usize;
    let mut scores = Vec::with_capacity(len);
    for i in 0..len {
        let score = env
            .get_object_array_element(&candidates, i as i32)
            .ok()
            .and_then(|obj| {
                let s = JString::from(obj);
                env.get_string(&s).ok().map(|js| String::from(js))
            })
            .map(|text| fuzzy_score(&q, &text))
            .unwrap_or(0);
        scores.push(score);
    }
    let out = env.new_int_array(scores.len() as i32).expect("alloc score array");
    let _ = env.set_int_array_region(&out, 0, &scores);
    out.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_convx_music_native_FyNativeAccelerator_nativeParseTrackStem(
    mut env: JNIEnv,
    _class: JClass,
    stem: JString,
) -> jstring {
    let input: String = env.get_string(&stem).map(Into::into).unwrap_or_default();
    let (artist, title) = parse_track_stem(&input);
    let combined = format!("{}\t{}", artist, title);
    env.new_string(combined)
        .map(JString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_fuzzy_score_ordering() {
        let exact = fuzzy_score("blue", "Blue");
        let prefix = fuzzy_score("blue", "Blue Train");
        let contains = fuzzy_score("blue", "Kind of Blue");
        let none = fuzzy_score("blue", "Red Alert");
        assert!(exact > prefix);
        assert!(prefix > contains);
        assert!(contains > 0);
        assert_eq!(none, 0);
    }

    #[test]
    fn test_parse_track_stem() {
        assert_eq!(parse_track_stem("01 - Miles Davis - So What"), ("Miles Davis".into(), "So What".into()));
        assert_eq!(parse_track_stem("Daft Punk - Voyager"), ("Daft Punk".into(), "Voyager".into()));
        assert_eq!(parse_track_stem("Solo Track"), ("".into(), "Solo Track".into()));
    }

    #[test]
    fn test_dominant_color() {
        let teal = 0xFF1090A0u32 as i32;
        let black = 0xFF050505u32 as i32;
        let pixels = vec![black, black, teal, teal, teal, 0xFFFAFAFAu32 as i32];
        let out = dominant_color_argb(&pixels, 1) as u32;
        assert_eq!(out & 0xFF000000, 0xFF000000);
        let b = out & 0xFF;
        let g = (out >> 8) & 0xFF;
        let r = (out >> 16) & 0xFF;
        assert!(b > r && g > r);
    }

    #[test]
    fn test_fingerprint_stability() {
        let a = fnv1a_fingerprint("srv1", "flac/album/01.flac", 42_000_000);
        let b = fnv1a_fingerprint("srv1", "flac/album/01.flac", 42_000_000);
        let c = fnv1a_fingerprint("srv1", "flac/album/01.flac", 42_000_001);
        assert_eq!(a, b);
        assert_ne!(a, c);
    }
}
