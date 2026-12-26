//! The few things of Windows' Direct2D that the drawing asks for, done by the
//! processor and without Windows. The names are the ones Windows gives them, so
//! that the drawing itself is the same one as on the computer.
#![allow(non_snake_case, non_camel_case_types, non_upper_case_globals, clippy::missing_safety_doc)]

pub mod core {
    #[derive(Debug, Clone)]
    pub struct Error(pub &'static str);
    impl std::fmt::Display for Error {
        fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
            f.write_str(self.0)
        }
    }
    impl std::error::Error for Error {}
    pub type Result<T> = std::result::Result<T, Error>;

    /// One thing seen as another.
    pub trait Interface {
        fn cast<'a, T: From<&'a Self>>(&'a self) -> Result<T> {
            Ok(T::from(self))
        }
    }
}

pub mod numerics {
    #[derive(Clone, Copy, Debug, Default, PartialEq)]
    pub struct Vector2 {
        pub X: f32,
        pub Y: f32,
    }

    /// What is on its left comes first.
    #[repr(C)]
    #[derive(Clone, Copy, Debug, Default, PartialEq)]
    pub struct Matrix3x2 {
        pub M11: f32,
        pub M12: f32,
        pub M21: f32,
        pub M22: f32,
        pub M31: f32,
        pub M32: f32,
    }

    impl Matrix3x2 {
        pub const fn identity() -> Self {
            Self { M11: 1.0, M12: 0.0, M21: 0.0, M22: 1.0, M31: 0.0, M32: 0.0 }
        }

        pub fn on(&self, x: f32, y: f32) -> (f32, f32) {
            (x * self.M11 + y * self.M21 + self.M31, x * self.M12 + y * self.M22 + self.M32)
        }
    }

    impl std::ops::Mul for Matrix3x2 {
        type Output = Self;
        fn mul(self, o: Self) -> Self {
            Self {
                M11: self.M11 * o.M11 + self.M12 * o.M21,
                M12: self.M11 * o.M12 + self.M12 * o.M22,
                M21: self.M21 * o.M11 + self.M22 * o.M21,
                M22: self.M21 * o.M12 + self.M22 * o.M22,
                M31: self.M31 * o.M11 + self.M32 * o.M21 + o.M31,
                M32: self.M31 * o.M12 + self.M32 * o.M22 + o.M32,
            }
        }
    }
}

pub mod d2d {
    use super::core::{Interface, Result};
    use super::numerics::{Matrix3x2, Vector2};
    use std::cell::{Cell, RefCell};
    use std::mem::ManuallyDrop;
    use std::rc::Rc;
    use tiny_skia as ts;

    #[repr(C)]
    #[derive(Clone, Copy, Debug, Default, PartialEq)]
    pub struct D2D1_COLOR_F {
        pub r: f32,
        pub g: f32,
        pub b: f32,
        pub a: f32,
    }
    #[repr(C)]
    #[derive(Clone, Copy, Debug, Default)]
    pub struct D2D_RECT_F {
        pub left: f32,
        pub top: f32,
        pub right: f32,
        pub bottom: f32,
    }
    #[repr(C)]
    #[derive(Clone, Copy, Debug, Default)]
    pub struct D2D_RECT_U {
        pub left: u32,
        pub top: u32,
        pub right: u32,
        pub bottom: u32,
    }
    #[derive(Clone, Copy, Debug, Default)]
    pub struct D2D1_ELLIPSE {
        pub point: Vector2,
        pub radiusX: f32,
        pub radiusY: f32,
    }
    #[derive(Clone, Copy, Debug, Default)]
    pub struct D2D1_ROUNDED_RECT {
        pub rect: D2D_RECT_F,
        pub radiusX: f32,
        pub radiusY: f32,
    }
    #[derive(Clone, Copy, Debug, Default)]
    pub struct D2D1_BEZIER_SEGMENT {
        pub point1: Vector2,
        pub point2: Vector2,
        pub point3: Vector2,
    }

