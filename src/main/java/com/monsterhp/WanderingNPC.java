package com.monsterhp;

import lombok.Getter;
import lombok.Setter;
import net.runelite.api.NPC;

public class WanderingNPC {
    @Getter
    private final int npcIndex;

    @Getter
    private final String npcName;

    @Getter
    private final int id;
    @Getter
    @Setter
    private NPC npc;

    @Getter
    @Setter
    private double currentHp;

    @Getter
    @Setter
    private double healthRatio;

    @Getter
    @Setter
    private double healthScale;

    @Getter
    @Setter
    private boolean isDead;

    @Getter
    @Setter
    private NpcRule.DisplayType hpDisplayType;

    @Getter
    @Setter
    private int healthThreshold;

    @Getter
    @Setter
    private boolean healthThresholdPercent;

    @Getter
    @Setter
    private boolean supportsNumeric;

    WanderingNPC(NPC npc) {
        this.npc = npc;
        this.id = npc.getId();
        this.npcName = npc.getName();
        this.npcIndex = npc.getIndex();
        this.currentHp = 100;
        this.healthRatio = 100;
        this.healthScale = npc.getHealthScale();
        this.isDead = false;
        this.hpDisplayType = NpcRule.DisplayType.DEFAULT;
        this.healthThreshold = 0;
        this.healthThresholdPercent = false;
        this.supportsNumeric = true;
    }
}