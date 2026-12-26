//! Takes the pictures the phone shows: what it does, moment by moment, as the
//! one on the computer does it. Each clip is asked for by its name.
use crate::body::motion::{Body, Sight};
use crate::body::moves::{self, BREATH};
use crate::body::pose::Pose;
use crate::body::pose::Arm;
use crate::body::{habits, note, wear};
use crate::clothes::{ChuteKind, Kind};
use crate::draw::painter::{Doll, Painter};
use crate::draw::picture::{take, view, Picture};
use crate::draw::props::Bubble;
use crate::geom::{smooth, v, V2};
use crate::look::{Lived, Look};
use crate::mind::Thought;
use crate::win::core::Result;
use crate::wish::{Bin, Food, Lands, Paper, Show, Stunt, Wish};
use crate::world::{rect, Screen, World};
use std::fmt::Write;

/// Pixels of a unit, for the way it moves: how large it is drawn is another
/// matter.
const FINE: f32 = 2.2;
/// The room a picture has, in units, and where its feet are in there; and more
/// of that for what carries it down.
const ROOM: (V2, V2) = (v(440.0, 300.0), v(220.0, 255.0));
const SKY: (V2, V2) = (v(760.0, 470.0), v(380.0, 390.0));
const FLOOR: f32 = 4000.0;
const STEP: f32 = 1.0 / 240.0;
const CALM: f32 = 3.8;
/// Longer than anything it does.
const MOST: usize = 600;

struct Shot {
    sight: Sight,
    /// From where it stands, in pixels: a leap is seen in the picture.
    off: V2,
    /// How far it went since the one before, in units.
    goes: V2,
    /// How much there is of what it thinks of.
    cloud: f32,
}

pub struct Clip {
    fps: f32,
    shots: Vec<Shot>,
    thought: Option<Thought>,
    /// It writes on its yellow sheet: that is in two pictures, one below the
    /// words and one above them.
    pub sheet: bool,
    room: (V2, V2),
}

/// What it does under this name, if it is one of a `Show`.
fn show(name: &str) -> Option<Show> {
    let one = |kind: &str| serde_json::Value::String(kind.into());
    if name == "rummage" {
        return Some(Show::Rummage(Bin::Own));
    }
    if let Some(food) = name.strip_prefix("eat_") {
        return serde_json::from_value::<Food>(one(food)).ok().map(Show::Eat);
    }
    if let Some(paper) = name.strip_prefix("fold_") {
        return serde_json::from_value::<Paper>(one(paper)).ok().map(Show::Fold);
    }
    if let Some((stunt, lands)) = name.split_once('_') {
        return Some(Show::Stunt(serde_json::from_value::<Stunt>(one(stunt)).ok()?, serde_json::from_value::<Lands>(one(lands)).ok()?));
    }
    serde_json::from_value::<Show>(one(name)).ok()
}

fn thought(name: &str) -> Option<Thought> {
    Some(match name {
        "music" => Thought::Music,
        "flying" => Thought::Flying,
        "mountain" => Thought::Mountain,
        "game" => Thought::Game,
        "heart" => Thought::Heart,
        "ball" => Thought::Ball,
        "letter" => Thought::Letter,
        "stars" => Thought::Stars,
        "sheep" => Thought::Sheep,
        "bath" => Thought::Bath,
        "scissors" => Thought::Scissors,
        "moon" => Thought::Moon,
        "battery" => Thought::Battery,
        "mosque" => Thought::Mosque,
        food => Thought::Food(serde_json::from_value::<Food>(serde_json::Value::String(food.into())).ok()?),
    })
}

fn world() -> World {
    World { screens: vec![Screen { name: "one".into(), all: rect(0.0, 0.0, 9000.0, FLOOR), floor: FLOOR, scale: 1.0, main: true }], ..World::default() }
}

/// In its clothes, and as old as it is.
fn body(look: &Look) -> Body {
    let mut b = Body::new(FINE, 7);
    b.watches = false;
    b.clumsy = 0.0;
    (b.hat, b.thick, b.chute) = (wear::hat(look), wear::thick(look), look.clothes.chute.kind);
    (b.hair, _, b.old) = look.lived.much();
    b
}

/// It stands there and has got used to it, at the beginning of a breath.
fn calm(look: &Look, world: &World) -> Body {
    let mut b = body(look);
    b.appear(world, v(4500.0, FLOOR), false);
    b.blink = 1e9;
    for _ in 0..240 * 8 {
        b.step(STEP, world, v(0.0, 0.0));
    }
    b.wish(Wish::Stand { secs: 1e9 }, world);
    let left = (CALM - b.clock.rem_euclid(CALM)) / 240.0;
    for _ in 0..240 {
        b.step(left, world, v(0.0, 0.0));
    }
    b
}

