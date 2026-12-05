package dev.threecrowns;

import java.util.List;

/** Real coordinates read from the Unstable Kingdoms mod (Java map). */
final class Places {
    static final String OW = "minecraft:overworld";
    static final String NE = "minecraft:the_nether";
    static final String EN = "minecraft:the_end";

    record Spot(String id, String name, String dim, double x, double y, double z) {}

    static final Spot ZAM      = new Spot("zam",     "Zam empire",             OW, 20158, 135, 20292);
    static final Spot COUNCIL  = new Spot("council", "Northern Council HQ",    OW, -10,   70,  -2368);
    static final Spot CINDER   = new Spot("cinder",  "Cindercrest",            OW, 29,    245, 48);
    static final Spot CLOWN    = new Spot("clown",   "Clown Pierce's castle",  NE, 32,    153, 625);
    // Spoke's base: The Law's End Base sits on the End's main island. Swap these numbers if you find his real base.
    static final Spot ENDBASE  = new Spot("end",     "Spoke's End base",       EN, 0,     64,  0);

    static final List<Spot> ALL = List.of(ZAM, COUNCIL, CINDER, CLOWN, ENDBASE);

    static Spot byId(String id) {
        for (Spot s : ALL) if (s.id().equalsIgnoreCase(id)) return s;
        return null;
    }
}
