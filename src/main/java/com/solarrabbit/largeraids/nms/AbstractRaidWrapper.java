package com.solarrabbit.largeraids.nms;

import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

public interface AbstractRaidWrapper {
    boolean isEmpty();

    void stop();

    boolean isBetweenWaves();

    boolean hasFirstWaveSpawned();

    void setRaidOmenLevel(int level);

    int getTotalGroups();

    int getGroupsSpawned();

    void setGroupsSpawned(int groupsSpawned);

    int getTotalRaidersAlive();

    void hideVanillaBossBar();

    float getBossBarProgress();

    void keepAlive();

    void joinRaid(int i, AbstractRaiderWrapper raider, @Nullable AbstractBlockPositionWrapper blockPosition,
                  boolean flag);

    boolean addWaveMob(int wave, AbstractRaiderWrapper raider, boolean flag);

    void removeFromRaid(AbstractRaiderWrapper raider, boolean flag);

    Set<UUID> getHeroesOfTheVillage();

    boolean isActive();
}