    #[derive(Clone, Copy, PartialEq, Eq)]
    pub enum Fill {
        Alternate,
        Winding,
    }
    pub const D2D1_FILL_MODE_WINDING: Fill = Fill::Winding;
    pub const D2D1_FIGURE_BEGIN_FILLED: bool = true;
    pub const D2D1_FIGURE_BEGIN_HOLLOW: bool = false;
    pub const D2D1_FIGURE_END_CLOSED: bool = true;
    pub const D2D1_FIGURE_END_OPEN: bool = false;
    pub const D2D1_ANTIALIAS_MODE_PER_PRIMITIVE: bool = true;
    pub const D2D1_ANTIALIAS_MODE_ALIASED: bool = false;
    pub const D2D1_LAYER_OPTIONS1_NONE: () = ();
    pub const D2D1_BITMAP_INTERPOLATION_MODE_LINEAR: () = ();
    pub const D2D1_SPRITE_OPTIONS_NONE: () = ();

    // What one draws with.

    pub struct Stops(Vec<ts::GradientStop>);

    pub fn stops(list: &[(f32, D2D1_COLOR_F)]) -> Rc<Stops> {
        let color = |c: D2D1_COLOR_F| ts::Color::from_rgba(c.r.clamp(0.0, 1.0), c.g.clamp(0.0, 1.0), c.b.clamp(0.0, 1.0), c.a.clamp(0.0, 1.0)).unwrap_or(ts::Color::TRANSPARENT);
        let mut all = Vec::with_capacity(list.len());
        for (i, (at, c)) in list.iter().enumerate() {
            // Between a clear and a solid color Direct2D mixes what is seen of
            // them, and not the colors themselves.
            if let Some((was, b)) = i.checked_sub(1).map(|i| list[i]) {
                if (b.a - c.a).abs() > 0.004 && ((b.r - c.r).abs() + (b.g - c.g).abs() + (b.b - c.b).abs()) > 0.004 {
                    for k in 1..6 {
                        let k = k as f32 / 6.0;
                        let a = b.a + (c.a - b.a) * k;
                        let one = |x: f32, y: f32| (x * b.a * (1.0 - k) + y * c.a * k) / a.max(1e-5);
                        all.push(ts::GradientStop::new(was + (at - was) * k, color(D2D1_COLOR_F { r: one(b.r, c.r), g: one(b.g, c.g), b: one(b.b, c.b), a })));
                    }
                }
            }
            all.push(ts::GradientStop::new(*at, color(*c)));
        }
        Rc::new(Stops(all))
    }

    struct Radial {
        stops: Rc<Stops>,
        middle: Cell<Vector2>,
        from: Cell<Vector2>,
        half: Cell<(f32, f32)>,
    }

    struct Linear {
        stops: Rc<Stops>,
        from: Cell<Vector2>,
        to: Cell<Vector2>,
        way: Cell<Matrix3x2>,
    }

    #[derive(Clone)]
    pub struct ID2D1SolidColorBrush(Rc<Cell<D2D1_COLOR_F>>);
    #[derive(Clone)]
    pub struct ID2D1RadialGradientBrush(Rc<Radial>);
    #[derive(Clone)]
    pub struct ID2D1LinearGradientBrush(Rc<Linear>);
    #[derive(Clone)]
    pub enum ID2D1Brush {
        Solid(ID2D1SolidColorBrush),
        Radial(ID2D1RadialGradientBrush),
        Linear(ID2D1LinearGradientBrush),
    }

    impl ID2D1SolidColorBrush {
        pub fn new(color: &D2D1_COLOR_F) -> Self {
            Self(Rc::new(Cell::new(*color)))
        }
        pub unsafe fn SetColor(&self, color: &D2D1_COLOR_F) {
            self.0.set(*color);
        }
    }

