package com.monsterhp;

public class NpcRule {
    public static enum DisplayType {
        DEFAULT("Default", ""),
        NUMERIC("Numeric", "n"),
        PERCENTAGE("Percentage", "p"),
        BOTH("Numeric and percentage", "np");

        // Text shown in the right-click menu
        public final String label;

        // Keyword used in the NPC lists, empty if there is none
        public final String keyword;

        DisplayType(String label, String keyword) {
            this.label = label;
            this.keyword = keyword;
        }
    }

    public final String namePattern;
    public final DisplayType displayType;
    public final Integer threshold;

    // True if written with a % sign (e.g. "man:np:10%"), then it's a percentage for every display type
    public final boolean thresholdPercent;

    public NpcRule(String namePattern, DisplayType displayType, Integer threshold, boolean thresholdPercent) {
        this.namePattern = namePattern;
        this.displayType = displayType;
        this.threshold = threshold;
        this.thresholdPercent = thresholdPercent;
    }
}