fn wait(b: &mut Body, world: &World, secs: f32) {
    for _ in 0..(240.0 * secs) as usize {
        b.step(STEP, world, v(0.0, 0.0));
    }
}

/// Pictures until `ends` says so.
fn film(b: &mut Body, world: &World, fps: f32, mut each: impl FnMut(&mut Body, usize), mut ends: impl FnMut(&Body, usize) -> bool) -> Vec<Shot> {
    let (mut shots, mut was) = (Vec::new(), b.at);
    for n in 0..MOST {
        each(b, n);
        if ends(b, n) {
            break;
        }
        let Some(sight) = b.sight(world) else { break };
        shots.push(Shot { off: sight.feet - b.at, sight, goes: (b.at - was) * (1.0 / FINE), cloud: 0.0 });
        was = b.at;
        let parts = (1.0 / fps / STEP).round();
        for _ in 0..parts as usize {
            b.step(1.0 / fps / parts, world, v(0.0, 0.0));
        }
    }
    shots
}

/// One step again and again, and how it gets into that and out of it.
fn steps(what: &str, side: f32, old: f32) -> Vec<Shot> {
    let at = |far: f32| moves::walk(far, side, false);
    let shot = |pose: Pose, goes: f32| {
        // As body/motion.rs has it: who is old stoops, and takes a cane.
        let mut pose = if old > 0.0 { habits::stoop(pose, old) } else { pose };
        let cane = (old > 0.7) as u8 as f32;
        if cane > 0.0 {
            pose.arms[1] = Arm { up: 0.30, forward: pose.arms[1].forward * 0.4 + 0.30, bend: 0.10, more: 0.0 };
        }
        Shot { sight: Sight { pose, above: Some(0.0), cane, ..Sight::default() }, off: v(0.0, 0.0), goes: v(goes * side, 0.0), cloud: 0.0 }
    };
    let (n, m) = (24, 9);
    let step = 27.0 / n as f32;
    match what {
        "walk" => (0..n).map(|i| shot(at(i as f32 * step), step)).collect(),
        "start" => {
            let far: Vec<f32> = (0..m).map(|i| step * smooth(0.0, m as f32 - 1.0, i as f32 + 0.5)).collect();
            let mut gone = -far.iter().sum::<f32>();
            (0..m).map(|i| { let k = smooth(-0.5, m as f32 - 0.5, i as f32); let s = shot(moves::stand(0.0).to(&at(gone), k), far[i]); gone += far[i]; s }).collect()
        }
        _ => {
            let mut gone = 0.0;
            (0..m).map(|i| { let far = step * smooth(m as f32, 0.0, i as f32); let k = smooth(-0.5, m as f32 - 0.5, i as f32 + 0.5); let s = shot(at(gone).to(&moves::stand(0.0), k), far); gone += far; s }).collect()
        }
    }
}