    impl ID2D1RadialGradientBrush {
        pub fn new(stops: Rc<Stops>) -> Self {
            Self(Rc::new(Radial { stops, middle: Cell::default(), from: Cell::default(), half: Cell::new((1.0, 1.0)) }))
        }
        pub unsafe fn SetCenter(&self, at: Vector2) {
            self.0.middle.set(at);
        }
        pub unsafe fn SetGradientOriginOffset(&self, by: Vector2) {
            self.0.from.set(by);
        }
        pub unsafe fn SetRadiusX(&self, x: f32) {
            self.0.half.set((x, self.0.half.get().1));
        }
        pub unsafe fn SetRadiusY(&self, y: f32) {
            self.0.half.set((self.0.half.get().0, y));
        }
    }

    impl ID2D1LinearGradientBrush {
        pub fn new(from: Vector2, to: Vector2, stops: Rc<Stops>) -> Self {
            Self(Rc::new(Linear { stops, from: Cell::new(from), to: Cell::new(to), way: Cell::new(Matrix3x2::identity()) }))
        }
        pub unsafe fn SetStartPoint(&self, at: Vector2) {
            self.0.from.set(at);
        }
        pub unsafe fn SetEndPoint(&self, at: Vector2) {
            self.0.to.set(at);
        }
        pub unsafe fn SetTransform(&self, way: &Matrix3x2) {
            self.0.way.set(*way);
        }
    }

    impl Interface for ID2D1SolidColorBrush {}
    impl Interface for ID2D1RadialGradientBrush {}
    impl Interface for ID2D1LinearGradientBrush {}
    impl From<&ID2D1SolidColorBrush> for ID2D1Brush {
        fn from(b: &ID2D1SolidColorBrush) -> Self {
            Self::Solid(b.clone())
        }
    }
    impl From<&ID2D1RadialGradientBrush> for ID2D1Brush {
        fn from(b: &ID2D1RadialGradientBrush) -> Self {
            Self::Radial(b.clone())
        }
    }
    impl From<&ID2D1LinearGradientBrush> for ID2D1Brush {
        fn from(b: &ID2D1LinearGradientBrush) -> Self {
            Self::Linear(b.clone())
        }
    }

    /// Whatever has a color for each place. None if nothing would be seen.
    pub trait Ink {
        fn shader(&self) -> Option<ts::Shader<'static>>;
    }

