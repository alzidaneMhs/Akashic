package io.github.azenenen.akashic.weapon;

/** Groups of weapon types. Weapons of the owned ones exist only once and belong to one player. */
public enum Category {
    CLOSE(true),
    RANGE(true),
    TRIDENT(false),
    PICKAXE(false);

    private final boolean owned;

    Category(boolean owned) {
        this.owned = owned;
    }

    public boolean owned() {
        return owned;
    }
}
