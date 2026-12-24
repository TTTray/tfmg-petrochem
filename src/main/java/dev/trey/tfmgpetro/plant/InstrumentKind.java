package dev.trey.tfmgpetro.plant;

/** What clips onto a pipe. */
public enum InstrumentKind {
    FLOW("flow_meter"), PRESSURE("pressure_gauge");

    public final String id;
    InstrumentKind(String id) { this.id = id; }
}
