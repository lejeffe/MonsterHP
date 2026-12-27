package com.monsterhp;

import java.util.ArrayList;
import java.util.List;

import net.runelite.client.util.Text;
import net.runelite.client.util.WildcardMatcher;

/**
 * Lookup and editing of the comma separated NPC lists from the config, e.g. "goblin,man:n:10,skele*:np"
 */
final class NpcRuleList {
    private NpcRuleList() {
    }

    // Lowercase and without non-breaking spaces, so names can be compared with the config entries
    static String normalizeName(String npcName) {
        return npcName == null ? null : npcName.replace('\u00A0', ' ').toLowerCase();
    }

    // False for unnamed NPCs (the game can name them "null") and names containing the separators used by the list
    static boolean isStorableName(String npcName) {
        return npcName != null && !npcName.trim().isEmpty() && !npcName.equalsIgnoreCase("null")
            && npcName.indexOf(',') < 0 && npcName.indexOf(':') < 0;
    }

    /**
     * Finds the rule for an NPC. Exact names go first, then wildcards in list order, then ids.
     *
     * @return the rule, or null if the NPC is in neither of the lists
     */
    static NpcRule findRule(List<String> nameEntries, List<String> idEntries, String npcName, int npcId) {
        String name = normalizeName(npcName);
        if (name != null) {
            NpcRule wildcardRule = null;
            for (String entry : nameEntries) {
                NpcRule rule = MonsterHPPlugin.getNpcRule(entry);
                if (name.equals(normalizeName(rule.namePattern))) {
                    return rule;
                }
                if (wildcardRule == null && WildcardMatcher.matches(rule.namePattern, name)) {
                    wildcardRule = rule;
                }
            }
            if (wildcardRule != null) {
                return wildcardRule;
            }
        }

        String id = String.valueOf(npcId);
        for (String entry : idEntries) {
            NpcRule rule = MonsterHPPlugin.getNpcRule(entry);
            if (rule.namePattern.equals(id)) {
                return rule;
            }
        }
        return null;
    }

    // True if the NPC has its own entry, wildcards don't count
    static boolean hasExactEntry(List<String> nameEntries, String npcName) {
        return nameEntries.stream().anyMatch(entry -> isExactEntry(entry, npcName));
    }

    /**
     * Saves the display type and threshold of an NPC. Adds the NPC if it has no entry of its own.
     *
     * @param threshold can be null for no threshold
     */
    static String setEntry(String csv, String npcName, NpcRule.DisplayType displayType, Integer threshold, boolean thresholdPercent) {
        List<String> entries = new ArrayList<>(Text.fromCSV(csv));
        for (int i = 0; i < entries.size(); i++) {
            if (isExactEntry(entries.get(i), npcName)) {
                // Keep the name as the user typed it
                String name = MonsterHPPlugin.getNpcRule(entries.get(i)).namePattern;
                entries.set(i, formatEntry(name, displayType, threshold, thresholdPercent));
                return Text.toCSV(entries);
            }
        }

        entries.add(formatEntry(normalizeName(npcName), displayType, threshold, thresholdPercent));
        return Text.toCSV(entries);
    }

    // Removes the NPC's own entry, wildcards are left alone
    static String remove(String csv, String npcName) {
        List<String> entries = new ArrayList<>(Text.fromCSV(csv));
        entries.removeIf(entry -> isExactEntry(entry, npcName));
        return Text.toCSV(entries);
    }

    private static boolean isExactEntry(String entry, String npcName) {
        String name = normalizeName(npcName);
        return name != null && name.equals(normalizeName(MonsterHPPlugin.getNpcRule(entry).namePattern));
    }

    private static String formatEntry(String name, NpcRule.DisplayType displayType, Integer threshold, boolean thresholdPercent) {
        StringBuilder entry = new StringBuilder(name);
        if (!displayType.keyword.isEmpty()) {
            entry.append(':').append(displayType.keyword);
        }
        if (threshold != null) {
            entry.append(':').append(threshold);
            if (thresholdPercent) {
                entry.append('%');
            }
        }
        return entry.toString();
    }
}
