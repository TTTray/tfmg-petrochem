package dev.trey.tfmgpetro.trade;

/** Lets a set amount through and stops: the metering valve and the metering pump, for the control room. */
public interface Batch {
    int flow();
    /** mB still to come. */
    long open();
    long sold();
    boolean stopped();
    void stop(boolean on);
    int lot();
    void lot(int mb);
    void batch();
    void cancel();
}