    impl Ink for ID2D1SolidColorBrush {
        fn shader(&self) -> Option<ts::Shader<'static>> {
            let c = self.0.get();
            if c.a <= 0.0 {
                return None;
            }
            ts::Color::from_rgba(c.r.clamp(0.0, 1.0), c.g.clamp(0.0, 1.0), c.b.clamp(0.0, 1.0), c.a.clamp(0.0, 1.0)).map(ts::Shader::SolidColor)
        }
    }

    impl Ink for ID2D1RadialGradientBrush {
        fn shader(&self) -> Option<ts::Shader<'static>> {
            let (r, at, off) = (&self.0, self.0.middle.get(), self.0.from.get());
            let (x, y) = r.half.get();
            if !(x > 1e-4 && y > 1e-4) {
                return None;
            }
            // The brightest place has to be inside.
            let (mut fx, mut fy) = (off.X / x, off.Y / y);
            let far = (fx * fx + fy * fy).sqrt();
            if far > 0.98 {
                (fx, fy) = (fx / far * 0.98, fy / far * 0.98);
            }
            ts::RadialGradient::new(ts::Point::from_xy(fx, fy), ts::Point::from_xy(0.0, 0.0), 1.0, r.stops.0.clone(), ts::SpreadMode::Pad, ts::Transform::from_row(x, 0.0, 0.0, y, at.X, at.Y))
        }
    }

    impl Ink for ID2D1LinearGradientBrush {
        fn shader(&self) -> Option<ts::Shader<'static>> {
            let (from, to) = (self.0.from.get(), self.0.to.get());
            ts::LinearGradient::new(ts::Point::from_xy(from.X, from.Y), ts::Point::from_xy(to.X, to.Y), self.0.stops.0.clone(), ts::SpreadMode::Pad, row(&self.0.way.get()))
        }
    }

    impl Ink for ID2D1Brush {
        fn shader(&self) -> Option<ts::Shader<'static>> {
            match self {
                Self::Solid(b) => b.shader(),
                Self::Radial(b) => b.shader(),
                Self::Linear(b) => b.shader(),
            }
        }
    }

    fn row(m: &Matrix3x2) -> ts::Transform {
        ts::Transform::from_row(m.M11, m.M12, m.M21, m.M22, m.M31, m.M32)
    }

    // Shapes.

    #[derive(Clone)]
    pub struct ID2D1PathGeometry1(Rc<(Option<ts::Path>, ts::FillRule)>);
    pub type ID2D1Geometry = ID2D1PathGeometry1;
    impl Interface for ID2D1PathGeometry1 {}
    impl From<&ID2D1PathGeometry1> for ID2D1PathGeometry1 {
        fn from(g: &ID2D1PathGeometry1) -> Self {
            g.clone()
        }
    }

    pub struct ID2D1GeometrySink {
        way: RefCell<ts::PathBuilder>,
        rule: Cell<ts::FillRule>,
    }

    impl ID2D1GeometrySink {
        pub fn new() -> Self {
            Self { way: RefCell::new(ts::PathBuilder::new()), rule: Cell::new(ts::FillRule::EvenOdd) }
        }
        pub fn done(self) -> ID2D1PathGeometry1 {
            ID2D1PathGeometry1(Rc::new((self.way.into_inner().finish(), self.rule.get())))
        }
        pub unsafe fn SetFillMode(&self, mode: Fill) {
            self.rule.set(if mode == Fill::Winding { ts::FillRule::Winding } else { ts::FillRule::EvenOdd });
        }
        pub unsafe fn BeginFigure(&self, at: Vector2, _filled: bool) {
            self.way.borrow_mut().move_to(at.X, at.Y);
        }
        pub unsafe fn AddLine(&self, to: Vector2) {
            self.way.borrow_mut().line_to(to.X, to.Y);
        }
        pub unsafe fn AddLines(&self, all: &[Vector2]) {
            let mut way = self.way.borrow_mut();
            all.iter().for_each(|p| way.line_to(p.X, p.Y));
        }
        pub unsafe fn AddBezier(&self, b: &D2D1_BEZIER_SEGMENT) {
            self.way.borrow_mut().cubic_to(b.point1.X, b.point1.Y, b.point2.X, b.point2.Y, b.point3.X, b.point3.Y);
        }
        pub unsafe fn EndFigure(&self, closed: bool) {
            if closed {
                self.way.borrow_mut().close();
            }
        }
    }

    /// Round ends and corners. Without it they are cut off and pointed.
    #[derive(Clone)]
    pub struct ID2D1StrokeStyle1;
    pub trait Ends {
        fn round(self) -> bool;
    }
    impl Ends for &ID2D1StrokeStyle1 {
        fn round(self) -> bool {
            true
        }
    }
    impl Ends for Option<&ID2D1StrokeStyle1> {
        fn round(self) -> bool {
            self.is_some()
        }
    }

    pub struct ID2D1Layer;
    pub struct D2D1_LAYER_PARAMETERS1 {
        pub contentBounds: D2D_RECT_F,
        pub geometricMask: ManuallyDrop<Option<ID2D1Geometry>>,
        pub maskAntialiasMode: bool,
        pub maskTransform: Matrix3x2,
        pub opacity: f32,
        pub opacityBrush: ManuallyDrop<Option<ID2D1Brush>>,
        pub layerOptions: (),
    }

    // Many small pictures at once.

    pub struct Sprite {
        pub place: D2D_RECT_F,
        pub from: D2D_RECT_U,
        pub color: D2D1_COLOR_F,
        pub way: Matrix3x2,
    }

    // Where it is drawn.

    /// A piece of what is drawn: its left upper corner is at `at`.
    struct Sheet {
        at: (i32, i32),
        map: ts::Pixmap,
        /// Only what is inside, and how much of it.
        mask: Option<ts::Mask>,
        solid: f32,
    }

    struct State {
        sheets: Vec<Sheet>,
        view: Matrix3x2,
    }

    #[derive(Clone)]
    pub struct Canvas(Rc<RefCell<State>>);

    impl Canvas {
        pub fn new() -> Self {
            Self(Rc::new(RefCell::new(State { sheets: Vec::new(), view: Matrix3x2::identity() })))
        }

        /// From now on on something clear.
        pub fn begin(&self, map: ts::Pixmap) {
            *self.0.borrow_mut() = State { sheets: vec![Sheet { at: (0, 0), map, mask: None, solid: 1.0 }], view: Matrix3x2::identity() };
        }

        pub fn end(&self) -> ts::Pixmap {
            while self.0.borrow().sheets.len() > 1 {
                unsafe { self.PopLayer() };
            }
            self.0.borrow_mut().sheets.pop().expect("begun").map
        }

        fn draw(&self, ink: &impl Ink, put: impl FnOnce(&mut ts::Pixmap, &ts::Paint, ts::Transform)) {
            let Some(shader) = ink.shader() else { return };
            let mut state = self.0.borrow_mut();
            let view = state.view;
            let Some(sheet) = state.sheets.last_mut() else { return };
            let (x, y) = sheet.at;
            let way = row(&Matrix3x2 { M31: view.M31 - x as f32, M32: view.M32 - y as f32, ..view });
            // What is as flat as a line has nothing to show.
            if !way.is_finite() || (way.sx * way.sy - way.kx * way.ky).abs() < 1e-9 {
                return;
            }
            put(&mut sheet.map, &ts::Paint { shader, anti_alias: true, ..ts::Paint::default() }, way);
        }

        fn fill(&self, path: Option<ts::Path>, rule: ts::FillRule, ink: &impl Ink) {
            let Some(path) = path else { return };
            self.draw(ink, |map, paint, way| map.fill_path(&path, paint, rule, way, None));
        }

        fn line(&self, path: Option<ts::Path>, ink: &impl Ink, wide: f32, round: bool) {
            let Some(path) = path.filter(|_| wide > 0.0) else { return };
            let stroke = if round { ts::Stroke { width: wide, line_cap: ts::LineCap::Round, line_join: ts::LineJoin::Round, ..ts::Stroke::default() } } else { ts::Stroke { width: wide, miter_limit: 10.0, ..ts::Stroke::default() } };
            self.draw(ink, |map, paint, way| map.stroke_path(&path, paint, &stroke, way, None));
        }

        pub unsafe fn SetTransform(&self, view: &Matrix3x2) {
            self.0.borrow_mut().view = *view;
        }
        pub unsafe fn SetAntialiasMode(&self, _soft: bool) {}
        pub unsafe fn FillGeometry(&self, shape: &ID2D1PathGeometry1, ink: &impl Ink, _: Option<&ID2D1Brush>) {
            self.fill(shape.0 .0.clone(), shape.0 .1, ink);
        }
        pub unsafe fn DrawGeometry(&self, shape: &ID2D1PathGeometry1, ink: &impl Ink, wide: f32, ends: impl Ends) {
            self.line(shape.0 .0.clone(), ink, wide, ends.round());
        }
        pub unsafe fn FillEllipse(&self, e: &D2D1_ELLIPSE, ink: &impl Ink) {
            self.fill(oval(e), ts::FillRule::Winding, ink);
        }
        pub unsafe fn DrawEllipse(&self, e: &D2D1_ELLIPSE, ink: &impl Ink, wide: f32, _: Option<&ID2D1StrokeStyle1>) {
            self.line(oval(e), ink, wide, false);
        }
        pub unsafe fn FillRoundedRectangle(&self, r: &D2D1_ROUNDED_RECT, ink: &impl Ink) {
            self.fill(block(r), ts::FillRule::Winding, ink);
        }
        pub unsafe fn DrawRoundedRectangle(&self, r: &D2D1_ROUNDED_RECT, ink: &impl Ink, wide: f32, _: Option<&ID2D1StrokeStyle1>) {
            self.line(block(r), ink, wide, false);
        }
        pub unsafe fn DrawLine(&self, from: Vector2, to: Vector2, ink: &impl Ink, wide: f32, ends: impl Ends) {
            let mut way = ts::PathBuilder::new();
            way.move_to(from.X, from.Y);
            way.line_to(to.X, to.Y);
            self.line(way.finish(), ink, wide, ends.round());
        }

        /// Until it is popped all goes onto a sheet of its own, just as large
        /// as `contentBounds`.
        pub unsafe fn PushLayer(&self, with: &D2D1_LAYER_PARAMETERS1, _: Option<&ID2D1Layer>) {
            let mut state = self.0.borrow_mut();
            let view = state.view;
            let below = state.sheets.last().expect("begun");
            let (b, end) = (&with.contentBounds, ((below.at.0 + below.map.width() as i32) as f32, (below.at.1 + below.map.height() as i32) as f32));
            let ends = [view.on(b.left, b.top), view.on(b.right, b.top), view.on(b.left, b.bottom), view.on(b.right, b.bottom)];
            let low = |of: fn(&(f32, f32)) -> f32, from: i32| (ends.iter().map(of).fold(f32::MAX, f32::min).floor() - 1.0).max(from as f32) as i32;
            let high = |of: fn(&(f32, f32)) -> f32, till: f32| (ends.iter().map(of).fold(f32::MIN, f32::max).ceil() + 1.0).min(till) as i32;
            let at = (low(|e| e.0, below.at.0), low(|e| e.1, below.at.1));
            let size = ((high(|e| e.0, end.0) - at.0).max(1) as u32, (high(|e| e.1, end.1) - at.1).max(1) as u32);
            let map = ts::Pixmap::new(size.0, size.1).expect("a small one");
            let mask = with.geometricMask.as_ref().map(|shape| {
                let mut mask = ts::Mask::new(size.0, size.1).expect("a small one");
                if let Some(path) = &shape.0 .0 {
                    let way = with.maskTransform * view;
                    mask.fill_path(path, shape.0 .1, true, row(&Matrix3x2 { M31: way.M31 - at.0 as f32, M32: way.M32 - at.1 as f32, ..way }));
                }
                mask
            });
            state.sheets.push(Sheet { at, map, mask, solid: with.opacity });
        }

        pub unsafe fn PopLayer(&self) {
            let mut state = self.0.borrow_mut();
            if state.sheets.len() < 2 {
                return;
            }
            let top = state.sheets.pop().unwrap();
            let below = state.sheets.last_mut().unwrap();
            let solid = (top.solid.clamp(0.0, 1.0) * 255.0).round() as u32;
            let (w, h) = (top.map.width() as usize, top.map.height() as usize);
            let (dx, dy, wide) = ((top.at.0 - below.at.0) as usize, (top.at.1 - below.at.1) as usize, below.map.width() as usize);
            let (from, to) = (top.map.data(), below.map.data_mut());
            for y in 0..h {
                let source = &from[y * w * 4..(y + 1) * w * 4];
                let start = ((y + dy) * wide + dx) * 4;
                let Some(goal) = to.get_mut(start..start + w * 4) else { continue };
                for (x, (s, g)) in source.chunks_exact(4).zip(goal.chunks_exact_mut(4)).enumerate() {
                    if s[3] == 0 {
                        continue;
                    }
                    let much = match &top.mask {
                        Some(m) => m.data()[y * w + x] as u32 * solid / 255,
                        None => solid,
                    };
                    if much == 0 {
                        continue;
                    }
                    let rest = 255 - parts(s[3] as u32 * much);
                    for c in 0..4 {
                        g[c] = (parts(s[c] as u32 * much) + parts(g[c] as u32 * rest)).min(255) as u8;
                    }
                }
            }
        }

        /// Each is a piece of `picture`, in a color, put as its `way` has it.
        pub fn sprites(&self, all: &[Sprite], picture: &ts::Pixmap) {
            let mut state = self.0.borrow_mut();
            let view = state.view;
            let Some(sheet) = state.sheets.last_mut() else { return };
            let view = Matrix3x2 { M31: view.M31 - sheet.at.0 as f32, M32: view.M32 - sheet.at.1 as f32, ..view };
            for one in all {
                sprite(&mut sheet.map, one, picture, &view);
            }
        }
    }

    /// x / 255, rounded.
    #[inline(always)]
    fn parts(x: u32) -> u32 {
        (x * 257 + 32_896) >> 16
    }

    fn oval(e: &D2D1_ELLIPSE) -> Option<ts::Path> {
        let rect = ts::Rect::from_ltrb(e.point.X - e.radiusX, e.point.Y - e.radiusY, e.point.X + e.radiusX, e.point.Y + e.radiusY)?;
        ts::PathBuilder::from_oval(rect)
    }

    fn block(r: &D2D1_ROUNDED_RECT) -> Option<ts::Path> {
        let b = &r.rect;
        let (x, y) = (r.radiusX.min((b.right - b.left) / 2.0), r.radiusY.min((b.bottom - b.top) / 2.0));
        // How far the handles of a quarter are from its corner.
        let (kx, ky) = (x * 0.447_715, y * 0.447_715);
        let mut way = ts::PathBuilder::new();
        way.move_to(b.left + x, b.top);
        way.line_to(b.right - x, b.top);
        way.cubic_to(b.right - kx, b.top, b.right, b.top + ky, b.right, b.top + y);
        way.line_to(b.right, b.bottom - y);
        way.cubic_to(b.right, b.bottom - ky, b.right - kx, b.bottom, b.right - x, b.bottom);
        way.line_to(b.left + x, b.bottom);
        way.cubic_to(b.left + kx, b.bottom, b.left, b.bottom - ky, b.left, b.bottom - y);
        way.line_to(b.left, b.top + y);
        way.cubic_to(b.left, b.top + ky, b.left + kx, b.top, b.left + x, b.top);
        way.close();
        way.finish()
    }

    /// One lock is some hundred pixels, and there are thousands of them: this
    /// is where nearly all of the time goes.
    fn sprite(map: &mut ts::Pixmap, s: &Sprite, picture: &ts::Pixmap, view: &Matrix3x2) {
        let (wide, high) = (map.width() as i32, map.height() as i32);
        let to = s.way * *view;
        let (pw, ph) = (s.place.right - s.place.left, s.place.bottom - s.place.top);
        // From 0 to 1 across the piece, and down.
        let (ax, ay, bx, by) = (to.M11 * pw, to.M12 * pw, to.M21 * ph, to.M22 * ph);
        let (ox, oy) = to.on(s.place.left, s.place.top);
        let det = ax * by - ay * bx;
        if !det.is_finite() || det.abs() < 1e-3 {
            return;
        }
        let xs = [ox, ox + ax, ox + bx, ox + ax + bx];
        let ys = [oy, oy + ay, oy + by, oy + ay + by];
        let least = |a: [f32; 4]| a.into_iter().fold(f32::MAX, f32::min);
        let most = |a: [f32; 4]| a.into_iter().fold(f32::MIN, f32::max);
        let (top, bottom) = ((least(ys) - 0.5).ceil().max(0.0) as i32, ((most(ys) - 0.5).ceil() as i32).min(high));
        let (left, right) = ((least(xs) - 0.5).ceil().max(0.0) as i32, ((most(xs) - 0.5).ceil() as i32).min(wide));
        if top >= bottom || left >= right {
            return;
        }
        let (cw, ch) = ((s.from.right - s.from.left) as i32, (s.from.bottom - s.from.top) as i32);
        // Steps in the piece for one pixel to the right, and one down, in 1/65536.
        const ONE: f32 = 65_536.0;
        let (ux, uy) = (by / det * cw as f32, -bx / det * cw as f32);
        let (vx, vy) = (-ay / det * ch as f32, ax / det * ch as f32);
        let color = [s.color.r * s.color.a, s.color.g * s.color.a, s.color.b * s.color.a, s.color.a].map(|c| (c.clamp(0.0, 1.0) * 256.0).round() as u32);
        let (stride, data) = (picture.width() as usize * 4, picture.data());
        let start = s.from.left as usize * 4 + s.from.top as usize * stride;
        let line = map.width() as usize * 4;
        let out = map.data_mut();
        for y in top..bottom {
            let (dx, dy) = (left as f32 + 0.5 - ox, y as f32 + 0.5 - oy);
            let (u, v) = (dx * ux + dy * uy, dx * vx + dy * vy);
            // Only the pixels of this row that are inside.
            let (mut from, mut till) = (0.0f32, (right - left) as f32);
            for (at, step, end) in [(u, ux, cw as f32), (v, vx, ch as f32)] {
                if step.abs() < 1e-7 {
                    if at < 0.0 || at >= end {
                        till = -1.0;
                    }
                } else {
                    let (a, b) = (-at / step, (end - at) / step);
                    from = from.max(a.min(b));
                    till = till.min(a.max(b));
                }
            }
            let (first, last) = (from.ceil() as i32, till.ceil().min((right - left) as f32) as i32);
            if first >= last {
                continue;
            }
            let (mut fu, mut fv) = (((u + ux * first as f32 - 0.5) * ONE) as i32, ((v + vx * first as f32 - 0.5) * ONE) as i32);
            let (su, sv) = ((ux * ONE) as i32, (vx * ONE) as i32);
            let row = y as usize * line + (left + first) as usize * 4;
            for g in out[row..row + (last - first) as usize * 4].chunks_exact_mut(4) {
                let (iu, iv) = (fu >> 16, fv >> 16);
                let (tu, tv) = (((fu >> 8) & 255) as u32, ((fv >> 8) & 255) as u32);
                let (u0, u1) = (iu.clamp(0, cw - 1) as usize * 4, (iu + 1).clamp(0, cw - 1) as usize * 4);
                let (v0, v1) = (iv.clamp(0, ch - 1) as usize * stride, (iv + 1).clamp(0, ch - 1) as usize * stride);
                fu = fu.wrapping_add(su);
                fv = fv.wrapping_add(sv);
                let read = |at: usize| u32::from_le_bytes(data[at..at + 4].try_into().unwrap());
                let (a, b, c, d) = (read(start + v0 + u0), read(start + v0 + u1), read(start + v1 + u0), read(start + v1 + u1));
                if a | b | c | d == 0 {
                    continue;
                }
                // Two colors at a time.
                const EVEN: u32 = 0x00FF_00FF;
                let mix = |a: u32, b: u32, t: u32| {
                    let low = (((a & EVEN) * (256 - t) + (b & EVEN) * t) >> 8) & EVEN;
                    let high = (((a >> 8) & EVEN) * (256 - t) + ((b >> 8) & EVEN) * t) & !EVEN;
                    low | high
                };
                let texel = mix(mix(a, b, tu), mix(c, d, tu), tv).to_le_bytes();
                let solid = texel[3] as u32 * color[3];
                if solid < 128 {
                    continue;
                }
                let rest = 65_280 - solid.min(65_280);
                for i in 0..4 {
                    // Both parts in 1/256 of 255, with one rounding.
                    let sum = texel[i] as u32 * color[i] * 255 + g[i] as u32 * rest;
                    g[i] = ((sum + 32_640) / 65_280).min(255) as u8;
                }
            }
        }
    }

    pub fn nothing() -> Result<()> {
        Ok(())
    }
}

#[allow(non_snake_case)]
pub mod Win32 {
    pub mod Graphics {
        pub mod Direct2D {
            pub use super::super::super::d2d::*;
            pub mod Common {
                pub use super::super::super::super::d2d::{Fill, D2D1_BEZIER_SEGMENT, D2D1_COLOR_F, D2D1_FIGURE_BEGIN_FILLED, D2D1_FIGURE_BEGIN_HOLLOW, D2D1_FIGURE_END_CLOSED, D2D1_FIGURE_END_OPEN, D2D1_FILL_MODE_WINDING, D2D_RECT_F, D2D_RECT_U};
            }
        }
    }
}
