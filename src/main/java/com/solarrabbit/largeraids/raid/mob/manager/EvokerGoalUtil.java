package com.solarrabbit.largeraids.raid.mob.manager;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftRaider;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Spellcaster;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class EvokerGoalUtil {
    public static final double EVOKER_MOVEMENT_SPEED = 0.375; // 25% slower than vanilla 0.5
    private static final MethodHandle GOAL_SELECTOR_GETTER;

    static {
        MethodHandle getter = null;
        try {
            getter = MethodHandles.privateLookupIn(Mob.class, MethodHandles.lookup())
                    .findGetter(Mob.class, "goalSelector", GoalSelector.class);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
        }
        GOAL_SELECTOR_GETTER = getter;
    }

    public static GoalSelector getGoalSelector(Mob mob) {
        if (mob == null || GOAL_SELECTOR_GETTER == null) return null;
        try {
            return (GoalSelector) GOAL_SELECTOR_GETTER.invokeExact(mob);
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static void applyEvokerSpeed(LivingEntity entity) {
        if (entity instanceof Evoker) {
            AttributeInstance speedAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speedAttr != null) {
                speedAttr.setBaseValue(EVOKER_MOVEMENT_SPEED);
            }
        }
    }

    public static void injectRaidFleeGoal(Spellcaster evoker, Location raidCenter) {
        applyEvokerSpeed(evoker);
        try {
            net.minecraft.world.entity.raid.Raider nmsEvoker = ((CraftRaider) evoker).getHandle();
            GoalSelector goalSelector = getGoalSelector(nmsEvoker);
            if (goalSelector == null) return;

            List<Goal> toRemove = new ArrayList<>();
            for (WrappedGoal wrapped : goalSelector.getAvailableGoals()) {
                Goal underlying = wrapped.getGoal();
                String className = underlying.getClass().getSimpleName();
                if (className.contains("AvoidEntity") || className.contains("Avoid") || className.contains("Flee")) {
                    toRemove.add(underlying);
                }
            }
            for (Goal goal : toRemove) {
                goalSelector.removeGoal(goal);
            }

            goalSelector.addGoal(1, new EvokerRaidFleeGoal(nmsEvoker, raidCenter));
        } catch (Exception ignored) {}
    }

    public static class EvokerRaidFleeGoal extends Goal {
        private static final double DETECT_RANGE_SQ = 64.0;
        private static final double CONTINUE_RANGE_SQ = 100.0;
        private static final double MAX_RADIUS_SQ = 100.0 * 100.0;

        private final Mob mob;
        private final ServerLevel centerLevel;
        private final double centerX;
        private final double centerZ;
        private final boolean hasCenter;

        private ServerPlayer targetPlayer;
        private int scanCooldown;
        private int repathCooldown;

        public EvokerRaidFleeGoal(Mob mob, Location raidCenter) {
            this.mob = mob;
            if (raidCenter != null && raidCenter.getWorld() instanceof CraftWorld craftWorld) {
                this.centerLevel = craftWorld.getHandle();
                this.centerX = raidCenter.getX();
                this.centerZ = raidCenter.getZ();
                this.hasCenter = true;
            } else {
                this.centerLevel = null;
                this.centerX = 0.0;
                this.centerZ = 0.0;
                this.hasCenter = false;
            }
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (++scanCooldown < 5) return false;
            scanCooldown = 0;

            if (!mob.isAlive() || !(mob.level() instanceof ServerLevel level)) return false;

            double mx = mob.getX();
            double my = mob.getY();
            double mz = mob.getZ();

            ServerPlayer nearest = null;
            double nearestDistSq = DETECT_RANGE_SQ;

            for (ServerPlayer p : level.players()) {
                if (!p.isCreative() && !p.isSpectator() && p.isAlive()) {
                    double distSq = p.distanceToSqr(mx, my, mz);
                    if (distSq < nearestDistSq) {
                        nearestDistSq = distSq;
                        nearest = p;
                    }
                }
            }

            if (nearest == null) return false;
            this.targetPlayer = nearest;
            return true;
        }

        @Override
        public void start() {
            repathCooldown = 0;
            moveAwayFromPlayer();
        }

        @Override
        public void stop() {
            targetPlayer = null;
        }

        @Override
        public void tick() {
            if (targetPlayer != null && targetPlayer.isAlive()) {
                if (++repathCooldown >= 10 || mob.getNavigation().isDone()) {
                    repathCooldown = 0;
                    moveAwayFromPlayer();
                }
            }
        }

        private void moveAwayFromPlayer() {
            double mx = mob.getX();
            double my = mob.getY();
            double mz = mob.getZ();

            double fx = mx - targetPlayer.getX();
            double fy = my - targetPlayer.getY();
            double fz = mz - targetPlayer.getZ();
            double lenSq = fx * fx + fy * fy + fz * fz;
            if (lenSq < 1e-6) {
                fx = 1.0;
                fy = 0.0;
                fz = 0.0;
            } else {
                double invLen = 1.0 / Math.sqrt(lenSq);
                fx *= invLen;
                fy *= invLen;
                fz *= invLen;
            }

            double targetX = mx + fx * 8.0;
            double targetY = my + fy * 8.0;
            double targetZ = mz + fz * 8.0;

            if (hasCenter && mob.level() == centerLevel) {
                double dxCenter = targetX - centerX;
                double dzCenter = targetZ - centerZ;
                if (dxCenter * dxCenter + dzCenter * dzCenter > MAX_RADIUS_SQ) {
                    double toCx = centerX - mx;
                    double toCz = centerZ - mz;
                    double toLenSq = toCx * toCx + toCz * toCz;
                    if (toLenSq > 1e-6) {
                        double invToLen = 1.0 / Math.sqrt(toLenSq);
                        double bx = fx + (toCx * invToLen) * 1.5;
                        double bz = fz + (toCz * invToLen) * 1.5;
                        double bLenSq = bx * bx + fy * fy + bz * bz;
                        if (bLenSq > 1e-6) {
                            double invBLen = 1.0 / Math.sqrt(bLenSq);
                            bx *= invBLen;
                            fy *= invBLen;
                            bz *= invBLen;
                        }
                        targetX = mx + bx * 8.0;
                        targetY = my + fy * 8.0;
                        targetZ = mz + bz * 8.0;
                    }
                }
            }

            mob.getNavigation().moveTo(targetX, targetY, targetZ, 0.80);
        }

        @Override
        public boolean canContinueToUse() {
            if (targetPlayer == null || !targetPlayer.isAlive() || targetPlayer.isCreative() || targetPlayer.isSpectator()) {
                return false;
            }
            if (!mob.isAlive() || mob.level() != targetPlayer.level()) {
                return false;
            }
            return targetPlayer.distanceToSqr(mob.getX(), mob.getY(), mob.getZ()) <= CONTINUE_RANGE_SQ
                    && !mob.getNavigation().isDone();
        }
    }
}