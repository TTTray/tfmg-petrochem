package dev.trey.tfmgpetro.plant;

/** What clips onto a pipe. */
public enum InstrumentKind {
    FLOW("flow_meter"), PRESSURE("pressure_gauge"),
    /** Only tells what is inside and which way it goes. */
    LABEL("pipe_label");

    public final String id;
    InstrumentKind(String id) { this.id = id; }
}
