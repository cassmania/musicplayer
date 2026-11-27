use serde::{Deserialize, Serialize};
use std::f32::consts::PI;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EqPreset {
    pub id: String,
    pub name_ko: String,
    pub name_en: String,
    pub bands_10: [f32; 10],
    pub bass_boost: u16,
    pub virtualizer: u16,
    pub reverb_index: u8,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize)]
pub struct BiquadCoeffs {
    pub b0: f32,
    pub b1: f32,
    pub b2: f32,
    pub a1: f32,
    pub a2: f32,
}

pub const BANDS_10_HZ: [f32; 10] = [
    31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];

pub const BANDS_5_HZ: [f32; 5] = [60.0, 230.0, 910.0, 3600.0, 14000.0];

/// Computes RBJ Audio EQ Cookbook peaking filter coefficients for a frequency band.
pub fn compute_peaking_biquad(sample_rate: f32, freq_hz: f32, q: f32, gain_db: f32) -> BiquadCoeffs {
    let clamped_gain = gain_db.clamp(-15.0, 15.0);
    let a = 10.0_f32.powf(clamped_gain / 40.0);
    let omega = 2.0 * PI * (freq_hz.min(sample_rate * 0.45)) / sample_rate;
    let sin_w = omega.sin();
    let cos_w = omega.cos();
    let alpha = sin_w / (2.0 * q.max(0.1));

    let b0 = 1.0 + alpha * a;
    let b1 = -2.0 * cos_w;
    let b2 = 1.0 - alpha * a;
    let a0 = 1.0 + alpha / a;
    let a1 = -2.0 * cos_w;
    let a2 = 1.0 - alpha / a;

    BiquadCoeffs {
        b0: b0 / a0,
        b1: b1 / a0,
        b2: b2 / a0,
        a1: a1 / a0,
        a2: a2 / a0,
    }
}

/// Maps 10-band EQ gains (-15dB..+15dB) down to an arbitrary N-band hardware Android Equalizer.
pub fn resample_10_to_hardware_bands(bands_10: &[f32; 10], hw_centers_hz: &[f32]) -> Vec<i16> {
    hw_centers_hz
        .iter()
        .map(|&hz| {
            let db = interpolate_curve(bands_10, hz);
            (db * 100.0).round().clamp(-1500.0, 1500.0) as i16
        })
        .collect()
}

fn interpolate_curve(bands_10: &[f32; 10], target_hz: f32) -> f32 {
    if target_hz <= BANDS_10_HZ[0] {
        return bands_10[0];
    }
    if target_hz >= BANDS_10_HZ[9] {
        return bands_10[9];
    }
    for i in 0..9 {
        let f0 = BANDS_10_HZ[i];
        let f1 = BANDS_10_HZ[i + 1];
        if target_hz >= f0 && target_hz <= f1 {
            let log_t = (target_hz.ln() - f0.ln()) / (f1.ln() - f0.ln());
            return bands_10[i] + (bands_10[i + 1] - bands_10[i]) * log_t;
        }
    }
    0.0
}

