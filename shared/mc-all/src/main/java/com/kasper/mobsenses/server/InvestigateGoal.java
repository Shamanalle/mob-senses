package com.kasper.mobsenses.server;

import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.TacticalTargets;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Low-priority investigation goal attached lazily to listener mobs.
 *
 * <p>When a mob hears a sound and has no active combat target, it walks toward the noise
 * origin, looks around left and right for a couple of seconds, and returns to its normal
 * routine if nothing is found before the timeout expires.
 */
public final class InvestigateGoal extends Goal {

    public static final int PRIORITY = 6;
    private static final int MAX_INVESTIGATE_TICKS = 160;
    private static final int LOOK_AROUND_TICKS = 50;
    private static final int SUSPICION_PAUSE_TICKS = 36;
    private static final long SUSPICION_WINDOW_MS = 4500L;
    private static final double ARRIVAL_DIST_SQ = 3.25;
    private static final double WAYPOINT_STEP_DIST = 14.0;

    private static final Field GOAL_SELECTOR_FIELD = findGoalSelectorField(0);
    private static final Field TARGET_SELECTOR_FIELD = findGoalSelectorField(1);
    private static final Field AVAILABLE_GOALS_FIELD = findAvailableGoalsField();
    private static final Field LOOK_AT_PLAYER_TARGET_FIELD = findLookAtPlayerTargetField();
    private static final MemoryModuleType<?> NEAREST_VISIBLE_ATTACKABLE_PLAYER_MEM = findMemoryModuleType(
            "NEAREST_VISIBLE_ATTACKABLE_PLAYER",
            "NEAREST_VISIBLE_TARGETABLE_PLAYER",
            "field_22354",
            "f_148206_",
            "field_234102_l_");
    private static final MemoryModuleType<?> NEAREST_TARGETABLE_PLAYER_NO_GOLD_MEM = findMemoryModuleType(
            "NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD",
            "field_22342",
            "f_26345_",
            "field_234088_V_");
    private static final Map<Mob, InvestigateGoal> GOALS = Collections.synchronizedMap(new WeakHashMap<>());

    private final Mob mob;
    private double targetX;
    private double targetY;
    private double targetZ;
    private double speedModifier = 1.05;
    private int ticksRemaining;
    private int lookTicks;
    private int suspicionTicks;
    private int repathCooldown;
    private long lastAlertMs;
    private long suspiciousUntilMs;
    private long priorityUntilMs;

    public InvestigateGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /**
     * Directs {@code mob} to investigate {@code (x, y, z)}, installing an {@link InvestigateGoal}
     * in its {@code goalSelector} if not already present.
     */
    public static boolean alert(Mob mob, double x, double y, double z, double speed) {
        return alert(mob, x, y, z, speed, false);
    }

    /**
     * Directs {@code mob} to investigate {@code (x, y, z)}, optionally bypassing the per-mob alert cooldown
     * (used for darkness escape Last Known Position and stealth ambush sweeps).
     */
    public static boolean alert(Mob mob, double x, double y, double z, double speed, boolean bypassCooldown) {
        return alert(mob, x, y, z, speed, bypassCooldown, false);
    }

    /**
     * Directs {@code mob} to investigate {@code (x, y, z)}, optionally bypassing cooldown and/or overriding
     * the close-target lock (used for intentional decoys and tactical bullet impacts).
     */
    public static boolean alert(Mob mob, double x, double y, double z, double speed,
                                boolean bypassCooldown, boolean forceRetarget) {
        if (mob == null || !mob.isAlive() || mob.isNoAi() || mob.isPassenger() || hasCombatTarget(mob)) {
            return false;
        }
        InvestigateGoal goal = getOrInstall(mob);
        if (goal == null) {
            // Fallback if goalSelector reflection fails: issue a direct or stepped navigation moveTo
            moveTowards(mob, x, y, z, speed);
            mob.getLookControl().setLookAt(x, y + 0.5, z);
            applyBrainInvestigation(mob, x, y, z, speed, MAX_INVESTIGATE_TICKS, true);
            return true;
        }
        return goal.triggerNow(x, y, z, speed, bypassCooldown, forceRetarget);
    }

