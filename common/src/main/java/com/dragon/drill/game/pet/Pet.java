package com.dragon.drill.game.pet;

import net.minecraft.nbt.CompoundTag;

/**
 * One pet a player owns (kept through the collapse). stars 1-5, shiny 1 in 100. It gets exp from the blocks its owner
 * breaks while it is out; it evolves at Lv 10 and Lv 30 (sooner with the pet tree).
 */
public final class Pet {
    public static final double[] STAR_MULT = {1, 1.3, 1.7, 2.2, 3.0};
    public static final double[] STAGE_MULT = {1, 1.5, 2.2};
    public static final int MAX_LEVEL = 50;
    public static final double SHINY_MULT = 1.2;

    public final int id;
    public final PetSpecies species;
    public final int stars;
    public final boolean shiny;
    public int lv = 1;
    public long exp;

    public Pet(int id, PetSpecies species, int stars, boolean shiny) {
        this.id = id;
        this.species = species;
        this.stars = Math.max(1, Math.min(5, stars));
        this.shiny = shiny;
    }

    /** Blocks needed for the next level. */
    public static long expNeed(int lv) {
        return (long) (40 * Math.pow(1.12, lv - 1));
    }

    /** 0, 1, 2 (evolve at evo1 / evo2). */
    public int stage(int evo1, int evo2) {
        return lv >= evo2 ? 2 : lv >= evo1 ? 1 : 0;
    }

    /** How strong it is (the effects scale with this): stars x level x stage x shiny. */
    public double power(int evo1, int evo2, double shinyMult) {
        return STAR_MULT[stars - 1] * (1 + 0.04 * (lv - 1)) * STAGE_MULT[stage(evo1, evo2)] * (shiny ? shinyMult : 1);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putString("species", species.name());
        t.putInt("stars", stars);
        t.putBoolean("shiny", shiny);
        t.putInt("lv", lv);
        t.putLong("exp", exp);
        return t;
    }

    public static Pet load(CompoundTag t) {
        PetSpecies sp;
        try {
            sp = PetSpecies.valueOf(t.getString("species"));
        } catch (IllegalArgumentException e) {
            return null;
        }
        Pet p = new Pet(t.getInt("id"), sp, t.getInt("stars"), t.getBoolean("shiny"));
        p.lv = Math.max(1, t.getInt("lv"));
        p.exp = t.getLong("exp");
        return p;
    }

    /** An egg waiting to hatch: kind (0 shallow, 1 deep, 2 void) and the blocks broken while it is warmed. */
    public static final class Egg {
        public static final int SHALLOW = 0, DEEP = 1, VOID = 2;
        /** Blocks to hatch, by kind. */
        public static final int[] NEED = {300, 800, 2000};
        /** Chances of 1-5 stars, by kind. */
        public static final double[][] STARS = {{60, 28, 9, 2.5, 0.5}, {30, 38, 20, 9, 3}, {0, 20, 40, 28, 12}};

        public final int kind;
        public long progress;

        public Egg(int kind) {
            this.kind = Math.max(0, Math.min(2, kind));
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("kind", kind);
            t.putLong("progress", progress);
            return t;
        }

        public static Egg load(CompoundTag t) {
            Egg e = new Egg(t.getInt("kind"));
            e.progress = t.getLong("progress");
            return e;
        }
    }
}
