//! Takes clips on the computer, to look at them and to see how long it takes:
//! film <look.json> <fine> <folder or -> <clip>...
use mishmish::draw::painter::{Doll, Painter};
use mishmish::film::{clip, read};
use std::time::Instant;

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let (look, fine) = (read(&std::fs::read(&args[0]).unwrap()), args[1].parse::<f32>().unwrap());
    let begun = Instant::now();
    let (mut p, doll) = (Painter::new(), Doll::new(&look, fine));
    println!("doll {} locks, {:.1} ms", doll.locks(), begun.elapsed().as_secs_f32() * 1000.0);
    for name in &args[3..] {
        let begun = Instant::now();
        let Some(clip) = clip(&look, name) else { println!("{name}: there is none"); continue };
        let moved = begun.elapsed().as_secs_f32() * 1000.0;
        let begun = Instant::now();
        let mut far = [0i32; 4];
        for n in 0..clip.count() {
            for layer in if clip.sheet { 1..3u8 } else { 0..1u8 } {
                let Some((x, y, one)) = clip.picture(&mut p, &doll, fine, n, layer).unwrap() else { continue };
                far = [far[0].min(x), far[1].min(y), far[2].max(x + one.width as i32), far[3].max(y + one.height as i32)];
                if args[2] != "-" {
                    let folder = format!("{}/{name}", args[2]);
                    std::fs::create_dir_all(&folder).unwrap();
                    let mut plain = one.pixels.clone();
                    for p in plain.chunks_exact_mut(4).filter(|p| p[3] > 0 && p[3] < 255) {
                        let a = p[3] as u32;
                        p[..3].iter_mut().for_each(|c| *c = ((*c as u32 * 255 + a / 2) / a).min(255) as u8);
                    }
                    let file = std::fs::File::create(format!("{folder}/{layer}{n:03}_{x}_{y}.png")).unwrap();
                    let mut out = png::Encoder::new(file, one.width, one.height);
                    out.set_color(png::ColorType::Rgba);
                    out.write_header().unwrap().write_image_data(&plain).unwrap();
                }
            }
        }
        println!("{name}: {} pictures, moves {moved:.0} ms, {:.1} ms each, from {},{} to {},{}", clip.count(), begun.elapsed().as_secs_f32() * 1000.0 / clip.count().max(1) as f32, far[0], far[1], far[2], far[3]);
    }
}