    /**
     * Triggers Stage-1 suspicion: stops the mob, faces {@code (x, y, z)} for a brief pause, and plays a
     * subtle ambient cue. Returns {@code false} if the mob is unavailable or already primed so the caller
     * escalates to Stage-2 full investigation.
     */
    public static boolean makeSuspicious(Mob mob, double x, double y, double z) {
        if (mob == null || !mob.isAlive() || mob.isNoAi() || mob.isPassenger() || hasCombatTarget(mob)) {
            return false;
        }
        InvestigateGoal goal = getOrInstall(mob);
        if (goal == null) {
            return false;
        }
        return goal.startSuspicion(x, y, z);
    }

    private static void moveTowards(Mob mob, double targetX, double targetY, double targetZ, double speed) {
        double dx = targetX - mob.getX();
        double dy = targetY - mob.getY();
        double dz = targetZ - mob.getZ();
        double horizDist = Math.hypot(dx, dz);
        if (horizDist <= WAYPOINT_STEP_DIST && mob.getNavigation().moveTo(targetX, targetY, targetZ, speed)) {
            return;
        }
        if (horizDist > 1.0e-3) {
            double step = Math.min(WAYPOINT_STEP_DIST, horizDist);
            double wx = mob.getX() + (dx / horizDist) * step;
            double wy = mob.getY() + (dy / Math.max(1.0, horizDist)) * Math.min(4.0, step);
            double wz = mob.getZ() + (dz / horizDist) * step;
            if (!mob.getNavigation().moveTo(wx, wy, wz, speed)) {
                mob.getNavigation().moveTo(targetX, targetY, targetZ, speed);
            }
        } else {
            mob.getNavigation().moveTo(targetX, targetY, targetZ, speed);
        }
    }

    public static InvestigateGoal getOrInstall(Mob mob) {
        InvestigateGoal existing = GOALS.get(mob);
        if (existing != null) {
            return existing;
        }
        GoalSelector selector = goalSelector(mob);
        if (selector == null) {
            return null;
        }
        InvestigateGoal created = new InvestigateGoal(mob);
        selector.addGoal(PRIORITY, created);
        GOALS.put(mob, created);
        return created;
    }

    public void trigger(double x, double y, double z, double speed) {
        triggerNow(x, y, z, speed, false);
    }

    public boolean triggerNow(double x, double y, double z, double speed, boolean bypassCooldown) {
        return triggerNow(x, y, z, speed, bypassCooldown, false);
    }

    public boolean triggerNow(double x, double y, double z, double speed,
                              boolean bypassCooldown, boolean forceRetarget) {
        long now = System.currentTimeMillis();
        long cooldown = MobSenses.settings().alertCooldownMs();
        boolean upgradingFromSuspicion = this.suspicionTicks > 0 || now < this.suspiciousUntilMs;
        if (!bypassCooldown && isInvestigating() && now < this.priorityUntilMs) {
            return false;
        }
        double sameSpotDistSq = (x - this.targetX) * (x - this.targetX) + (z - this.targetZ) * (z - this.targetZ);
        if (!bypassCooldown && !upgradingFromSuspicion && isInvestigating()
                && now - lastAlertMs < cooldown && sameSpotDistSq < 4.0 && speed <= this.speedModifier) {
            return false;
        }
        if (isInvestigating()) {
            double curDistSq = (this.targetX - mob.getX()) * (this.targetX - mob.getX())
                    + (this.targetZ - mob.getZ()) * (this.targetZ - mob.getZ());
            double nextDistSq = (x - mob.getX()) * (x - mob.getX())
                    + (z - mob.getZ()) * (z - mob.getZ());
            if (sameSpotDistSq < 4.0 && nextDistSq <= ARRIVAL_DIST_SQ && Math.abs(y - mob.getY()) <= 2.5) {
                this.lastAlertMs = now;
                int configuredTicks = (int) Math.round(MobSenses.settings().investigationSeconds() * 20.0);
                this.ticksRemaining = Math.max(this.ticksRemaining, configuredTicks);
                mob.getLookControl().setLookAt(x, y + 0.5, z);
                return false;
            }
            if (TacticalTargets.shouldKeepCloserTarget(
                    this.lookTicks, this.speedModifier, speed, curDistSq, nextDistSq,
                    upgradingFromSuspicion || bypassCooldown || forceRetarget)) {
                return false;
            }
        }
        double nextSpeed = speed;
        if (!upgradingFromSuspicion && isInvestigating() && this.lookTicks == 0) {
            nextSpeed = Math.max(this.speedModifier, speed);
        }
        if (bypassCooldown) {
            this.priorityUntilMs = now + 2500L;
        }
        this.lastAlertMs = now;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.speedModifier = nextSpeed;
        int configuredTicks = (int) Math.round(MobSenses.settings().investigationSeconds() * 20.0);
        double dist = Math.hypot(x - mob.getX(), z - mob.getZ());
        this.ticksRemaining = Math.max(configuredTicks, (int) Math.min(1200, dist * 7.0));
        this.lookTicks = 0;
        this.suspicionTicks = 0;
        this.suspiciousUntilMs = 0L;
        this.repathCooldown = 0;
        if (!hasCombatTarget(mob)) {
            moveTowards(mob, x, y, z, nextSpeed);
            mob.getLookControl().setLookAt(x, y + 0.5, z);
            applyBrainInvestigation(mob, x, y, z, nextSpeed, this.ticksRemaining, true);
        }
        return true;
    }

