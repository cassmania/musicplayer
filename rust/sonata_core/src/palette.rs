//! 사진 테마용 색 뽑기: ARGB 픽셀에서 대표색(가장 많은 색)과 강조색(선명하면서 많은 색).
//! Kotlin 대체 구현(RustAudioBridge.extractPaletteKotlin)과 결과가 같아야 한다.

/// 5비트(32단계) RGB 칸 번호.
fn bucket(argb: i32) -> usize {
    let p = argb as u32;
    let r = (p >> 16) & 0xFF;
    let g = (p >> 8) & 0xFF;
    let b = p & 0xFF;
    (((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3)) as usize
}

/// 칸 가운데 색(불투명 ARGB).
fn center(q: usize) -> i32 {
    let r = (((q >> 10) & 31) << 3 | 4) as u32;
    let g = (((q >> 5) & 31) << 3 | 4) as u32;
    let b = ((q & 31) << 3 | 4) as u32;
    (0xFF00_0000u32 | (r << 16) | (g << 8) | b) as i32
}

/// 채도 × 밝기(0..1).
fn vividness(argb: i32) -> f64 {
    let p = argb as u32;
    let r = ((p >> 16) & 0xFF) as f64;
    let g = ((p >> 8) & 0xFF) as f64;
    let b = (p & 0xFF) as f64;
    let max = r.max(g).max(b);
    let min = r.min(g).min(b);
    if max <= 0.0 {
        return 0.0;
    }
    ((max - min) / max) * (max / 255.0)
}

/// [대표색, 강조색]. 불투명 픽셀이 없으면 빈 배열.
pub fn extract_palette(pixels: &[i32]) -> Vec<i32> {
    let mut counts = vec![0u32; 1 << 15];
    let mut any = false;
    for &px in pixels {
        if ((px as u32) >> 24) >= 128 {
            counts[bucket(px)] += 1;
            any = true;
        }
    }
    if !any {
        return Vec::new();
    }
    let mut dom = 0usize;
    let mut vib = 0usize;
    let mut vib_score = -1.0f64;
    for (q, &n) in counts.iter().enumerate() {
        if n == 0 {
            continue;
        }
        if n > counts[dom] {
            dom = q;
        }
        let v = vividness(center(q));
        let score = f64::from(n) * v * v;
        if score > vib_score {
            vib_score = score;
            vib = q;
        }
    }
    vec![center(dom), center(vib)]
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn picks_most_common_and_most_vivid() {
        let grey = 0xFF80_8080u32 as i32;
        let red = 0xFFFF_0000u32 as i32;
        let mut px = vec![grey; 90];
        px.extend(std::iter::repeat(red).take(10));
        let out = extract_palette(&px);
        assert_eq!(out[0], center(bucket(grey)));
        assert_eq!(out[1], center(bucket(red)));
    }

    #[test]
    fn transparent_only_gives_empty() {
        assert!(extract_palette(&[0x0012_3456]).is_empty());
    }
}
