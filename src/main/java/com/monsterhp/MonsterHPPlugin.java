package com.monsterhp;


import com.google.common.annotations.VisibleForTesting;
import com.google.inject.Provides;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import javax.inject.Inject;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Text;
import net.runelite.client.util.WildcardMatcher;
import static net.runelite.api.gameval.NpcID.*;
import static net.runelite.api.gameval.VarbitID.*;

@Slf4j
@PluginDescriptor(
        name = "Monster HP Percentage"
)
public class MonsterHPPlugin extends Plugin {
    // HP thresholds in the right-click menu in percent, converted to HP for numeric display
    private static final int[] THRESHOLD_PRESETS = {5, 10, 15, 25, 50};

    @Inject
    private Client client;

    @Inject
    private MonsterHPConfig config;

    @Inject
    private OverlayManager overlayManager;

    @Inject
    private MonsterHPOverlay monsterhpoverlay;

    @Inject
    private ClientThread clientThread;

    @Inject
    private ConfigManager configManager;

    @Inject
    private ChatboxPanelManager chatboxPanelManager;

    @Inject
    private NPCManager npcManager;

    @Getter(AccessLevel.PACKAGE)
    private final Map<Integer, WanderingNPC> wanderingNPCs = new HashMap<>();

    private List<String> selectedNpcs = new ArrayList<>();

    private List<String> selectedNpcsWithRules = new ArrayList<>();

    private List<String> selectedNpcIDs = new ArrayList<>();

    private List<String> selectedNpcIDsWithRules = new ArrayList<>();

    private List<String> npcShowAllBlacklist = new ArrayList<>();

    private boolean npcShowAll = true;

    @Provides
    MonsterHPConfig getConfig(ConfigManager configManager) {
        return configManager.getConfig(MonsterHPConfig.class);
    }

    @Override
    protected void startUp() throws Exception {
        overlayManager.add(monsterhpoverlay);
        selectedNpcs = getSelectedNpcNames(false);
        selectedNpcsWithRules = getSelectedNpcNames(true);
        selectedNpcIDs = getSelectedNpcIds(false);
        selectedNpcIDsWithRules = getSelectedNpcIds(true);

        this.npcShowAll = config.npcShowAll();
        npcShowAllBlacklist = getShowAllBlacklistNames();

        clientThread.invokeLater(this::rebuildAllNpcs);
    }

    @Override
    protected void shutDown() throws Exception {
        overlayManager.remove(monsterhpoverlay);
        wanderingNPCs.clear();
    }

    @Subscribe
    public void onNpcSpawned(NpcSpawned npcSpawned) {
        final NPC npc = npcSpawned.getNpc();
        if (!isNpcInList(npc)) return;

        wanderingNPCs.put(npc.getIndex(), createWanderingNpc(npc));
    }

    @Subscribe
    public void onNpcDespawned(NpcDespawned npcDespawned) {
        final NPC npc = npcDespawned.getNpc();

        if (npc == null || !isNpcInList(npc)) return;

        wanderingNPCs.remove(npc.getIndex());
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged gameStateChanged) {
        if (gameStateChanged.getGameState() == GameState.LOGIN_SCREEN ||
            gameStateChanged.getGameState() == GameState.HOPPING) {
            wanderingNPCs.clear();
        }
    }

    // onNpcChanged is mostly required for id listing to work when npc is changing id but name remain the same
    // Example: npcs like phantom muspah have multiple ids(transitions) but same static name
    // so this applies and removes the text accordingly on npc id change if in list
    @Subscribe
    public void onNpcChanged(NpcChanged e) {
        final NPC npc = e.getNpc();
        int id = npc.getId();
        int idx = npc.getIndex();

        // Duke Sucellus have no onNpcDespawned when dying but fires sometimes on instance leaving if npc is not dead but in 12167(DUKE_SUCELLUS_ASLEEP) state...
        // So we have to do this special little step
        if (id == DUKE_SUCELLUS_DEAD || id == DUKE_SUCELLUS_DEAD_QUEST) {
            wanderingNPCs.remove(idx);
        }

        // Actual method
        if (isNpcInList(npc)) {
            wanderingNPCs.put(idx, createWanderingNpc(npc));
        } else {
            wanderingNPCs.remove(idx);
        }
    }