    private boolean startSuspicion(double x, double y, double z) {
        long now = System.currentTimeMillis();
        if ((isInvestigating() && this.suspicionTicks == 0) || now < this.suspiciousUntilMs) {
            this.suspicionTicks = 0;
            this.suspiciousUntilMs = 0L;
            return false;
        }
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.speedModifier = 0.0;
        this.suspicionTicks = SUSPICION_PAUSE_TICKS;
        this.ticksRemaining = SUSPICION_PAUSE_TICKS;
        this.lookTicks = 0;
        this.lastAlertMs = now;
        this.suspiciousUntilMs = now + SUSPICION_WINDOW_MS;
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(x, y + 0.5, z);
        applyBrainInvestigation(mob, x, y, z, 0.0, SUSPICION_PAUSE_TICKS, false);
        try {
            mob.playAmbientSound();
        } catch (Throwable ignored) {
        }
        return true;
    }

    public boolean isSuspicious() {
        return suspicionTicks > 0 && ticksRemaining > 0 && !mob.isPassenger() && !hasCombatTarget(mob);
    }

    public boolean isInvestigating() {
        return ticksRemaining > 0 && !mob.isPassenger() && !hasCombatTarget(mob);
    }

    /** Whether {@code mob} currently has an active {@link InvestigateGoal} task steering it. */
    public static boolean isActivelyControlling(Mob mob) {
        if (mob == null || mob.isPassenger()) {
            return false;
        }
        InvestigateGoal goal = GOALS.get(mob);
        return goal != null && goal.ticksRemaining > 0 && !hasCombatTarget(mob);
    }

    public double targetX() {
        return targetX;
    }

    public double targetY() {
        return targetY;
    }

    public double targetZ() {
        return targetZ;
    }

    @Override
    public boolean canUse() {
        return ticksRemaining > 0 && !hasCombatTarget(mob) && !mob.isPassenger();
    }

    @Override
    public boolean canContinueToUse() {
        return ticksRemaining > 0 && !hasCombatTarget(mob) && !mob.isPassenger();
    }

    @Override
    public void start() {
        repathCooldown = 0;
        if (suspicionTicks > 0) {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(targetX, targetY + 0.5, targetZ);
            return;
        }
        moveTowards(mob, targetX, targetY, targetZ, speedModifier);
        mob.getLookControl().setLookAt(targetX, targetY + 0.5, targetZ);
    }

    @Override
    public void stop() {
        ticksRemaining = 0;
        lookTicks = 0;
        suspicionTicks = 0;
        priorityUntilMs = 0L;
        if (!hasCombatTarget(mob)) {
            mob.getNavigation().stop();
        }
    }

