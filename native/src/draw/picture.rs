//! Drawing into a picture: for the settings, and for each moment of what it does.
use super::painter::{Doll, Painter};
use crate::body::chutes;
use crate::body::motion::{Chute, Sight};
use crate::body::pose::Pose;
use crate::body::wear::{aside, tall};
use crate::clothes::ChuteKind;
use crate::look::{EarShape, Look};
use crate::win::core::Result;
use crate::win::numerics::Matrix3x2;

/// Red, green, blue and how solid, for each pixel, row by row; the colors are
/// darkened by what shines through.
pub struct Picture {
    pub width: u32,
    pub height: u32,
    pub pixels: Vec<u8>,
}

/// What `draw` draws, on nothing.
pub fn take(painter: &mut Painter, width: u32, height: u32, draw: impl FnOnce(&mut Painter) -> Result<()>) -> Result<Picture> {
    painter.dc.begin(tiny_skia::Pixmap::new(width.max(1), height.max(1)).ok_or(crate::win::core::Error("too large"))?);
    let drawn = draw(painter);
    let map = painter.dc.end();
    drawn?;
    Ok(Picture { width: map.width(), height: map.height(), pixels: map.take() })
}

/// `fine` pixels for a unit, and between its feet is that place.
pub fn view(fine: f32, x: f32, y: f32) -> Matrix3x2 {
    Matrix3x2 { M11: fine, M12: 0.0, M21: 0.0, M22: fine, M31: x, M32: y }
}

/// How much higher than its hair the ears go, in units.
fn ears(look: &Look) -> f32 {
    let high = match look.ears.shape {
        EarShape::Long => 40.0,
        EarShape::Pointed => 14.0,
        _ => 0.0,
    };
    high * (look.ears.size as f32 / 100.0).max(1.0)
}

/// How it looks when it stands there and looks at you, on nothing: for a page
/// where one chooses how it should be. As large as fits into the picture.
pub fn portrait(painter: &mut Painter, look: &Look, width: u32, height: u32) -> Result<Picture> {
    let (aside, up) = (aside(look), (112.0 + ears(look)).max(80.0 + tall(look)));
    let fine = (width as f32 / (aside * 2.0)).min(height as f32 / (up + 6.0)).max(0.05);
    let doll = Doll::new(look, fine);
    let view = view(fine, width as f32 / 2.0, height as f32 / 2.0 + (up - 6.0) / 2.0 * fine);
    take(painter, width, height, |p| p.creature(&doll, &Pose::default(), &view))
}

/// How it comes down from high up with what `look.clothes.chute` names, or with
/// its shorts if that is none: all of it, open, on nothing.
pub fn portrait_falling(painter: &mut Painter, look: &Look, width: u32, height: u32) -> Result<Picture> {
    let kind = if look.clothes.chute.is_on() { look.clothes.chute.kind } else { ChuteKind::Shorts };
    // A moment at which its eyes are open.
    let (t, clock) = (2.35, 2.35);
    let swing = chutes::way(kind, clock).rest * 0.6;
    let mut pose = chutes::pose(kind, t, clock, swing);
    pose.lean += swing;
    pose.busy = 1.0;
    let sight = Sight { pose, chute: Some(Chute { kind, out: 1.0, held: 1.0, open: 1.0, down: None, failed: None, swing }), clock, ..Sight::default() };
    let draw = |p: &mut Painter, fine: f32, x: f32, y: f32| {
        let (doll, view) = (Doll::new(look, fine), view(fine, x, y));
        p.behind(&sight, look, &view).and_then(|_| p.creature(&doll, &sight.pose, &view)).and_then(|_| p.around(&sight, look, &view))
    };
    // Once small, to see how much room it takes.
    const SMALL: u32 = 200;
    let small = take(painter, SMALL, SMALL, |p| draw(p, 0.5, 100.0, 140.0))?;
    let (left, top, right, bottom) = small.filled().unwrap_or((0, 0, SMALL, SMALL));
    let (wide, tall) = ((right - left) as f32 * 2.0 + 4.0, (bottom - top) as f32 * 2.0 + 4.0);
    let fine = ((width as f32 - 4.0) / wide).min((height as f32 - 4.0) / tall).max(0.05);
    let middle = ((left + right) as f32 - 200.0, (top + bottom) as f32 - 280.0);
    take(painter, width, height, |p| draw(p, fine, width as f32 / 2.0 - middle.0 * fine, height as f32 / 2.0 - middle.1 * fine))
}

impl Picture {
    /// The room that isn't empty: from the left, the top, to the right and the
    /// bottom, the last two being one further.
    pub fn filled(&self) -> Option<(u32, u32, u32, u32)> {
        let wide = self.width as usize * 4;
        // All of a row at once: that is much faster than to stop at the first.
        let seen = |row: &[u8]| row.chunks_exact(4).fold(0, |most, p| p[3].max(most)) > 3;
        let rows = || self.pixels.chunks_exact(wide);
        let top = rows().position(seen)?;
        let bottom = self.height as usize - rows().rev().position(seen)?;
        let (mut left, mut right) = (self.width as usize, 0);
        for row in rows().take(bottom).skip(top) {
            if let Some(x) = row[..left * 4].chunks_exact(4).position(|p| p[3] > 3) {
                left = x;
            }
            if let Some(x) = row[right * 4..].chunks_exact(4).rposition(|p| p[3] > 3) {
                right += x + 1;
            }
        }
        Some((left as u32, top as u32, right as u32, bottom as u32))
    }

    pub fn cut(&self, (left, top, right, bottom): (u32, u32, u32, u32)) -> Picture {
        let row = |y: u32| &self.pixels[((y * self.width + left) * 4) as usize..((y * self.width + right) * 4) as usize];
        Picture { width: right - left, height: bottom - top, pixels: (top..bottom).flat_map(|y| row(y).iter().copied()).collect() }
    }
}