pub fn builtin_presets() -> Vec<EqPreset> {
    vec![
        EqPreset { id: "custom".into(), name_ko: "맞춤".into(), name_en: "Custom".into(), bands_10: [0.0; 10], bass_boost: 350, virtualizer: 300, reverb_index: 0 },
        EqPreset { id: "normal".into(), name_ko: "보통".into(), name_en: "Normal".into(), bands_10: [1.0, 0.5, 0.0, 0.0, 0.5, 1.0, 1.0, 0.5, 1.0, 1.5], bass_boost: 250, virtualizer: 200, reverb_index: 0 },
        EqPreset { id: "rock".into(), name_ko: "락".into(), name_en: "Rock".into(), bands_10: [4.5, 3.5, 2.0, 0.5, -1.0, -0.5, 1.5, 3.0, 4.0, 4.5], bass_boost: 500, virtualizer: 400, reverb_index: 2 },
        EqPreset { id: "flat".into(), name_ko: "플랫".into(), name_en: "Flat".into(), bands_10: [0.0; 10], bass_boost: 0, virtualizer: 0, reverb_index: 0 },
        EqPreset { id: "classical".into(), name_ko: "클래시컬".into(), name_en: "Classical".into(), bands_10: [3.5, 2.5, 1.5, 0.0, -0.5, 0.0, 1.5, 2.5, 3.5, 4.0], bass_boost: 150, virtualizer: 550, reverb_index: 5 },
        EqPreset { id: "hiphop".into(), name_ko: "힙합".into(), name_en: "Hip-Hop".into(), bands_10: [5.5, 4.5, 2.5, 1.0, -1.0, -0.5, 1.0, 2.5, 3.0, 3.5], bass_boost: 750, virtualizer: 450, reverb_index: 1 },
        EqPreset { id: "acoustic".into(), name_ko: "어쿠스틱".into(), name_en: "Acoustic".into(), bands_10: [2.5, 2.0, 1.0, 1.5, 2.0, 1.5, 2.0, 3.0, 3.5, 2.0], bass_boost: 200, virtualizer: 350, reverb_index: 1 },
        EqPreset { id: "treble".into(), name_ko: "고음 부스트".into(), name_en: "Treble Boost".into(), bands_10: [-1.0, -0.5, 0.0, 0.5, 1.5, 2.5, 4.0, 5.5, 6.0, 6.5], bass_boost: 100, virtualizer: 300, reverb_index: 0 },
        EqPreset { id: "folk".into(), name_ko: "포크".into(), name_en: "Folk".into(), bands_10: [2.0, 1.5, 0.5, 1.0, 2.0, 1.5, 1.0, 2.0, 2.5, 1.5], bass_boost: 200, virtualizer: 250, reverb_index: 1 },
        EqPreset { id: "headphone".into(), name_ko: "헤드폰".into(), name_en: "Headphone".into(), bands_10: [3.0, 4.0, 2.5, 0.5, -1.0, 0.5, 2.0, 3.5, 4.0, 3.0], bass_boost: 400, virtualizer: 700, reverb_index: 2 },
        EqPreset { id: "deep".into(), name_ko: "딥".into(), name_en: "Deep".into(), bands_10: [6.0, 5.0, 3.0, 1.0, -1.5, -2.0, -1.0, 1.0, 2.0, 2.5], bass_boost: 800, virtualizer: 500, reverb_index: 3 },
        EqPreset { id: "lounge".into(), name_ko: "라운지".into(), name_en: "Lounge".into(), bands_10: [2.0, 3.0, 2.0, 0.0, -1.0, 0.5, 1.5, 2.0, 1.5, 1.0], bass_boost: 350, virtualizer: 600, reverb_index: 3 },
        EqPreset { id: "rnb".into(), name_ko: "리듬&블루스".into(), name_en: "R&B".into(), bands_10: [4.0, 5.0, 3.0, 0.5, -1.5, 0.5, 2.0, 2.5, 3.0, 2.5], bass_boost: 600, virtualizer: 450, reverb_index: 2 },
        EqPreset { id: "bass".into(), name_ko: "베이스 부스트".into(), name_en: "Bass Boost".into(), bands_10: [7.5, 6.5, 4.5, 2.0, 0.0, 0.0, 0.0, 0.0, 0.5, 0.5], bass_boost: 900, virtualizer: 300, reverb_index: 0 },
        EqPreset { id: "electronic".into(), name_ko: "일렉트로닉".into(), name_en: "Electronic".into(), bands_10: [4.0, 4.0, 3.0, 2.0, -1.0, 1.5, 2.5, 3.5, 4.5, 4.0], bass_boost: 600, virtualizer: 700, reverb_index: 5 },
        EqPreset { id: "dance".into(), name_ko: "댄스".into(), name_en: "Dance".into(), bands_10: [5.0, 4.5, 2.5, 0.0, 1.0, 2.5, 3.5, 3.0, 3.5, 3.0], bass_boost: 650, virtualizer: 550, reverb_index: 2 },
        EqPreset { id: "pop".into(), name_ko: "팝".into(), name_en: "Pop".into(), bands_10: [-1.0, 1.0, 3.0, 4.0, 3.0, 1.0, -0.5, 1.0, 2.5, 3.0], bass_boost: 350, virtualizer: 400, reverb_index: 1 },
        EqPreset { id: "straight".into(), name_ko: "스트레이트".into(), name_en: "Straight".into(), bands_10: [0.5, 0.5, 0.0, 0.0, 0.0, 0.5, 0.5, 0.5, 0.5, 0.5], bass_boost: 100, virtualizer: 150, reverb_index: 0 },
        EqPreset { id: "jazz".into(), name_ko: "재즈".into(), name_en: "Jazz".into(), bands_10: [3.0, 2.0, 1.0, 2.0, -1.0, -0.5, 1.5, 2.5, 3.5, 3.0], bass_boost: 300, virtualizer: 500, reverb_index: 2 },
        EqPreset { id: "metal".into(), name_ko: "헤비 메탈".into(), name_en: "Heavy Metal".into(), bands_10: [4.0, 3.0, 1.5, -2.0, -3.0, 0.0, 3.0, 4.5, 4.0, 3.0], bass_boost: 550, virtualizer: 400, reverb_index: 2 },
        EqPreset { id: "vocal".into(), name_ko: "보컬 강화".into(), name_en: "Vocal Boost".into(), bands_10: [-1.5, -1.0, 0.0, 2.0, 4.5, 5.0, 4.0, 2.0, 1.0, 0.0], bass_boost: 150, virtualizer: 350, reverb_index: 1 },
        EqPreset { id: "latin".into(), name_ko: "라틴".into(), name_en: "Latin".into(), bands_10: [3.5, 2.5, 0.0, 0.0, -1.0, -0.5, 1.5, 3.0, 4.0, 4.5], bass_boost: 450, virtualizer: 450, reverb_index: 2 },
        EqPreset { id: "loud".into(), name_ko: "라우드".into(), name_en: "Loud".into(), bands_10: [5.0, 4.0, 2.0, 0.5, 1.0, 2.0, 3.5, 4.5, 5.0, 4.5], bass_boost: 700, virtualizer: 500, reverb_index: 1 },
        EqPreset { id: "piano".into(), name_ko: "피아노".into(), name_en: "Piano".into(), bands_10: [2.5, 2.0, 1.0, 2.0, 2.5, 2.0, 2.5, 3.5, 3.0, 2.0], bass_boost: 200, virtualizer: 450, reverb_index: 4 },
    ]
}
