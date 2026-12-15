package com.solarrabbit.largeraids.versioned.nms;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.solarrabbit.largeraids.nms.AbstractBlockPositionWrapper;
import com.solarrabbit.largeraids.nms.AbstractRaidWrapper;
import com.solarrabbit.largeraids.nms.AbstractRaiderWrapper;

import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raid;

public class RaidWrapper implements AbstractRaidWrapper {
    private static final VarHandle GROUPS_SPAWNED_HANDLE;
    private static final VarHandle RAID_EVENT_HANDLE;

    static {
        VarHandle groupsHandle = null;
        VarHandle eventHandle = null;
        try {
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(Raid.class, MethodHandles.lookup());
            groupsHandle = privateLookup.findVarHandle(Raid.class, "groupsSpawned", int.class);
            eventHandle = privateLookup.findVarHandle(Raid.class, "raidEvent", ServerBossEvent.class);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
        }
        GROUPS_SPAWNED_HANDLE = groupsHandle;
        RAID_EVENT_HANDLE = eventHandle;
    }

    final Raid raid;
    final ServerLevel server;
    private final ServerBossEvent raidEvent;

    RaidWrapper(Raid raid, ServerLevel server) {
        this.raid = raid;
        this.server = server;
        this.raidEvent = (raid != null && RAID_EVENT_HANDLE != null)
                ? (ServerBossEvent) RAID_EVENT_HANDLE.get(raid)
                : null;
    }

    @Override
    public boolean isEmpty() {
        return raid == null;
    }

    @Override
    public void stop() {
        if (raid != null) {
            raid.stop();
        }
    }

    @Override
    public boolean isBetweenWaves() {
        return raid != null && raid.isBetweenWaves();
    }

    @Override
    public boolean hasFirstWaveSpawned() {
        return raid != null && raid.hasFirstWaveSpawned();
    }

    @Override
    public void setRaidOmenLevel(int level) {
        if (this.raid != null) {
            this.raid.setRaidOmenLevel(level);
        }
    }

    @Override
    public int getTotalGroups() {
        return this.raid == null ? 0 : this.raid.numGroups;
    }

    @Override
    public int getGroupsSpawned() {
        return this.raid == null ? 0 : this.raid.getGroupsSpawned();
    }

    @Override
    public void setGroupsSpawned(int groupsSpawned) {
        if (this.raid == null || GROUPS_SPAWNED_HANDLE == null) return;
        GROUPS_SPAWNED_HANDLE.set(this.raid, groupsSpawned);
    }

    @Override
    public int getTotalRaidersAlive() {
        return this.raid == null ? 0 : this.raid.getTotalRaidersAlive();
    }

    @Override
    public void hideVanillaBossBar() {
        if (this.raidEvent != null) {
            this.raidEvent.setVisible(false);
        }
    }

    @Override
    public float getBossBarProgress() {
        return this.raidEvent == null ? 1.0f : this.raidEvent.getProgress();
    }

    @Override
    public void joinRaid(int i, AbstractRaiderWrapper raider, @Nullable AbstractBlockPositionWrapper blockPosition,
                         boolean flag) {
        if (this.raid == null) return;
        raid.joinRaid(server, i, ((RaiderWrapper) raider).raider,
                blockPosition == null ? null : ((BlockPositionWrapper) blockPosition).blockPos, flag);
    }

    @Override
    public boolean addWaveMob(int wave, AbstractRaiderWrapper raider, boolean flag) {
        return this.raid != null && this.raid.addWaveMob(server, wave, ((RaiderWrapper) raider).raider, flag);
    }

    @Override
    public void removeFromRaid(AbstractRaiderWrapper raider, boolean flag) {
        if (this.raid != null) {
            this.raid.removeFromRaid(server, ((RaiderWrapper) raider).raider, flag);
        }
    }

    @Override
    public Set<UUID> getHeroesOfTheVillage() {
        return this.raid == null ? Collections.emptySet() : this.raid.heroesOfTheVillage;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof RaidWrapper other) {
            return this.raid != null && this.raid == other.raid;
        }
        return false;
    }

    @Override
    public int hashCode() {
        return this.raid == null ? 0 : this.raid.hashCode();
    }

    @Override
    public boolean isActive() {
        return raid != null && raid.isActive();
    }
}