package com.kasper.mobsenses;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TacticalTargetsTest {

    @Test
    void twoStageSuspicionTriggersOnlyInOuterFringeForNonUrgentSounds() {
        assertTrue(TacticalTargets.shouldPauseSuspiciously(NoiseModel.Kind.STEP, 9.0 * 9.0, 12.0, true));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(NoiseModel.Kind.STEP, 5.0 * 5.0, 12.0, true));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(NoiseModel.Kind.STEP, 9.0 * 9.0, 12.0, false));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(NoiseModel.Kind.GUNSHOT, 35.0 * 35.0, 44.0, true));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(NoiseModel.Kind.EXPLOSION, 30.0 * 30.0, 36.0, true));
        // Q-thrown decoys skip Stage-1 stationary pause so guards walk directly to the decoy
        assertTrue(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.PROJECTILE, "minecraft:projectile_land", 14.0 * 14.0, 16.0, true));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.PROJECTILE, "mobsenses:decoy_land", 14.0 * 14.0, 16.0, true));
    }

    @Test
    void goldenAngleFanOutProducesDistinctPointsInsideRing() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            TacticalTargets.Point3 p = TacticalTargets.fanOutOffset(i);
            double r = Math.hypot(p.x(), p.z());
            assertTrue(r >= TacticalTargets.DEFAULT_HORDE_RING_MIN - 1e-6
                    && r <= TacticalTargets.DEFAULT_HORDE_RING_MAX + 1e-6, "Unexpected radius " + r);
            String key = Math.round(p.x() * 100.0) + "," + Math.round(p.z() * 100.0);
            assertTrue(seen.add(key), "Duplicate ring point for index " + i);
        }
    }

    @Test
    void safeGoalFilterAvoidsHazardsAndSnapsToNearestStandableSpot() {
        TacticalTargets.HazardWorld lavaPit = new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return x == 10 && z == 10 && y >= 63 && y <= 64;
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                return !(x == 10 && z == 10) && y == 64;
            }
        };

        TacticalTargets.Point3 snapped = TacticalTargets.resolveSafeGoal(
                lavaPit, true, 10.5, 64.0, 10.5, 4.0, 64.0, 4.0);
        assertNotNull(snapped);
        assertNotEquals(10, (int) Math.floor(snapped.x()) & (int) Math.floor(snapped.z()));
        assertTrue(Math.floor(snapped.x()) != 10 || Math.floor(snapped.z()) != 10);

        TacticalTargets.Point3 disabled = TacticalTargets.resolveSafeGoal(
                lavaPit, false, 10.5, 64.0, 10.5, 4.0, 64.0, 4.0);
        assertNotNull(disabled);
        assertEquals(10.5, disabled.x(), 1e-6);

        TacticalTargets.HazardWorld nowhereSafe = new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return true;
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                return false;
            }
        };
        assertNull(TacticalTargets.resolveSafeGoal(nowhereSafe, true, 10.5, 64.0, 10.5, 4.0, 64.0, 4.0));
    }

    @Test
    void stealthAmbushSweepsWhenHealthyAndFleesWhenCriticallyWounded() {
        TacticalTargets.AmbushPlan healthy = TacticalTargets.planAmbushReaction(
                0.0, 64.0, 0.0, 24.0, 64.0, 0.0, 18.0, 20.0, 1.05, 1.32, 0.5);
        assertFalse(healthy.flee());
        assertTrue(healthy.targetX() > 5.0, "Healthy mob sweeps toward sniper sector");
        assertEquals(1.32, healthy.speed(), 1e-6);

        TacticalTargets.AmbushPlan lowHp = TacticalTargets.planAmbushReaction(
                0.0, 64.0, 0.0, 24.0, 64.0, 0.0, 5.0, 20.0, 1.05, 1.32, 0.5);
        assertTrue(lowHp.flee());
        assertTrue(lowHp.targetX() < -5.0, "Critically hurt mob flees opposite to sniper");

        TacticalTargets.AmbushPlan elevatedSniper = TacticalTargets.planAmbushReaction(
                0.0, 64.0, 0.0, 24.0, 84.0, 0.0, 18.0, 20.0, 1.05, 1.32, 0.5);
        assertFalse(elevatedSniper.flee());
        assertTrue(elevatedSniper.targetY() <= 68.0 && elevatedSniper.targetY() >= 60.0,
                "Elevation step toward elevated sniper stays clamped to <= 4 blocks from mobY");
    }

    @Test
    void twoBlockPitHazardIsRejectedWhileSafeOneBlockBridgeRemainsAllowed() {
        TacticalTargets.HazardWorld deepPit = new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return x == 10 && z == 10 && y == 62;
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                return (x != 10 || z != 10) && y == 64;
            }
        };

        TacticalTargets.Point3 pitSnapped = TacticalTargets.resolveSafeGoal(
                deepPit, true, 10.5, 64.0, 10.5, 4.0, 64.0, 4.0);
        assertNotNull(pitSnapped);
        assertTrue(Math.floor(pitSnapped.x()) != 10 || Math.floor(pitSnapped.z()) != 10,
                "Pit 2 blocks below non-standable goal must snap to safe edge");

        TacticalTargets.Point3 eyeHeightSnapped = TacticalTargets.resolveSafeGoal(
                deepPit, true, 10.5, 65.0, 10.5, 4.0, 64.0, 4.0);
        assertNotNull(eyeHeightSnapped);
        assertTrue(Math.floor(eyeHeightSnapped.x()) != 10 || Math.floor(eyeHeightSnapped.z()) != 10,
                "Pit 3 blocks below eye-height air goal must also snap to safe edge");

        TacticalTargets.HazardWorld oneBlockBridge = new TacticalTargets.HazardWorld() {
            @Override
            public boolean isHazardous(int x, int y, int z) {
                return y == 62;
            }

            @Override
            public boolean isStandable(int x, int y, int z) {
                return y == 64;
            }
        };

        TacticalTargets.Point3 keptBridge = TacticalTargets.resolveSafeGoal(
                oneBlockBridge, true, 10.5, 64.0, 10.5, 4.0, 64.0, 4.0);
        assertNotNull(keptBridge);
        assertEquals(10.5, keptBridge.x(), 1e-6);
        assertEquals(64.0, keptBridge.y(), 1e-6);
        assertEquals(10.5, keptBridge.z(), 1e-6);
    }

    @Test
    void closeTargetLockHoldsAgainstAmbientNoiseButYieldsToIntentionalLures() {
        assertTrue(TacticalTargets.isIntentionalLure("mobsenses:decoy_land"));
        assertTrue(TacticalTargets.isIntentionalLure("mobsenses:bullet_impact"));
        assertFalse(TacticalTargets.isIntentionalLure("minecraft:step"));
        assertFalse(TacticalTargets.isIntentionalLure("mobsenses:gunshot"));
        assertFalse(TacticalTargets.isIntentionalLure(null));

        assertTrue(TacticalTargets.shouldKeepCloserTarget(0, 1.0, 1.0, 16.0, 100.0, false),
                "Much closer active investigation (4m vs 10m) must reject equal-speed ambient noise");
        assertFalse(TacticalTargets.shouldKeepCloserTarget(0, 1.0, 1.0, 80.0, 100.0, false),
                "Comparable distance (>= 0.72 ratio) may update to newer target");
        assertFalse(TacticalTargets.shouldKeepCloserTarget(5, 1.0, 1.0, 16.0, 100.0, false),
                "Look-around phase releases distance lock");
        assertFalse(TacticalTargets.shouldKeepCloserTarget(0, 1.0, 1.15, 16.0, 100.0, false),
                "Higher-urgency sound overrides closer low-urgency target");
        assertFalse(TacticalTargets.shouldKeepCloserTarget(
                        0, 1.0, 1.0, 16.0, 100.0, TacticalTargets.isIntentionalLure("mobsenses:decoy_land")),
                "Q-thrown decoy lure must pull guard off a close ambient sound");
        assertFalse(TacticalTargets.shouldKeepCloserTarget(
                        0, 1.0, 1.0, 16.0, 100.0, TacticalTargets.isIntentionalLure("mobsenses:bullet_impact")),
                "Bullet wall-impact lure must pull guard off a close ambient sound");
    }

    @Test
    void customAmbushFleeThresholdControlsRetreatVsSweep() {
        TacticalTargets.AmbushPlan neverFlee = TacticalTargets.planAmbushReaction(
                0.0, 64.0, 0.0, 24.0, 64.0, 0.0,
                1.0, 20.0, 1.05, 1.32, 0.5, 0.0);
        assertFalse(neverFlee.flee(), "0% flee threshold disables retreat even at 1 HP");
        assertTrue(neverFlee.targetX() > 5.0);

        TacticalTargets.AmbushPlan customHighThreshold = TacticalTargets.planAmbushReaction(
                0.0, 64.0, 0.0, 24.0, 64.0, 0.0,
                10.0, 20.0, 1.05, 1.32, 0.5, 0.60);
        assertTrue(customHighThreshold.flee(), "50% HP must flee when threshold is raised to 60%");
        assertTrue(customHighThreshold.targetX() < -5.0);
    }

    @Test
    void vehicleEngineAllowsOuterFringeSuspicionWhileVehicleHornIsUrgent() {
        assertFalse(TacticalTargets.isUrgentKind(NoiseModel.Kind.VEHICLE));
        assertFalse(TacticalTargets.isUrgentEvent(NoiseModel.Kind.VEHICLE, "mobsenses:vehicle_engine"));
        assertTrue(TacticalTargets.isUrgentEvent(NoiseModel.Kind.VEHICLE, "mobsenses:vehicle_horn"));

        // Distant engine rumble in outer fringe (> 0.62 * range) triggers Stage-1 suspicion pause
        assertTrue(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.VEHICLE, "mobsenses:vehicle_engine", 22.0 * 22.0, 26.0, true));
        // Closer engine rumble skips suspicion and draws mobs right away
        assertFalse(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.VEHICLE, "mobsenses:vehicle_engine", 10.0 * 10.0, 26.0, true));
        // Loud vehicle horn skips Stage-1 suspicion pause even at the outer fringe
        assertFalse(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.VEHICLE, "mobsenses:vehicle_horn", 34.0 * 34.0, 38.0, true));
        // Vehicle cannon & laser are Kind.GUNSHOT (urgent)
        assertFalse(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.GUNSHOT, "mobsenses:vehicle_cannon", 50.0 * 50.0, 56.0, true));
        assertFalse(TacticalTargets.shouldPauseSuspiciously(
                NoiseModel.Kind.GUNSHOT, "mobsenses:vehicle_laser", 28.0 * 28.0, 32.0, true));
    }
}
