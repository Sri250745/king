package dev.threecrowns;

/** The three sides. Each has a roster of bots (400 total) and VexBot kits to wear. */
enum Faction {
    OVERWORLD("Overworld", "Zam_", 160,
        new String[]{"RoyalArmyCivil", "RoyalArmyCivil_2", "RoyalArmyCivil_3", "zamempire", "princezam_2", "princezam_3", "princezam_4"},
        new String[]{"Flame_SpearMace", "Flame_SpearMace_2", "Flame_SpearMace_3", "Pvp-Spearmace", "spearmaceend"}),
    NETHER("Nether", "Clown_", 130,
        new String[]{"clownsoldier", "Clown", "CMLawNeth", "CMLawNeth_2", "nethlaw"},
        new String[]{"Clown", "CMLawNeth_2"}),
    END("End", "Null_", 110,
        new String[]{"NullSpokeArmy", "NullSolider", "NullSolider_2", "nullarmy_2", "NullArmy"},
        new String[]{"commandernull", "NullCommander_2", "nullcommander"});

    static final String[] CINDER_KITS = {"Cindercrest_Soldier", "Cindercrest_Soldier_2", "Cindercrest_Soldier_3"};

    final String label, prefix;
    final int size;
    final String[] soldiers, elite;

    Faction(String label, String prefix, int size, String[] soldiers, String[] elite) {
        this.label = label; this.prefix = prefix; this.size = size; this.soldiers = soldiers; this.elite = elite;
    }
}
