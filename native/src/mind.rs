//! What can be in the small cloud above it: what it dreams of, and rarely what
//! it thinks of while it is awake.
use crate::wish::Food;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Thought {
    /// It ate that, or would like to.
    Food(Food),
    Music,
    /// It was thrown, and in the dream it can fly.
    Flying,
    /// It climbed windows: in the dream they are mountains.
    Mountain,
    Game,
    /// It was stroked.
    Heart,
    Ball,
    Letter,
    /// Nothing much happened.
    Stars,
    Sheep,
    /// It would like to be washed.
    Bath,
    /// Its fur is too long.
    Scissors,
    /// It is late.
    Moon,
    /// The battery is nearly empty.
    Battery,
    /// It is time to pray.
    Mosque,
}
