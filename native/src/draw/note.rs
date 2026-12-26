//! The yellow sheet it writes on: cut out by hand, with lines and a corner that
//! curls, what is written there, the pencil, and the pin that holds it.
use super::painter::{placed, point, Doll, Painter};
use super::picture::{take, Picture};
use crate::body::figure::Part;
use crate::body::motion::Sight;
use crate::body::note::{self, ASKEW, FIRST, HALF, PIN, PITCH, STICKS};
use crate::color::{hex, Rgb};
use crate::geom::{smooth, v, Dice, V2};
use crate::sayings;
use crate::wish::Show;
use crate::win::core::Result;
use crate::win::numerics::Matrix3x2;

const RULE: Rgb = hex(0x5E93BE);
/// What a picture of it has around it, for its shadow and the pin.
const AROUND: V2 = v(22.0, 26.0);

/// Its edge as scissors leave it that a hand leads: nearly straight, with a
/// corner where they were set again. Its lower left corner is rolled up.
fn edge() -> Vec<V2> {
    let mut dice = Dice::new(41);
    let corners = [v(-HALF.x + 2.0, -HALF.y + 3.0), v(HALF.x - 3.0, -HALF.y), v(HALF.x, HALF.y - 4.0), v(-HALF.x + 34.0, HALF.y)];
    let mut line = Vec::new();
    for (a, b) in corners.iter().zip(&corners[1..]) {
        let (way, steps) = (*b - *a, ((*b - *a).len() / 23.0) as usize);
        let off = way.unit().side();
        for i in 0..steps {
            let k = i as f32 / steps as f32;
            line.push(*a + way * k + if i == 0 { v(0.0, 0.0) } else { off * (2.3 * dice.about()) });
        }
    }
    line.push(corners[3]);
    // Where it is bent, and up the left side again.
    line.extend([v(-HALF.x + 17.0, HALF.y - 13.0), v(-HALF.x + 1.5, HALF.y - 31.0), v(-HALF.x + 3.0, 30.0), v(-HALF.x - 0.5, -14.0), v(-HALF.x + 3.2, -52.0)]);
    line
}

impl Painter {
    /// The sheet about 0 in lengths of its own, as `to` has it, without words.
    fn yellow(&mut self, n: u16, to: &Matrix3x2) -> Result<()> {
        let line = edge();
        let shape = self.corners(&line, true)?;
        let dc = self.dc.clone();
        unsafe {
            // Its shadow, softer further out.
            dc.SetTransform(&placed(v(2.0, 5.0), 0.0, v(1.0, 1.0), to));
            for wide in [22.0, 16.0, 11.0, 7.0, 3.5] {
                dc.DrawGeometry(&shape, self.ink(hex(0x2B1C05), 0.045), wide, &self.round);
            }
            dc.FillGeometry(&shape, self.ink(hex(0x2B1C05), 0.20), None);
            dc.SetTransform(to);
            let still = Matrix3x2::identity();
            let paper = self.along(v(-60.0, -HALF.y), v(50.0, HALF.y), &still, &[(0.0, hex(0xF6C23A), 1.0), (0.22, hex(0xFBD251), 1.0), (0.62, hex(0xFFE37F), 1.0), (1.0, hex(0xF8D152), 1.0)])?;
            dc.FillGeometry(&shape, &paper, None);
            // Lines, and one down the side where it begins.
            for row in 0..5 {
                let y = FIRST + PITCH * row as f32;
                let from = if y > 66.0 { -HALF.x + 30.0 + (y - 66.0) * 0.2 } else { -HALF.x + 5.0 };
                dc.DrawLine(point(v(from, y)), point(v(HALF.x - 4.0, y)), self.ink(RULE, 0.50), 1.1, None);
            }
            let side = if sayings::get(n).arabic { HALF.x - 13.0 } else { -HALF.x + 13.0 };
            dc.DrawLine(point(v(side, -HALF.y + 4.0)), point(v(side, if side > 0.0 { HALF.y - 6.0 } else { HALF.y - 34.0 })), self.ink(hex(0xD9584A), 0.42), 1.1, None);
            dc.DrawGeometry(&shape, self.ink(hex(0xB9831A), 0.55), 0.9, &self.round);

            // The corner, rolled over: its shadow on the sheet, and its back.
            let (a, b, tip) = (v(-HALF.x + 1.5, HALF.y - 31.0), v(-HALF.x + 34.0, HALF.y), v(-HALF.x + 31.0, HALF.y - 34.0));
            let roll = |off: V2, more: f32| [a + off, a.to(tip, 0.5) + v(-3.0, -5.0) * more + off, tip + off + v(2.0, -2.0) * more, tip.to(b, 0.5) + v(5.0, 3.0) * more + off, b + off, a.to(b, 0.5) + v(2.0, -2.0) + off];
            for (off, more, dark) in [(v(3.0, -3.0), 1.5, 0.06), (v(2.0, -2.0), 1.3, 0.08), (v(1.0, -1.0), 1.1, 0.10)] {
                let shade = self.through(&roll(off, more), true)?;
                dc.FillGeometry(&shade, self.ink(hex(0x6B4405), dark), None);
            }
            let back = self.through(&roll(v(0.0, 0.0), 1.0), true)?;
            let sheen = self.along(a.to(b, 0.5), tip, &still, &[(0.0, hex(0xE0A62C), 1.0), (0.35, hex(0xFFEFAE), 1.0), (0.70, hex(0xFFE58C), 1.0), (1.0, hex(0xEDBB43), 1.0)])?;
            dc.FillGeometry(&back, &sheen, None);
        }
        Ok(())
    }

