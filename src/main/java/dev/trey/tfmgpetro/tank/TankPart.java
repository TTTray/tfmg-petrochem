package dev.trey.tfmgpetro.tank;

/** A block of TFMG's steel tank, see SteelTankMixin. */
public interface TankPart {
    /** One of the blocks that only stand there; the fluid is with another. */
    boolean tfmgpetro$justStands();
}
