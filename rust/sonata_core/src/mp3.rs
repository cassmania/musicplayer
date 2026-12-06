//! 다운로더 MP3 변환용 인코더(네이티브 LAME). 자바 jump3r 대신 써서 변환 시간을 줄인다.

use mp3lame_encoder::{Bitrate, Builder, Encoder, FlushNoGap, InterleavedPcm, MonoPcm, Quality};

pub struct Mp3 {
    enc: Encoder,
    ch: u8,
}

fn bitrate(kbps: u32) -> Bitrate {
    match kbps {
        320.. => Bitrate::Kbps320,
        256.. => Bitrate::Kbps256,
        224.. => Bitrate::Kbps224,
        192.. => Bitrate::Kbps192,
        160.. => Bitrate::Kbps160,
        128.. => Bitrate::Kbps128,
        112.. => Bitrate::Kbps112,
        _ => Bitrate::Kbps96,
    }
}

impl Mp3 {
    /// rate: 표본 빈도, ch: 1 또는 2, kbps: 고정 비트레이트. 품질은 자바판(jump3r QUALITY_MIDDLE)과 같은 5.
    pub fn new(rate: u32, ch: u8, kbps: u32) -> Option<Self> {
        let ch = ch.clamp(1, 2);
        let mut b = Builder::new()?;
        b.set_num_channels(ch).ok()?;
        b.set_sample_rate(rate).ok()?;
        b.set_brate(bitrate(kbps)).ok()?;
        b.set_quality(Quality::Good).ok()?;
        Some(Self { enc: b.build().ok()?, ch })
    }

    /// 16비트 PCM(채널이 섞인 순서)을 넣고 나온 MP3 바이트를 out 뒤에 붙인다.
    pub fn encode(&mut self, pcm: &[i16], out: &mut Vec<u8>) -> bool {
        // LAME 는 출력 칸 크기 0 을 '무제한'으로 알아 넘쳐 쓴다 → 넉넉히(1.25배 + 7200) 미리 잡는다
        out.reserve(pcm.len() / self.ch as usize * 5 / 4 + 7200);
        let r = if self.ch == 1 {
            self.enc.encode_to_vec(MonoPcm(pcm), out)
        } else {
            self.enc.encode_to_vec(InterleavedPcm(&pcm[..pcm.len() / 2 * 2]), out)
        };
        r.is_ok()
    }

    /// 남은 프레임을 내보낸다.
    pub fn finish(&mut self, out: &mut Vec<u8>) -> bool {
        out.reserve(7200);
        self.enc.flush_to_vec::<FlushNoGap>(out).is_ok()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn encodes_one_second_of_sine() {
        let mut m = Mp3::new(44_100, 2, 320).expect("인코더");
        let pcm: Vec<i16> = (0..44_100 * 2)
            .map(|i| ((i / 2) as f32 * 440.0 * 2.0 * std::f32::consts::PI / 44_100.0).sin())
            .map(|x| (x * 12_000.0) as i16)
            .collect();
        let mut out = Vec::new();
        assert!(m.encode(&pcm, &mut out));
        assert!(m.finish(&mut out));
        // 320kbps 1초 ≈ 40KB, 첫 바이트는 프레임 동기(0xFF)
        assert!(out.len() > 30_000 && out.len() < 50_000, "크기 {}", out.len());
        assert_eq!(out[0], 0xFF);
    }
}