    @Override
    public void tick() {
        ticksRemaining--;
        if (suspicionTicks > 0) {
            suspicionTicks--;
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(targetX, targetY + 0.5, targetZ);
            if (suspicionTicks <= 0) {
                ticksRemaining = 0;
            }
            return;
        }
        double dx = targetX - mob.getX();
        double dy = targetY - mob.getY();
        double dz = targetZ - mob.getZ();
        double horizSq = dx * dx + dz * dz;
        double absDy = Math.abs(dy);
        boolean arrived = (horizSq <= ARRIVAL_DIST_SQ && absDy <= 2.5)
                || (horizSq <= 6.25 && absDy <= 3.5 && repathCooldown < 14 && mob.getNavigation().isDone());

        if (arrived || (lookTicks > 0)) {
            mob.getNavigation().stop();
            lookTicks++;
            double angle = (lookTicks * 0.18) + (mob.getId() * 0.7);
            double lx = mob.getX() + Math.cos(angle) * 3.0;
            double lz = mob.getZ() + Math.sin(angle) * 3.0;
            mob.getLookControl().setLookAt(lx, mob.getEyeY(), lz);
            if (lookTicks >= LOOK_AROUND_TICKS) {
                ticksRemaining = 0;
            }
            return;
        }

        mob.getLookControl().setLookAt(targetX, targetY + 0.5, targetZ);
        if (--repathCooldown <= 0 || mob.getNavigation().isDone()) {
            repathCooldown = 15;
            moveTowards(mob, targetX, targetY, targetZ, speedModifier);
        }
    }

    /**
     * Clears {@code mob}'s active combat target, stops running target-selector goals and player
     * stare goals, erases Brain combat/vision memories safely, and resets SEM synced combat state.
     */
    public static void clearCombatTarget(Mob mob, boolean clearLastHurt) {
        clearCombatTarget(mob, clearLastHurt, null);
    }

