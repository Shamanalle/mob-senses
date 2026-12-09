package com.kasper.mobsenses;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SightModelTest {

    @Test
    void heldLightExtendsSightAndDarknessPlusSneakingHidesPlayer() {
        int torchLight = SightModel.heldItemLight("minecraft:torch");
        int lanternLight = SightModel.heldItemLight("minecraft:lantern");
        int swordLight = SightModel.heldItemLight("minecraft:iron_sword");

        assertEquals(14, torchLight);
        assertEquals(15, lanternLight);
        assertEquals(0, swordLight);

        double darkSneak = SightModel.effectiveSightRange(
                SightModel.DEFAULT_SIGHT_RANGE, 0, 0, 0, true, false, Preset.DEFAULT);
        double darkStand = SightModel.effectiveSightRange(
                SightModel.DEFAULT_SIGHT_RANGE, 0, 0, 0, false, false, Preset.DEFAULT);
        double darkWithTorch = SightModel.effectiveSightRange(
                SightModel.DEFAULT_SIGHT_RANGE, 0, 0, torchLight, false, false, Preset.DEFAULT);
        double daylightStand = SightModel.effectiveSightRange(
                SightModel.DEFAULT_SIGHT_RANGE, 0, 15, 0, false, false, Preset.DEFAULT);

        assertTrue(darkSneak < darkStand, "Sneaking in darkness must reduce detection range further");
        assertTrue(darkStand < daylightStand, "Darkness must reduce detection range compared to daylight");
        assertTrue(darkWithTorch > daylightStand, "Holding a torch in darkness lights the player up like a beacon");

        int darkPct = SightModel.lightExposurePercent(0, 0, 0, true);
        int torchPct = SightModel.lightExposurePercent(0, 0, torchLight, false);
        assertTrue(torchPct > darkPct + 50);
    }

    @Test
    void presetSightMultiplierAndInvisibilityAndDarknessToggleBehaveAccurately(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        MobSenses.start(dir, new MobSenses.Platform("Test", "1.21.1"), false);
        int lanternLight = SightModel.heldItemLight("minecraft:lantern");

        double subtleTorch = SightModel.effectiveSightRange(16.0, 0, 15, lanternLight, false, false, Preset.SUBTLE);
        double defaultTorch = SightModel.effectiveSightRange(16.0, 0, 15, lanternLight, false, false, Preset.DEFAULT);
        double hardcoreTorch = SightModel.effectiveSightRange(16.0, 0, 15, lanternLight, false, false, Preset.HARDCORE);
        assertTrue(subtleTorch < defaultTorch, "Subtle preset must soften torch sight amplification");
        assertTrue(hardcoreTorch > defaultTorch, "Hardcore preset must sharpen torch sight amplification");

        double subtleDark = SightModel.effectiveSightRange(16.0, 0, 0, 0, false, false, Preset.SUBTLE);
        double hardcoreDark = SightModel.effectiveSightRange(16.0, 0, 0, 0, false, false, Preset.HARDCORE);
        assertTrue(subtleDark > hardcoreDark, "Preset sight multiplier scales deviation around baseline 1.0");

        int visibleDayPct = SightModel.lightExposurePercent(0, 15, 0, false, false);
        int invisibleDayPct = SightModel.lightExposurePercent(0, 15, 0, false, true);
        int invisibleWithTorchPct = SightModel.lightExposurePercent(0, 0, lanternLight, false, true);
        assertTrue(invisibleDayPct < visibleDayPct - 40, "Invisibility without held light must drop HUD exposure");
        assertTrue(invisibleWithTorchPct > 65, "Holding a lantern while invisible still exposes the player");

        MobSenses.settings().setOption("darkness_stealth_enabled", "false");
        try {
            double pitchDarkNoStealth = SightModel.effectiveSightRange(16.0, 0, 0, 0, true, false, Preset.DEFAULT);
            assertEquals(16.0, pitchDarkNoStealth, 1e-6,
                    "Disabling darkness_stealth_enabled must keep sight at full baseline in darkness");
        } finally {
            MobSenses.settings().setOption("darkness_stealth_enabled", "true");
        }
    }

    @Test
    void highHeldLightAndSprintingScaleAboveLegacyCeiling() {
        assertTrue(SightModel.MAX_VISIBILITY_FACTOR >= 3.75,
                "MAX_VISIBILITY_FACTOR must allow held light + sprint scaling up to 3.75x");
        ServerSettings s = MobSenses.settings();
        String prevHeldBonus = s.getOption("held_light_bonus");
        String prevSprintMult = s.getOption("sprint_sight_multiplier");
        try {
            assertTrue(s.setOption("held_light_bonus", "2.0"));
            assertTrue(s.setOption("sprint_sight_multiplier", "1.5"));

            int lanternLight = SightModel.heldItemLight("minecraft:lantern");
            double walkFactor = SightModel.visibilityFactor(0, 15, lanternLight, false, false, s);
            double sprintFactor = SightModel.visibilityFactor(0, 15, lanternLight, false, true, s);

            assertTrue(walkFactor > 1.85,
                    "Daylight + lantern + held_light_bonus=2.0 must exceed legacy 1.85x cap, was " + walkFactor);
            assertTrue(sprintFactor > walkFactor && sprintFactor <= SightModel.MAX_VISIBILITY_FACTOR,
                    "Sprinting must amplify visibility above walking without exceeding MAX_VISIBILITY_FACTOR, was "
                            + sprintFactor);

            double sprintRange = SightModel.effectiveSightRange(16.0, 0, 15, lanternLight, false, true, Preset.DEFAULT);
            assertTrue(sprintRange > 16.0 * 1.85,
                    "Sprinting with lantern must extend effective sight beyond 1.85x base range, was " + sprintRange);
        } finally {
            if (prevHeldBonus != null) {
                s.setOption("held_light_bonus", prevHeldBonus);
            }
            if (prevSprintMult != null) {
                s.setOption("sprint_sight_multiplier", prevSprintMult);
            }
        }
    }

    @Test
    void directionalMobFovConeAndCloseBackSenseBehaveAccurately() {
        // When FOV is disabled, mobs see 360 degrees even directly behind their back at distance
        assertTrue(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, -8, false, 150.0, 2.0));

        // Mob facing South (yaw=0 -> +Z) with 150 deg cone (half-angle = 75 deg) and 2m back sixth-sense
        assertTrue(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, 10, true, 150.0, 2.0), "Directly ahead (+Z)");
        assertTrue(SightModel.isWithinFov(0, 65, 0, 0.0f, -8, 65, 3, true, 150.0, 2.0), "Inside left front (~69 deg)");
        assertFalse(SightModel.isWithinFov(0, 65, 0, 0.0f, 8, 65, 1, true, 150.0, 2.0), "Outside right (~83 deg)");
        assertFalse(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, -6, true, 150.0, 2.0), "Behind at 6m");

        // All other cardinal head rotations: West (90 -> -X), East (-90 -> +X), North (180/-180 -> -Z)
        assertTrue(SightModel.isWithinFov(0, 65, 0, 90.0f, -6, 65, 0, true, 120.0, 2.0), "Facing West sees -X");
        assertFalse(SightModel.isWithinFov(0, 65, 0, 90.0f, 6, 65, 0, true, 120.0, 2.0), "Facing West blind to +X");
        assertTrue(SightModel.isWithinFov(0, 65, 0, -90.0f, 6, 65, 0, true, 120.0, 2.0), "Facing East sees +X");
        assertTrue(SightModel.isWithinFov(0, 65, 0, 180.0f, 0, 65, -6, true, 120.0, 2.0), "Facing North sees -Z");
        assertTrue(SightModel.isWithinFov(0, 65, 0, -540.0f, 0, 65, -6, true, 120.0, 2.0), "Wrapped yaw normalized");

        // Close rear sixth-sense perimeter vs pure blind spot (0m)
        assertTrue(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, -1.5, true, 150.0, 2.0),
                "Touching within 2m back sense alerts mob");
        assertFalse(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, -1.5, true, 150.0, 0.0),
                "With 0m back sense, directly behind remains blind");

        // 360 deg slider / NaN yaw safety
        assertTrue(SightModel.isWithinFov(0, 65, 0, 0.0f, 0, 65, -10, true, 360.0, 0.0));
        assertTrue(SightModel.isWithinFov(0, 65, 0, Float.NaN, 0, 65, -10, true, 120.0, 0.0));
    }

    @Test
    void flashlightHeadlampModsNbtComponentsAndExclusionsEvaluatedAccurately() {
        // Exclusions MUST run before generic "torch" / "lantern" rules
        String[] excludedNonLights = {
                "flashlightmod:battery",
                "gunflashlight:battery",
                "flashlight:battery",
                "flashlight:flashlight_off",
                "flashlight:night_vision_goggles_helmet",
                "anotherflashlightmodport:flashlight_off",
                "anotherflashlightmodport:shake_light_off",
                "custom:torchlight_off",
                "custom:lantern_off",
                "custom:dead_flashlight",
                "custom:empty_lantern",
                "custom:broken_torch",
                "custom:flashlight_bulb",
                "custom:flashlight_lens",
                "custom:flashlight_casing"
        };
        for (String id : excludedNonLights) {
            assertEquals(0, SightModel.heldItemLight(id), "Excluded item must return 0: " + id);
            assertEquals(0, SightModel.heldItemLight(id, "{IsOn:1b,enabled:1b,active:1b}"),
                    "Excluded item must return 0 even with ON tags: " + id);
        }

        // Flashier Flashlights (keerdm, Forge 1.20.1) — IsOn + BatterySlot / BatteryEnergy
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight", "{}"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:0b,BatterySlot:{id:\"flashlightmod:battery\",Count:1b,tag:{BatteryEnergy:10000}}}"));
        assertEquals(15, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:1b,BatterySlot:{id:\"flashlightmod:battery\",Count:1b,tag:{BatteryEnergy:8500}}}"));
        // CRITICAL: missing BatteryEnergy on a fresh battery means FULL energy (10000 FE), NOT 0!
        assertEquals(15, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:1b,BatterySlot:{id:\"flashlightmod:battery\",Count:1b}}"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:1b,BatterySlot:{id:\"flashlightmod:battery\",Count:1b,tag:{BatteryEnergy:0}}}"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:1b,BatterySlot:{}}"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight",
                "{IsOn:1b,BatterySlot:{id:\"minecraft:air\",Count:0b}}"));
        assertEquals(15, SightModel.heldItemLight("flashlightmod:flashlight", "{IsOn:1b}"));

        // Immersive Flashlights (Shen79, NeoForge 1.21.1) — same registry ID, DataComponents.CUSTOM_DATA enabled
        assertEquals(15, SightModel.heldItemLight("flashlightmod:flashlight",
                "{minecraft:custom_data=>CustomData[{enabled:1b}]}"));
        assertEquals(0, SightModel.heldItemLight("flashlightmod:flashlight",
                "{minecraft:custom_data=>CustomData[{enabled:0b}]}"));

        // Powered Flashlight — requires active == true && energy > 0
        assertEquals(15, SightModel.heldItemLight("powered_flashlight:flashlight", "{active:1b,energy:500}"));
        assertEquals(0, SightModel.heldItemLight("powered_flashlight:flashlight", "{active:1b,energy:0}"));
        assertEquals(0, SightModel.heldItemLight("powered_flashlight:flashlight", "{active:0b,energy:500}"));
        assertEquals(0, SightModel.heldItemLight("powered_flashlight:flashlight", "{active:1b}"));
        assertEquals(15, SightModel.heldItemLight("powered_flashlight:flashlight",
                "{powered_flashlight:active=>true,powered_flashlight:energy=>120}"));
        assertEquals(0, SightModel.heldItemLight("powered_flashlight:flashlight",
                "{powered_flashlight:active=>true,powered_flashlight:energy=>0}"));

        // Simple Flashlight (Fabric 1.21.1) — DataComponent flashlights:is_on
        assertEquals(15, SightModel.heldItemLight("flashlights:flashlight", "{flashlights:is_on=>true}"));
        assertEquals(0, SightModel.heldItemLight("flashlights:flashlight", "{flashlights:is_on=>false}"));
        assertEquals(15, SightModel.heldItemLight("flashlights:flashlight", "{\"flashlights:is_on\":true}"));
        assertEquals(15, SightModel.heldItemLight("flashlights:flashlight", "{is_on:1b}"));
        assertEquals(0, SightModel.heldItemLight("flashlights:flashlight", "{}"));

        // Item-swap ON IDs (TCT Flashlight, Another Flashlight Mod)
        assertEquals(15, SightModel.heldItemLight("flashlight:flashlight"));
        assertEquals(15, SightModel.heldItemLight("flashlight:lantern"));
        assertEquals(15, SightModel.heldItemLight("flashlight:headlamp_helmet"));
        assertEquals(15, SightModel.heldItemLight("anotherflashlightmodport:flashlight_on"));
        assertEquals(15, SightModel.heldItemLight("anotherflashlightmodport:shake_light_on"));

        // Conservative generic flashlight/headlamp fallback (never leaks stealth on OFF/fresh items or "torch" substring)
        assertEquals(0, SightModel.heldItemLight("gunflashlight:flashlight", "{gunflashlight_battery:1.0f}"));
        assertEquals(0, SightModel.heldItemLight("custom:torchlight"));
        assertEquals(0, SightModel.heldItemLight("custom:torchlight", "{}"));
        assertEquals(0, SightModel.heldItemLight("custom:tactical_flashlight", "{energy:1000}"));
        assertEquals(0, SightModel.heldItemLight("custom:tactical_flashlight", "{Description:\"Turn on\"}"));
        assertEquals(15, SightModel.heldItemLight("custom:torchlight", "{IsOn:1b}"));
        assertEquals(15, SightModel.heldItemLight("custom:tactical_light", "{lit=>true}"));
        assertEquals(15, SightModel.heldItemLight("custom:miner_headlamp", "{enabled:true,charge:0.8f}"));
        assertEquals(0, SightModel.heldItemLight("custom:miner_headlamp", "{enabled:true,charge:0.0f}"));
        assertEquals(0, SightModel.heldItemLight("custom:tactical_flashlight", "{active:true,energy:0}"));
        assertEquals(0, SightModel.heldItemLight("custom:tactical_flashlight", "{IsOn:0b,powered:1b}"));
        assertEquals(15, SightModel.heldItemLight("custom:tactical_flashlight", "{powered:1b}"));

        // Item classification helpers
        assertTrue(SightModel.isFlashlightItem("flashlightmod:flashlight"));
        assertTrue(SightModel.isFlashlightItem("powered_flashlight:flashlight"));
        assertTrue(SightModel.isFlashlightItem("flashlights:flashlight"));
        assertTrue(SightModel.isFlashlightItem("gunflashlight:flashlight"));
        assertTrue(SightModel.isFlashlightItem("flashlight:flashlight"));
        assertTrue(SightModel.isFlashlightItem("anotherflashlightmodport:shake_light_on"));
        assertTrue(SightModel.isFlashlightItem("custom:torchlight"));
        assertTrue(SightModel.isFlashlightItem("custom:tactical_light"));
        assertFalse(SightModel.isFlashlightItem("flashlightmod:battery"));
        assertFalse(SightModel.isFlashlightItem("flashlight:lantern"));
        assertFalse(SightModel.isFlashlightItem("flashlight:headlamp_helmet"));
        assertFalse(SightModel.isFlashlightItem("flashlight:night_vision_goggles_helmet"));
        assertFalse(SightModel.isFlashlightItem("minecraft:torch"));

        assertTrue(SightModel.isHeadlampItem("flashlight:headlamp_helmet"));
        assertTrue(SightModel.isHeadlampItem("custom:miner_helmet"));
        assertTrue(SightModel.isHeadlampItem("custom:tactical_headlight"));
        assertFalse(SightModel.isHeadlampItem("flashlight:night_vision_goggles_helmet"));
        assertFalse(SightModel.isHeadlampItem("minecraft:iron_helmet"));
        assertFalse(SightModel.isHeadlampItem("flashlightmod:flashlight"));
        assertFalse(SightModel.isHeadlampItem("flashlight:battery"));
    }

    @Test
    void lightBeamConeMathAndAmbientContrastTaperBehaveAccurately() {
        // Beam pointing +Z from (0, 65, 0), range 24m, half-angle 25 deg
        assertTrue(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 0, 65, 10, 24.0, 25.0), "Directly on beam axis");
        assertTrue(SightModel.isInLightBeam(0, 65, 0, 0, 0, 5, 0, 65, 24.0, 24.0, 25.0), "Non-normalized dir & exact range");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 0, 65, 24.1, 24.0, 25.0), "Beyond range");
        assertTrue(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 4.0, 65, 10.0, 24.0, 25.0), "Inside cone (~21.8 deg)");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 6.0, 65, 10.0, 24.0, 25.0), "Outside cone (~31 deg)");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 0, 65, -5.0, 24.0, 25.0), "Behind origin");
        assertTrue(SightModel.isInLightBeam(0, 65, 0, 0, 1, 1, 0, 75, 10, 24.0, 20.0), "3D pitched upward beam");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 1, 1, 0, 65, 10, 24.0, 20.0), "45 deg below pitched beam");
        assertTrue(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 0, 65, 0, 24.0, 25.0), "Target at origin");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 0, 0, 0, 65, 5, 24.0, 25.0), "Zero direction rejected");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, 0, 0, 1, 0, 65, 5, 0.0, 25.0), "Zero range rejected");
        assertFalse(SightModel.isInLightBeam(0, 65, 0, Double.NaN, 0, 1, 0, 65, 5, 24.0, 25.0), "NaN rejected");

        // Contrast factor: 1.0 at <=5, linear 1.0 -> 0.35 across 6..11, 0.0 at >=12
        assertEquals(1.0, SightModel.beamContrastFactor(0), 1e-9);
        assertEquals(1.0, SightModel.beamContrastFactor(5), 1e-9);
        assertEquals(0.35, SightModel.beamContrastFactor(11), 1e-9);
        assertEquals(0.0, SightModel.beamContrastFactor(12), 1e-9);
        assertEquals(0.0, SightModel.beamContrastFactor(15), 1e-9);
        double prev = SightModel.beamContrastFactor(5);
        for (int light = 6; light <= 11; light++) {
            double cur = SightModel.beamContrastFactor(light);
            assertTrue(cur < prev && cur >= 0.35 - 1e-9,
                    "Expected strict monotonic taper at ambient=" + light + ", got " + cur);
            prev = cur;
        }
    }

    @Test
    void heldLightIsNotDimmedByCrouchingOrCrawlingWhileAmbientStealthPreservesMath() {
        ServerSettings cfg = new ServerSettings(null);

        // h = 0 preserves exact standing/sneaking math and adds lower crawling silhouette (0.45x)
        assertEquals(0.35, SightModel.visibilityFactor(0, 0, 0, false, false, false, cfg), 1e-9);
        assertEquals(0.21, SightModel.visibilityFactor(0, 0, 0, true, false, false, cfg), 1e-9);
        assertEquals(0.20, SightModel.visibilityFactor(0, 0, 0, false, true, false, cfg), 1e-9);
        assertEquals(1.00, SightModel.visibilityFactor(0, 15, 0, false, false, false, cfg), 1e-9);
        assertEquals(0.60, SightModel.visibilityFactor(0, 15, 0, true, false, false, cfg), 1e-9);
        assertEquals(0.45, SightModel.visibilityFactor(0, 15, 0, false, true, false, cfg), 1e-9);
        assertEquals(0.45, SightModel.visibilityFactor(0, 15, 0, true, true, false, cfg), 1e-9,
                "Crawling + sneaking must stay at crawling profile");
        assertEquals(1.15, SightModel.visibilityFactor(0, 15, 0, false, false, true, cfg), 1e-9);

        // h = 15 (flashlight / lantern / headlamp): 1.50x, 100%, 24.0m whether standing, crouching, or crawling
        for (int sky : new int[]{0, 15}) {
            assertEquals(1.50, SightModel.visibilityFactor(0, sky, 15, false, false, false, cfg), 1e-9);
            assertEquals(1.50, SightModel.visibilityFactor(0, sky, 15, true, false, false, cfg), 1e-9);
            assertEquals(1.50, SightModel.visibilityFactor(0, sky, 15, false, true, false, cfg), 1e-9);
            assertEquals(100, SightModel.lightExposurePercent(0, sky, 15, false, false, false, false, cfg));
            assertEquals(100, SightModel.lightExposurePercent(0, sky, 15, true, false, false, false, cfg));
            assertEquals(100, SightModel.lightExposurePercent(0, sky, 15, false, true, false, false, cfg));
            assertEquals(24.0, SightModel.effectiveSightRange(16.0, 0, sky, 15, false, false, false, Preset.DEFAULT, cfg), 1e-9);
            assertEquals(24.0, SightModel.effectiveSightRange(16.0, 0, sky, 15, true, false, false, Preset.DEFAULT, cfg), 1e-9);
            assertEquals(24.0, SightModel.effectiveSightRange(16.0, 0, sky, 15, false, true, false, Preset.DEFAULT, cfg), 1e-9);
        }

        // h = 10 (weak flashlight) in darkness stays consistent across standing/crouching/crawling (> 16m)
        double weakStand = SightModel.effectiveSightRange(16.0, 0, 0, 10, false, false, false, Preset.DEFAULT, cfg);
        double weakSneak = SightModel.effectiveSightRange(16.0, 0, 0, 10, true, false, false, Preset.DEFAULT, cfg);
        double weakCrawl = SightModel.effectiveSightRange(16.0, 0, 0, 10, false, true, false, Preset.DEFAULT, cfg);
        assertEquals(weakStand, weakSneak, 1e-9);
        assertEquals(weakStand, weakCrawl, 1e-9);
        assertTrue(weakStand > 17.5 && weakStand < 18.2, "Expected ~17.87m weak flashlight range, got " + weakStand);
        assertEquals(71, SightModel.lightExposurePercent(0, 0, 10, false, false, false, false, cfg));
        assertEquals(71, SightModel.lightExposurePercent(0, 0, 10, true, false, false, false, cfg));
        assertEquals(71, SightModel.lightExposurePercent(0, 0, 10, false, true, false, false, cfg));

        // h = 5 (candle) in daylight: crouching/crawling shrinks ambient silhouette down to candle brightness floor
        double candleDayStand = SightModel.visibilityFactor(0, 15, 5, false, false, false, cfg);
        double candleDaySneak = SightModel.visibilityFactor(0, 15, 5, true, false, false, cfg);
        double candleDayCrawl = SightModel.visibilityFactor(0, 15, 5, false, true, false, cfg);
        double candleDarkFloor = SightModel.visibilityFactor(0, 0, 5, false, false, false, cfg);
        assertTrue(candleDayStand > candleDaySneak && candleDaySneak > candleDayCrawl);
        assertEquals(candleDarkFloor, candleDayCrawl, 1e-9,
                "Crawling in daylight with candle must never dim below candle's own self-light");

        // Custom sneak_sight_multiplier scales crawling proportionally (0.75x) and never exceeds sneaking
        assertTrue(cfg.setOption("sneak_sight_multiplier", "0.80"));
        assertEquals(0.60, SightModel.postureFactor(false, true, false, cfg), 1e-9);
        assertTrue(cfg.setOption("sneak_sight_multiplier", "0.40"));
        assertEquals(0.30, SightModel.postureFactor(false, true, false, cfg), 1e-9);
    }

    @Test
    void lightExposurePercentHandlesPresetOffZeroSightRangeSprintingAndCustomNormalization() {
        ServerSettings cfg = new ServerSettings(null);

        // Sprinting in daylight raises HUD light above standing; crawling drops below sneaking
        int dayCrawl = SightModel.lightExposurePercent(0, 15, 0, false, true, false, false, cfg);
        int daySneak = SightModel.lightExposurePercent(0, 15, 0, true, false, false, false, cfg);
        int dayStand = SightModel.lightExposurePercent(0, 15, 0, false, false, false, false, cfg);
        int daySprint = SightModel.lightExposurePercent(0, 15, 0, false, false, true, false, cfg);
        assertEquals(19, dayCrawl);
        assertEquals(31, daySneak);
        assertEquals(62, dayStand);
        assertEquals(73, daySprint);

        // Preset.OFF and sight_range <= 0 zero out HUD light completely
        cfg.setPreset(Preset.OFF);
        assertEquals(0, SightModel.lightExposurePercent(15, 15, 15, false, false, true, false, cfg));
        cfg.setPreset(Preset.DEFAULT);
        assertTrue(cfg.setOption("sight_range", "0"));
        assertEquals(0, SightModel.lightExposurePercent(15, 15, 15, false, false, true, false, cfg));
        assertTrue(cfg.setOption("sight_range", "16"));

        // Dynamic normalization against custom darkness_min_visibility and held_light_bonus
        assertTrue(cfg.setOption("darkness_min_visibility", "0.30"));
        assertTrue(cfg.setOption("held_light_bonus", "1.0"));
        assertEquals(0, SightModel.lightExposurePercent(0, 0, 0, false, true, false, false, cfg));
        assertEquals(100, SightModel.lightExposurePercent(0, 0, 15, false, true, false, false, cfg));
        assertEquals(41, SightModel.lightExposurePercent(0, 15, 0, false, false, false, false, cfg));

        // Zero-span guard (darkness_min_visibility=1.0, held_light_bonus=0.0) never produces NaN
        assertTrue(cfg.setOption("darkness_min_visibility", "1.0"));
        assertTrue(cfg.setOption("held_light_bonus", "0.0"));
        assertEquals(100, SightModel.lightExposurePercent(0, 15, 0, false, false, false, false, cfg));
        assertEquals(0, SightModel.lightExposurePercent(0, 15, 0, false, false, false, true, cfg));
    }

    @Test
    void torchflowerUnlitItemsAndNonGlowingAmethystDoNotEmitHeldLight() {
        String[] nonGlowingItems = {
                "minecraft:torchflower",
                "minecraft:torchflower_seeds",
                "minecraft:potted_torchflower",
                "mod:unlit_torch",
                "mod:unlit_lantern",
                "mod:unlit_campfire",
                "mod:campfire_unlit",
                "mod:extinguished_torch",
                "mod:extinguished_campfire",
                "minecraft:amethyst_shard",
                "minecraft:amethyst_block",
                "minecraft:budding_amethyst",
                "curios:amethyst_ring",
                "mod:amethyst_charm"
        };
        for (String id : nonGlowingItems) {
            assertEquals(0, SightModel.heldItemLight(id), "False-positive held light must return 0: " + id);
        }

        // True glowing amethyst buds/clusters and real lit items still emit light
        assertEquals(5, SightModel.heldItemLight("minecraft:amethyst_cluster"));
        assertEquals(5, SightModel.heldItemLight("minecraft:large_amethyst_bud"));
        assertEquals(5, SightModel.heldItemLight("minecraft:medium_amethyst_bud"));
        assertEquals(5, SightModel.heldItemLight("minecraft:small_amethyst_bud"));
        assertEquals(15, SightModel.heldItemLight("mod:sunlit_lantern"));
    }
}
