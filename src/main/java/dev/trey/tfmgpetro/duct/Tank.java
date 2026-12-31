package dev.trey.tfmgpetro.duct;

/** What a transformer moves power between: a line, the line on the pylons, or the little buffer behind a pair of its screws. FE throughout. */
public interface Tank {
    double room();
    double fill();
    /** What can come out, and go in, this tick. */
    double spare();
    double space();
    /** @return what came out */
    double take(double most);
    /** @return what went in */
    double put(double most);
    default boolean lacks() { return false; }
}