/// None if there is nothing of that name.
pub fn clip(look: &Look, name: &str) -> Option<Clip> {
    let world = world();
    let plain = |fps: f32, shots: Vec<Shot>| Some(Clip { fps, shots, thought: None, sheet: false, room: ROOM });
    if let Some((what @ ("walk" | "start" | "stop"), way)) = name.split_once('_') {
        return plain(30.0, steps(what, if way == "l" { -1.0 } else { 1.0 }, look.lived.much().2));
    }
    let start = || calm(look, &world);
    match name {
        // One breath, in which it blinks once.
        "stand" => {
            let mut b = start();
            b.blink = b.clock + 1.9;
            return plain(10.0, film(&mut b, &world, 10.0, |b, n| if n > 22 { b.blink = 1e9 }, |_, n| n >= 38));
        }
        // Down onto the floor, there for one breath, and up again.
        "sit_down" => {
            let mut b = start();
            b.clock = CALM * 21.0;
            b.wish(Wish::Sit { secs: 1e9 }, &world);
            return plain(18.0, film(&mut b, &world, 18.0, |_, _| (), |_, n| n >= 16));
        }
        "sit" => {
            const REST: f32 = 4.2;
            let mut b = start();
            b.wish(Wish::Sit { secs: 1e9 }, &world);
            wait(&mut b, &world, 5.0);
            for _ in 0..240 {
                b.clock = REST * 40.0;
                b.step(STEP, &world, v(0.0, 0.0));
            }
            b.clock = REST * 40.0;
            b.blink = b.clock + 2.4;
            return plain(10.0, film(&mut b, &world, 10.0, |b, n| if n > 27 { b.blink = 1e9 }, |_, n| n >= 42));
        }
        "get_up" => {
            let mut b = start();
            b.wish(Wish::Sit { secs: 1e9 }, &world);
            wait(&mut b, &world, 6.0);
            b.wish(Wish::Stand { secs: 1e9 }, &world);
            return plain(18.0, film(&mut b, &world, 18.0, |_, _| (), |_, n| n >= 14));
        }
        // It lies down from standing, sleeps, and gets up again.
        "lie_down" => {
            let mut b = start();
            b.wish(Wish::Sleep, &world);
            return plain(15.0, film(&mut b, &world, 15.0, |_, _| (), |b, n| n > 44 && b.clock.rem_euclid(BREATH) < 1.0 / 15.0));
        }
        "wake" => {
            let mut b = asleep(look, &world);
            b.wish(Wish::Stand { secs: 1e9 }, &world);
            return plain(15.0, film(&mut b, &world, 15.0, |_, _| (), |_, n| n >= 34));
        }
        "sleep" => return plain(6.0, naps(look, &world, 1)),
        // In your hand, there and back.
        "held" => {
            let shot = |i: usize| { let t = 2.0 + i as f32 / 15.0; Shot { sight: Sight { pose: moves::held(t, 0.8), clock: t, ..Sight::default() }, off: v(0.0, 0.0), goes: v(0.0, 0.0), cloud: 0.0 } };
            return plain(15.0, (0..24).map(shot).collect());
        }
        // From not so high up it just drops.
        "drop" => return plain(20.0, falls(look, &world, 110.0, 14)),
        // Sixteen beats, and again.
        "dance" => {
            let mut b = start();
            b.wish(Wish::Dance { tempo: 120.0 }, &world);
            wait(&mut b, &world, 16.0);
            return plain(15.0, film(&mut b, &world, 15.0, |_, _| (), |_, n| n >= 240));
        }
        "note" => {
            let mut b = start();
            b.wish(Wish::Show(Show::Note(0)), &world);
            let shots = film(&mut b, &world, 12.0, |_, _| (), |b, n| n as f32 / 12.0 > note::LONG + 0.5 && b.showing().is_none());
            return Some(Clip { fps: 12.0, shots, thought: None, sheet: true, room: ROOM });
        }
        _ => {}
    }
    // From high up, with something that carries it, and from even higher.
    for (from, high) in [("fall_", 420.0), ("high_", 860.0)] {
        let Some(kind) = name.strip_prefix(from) else { continue };
        let mut look = look.clone();
        look.clothes.chute.kind = serde_json::from_value::<ChuteKind>(serde_json::Value::String(kind.into())).ok().filter(|k| *k != ChuteKind::None)?;
        return Some(Clip { fps: 20.0, shots: falls(&look, &world, high, 12), thought: None, sheet: false, room: SKY });
    }
    // What it dreams of, for two breaths, and what it thinks of.
    let cloud = |mut shots: Vec<Shot>, fps: f32, what: Thought| {
        let long = shots.len() as f32 / fps;
        for (i, s) in shots.iter_mut().enumerate() {
            let t = i as f32 / fps;
            s.cloud = smooth(0.3, 0.8, t) * smooth(long - 0.2, long - 0.6, t);
        }
        Some(Clip { fps, shots, thought: Some(what), sheet: false, room: ROOM })
    };
    if let Some(what) = name.strip_prefix("dream_") {
        return cloud(naps(look, &world, 2), 6.0, thought(what)?);
    }
    if let Some(what) = name.strip_prefix("think_") {
        let what = thought(what)?;
        let mut b = start();
        return cloud(film(&mut b, &world, 12.0, |_, _| (), |_, n| n >= 58), 12.0, what);
    }
    let what = show(name)?;
    let fps = if moves::long(what) > 8.0 { 14.0 } else { 18.0 };
    let mut b = start();
    b.wish(Wish::Show(what), &world);
    plain(fps, film(&mut b, &world, fps, |_, _| (), |b, n| n as f32 / fps > moves::long(what) + 0.55 && b.showing().is_none()))
}

fn asleep(look: &Look, world: &World) -> Body {
    let mut b = calm(look, world);
    b.wish(Wish::Sleep, world);
    wait(&mut b, world, 5.0);
    // At the beginning of a breath, and before it scratches its belly.
    while b.clock.rem_euclid(BREATH) > STEP * 1.5 || b.clock.rem_euclid(73.0) > 14.0 {
        b.step(STEP, world, v(0.0, 0.0));
    }
    b
}

fn naps(look: &Look, world: &World, breaths: usize) -> Vec<Shot> {
    let mut b = asleep(look, world);
    let count = (BREATH * 6.0).round() as usize * breaths;
    film(&mut b, world, 6.0, |_, _| (), |_, n| n >= count)
}

