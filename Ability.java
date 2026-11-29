package dev.gearsmp;

public enum Ability {
    FINAL_EXECUTION("Final Execution", "#ff3355", "final-execution"),
    ETERNAL_DOMAIN("Eternal Domain", "#a855f7", "eternal-domain"),
    LAST_HOPE("Last Hope", "#ffd24a", "last-hope");

    public final String display;
    public final String hex;
    public final String key;

    Ability(String display, String hex, String key) {
        this.display = display;
        this.hex = hex;
        this.key = key;
    }

    public Ability next() {
        Ability[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
