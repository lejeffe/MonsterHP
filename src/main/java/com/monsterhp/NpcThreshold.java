package com.monsterhp;

/**
 * HP threshold of an NPC, either in HP or in percent.
 * Without a % sign the display type decides: percent for percentage display, HP for numeric and for both.
 */
final class NpcThreshold {
    final int value;
    final boolean percent;

    NpcThreshold(int value, boolean percent) {
        this.value = value;
        this.percent = percent;
    }

    // True if a number without % sign is in HP. NPCs without a known max health can only use percent
    static boolean isHpByDefault(NpcRule.DisplayType displayType, Integer maxHealth) {
        return displayType != NpcRule.DisplayType.PERCENTAGE && maxHealth != null;
    }

    /**
     * Reads a threshold typed by the user.
     *
     * @return the threshold, or null if the input is not valid
     */
    static NpcThreshold parse(String input, NpcRule.DisplayType displayType, Integer maxHealth) {
        String number = input.trim();
        boolean hasSign = number.endsWith("%");
        if (hasSign) {
            number = number.substring(0, number.length() - 1).trim();
        }

        int value;
        try {
            value = Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return null;
        }

        boolean isPercent = hasSign || !isHpByDefault(displayType, maxHealth);
        if (value < 1 || (isPercent && value > 100)) {
            return null;
        }
        return new NpcThreshold(value, isPercent).convertTo(displayType, maxHealth);
    }

    // Converts between HP and percent if the display type needs it, showing both supports either of them
    NpcThreshold convertTo(NpcRule.DisplayType displayType, Integer maxHealth) {
        if (maxHealth == null) {
            return this;
        }
        if (displayType == NpcRule.DisplayType.NUMERIC && percent) {
            return new NpcThreshold(Math.max(1, (int) Math.round(value / 100.0 * maxHealth)), false);
        }
        if (displayType == NpcRule.DisplayType.PERCENTAGE && !percent) {
            return new NpcThreshold(Math.min(100, Math.max(1, (int) Math.round(100.0 * value / maxHealth))), true);
        }
        return this;
    }

    // The % sign is only needed where a number without it could be read as HP
    boolean needsPercentSign(NpcRule.DisplayType displayType) {
        return percent && displayType != NpcRule.DisplayType.PERCENTAGE;
    }

    boolean isSame(NpcThreshold other) {
        return other != null && value == other.value && percent == other.percent;
    }

    String getLabel() {
        return value + (percent ? "%" : " HP");
    }
}