    // Adds the "Monster HP" submenus when shift + right-clicking an NPC
    @Subscribe
    public void onMenuEntryAdded(MenuEntryAdded event) {
        final MenuEntry menuEntry = event.getMenuEntry();
        if (menuEntry.getType() != MenuAction.EXAMINE_NPC || !config.npcRightClickMenu() || !client.isKeyPressed(KeyCode.KC_SHIFT)) {
            return;
        }

        final NPC npc = menuEntry.getNpc();
        if (npc == null || !NpcRuleList.isStorableName(npc.getName())) {
            return;
        }

        final String npcName = npc.getName();
        final NpcRule currentRule = findNpcRule(npc);
        final Integer maxHealth = getMaxHealth(npc);
        final NpcThreshold currentThreshold = getThreshold(currentRule, maxHealth);

        createDisplayTypeMenu(event.getTarget(), npcName, currentRule, currentThreshold, maxHealth);
        createThresholdMenu(event.getTarget(), npcName, currentRule, currentThreshold, maxHealth);
    }

    private void createDisplayTypeMenu(String target, String npcName, NpcRule currentRule, NpcThreshold currentThreshold, Integer maxHealth) {
        final Menu submenu = createSubmenu(-1, "Monster HP", target);
        for (NpcRule.DisplayType displayType : NpcRule.DisplayType.values()) {
            boolean isCurrent = currentRule != null && currentRule.displayType == displayType;

            // Keep the threshold, converted if the new display type uses the other unit
            NpcThreshold threshold = currentThreshold == null || isCurrent ? currentThreshold
                    : currentThreshold.convertTo(resolveDisplayType(displayType), maxHealth);
            addOption(submenu, displayType.label, isCurrent, () -> saveNpcEntry(npcName, displayType, threshold));
        }

        // Only NPCs with their own entry can be removed, not those shown by a wildcard, id or show all
        if (NpcRuleList.hasExactEntry(selectedNpcsWithRules, npcName)) {
            addOption(submenu, "Remove", false, () -> saveNpcNames(NpcRuleList.remove(config.npcToShowHp(), npcName)));
        }
    }

    // Numeric display uses HP values, the others use percentages. Showing both also supports HP through "Custom..."
    private void createThresholdMenu(String target, String npcName, NpcRule currentRule, NpcThreshold currentThreshold, Integer maxHealth) {
        final NpcRule.DisplayType displayType = currentRule == null ? NpcRule.DisplayType.DEFAULT : currentRule.displayType;

        final Menu submenu = createSubmenu(-2, "Monster HP threshold", target);
        if (currentThreshold != null) {
            addOption(submenu, "None", false, () -> saveNpcEntry(npcName, displayType, null));
        }

        boolean isCurrentShown = currentThreshold == null;
        NpcThreshold previous = null;
        for (int preset : THRESHOLD_PRESETS) {
            NpcThreshold threshold = new NpcThreshold(preset, true).convertTo(resolveDisplayType(displayType), maxHealth);
            if (threshold.isSame(previous)) {
                continue; // NPCs with low max health can get the same HP for several presets
            }
            previous = threshold;

            boolean isCurrent = threshold.isSame(currentThreshold);
            isCurrentShown |= isCurrent;
            addOption(submenu, threshold.getLabel(), isCurrent, () -> saveNpcEntry(npcName, displayType, threshold));
        }

        // Thresholds that are not one of the presets, only shown for information
        if (!isCurrentShown) {
            addOption(submenu, currentThreshold.getLabel(), true, () -> {});
        }

        addOption(submenu, "Custom...", false, () -> openThresholdInput(npcName, displayType, maxHealth));
    }

    private void openThresholdInput(String npcName, NpcRule.DisplayType displayType, Integer maxHealth) {
        final NpcRule.DisplayType resolvedType = resolveDisplayType(displayType);

        String hint = "1-100%";
        if (NpcThreshold.isHpByDefault(resolvedType, maxHealth)) {
            hint = "max " + maxHealth + " HP" + (resolvedType == NpcRule.DisplayType.BOTH ? ", add % for percentage" : "");
        }

        chatboxPanelManager.openTextInput("HP threshold for " + npcName + " (" + hint + ")")
                .addCharValidator(c -> (c >= '0' && c <= '9') || c == '%')
                .onDone((Predicate<String>) input -> {
                    if (input.isEmpty()) {
                        return true;
                    }

                    NpcThreshold threshold = NpcThreshold.parse(input, resolvedType, maxHealth);
                    if (threshold == null) {
                        return false; // Keep the input open
                    }

                    saveNpcEntry(npcName, displayType, threshold);
                    return true;
                })
                .build();
    }