    /**
     * Clears {@code mob}'s active combat target against {@code hiddenTarget} (or any player when
     * {@code hiddenTarget == null}), stops running target-selector goals and matching
     * {@link LookAtPlayerGoal} instances, safely erases Brain target/vision memories, and resets
     * SEM synced combat state.
     */
    public static void clearCombatTarget(Mob mob, boolean clearLastHurt, Entity hiddenTarget) {
        if (mob == null) {
            return;
        }
        mob.setTarget(null);
        if (clearLastHurt) {
            mob.setLastHurtByMob(null);
        }
        GoalSelector targetSel = targetSelector(mob);
        if (targetSel != null && AVAILABLE_GOALS_FIELD != null) {
            try {
                Object raw = AVAILABLE_GOALS_FIELD.get(targetSel);
                if (raw instanceof Set<?>) {
                    for (Object entry : (Set<?>) raw) {
                        if (entry instanceof WrappedGoal) {
                            WrappedGoal wg = (WrappedGoal) entry;
                            if (wg.isRunning()) {
                                wg.stop();
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        eraseBrainCombatMemories(mob, clearLastHurt);
        stopLookAtPlayer(mob, hiddenTarget);
        SemCompat.clearCombatState(mob);
    }

    /**
     * Stops any currently running {@link LookAtPlayerGoal} in {@code mob}'s {@code goalSelector}
     * that is staring at {@code hiddenTarget} (or any {@link Player} when {@code hiddenTarget == null}).
     */
    public static boolean stopLookAtPlayer(Mob mob, Entity hiddenTarget) {
        if (mob == null || AVAILABLE_GOALS_FIELD == null) {
            return false;
        }
        GoalSelector goalSel = goalSelector(mob);
        if (goalSel == null) {
            return false;
        }
        boolean stopped = false;
        try {
            Object raw = AVAILABLE_GOALS_FIELD.get(goalSel);
            if (raw instanceof Set<?>) {
                for (Object entry : (Set<?>) raw) {
                    if (!(entry instanceof WrappedGoal)) {
                        continue;
                    }
                    WrappedGoal wg = (WrappedGoal) entry;
                    if (!wg.isRunning()) {
                        continue;
                    }
                    Goal inner = wg.getGoal();
                    if (!(inner instanceof LookAtPlayerGoal)) {
                        continue;
                    }
                    boolean matches = true;
                    if (LOOK_AT_PLAYER_TARGET_FIELD != null) {
                        Object looked = LOOK_AT_PLAYER_TARGET_FIELD.get(inner);
                        if (hiddenTarget != null) {
                            matches = (looked == hiddenTarget);
                        } else {
                            matches = (looked instanceof Player);
                        }
                    }
                    if (matches) {
                        wg.stop();
                        if (LOOK_AT_PLAYER_TARGET_FIELD != null) {
                            LOOK_AT_PLAYER_TARGET_FIELD.set(inner, null);
                        }
                        stopped = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return stopped;
    }

    /**
     * Returns {@code mob}'s effective combat target, checking {@link Mob#getTarget()} first and
     * falling back to {@link MemoryModuleType#ATTACK_TARGET} in {@link Mob#getBrain()} (needed for
     * Brain-driven mobs such as Hoglins and Zoglins that do not override {@code getTarget()}).
     */
    public static LivingEntity combatTarget(Mob mob) {
        if (mob == null) {
            return null;
        }
        LivingEntity direct = mob.getTarget();
        if (direct != null) {
            return direct;
        }
        try {
            Brain<?> brain = mob.getBrain();
            if (brain != null && brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
                return brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean hasCombatTarget(Mob mob) {
        return combatTarget(mob) != null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void eraseBrainCombatMemories(Mob mob, boolean clearLastHurt) {
        try {
            Brain<?> brain = mob.getBrain();
            if (brain == null) {
                return;
            }
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            brain.eraseMemory(MemoryModuleType.NEAREST_VISIBLE_PLAYER);
            if (NEAREST_VISIBLE_ATTACKABLE_PLAYER_MEM != null) {
                brain.eraseMemory((MemoryModuleType) NEAREST_VISIBLE_ATTACKABLE_PLAYER_MEM);
            }
            if (NEAREST_TARGETABLE_PLAYER_NO_GOLD_MEM != null) {
                brain.eraseMemory((MemoryModuleType) NEAREST_TARGETABLE_PLAYER_NO_GOLD_MEM);
            }
            if (brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET) && !isActivelyControlling(mob)) {
                brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
            }
            if (clearLastHurt) {
                brain.eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyBrainInvestigation(
            Mob mob, double x, double y, double z, double speed, int ticks, boolean walk) {
        try {
            Brain<?> brain = mob.getBrain();
            if (brain == null) {
                return;
            }
            boolean hasLook = brain.checkMemory(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED);
            boolean hasWalk = brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED);
            if (!hasLook && !hasWalk) {
                return;
            }
            BlockPos targetPos = new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            if (hasLook) {
                long lookExpiry = Math.max(20L, Math.min(ticks, 160));
                brain.setMemoryWithExpiry(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(targetPos), lookExpiry);
            }
            if (hasWalk) {
                if (walk) {
                    long walkExpiry = Math.max(40L, Math.min(ticks, 200));
                    brain.setMemoryWithExpiry(
                            MemoryModuleType.WALK_TARGET,
                            new WalkTarget(targetPos, (float) Math.max(0.5, speed), 2),
                            walkExpiry);
                } else {
                    brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Field findLookAtPlayerTargetField() {
        try {
            for (Field f : LookAtPlayerGoal.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == Entity.class) {
                    if (!Modifier.isPublic(f.getModifiers())) {
                        f.setAccessible(true);
                    }
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static MemoryModuleType<?> findMemoryModuleType(String... names) {
        for (String name : names) {
            try {
                Field f = MemoryModuleType.class.getDeclaredField(name);
                if (!Modifier.isStatic(f.getModifiers())
                        || !MemoryModuleType.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                if (!Modifier.isPublic(f.getModifiers())) {
                    f.setAccessible(true);
                }
                Object val = f.get(null);
                if (val instanceof MemoryModuleType<?>) {
                    return (MemoryModuleType<?>) val;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static GoalSelector goalSelector(Mob mob) {
        if (GOAL_SELECTOR_FIELD == null) {
            return null;
        }
        try {
            return (GoalSelector) GOAL_SELECTOR_FIELD.get(mob);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static GoalSelector targetSelector(Mob mob) {
        if (TARGET_SELECTOR_FIELD == null) {
            return null;
        }
        try {
            return (GoalSelector) TARGET_SELECTOR_FIELD.get(mob);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findGoalSelectorField(int ordinal) {
        try {
            int seen = 0;
            for (Field f : Mob.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && GoalSelector.class.isAssignableFrom(f.getType())) {
                    if (!Modifier.isPublic(f.getModifiers())) {
                        f.setAccessible(true);
                    }
                    if (seen == ordinal) {
                        return f;
                    }
                    seen++;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Field findAvailableGoalsField() {
        try {
            for (Field f : GoalSelector.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == Set.class) {
                    if (!Modifier.isPublic(f.getModifiers())) {
                        f.setAccessible(true);
                    }
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
