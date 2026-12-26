package dev.trey.tfmgpetro.wire;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import org.patryk3211.powergrid.collections.ModdedConfigs;

/** What a watt is worth. */
final class Rates {
    /** Power Grid's own: watts one SU makes, and takes. */
    private static double wattPerSu() { return Math.max(1e-6, ModdedConfigs.server().kinetics.torqueForStress.getF() / 94.24778); }

    /** FE one watt stands for in our machines, so that rotation made from wires costs what it costs in Power Grid's own motors, plus a bit. */
    static double machine() { return Config.wireEfficiency() / wattPerSu() / Config.motorSuPerFe(); }

    /** FE one watt becomes when it is stored or sent on, the same as in Power Grid's own connectors and inverters. */
    static double stored() { return Math.max(1e-6, ModdedConfigs.server().electricity.forgeEnergyPerWatt.getF()); }

    /** How often one gets back the rotation that made the power by going through FE. More than one is power for nothing. */
    static double gain() { return stored() * Config.motorSuPerFe() * wattPerSu(); }

    static void warn() {
        if (gain() > 1.05) TfmgPetro.LOG.warn("Power Grid turns 1 W into {} FE. A generator, a connector and an electric motor then give back {} times the rotation put in. forgeEnergyPerWatt = {} in powergrid-server.toml makes that about 80%.",
                (float) stored(), Math.round(gain() * 10) / 10.0, Math.round(0.8 / gain() * stored() * 1000) / 1000.0);
    }

    private Rates() {}
}