    private Menu createSubmenu(int index, String option, String target) {
        return client.getMenu().createMenuEntry(index)
                .setOption(option)
                .setTarget(target)
                .setType(MenuAction.RUNELITE)
                .createSubMenu();
    }

    private void addOption(Menu submenu, String label, boolean isCurrent, Runnable onClick) {
        submenu.createMenuEntry(0)
                .setOption(isCurrent ? ColorUtil.prependColorTag(label + " (current)", Color.GREEN) : label)
                .setType(MenuAction.RUNELITE)
                .onClick(e -> onClick.run());
    }

    // Default follows the plugin settings
    private NpcRule.DisplayType resolveDisplayType(NpcRule.DisplayType displayType) {
        if (displayType != NpcRule.DisplayType.DEFAULT) {
            return displayType;
        }
        if (config.numericAndPercentage()) {
            return NpcRule.DisplayType.BOTH;
        }
        return config.numericAllHealth() ? NpcRule.DisplayType.NUMERIC : NpcRule.DisplayType.PERCENTAGE;
    }

    // Returns null if the NPC has no threshold
    private NpcThreshold getThreshold(NpcRule rule, Integer maxHealth) {
        if (rule == null || rule.threshold == null || rule.threshold <= 0) {
            return null;
        }
        boolean isPercent = rule.thresholdPercent || !NpcThreshold.isHpByDefault(resolveDisplayType(rule.displayType), maxHealth);
        return new NpcThreshold(rule.threshold, isPercent);
    }

    // Returns null if the max health is unknown
    private Integer getMaxHealth(NPC npc) {
        if (BossUtil.isNpcBoss(npc)) {
            int bossHealth = client.getVarbitValue(HPBAR_HUD_BASEHP);
            if (bossHealth > 0) {
                return bossHealth;
            }
        }
        Integer maxHealth = npcManager.getHealth(npc.getId());
        return maxHealth != null && maxHealth > 0 ? maxHealth : null;
    }

    private void saveNpcEntry(String npcName, NpcRule.DisplayType displayType, NpcThreshold threshold) {
        Integer value = threshold == null ? null : threshold.value;
        boolean hasPercentSign = threshold != null && threshold.needsPercentSign(resolveDisplayType(displayType));
        saveNpcNames(NpcRuleList.setEntry(config.npcToShowHp(), npcName, displayType, value, hasPercentSign));
    }

    // Triggers onConfigChanged, which reloads the lists and rebuilds the tracked NPCs
    private void saveNpcNames(String npcNames) {
        configManager.setConfiguration("MonsterHP", "npcToShowHp", npcNames);
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        if (!config.showOverlay()) {
            return;
        }

        for (NPC npc : client.getTopLevelWorldView().npcs()) {
            if (!isNpcInList(npc)) {
                continue;
            }

            final WanderingNPC wnpc = wanderingNPCs.get(npc.getIndex());

            if (wnpc != null) {
                updateWnpcProperties(npc, wnpc);
            }
        }
    }

    private void updateWnpcProperties(NPC npc, WanderingNPC wnpc) {
        // Runelite api npc actor method to calculate npc hp ratio
        double monsterHp = ((double) npc.getHealthRatio() / (double) npc.getHealthScale() * 100);

        // Without a jagex health api we have to use duct tape fixes.
        // Normally we'd just use getHealthRatio and getHealthScale, but for some NPCS like TOA raid bosses we have to use varbits
        boolean isBoss = BossUtil.isNpcBoss(npc);
        if (isBoss) {
            final int curHp = client.getVarbitValue(HPBAR_HUD_HP);
            final int maxHp = client.getVarbitValue(HPBAR_HUD_BASEHP);
            if (maxHp > 0 && curHp >= 0) {
                double hpVarbitRatio = 100.0 * curHp / maxHp;
                if (hpVarbitRatio > 0) {
                    monsterHp = hpVarbitRatio;
                }
            } else {
                // If we can't get data just don't update.
                return;
            }
        }

        // Doom of Mokhaiotl - Burrow or shielded transition support
        boolean isDoomBoss = BossUtil.DOOM_BOSS_IDS.contains(npc.getId());

        // Update WanderingNPC properties
        boolean hasHealthBar = npc.getHealthRatio() >= 0 && npc.getHealthScale() > 0;
        if (!npc.isDead() && (hasHealthBar || isDoomBoss)) {
            wnpc.setHealthRatio(monsterHp);
            wnpc.setDead(false);
        } else if (npc.isDead()) {
            wnpc.setHealthRatio(0);
            if (config.hideDeath()) {
                wnpc.setDead(true);
            }
        }
    }