    /// A red one, with its needle at 0; `far` is how much of that is in.
    fn push_pin(&mut self, far: f32, to: &Matrix3x2) -> Result<()> {
        let dc = self.dc.clone();
        unsafe {
            dc.SetTransform(to);
            // It leans to the upper right, towards the light.
            let way = v(0.50, -0.866);
            let foot = way * (13.0 - 7.0 * far);
            if far > 0.5 {
                self.glow(v(5.0, 5.0), v(13.0, 7.5), &[(0.0, hex(0x3B1E00), 0.42), (0.5, hex(0x3B1E00), 0.20), (1.0, hex(0x3B1E00), 0.0)])?;
            }
            dc.DrawLine(point(v(0.0, 0.0)), point(foot), self.ink(hex(0x6E7682), 1.0), 1.9, &self.round);
            dc.DrawLine(point(v(-0.3, 0.0)), point(foot + v(-0.3, 0.0)), self.ink(hex(0xE9EEF4), 1.0), 0.8, &self.round);
            // From its foot to its head: a rim, a waist and a broad end.
            let across = way.side();
            let ring = |k: f32, half: f32| -> Vec<V2> { (0..20).map(|i| { let (s, c) = (i as f32 / 20.0 * std::f32::consts::TAU).sin_cos(); foot + way * (k + s * half * 0.42) + across * (c * half) }).collect() };
            let side = |parts: &[(f32, f32)]| -> Vec<V2> { parts.iter().map(|(k, half)| foot + way * *k + across * *half).chain(parts.iter().rev().map(|(k, half)| foot + way * *k - across * *half)).collect() };
            let still = Matrix3x2::identity();
            let red = [(0.0, hex(0xFF7A6B), 1.0), (0.28, hex(0xEE2F2A), 1.0), (0.70, hex(0xC1121A), 1.0), (1.0, hex(0x7E070F), 1.0)];
            for (points, half) in [(ring(0.0, 8.2), 8.2), (ring(1.8, 8.2), 8.2), (side(&[(2.0, 4.6), (6.0, 3.7), (11.0, 4.2), (13.5, 6.4)]), 6.0), (ring(14.0, 6.8), 6.8), (ring(16.5, 6.8), 6.8)] {
                let shape = self.corners(&points, true)?;
                let left = if across.x < 0.0 { across } else { -across };
                let fill = self.along(foot + left * half, foot - left * half, &still, &red)?;
                dc.FillGeometry(&shape, &fill, None);
            }
            let top = self.corners(&ring(16.5, 5.9), true)?;
            dc.FillGeometry(&top, self.ink(hex(0xF4524A), 1.0), None);
            self.glow(foot + way * 17.2 + v(-1.8, -0.8), v(3.4, 2.0), &[(0.0, hex(0xFFFFFF), 0.95), (0.5, hex(0xFFD9D4), 0.6), (1.0, hex(0xFFD9D4), 0.0)])
        }
    }