fn falls(look: &Look, world: &World, high: f32, after: usize) -> Vec<Shot> {
    let mut b = body(look);
    b.appear(world, v(4500.0, FLOOR - high * FINE), false);
    b.blink = 1e9;
    let mut stood = 0;
    film(&mut b, world, 20.0, |_, _| (), |b, _| { if b.doing() == "stand" { stood += 1 } stood > after })
}

/// Each number with a comma before the next one.
fn list(all: impl Iterator<Item = f32>) -> String {
    let mut out = String::from("[");
    for (i, x) in all.enumerate() {
        let _ = write!(out, "{}{:.3}", if i > 0 { "," } else { "" }, x);
    }
    out + "]"
}

impl Clip {
    pub fn count(&self) -> usize {
        self.shots.len()
    }

    /// All but the pictures: how fast, how many, how far it goes with each of
    /// them, and where its sheet is.
    pub fn told(&self) -> String {
        let of = |f: &dyn Fn(&Shot) -> f32| list(self.shots.iter().map(f));
        let mut out = format!("{{\"fps\":{},\"n\":{},\"dx\":{},\"dy\":{}", self.fps, self.shots.len(), of(&|s| s.goes.x), of(&|s| s.goes.y));
        if self.sheet {
            let at = |s: &Shot| s.sight.show.map_or(note::LONG, |s| s.1);
            let sheet = |f: &dyn Fn(note::Sheet) -> f32| of(&|s| f(note::sheet(0, at(s))));
            let _ = write!(out, ",\"t\":{},\"sx\":{},\"sy\":{},\"by\":{},\"turn\":{}", of(&at), sheet(&|s| s.at.x), sheet(&|s| s.at.y), sheet(&|s| s.by), sheet(&|s| s.turn));
            let _ = write!(out, ",\"row\":{},\"px\":{}", of(&|s| note::pencil(0, at(s)).map_or(-1.0, |p| if p.down { p.row as f32 } else { p.row as f32 + 0.5 })), of(&|s| note::pencil(0, at(s)).map_or(0.0, |p| p.at.x)));
        }
        out + "}"
    }

    /// One of the pictures, `fine` pixels being a unit, cut to what is in it,
    /// and where its left upper corner is, from between its feet. `layer` is 0
    /// for all, 1 for what is below the words of the sheet, 2 for what is above.
    pub fn picture(&self, p: &mut Painter, doll: &Doll, fine: f32, n: usize, layer: u8) -> Result<Option<(i32, i32, Picture)>> {
        let Some(shot) = self.shots.get(n) else { return Ok(None) };
        let (look, s) = (&doll.look, &shot.sight);
        let (room, feet) = self.room;
        let (wide, high) = ((room.x * fine).ceil(), (room.y * fine).ceil());
        let (x, y) = ((feet.x * fine).round(), (feet.y * fine).round());
        let view = view(fine, x + shot.off.x / FINE * fine, y + shot.off.y / FINE * fine);
        p.layer = layer;
        let all = take(p, wide as u32, high as u32, |p| {
            if layer != 2 {
                p.shadow(s, &view)?;
                p.behind(s, look, &view)?;
                p.creature(doll, &s.pose, &view)?;
                p.around(s, look, &view)?;
                if let Some(what) = self.thought {
                    p.bubble(&Bubble { what, shown: shot.cloud, at: v(21.0, -47.0) }, s, &view)?;
                }
            }
            p.over(doll, s, &view)
        })?;
        Ok(all.filled().map(|at| (at.0 as i32 - x as i32, at.1 as i32 - y as i32, all.cut(at))))
    }
}

/// What the app hands over: a look, and what its days have done to it, each
/// from 0 to 1.
pub fn read(text: &[u8]) -> Look {
    let all: serde_json::Value = serde_json::from_slice(text).unwrap_or_default();
    let mut look: Look = serde_json::from_value(all["look"].clone()).unwrap_or_default();
    let much = |key: &str| all[key].as_f64().unwrap_or(0.0) as f32;
    look.lived = Lived::of(much("hair"), much("dirt"), much("old"));
    look
}

/// All there is to wear, the outfits, and how it looks at first.
pub fn wardrobe() -> String {
    use crate::clothes::Outfit;
    let outfits: Vec<_> = Outfit::ALL.iter().map(|o| serde_json::json!({ "key": o, "names": o.names(), "clothes": o.clothes() })).collect();
    let chutes: Vec<_> = ChuteKind::ALL.iter().map(|k| serde_json::json!(k)).collect();
    serde_json::json!({ "pieces": crate::clothes::wardrobe(), "outfits": outfits, "usual": Look::default(), "chutes": chutes }).to_string()
}