    private boolean isNpcNameInShowAllBlacklist(NPC npc, String npcName) {
        // Edge case for shooting stars to solve it's null naming
        if (npc.getId() == STAR_HEADBAR_NPC && npcShowAllBlacklist.stream().anyMatch(pattern -> WildcardMatcher.matches(pattern, "crashed star"))) {
            return true;
        }

        // Check for exact match or wildcard match
        return npcName != null && (npcShowAllBlacklist.contains(npcName) ||
                npcShowAllBlacklist.stream().anyMatch(pattern -> WildcardMatcher.matches(pattern, npcName)));
    }

    private boolean isNpcNameInList(String npcName) {
        if (npcName == null) {
            return false;
        }

        // Check for exact match or wildcard match
        if (selectedNpcs.contains(npcName)) {
            return true;
        }
        for (String pattern : selectedNpcs) {
            if (pattern.indexOf('*') >= 0 && WildcardMatcher.matches(pattern, npcName)) {
                return true;
            }
        }
        return false;
    }

    private boolean isNpcIdInList(int npcId) {
        return selectedNpcIDs.contains(String.valueOf(npcId));
    }

    private boolean isNpcInList(NPC npc) {
        if (isNpcIdBlacklisted(npc)) return false;

        String npcName = npc.getName();
        String npcNameLower = NpcRuleList.normalizeName(npcName);

        boolean isInList = (isNpcNameInList(npcNameLower) || isNpcIdInList(npc.getId()));

        if (!isInList) {
            return this.npcShowAll && !isNpcNameInShowAllBlacklist(npc, npcNameLower);
        }

        return true;
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged configChanged) {
        if (Objects.equals(configChanged.getGroup(), "MonsterHP") && (Objects.equals(configChanged.getKey(), "npcShowAll") || Objects.equals(configChanged.getKey(), "npcShowAllBlacklist") || Objects.equals(configChanged.getKey(), "npcToShowHp") || Objects.equals(configChanged.getKey(), "npcIdToShowHp"))) {
            selectedNpcs = getSelectedNpcNames(false);
            selectedNpcsWithRules = getSelectedNpcNames(true);
            selectedNpcIDs = getSelectedNpcIds(false);
            selectedNpcIDsWithRules = getSelectedNpcIds(true);

            this.npcShowAll = config.npcShowAll();
            npcShowAllBlacklist = getShowAllBlacklistNames();

            clientThread.invokeLater(this::rebuildAllNpcs);
        }
    }

    List<String> getShowAllBlacklistNames() {
        String configNPCs = config.npcShowAllBlacklist().toLowerCase();
        return configNPCs.isEmpty() ? Collections.emptyList() : Text.fromCSV(configNPCs);
    }

    @VisibleForTesting
    List<String> getSelectedNpcNames(boolean includeRuleDisplay) {
        return parseConfigCsvList(config.npcToShowHp(), includeRuleDisplay);
    }

    @VisibleForTesting
    List<String> getSelectedNpcIds(boolean includeRuleDisplay) {
        return parseConfigCsvList(config.npcIdToShowHp(), includeRuleDisplay);
    }

    private List<String> parseConfigCsvList(String configValue, boolean includeRuleDisplay) {
        String config = configValue.toLowerCase();
        if (config.isEmpty()) {
            return Collections.emptyList();
        }

        // "Raw" contains the comma-separated RAW text, this includes npc rules like ":n"
        List<String> rawValues = Text.fromCSV(config);

        // If false, remove all rules from the string to create a list of only the NPC names/ids
        if (!includeRuleDisplay) {
            List<String> strippedValues = new ArrayList<>(rawValues);

            // Strips the rule suffixes from each entry if present
            strippedValues.replaceAll(entry -> {
                if (!entry.contains(":")) {
                    return entry;
                }

                // Handle edge cases like "::" or ":::".. where split[0] would be empty or non-existent
                String[] parts = entry.split(":");
                return parts.length > 0 && !parts[0].isEmpty() ? parts[0] : entry;
            });

            return strippedValues;
        }

        return rawValues;
    }