    /// Its point is at 0, and it lies back in the hand.
    fn note_pencil(&mut self, to: &Matrix3x2) -> Result<()> {
        unsafe { self.dc.SetTransform(to) };
        let part = |from: f32, till: f32, a: f32, b: f32| vec![v(from, -a), v(till, -b), v(till, b), v(from, a)];
        for (points, color) in [(part(9.0, 40.0, 3.1, 3.1), hex(0x2F9E77)), (vec![v(9.0, -3.1), v(40.0, -3.1), v(40.0, -1.1), v(9.0, -1.1)], hex(0x62C9A2)), (part(2.6, 9.0, 0.9, 3.1), hex(0xF0CFA0)), (part(0.0, 2.8, 0.2, 1.0), hex(0x2C2F3A)), (part(40.0, 43.0, 3.1, 3.1), hex(0xC9CFD8)), (part(43.0, 48.0, 3.0, 2.6), hex(0xF2828F))] {
            let shape = self.corners(&points, true)?;
            unsafe { self.dc.FillGeometry(&shape, self.ink(color, 1.0), None) };
        }
        Ok(())
    }

    /// The sheet and what is before it: this comes after the creature and all
    /// that is around it, as its hands are in front again.
    pub fn over(&mut self, doll: &Doll, s: &Sight, view: &Matrix3x2) -> Result<()> {
        let Some((Show::Note(n), t)) = s.show else { return Ok(()) };
        if t < 0.12 {
            return Ok(());
        }
        let sheet = note::sheet(n, t);
        let to = |at: V2, turn: f32, by: f32| placed(at, turn, v(by, by), view);
        let layer = self.layer;
        if layer != 2 {
            self.yellow(n, &to(sheet.at, sheet.turn, sheet.by))?;
        }
        if layer == 1 {
            return Ok(());
        }
        let pin = note::pin(n, t);
        if let Some((at, far)) = pin {
            self.push_pin(far, &to(at, sheet.turn, note::PINNED))?;
        }
        if (0.7..6.75).contains(&t) {
            let tip = note::pencil(n, t).map_or(v(0.0, 0.0), |p| p.at);
            let up = 1.0 - smooth(0.7, 0.95, t) * smooth(6.75, 6.4, t);
            let hand = crate::body::figure::hand(1, &s.pose).times(s.pose.size);
            // It lies in the hand, wherever that is.
            let at = sheet.on(tip).to(hand + v(-7.0, 1.0), up);
            let way = hand + v(-4.5, -5.5) - at;
            self.note_pencil(&to(at, way.y.atan2(way.x), 0.62))?;
        }
        // A star where it went in.
        let past = t - STICKS;
        if (0.0..0.5).contains(&past) {
            for i in 0..5 {
                let (sin, cos) = (-std::f32::consts::PI * (0.05 + 0.225 * i as f32)).sin_cos();
                let at = sheet.on(PIN) + v(cos, sin) * (9.0 + 26.0 * (1.0 - (-past * 8.0).exp()));
                self.star(at, 3.0 * smooth(0.5, 0.1, past), past * 4.0 + i as f32, smooth(0.5, 0.2, past), view)?;
            }
        }
        let (hands, arm) = (note::before(t), note::arm_before(t));
        self.parts(doll, &s.pose, view, |part| match part {
            Part::Hand(i) => hands.get(i).is_some_and(|b| *b),
            Part::Arm(1) => arm,
            _ => false,
        })
    }
}

/// The sheet as it hangs there, `wide` pixels from side to side, and where in
/// the picture the point of the pin is.
pub fn hanging(painter: &mut Painter, n: u16, wide: f32) -> Result<(Picture, V2)> {
    let by = wide / (HALF.x * 2.0);
    let half = (HALF + AROUND) * by;
    let size = ((half.x * 2.0).ceil() as u32, (half.y * 2.0).ceil() as u32);
    let to = placed(half, ASKEW, v(by, by), &Matrix3x2::identity());
    let picture = take(painter, size.0, size.1, |p| {
        p.yellow(n, &to)?;
        p.push_pin(1.0, &placed(half + PIN.turned(ASKEW) * by, ASKEW, v(by, by), &Matrix3x2::identity()))
    })?;
    Ok((picture, half + PIN.turned(ASKEW) * by))
}
