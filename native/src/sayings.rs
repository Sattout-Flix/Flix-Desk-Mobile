//! What it writes on its paper is put there by the phone: here is only how much
//! room four lines of it take, for the pencil goes along them.
pub struct Saying {
    pub text: &'static str,
    pub who: &'static str,
    pub arabic: bool,
}

pub fn get(_: u16) -> Saying {
    Saying { text: "سسسسسسسسسسسسسسس\nسسسسسسسسسسسسسسس\nسسسسسسسسسسسسسسس\nسسسسسسسسسسسسسسس", who: "سسسسسسسسسسسسس", arabic: true }
}

/// How wide a line is about: its letters without the marks above and below them.
pub fn letters(line: &str) -> usize {
    line.chars().filter(|c| !('\u{64B}'..='\u{65F}').contains(c) && *c != '\u{670}').count()
}