    // Returns null if the NPC has no entry in the name or id list
    private NpcRule findNpcRule(NPC npc) {
        return NpcRuleList.findRule(selectedNpcsWithRules, selectedNpcIDsWithRules, npc.getName(), npc.getId());
    }

    private WanderingNPC createWanderingNpc(NPC npc) {
        WanderingNPC wnpc = new WanderingNPC(npc);

        NpcRule rule = findNpcRule(npc);
        if (rule != null) {
            wnpc.setHpDisplayType(rule.displayType);
            if (rule.threshold != null) {
                wnpc.setHealthThreshold(rule.threshold);
                wnpc.setHealthThresholdPercent(rule.thresholdPercent);
            }
        }

        return wnpc;
    }

    private void rebuildAllNpcs() {
        Map<Integer, WanderingNPC> previousNpcs = new HashMap<>(wanderingNPCs);
        wanderingNPCs.clear();

        if (client.getGameState() != GameState.LOGGED_IN &&
            client.getGameState() != GameState.LOADING) {
            // NPCs are still in the client after logging out, ignore them
            return;
        }

        for (NPC npc : client.getTopLevelWorldView().npcs()) {
            if (isNpcInList(npc)) {
                WanderingNPC wnpc = createWanderingNpc(npc);

                // Keep the remembered HP, otherwise every list change would reset it to 100%
                WanderingNPC previous = previousNpcs.get(npc.getIndex());
                if (previous != null && previous.getNpc() == npc) {
                    wnpc.setHealthRatio(previous.getHealthRatio());
                    wnpc.setDead(previous.isDead());
                }

                wanderingNPCs.put(npc.getIndex(), wnpc);
            }
        }
    }

    // Not to be confused with show all blacklist, this is for specific npc ids
    public boolean isNpcIdBlacklisted(NPC npc) {
        String npcName = npc.getName();
        if (npcName != null) {
            int id = npc.getId();

            switch (npcName) {
                case "Duke Sucellus": // duke sucellus - allow only fight id to be tracked from duke
                    return id != DUKE_SUCELLUS_AWAKE && id != DUKE_SUCELLUS_ASLEEP;
                case "Vardorvis":
                    return id == VARDORVIS_BASE_POSTQUEST; // Vardorvis outside instance.
                case "Akkha":
                    return id == AKKHA_SPAWN; // Pre-enter room idle Akkha id 11789
                case "Muttadile":
                    // On name tagging this is duplicating dogodile junior's hp to submerged version
                    // this is due to name matching, I doubt anybody want submerged version
                    return id == RAIDS_DOGODILE_SUBMERGED;
                case "Yama":
                    // Blacklist everything but Yama the boss
                    return id != YAMA;
                default:
                    return false;
            }
        }

        return false;
    }

    public static NpcRule getNpcRule(String npcRaw) {
        String[] parts = npcRaw.split(":");

        // Name/id should always be first part index e.g., 'Guard' from: 'Guard:n:10'.
        String name = (parts.length > 0 && !parts[0].isEmpty()) ? parts[0] : "";
        NpcRule.DisplayType displayType = NpcRule.DisplayType.DEFAULT;
        Integer threshold = null;
        boolean thresholdPercent = false;

        // Start from index 1 to skip the name/id part
        // so a numeric id like "1234" is never misread as a threshold
        for (int i = 1; i < parts.length; i++) {
            String s = parts[i];
            if (s.equalsIgnoreCase("n")) {
                displayType = NpcRule.DisplayType.NUMERIC;
            } else if (s.equalsIgnoreCase("p")) {
                displayType = NpcRule.DisplayType.PERCENTAGE;
            } else if (s.equalsIgnoreCase("np") || s.equalsIgnoreCase("pn")) {
                displayType = NpcRule.DisplayType.BOTH;
            } else {
                try {
                    boolean isPercent = s.endsWith("%");
                    threshold = Integer.parseInt(isPercent ? s.substring(0, s.length() - 1) : s);
                    thresholdPercent = isPercent;
                }
                catch (NumberFormatException ignored) {} // ignore invalid parts
            }
        }

        return new NpcRule(name, displayType, threshold, thresholdPercent);
    }
}