package com.vellfire.energymonitor;

/** A topology describes possible paths, never measured axle torque. */
enum VehicleProfile {
    VELLFIRE("VELLFIRE", "Toyota Vellfire ATH20 · E-Four", Kind.HYBRID, Axle.AWD),
    HEV_F("HYBRID", "Гибрид · передний привод", Kind.HYBRID, Axle.FWD),
    HEV_R("HYBRID", "Гибрид · задний привод", Kind.HYBRID, Axle.RWD),
    HEV_A("HYBRID", "Гибрид · полный привод", Kind.HYBRID, Axle.AWD),
    EV_F("ELECTRIC", "Электромобиль · передний привод", Kind.EV, Axle.FWD),
    EV_R("ELECTRIC", "Электромобиль · задний привод", Kind.EV, Axle.RWD),
    EV_A("ELECTRIC", "Электромобиль · полный привод", Kind.EV, Axle.AWD),
    ICE_F("ENGINE", "ДВС · передний привод", Kind.ICE, Axle.FWD),
    ICE_R("ENGINE", "ДВС · задний привод", Kind.ICE, Axle.RWD),
    ICE_A("ENGINE", "ДВС · полный привод", Kind.ICE, Axle.AWD);

    enum Kind { HYBRID, EV, ICE }
    enum Axle { FWD, RWD, AWD }
    final String badge, label;
    final Kind kind;
    final Axle axle;

    VehicleProfile(String badge, String label, Kind kind, Axle axle) {
        this.badge = badge;
        this.label = label;
        this.kind = kind;
        this.axle = axle;
    }

    boolean hasBattery() { return kind != Kind.ICE; }
    boolean hasEngine() { return kind != Kind.EV; }
    boolean front() { return axle != Axle.RWD; }
    boolean rear() { return axle != Axle.FWD; }
    // A hybrid with an independent rear e-motor has no driveshaft to the ICE.
    boolean shaft() { return rear() && (kind == Kind.ICE || axle == Axle.RWD && hasEngine()); }

    static VehicleProfile restore(String name) {
        for (VehicleProfile v : values()) if (v.name().equals(name)) return v;
        return VELLFIRE;
    }
}
