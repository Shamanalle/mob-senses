package com.kasper.mobsenses;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AdminCommandsTest {

    @TempDir
    Path dir;

    private static AdminCommands.Context as(String language, String world) {
        return new AdminCommands.Context() {
            @Override
            public String language() {
                return language;
            }

            @Override
            public String world() {
                return world;
            }

            @Override
            public List<String> worlds() {
                return List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
            }
        };
    }

    private static final AdminCommands.Context CONSOLE = as("", null);

    @BeforeEach
    void start() {
        MobSenses.start(dir, new MobSenses.Platform("Test", "1.21.1"), false);
    }

    @Test
    void statusNamesVersionPlatformAndPreset() {
        String r = AdminCommands.execute("", CONSOLE).toString();
        assertTrue(r.contains("Mob Senses " + BuildInfo.version() + " on Test 1.21.1"), r);
        assertTrue(r.contains("Preset: Default (default)"), r);
        assertTrue(r.contains("Simple Voice Chat is not installed"), r);
        assertFalse(r.contains("command.mobsenses."), r);
    }

    @Test
    void presetIsSavedAndBadOnesRefused() {
        Reply done = AdminCommands.execute("preset hardcore", CONSOLE);
        assertFalse(done.refused());
        assertEquals(Preset.HARDCORE, MobSenses.settings().preset());
        Reply bad = AdminCommands.execute("preset loud", CONSOLE);
        assertTrue(bad.refused());
        assertTrue(bad.toString().contains("off, subtle, default, hardcore"), bad.toString());
        assertEquals(Preset.HARDCORE, MobSenses.settings().preset());
    }

    @Test
    void repliesInThePlayersLanguage() {
        String r = AdminCommands.execute("preset subtle", as("ru_ru", "minecraft:overworld")).toString();
        assertTrue(r.contains("Теперь пресет — Мягкий (subtle)."), r);
    }

    @Test
    void multipliersAcceptCommasAndRefuseOutOfRange() {
        assertFalse(AdminCommands.execute("hearing 1,5", CONSOLE).refused());
        assertEquals(1.5, MobSenses.settings().hearing(), 1e-9);
        assertTrue(AdminCommands.execute("sight 4", CONSOLE).refused());
        assertTrue(AdminCommands.execute("sight x", CONSOLE).refused());
        assertEquals(1.0, MobSenses.settings().sight(), 1e-9);
    }

    @Test
    void worldPresetsHereAndInherit() {
        assertFalse(AdminCommands.execute("world here off", as("en_us", "minecraft:the_nether")).refused());
        assertEquals(Preset.OFF, MobSenses.settings().presetOf("minecraft:the_nether"));
        assertTrue(AdminCommands.execute("world minecraft:moon off", CONSOLE).refused());
        assertFalse(AdminCommands.execute("world minecraft:the_nether inherit", CONSOLE).refused());
        assertEquals(Preset.DEFAULT, MobSenses.settings().presetOf("minecraft:the_nether"));
    }

    @Test
    void typoGetsASuggestion() {
        Reply r = AdminCommands.execute("prest", CONSOLE);
        assertTrue(r.refused());
        assertTrue(r.toString().contains("Did you mean /mobsenses preset?"), r.toString());
    }

    @Test
    void helpListsEverySubcommandWithoutBareKeys() {
        String r = AdminCommands.execute("help", as("de_de", null)).toString();
        for (String sub : new String[]{"status", "preset", "hearing", "sight", "voice", "world", "set", "get", "reset", "hud", "debug", "reload", "help"}) {
            assertTrue(r.contains("/mobsenses " + sub), sub + " in " + r);
        }
        assertFalse(r.contains("command.mobsenses."), r);
    }

    @Test
    void gameEventsAreCountedUnlessTheWorldIsOff() {
        long before = MobSenses.noise().total();
        MobSenses.gameEvent("minecraft:step", "minecraft:overworld", 0, 64, 0);
        assertEquals(before + 1, MobSenses.noise().total());
        MobSenses.settings().setWorldPreset("minecraft:the_end", Preset.OFF);
        MobSenses.gameEvent("minecraft:step", "minecraft:the_end", 0, 64, 0);
        assertEquals(before + 1, MobSenses.noise().total());
    }

    @Test
    void suggestions() {
        assertEquals(List.of("preset"), AdminCommands.suggestions("pre", CONSOLE));
        assertEquals(List.of("hardcore"), AdminCommands.suggestions("preset h", CONSOLE));
        assertEquals(List.of("on", "off"), AdminCommands.suggestions("voice ", CONSOLE));
        assertTrue(AdminCommands.suggestions("world ", as("en_us", "minecraft:overworld")).contains("here"));
        assertTrue(AdminCommands.suggestions("world here ", CONSOLE).contains("inherit"));
        assertEquals(List.of("on", "off"), AdminCommands.suggestions("debug ", CONSOLE));
        assertFalse(MobSenses.debug());
        assertFalse(AdminCommands.execute("debug", CONSOLE).refused());
        assertTrue(MobSenses.debug());
        assertFalse(AdminCommands.execute("debug off", CONSOLE).refused());
        assertFalse(MobSenses.debug());

        assertFalse(AdminCommands.execute("set gunshot_silenced_range 10", CONSOLE).refused());
        assertEquals(10.0, MobSenses.settings().gunshotSilencedRange(), 1e-6);
        assertTrue(AdminCommands.execute("set gunshot_silenced_range", CONSOLE).toString().contains("10"));
        assertTrue(AdminCommands.suggestions("set gun", CONSOLE).contains("gunshot_range"));
        assertFalse(AdminCommands.execute("reset gunshot_silenced_range", CONSOLE).refused());
        assertEquals(16.0, MobSenses.settings().gunshotSilencedRange(), 1e-6);
        assertTrue(AdminCommands.execute("get guns", CONSOLE).toString().contains("gunshot_range"));
        assertFalse(AdminCommands.execute("hud hotbar", CONSOLE).refused());
        assertEquals(ClientSettings.Anchor.HOTBAR, MobSenses.clientSettings().position());
        assertFalse(AdminCommands.execute("hud opacity 75", CONSOLE).refused());
        assertEquals(75, MobSenses.clientSettings().opacity());
        assertFalse(AdminCommands.execute("hud offset 14 22", CONSOLE).refused());
        assertEquals(14, MobSenses.clientSettings().x());
        assertEquals(22, MobSenses.clientSettings().y());
        assertFalse(AdminCommands.execute("hud bar scent off", CONSOLE).refused());
        assertFalse(MobSenses.clientSettings().showScent());
        assertFalse(AdminCommands.execute("hud reset", CONSOLE).refused());
        assertEquals(ClientSettings.Anchor.TOP_LEFT, MobSenses.clientSettings().position());
        assertEquals(100, MobSenses.clientSettings().opacity());
        assertTrue(MobSenses.clientSettings().showScent());
    }

    @Test
    void clientHudCommandDedicatedRefusalAndLanHudIsolation() {
        assertFalse(AdminCommands.executeHud("minimal", "en_us").refused());
        assertEquals(ClientSettings.Style.MINIMAL, MobSenses.clientSettings().style());
        assertFalse(AdminCommands.executeHud("tactical", "ru_ru").refused());
        assertEquals(ClientSettings.Style.TACTICAL, MobSenses.clientSettings().style());
        assertFalse(AdminCommands.executeHud("range off", "en_us").refused());
        assertFalse(MobSenses.clientSettings().showRange());
        assertTrue(AdminCommands.hudSuggestions("mi").contains("minimal"));
        assertTrue(AdminCommands.hudSuggestions("bar ").contains("range"));
        assertFalse(AdminCommands.executeHud("reset", "en_us").refused());
        assertTrue(MobSenses.clientSettings().showRange());

        AdminCommands.Context dedicated = new AdminCommands.Context() {
            @Override
            public String language() {
                return "en_us";
            }

            @Override
            public String world() {
                return "minecraft:overworld";
            }

            @Override
            public List<String> worlds() {
                return List.of("minecraft:overworld");
            }

            @Override
            public boolean isDedicatedServer() {
                return true;
            }
        };
        Reply refused = AdminCommands.execute("hud minimal", dedicated);
        assertTrue(refused.refused());
        assertTrue(refused.toString().contains("/mshud"), refused.toString());

        java.util.UUID host = java.util.UUID.randomUUID();
        java.util.UUID guest = java.util.UUID.randomUUID();
        MobSenses.hud().reset();
        MobSenses.setLocalPlayerId(host);
        try {
            MobSenses.gameEvent("minecraft:explode", "minecraft:overworld", 0, 64, 0,
                    NoiseModel.Posture.WALKING, null, null, true, 1.0, guest);
            assertEquals(0, MobSenses.hud().noisePercent(), "LAN guest noise must not spike host HUD");

            MobSenses.gameEvent("minecraft:explode", "minecraft:overworld", 0, 64, 0,
                    NoiseModel.Posture.WALKING, null, null, true, 1.0, host);
            assertTrue(MobSenses.hud().noisePercent() >= 80, "Local host noise must update host HUD");
        } finally {
            MobSenses.setLocalPlayerId(null);
            MobSenses.hud().reset();
        }
    }

    @Test
    void allowClientHudFairPlayLockAndClickableReplyChips() {
        assertTrue(MobSenses.settings().allowClientHud());
        Reply statusDefault = AdminCommands.execute("status", CONSOLE);
        assertFalse(statusDefault.toString().contains("locked by server"));
        assertTrue(statusDefault.lines().stream().anyMatch(Reply.Line::hasSpans), "status should carry clickable chips");
        for (Reply.Line line : statusDefault.lines()) {
            assertFalse(line.text().contains("["), "Plain console text must stay free of [chip] brackets: " + line.text());
        }

        assertFalse(AdminCommands.execute("set allow_client_hud false", CONSOLE).refused());
        assertFalse(MobSenses.settings().allowClientHud());
        String lockedStatus = AdminCommands.execute("status", CONSOLE).toString();
        assertTrue(lockedStatus.contains("Client Stealth HUD: locked by server"), lockedStatus);

        Reply presetReply = AdminCommands.execute("preset hardcore", CONSOLE);
        assertEquals("Preset is now Hardcore (hardcore).", presetReply.lines().get(0).text());
        assertTrue(presetReply.lines().get(0).hasSpans());
    }

    @Test
    void suggestAndSetV161TacticalOptions() {
        List<String> keys = AdminCommands.suggestions("set ", CONSOLE);
        assertTrue(keys.contains("scent_wall_muffling"));
        assertTrue(keys.contains("ambush_reaction_enabled"));
        assertTrue(keys.contains("ambush_flee_health_threshold"));
        assertTrue(keys.contains("ignore_bosses"));

        assertEquals(List.of("true", "false"), AdminCommands.suggestions("set ignore_bosses ", CONSOLE));
        assertEquals(List.of("true", "false"), AdminCommands.suggestions("set ambush_reaction_enabled ", CONSOLE));
        assertTrue(AdminCommands.suggestions("set scent_wall_muffling ", CONSOLE).containsAll(List.of("0", "1", "3")));
        assertTrue(AdminCommands.suggestions("set ambush_flee_health_threshold ", CONSOLE)
                .containsAll(List.of("0", "35", "75")));

        assertFalse(AdminCommands.execute("set scent_wall_muffling 2.25", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set ambush_reaction_enabled false", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set ambush_flee_health_threshold 0", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set ignore_bosses false", CONSOLE).refused());

        assertEquals(2.25, MobSenses.settings().scentWallMuffling(), 1e-6);
        assertFalse(MobSenses.settings().ambushReactionEnabled());
        assertEquals(0.0, MobSenses.settings().ambushFleeHealthThreshold(), 1e-6);
        assertFalse(MobSenses.settings().ignoreBosses());

        String aiCategory = AdminCommands.execute("get ai", CONSOLE).toString();
        assertTrue(aiCategory.contains("ignore_bosses"), aiCategory);
        assertTrue(aiCategory.contains("ambush_reaction_enabled"), aiCategory);
        assertTrue(aiCategory.contains("ambush_flee_health_threshold"), aiCategory);
        assertTrue(AdminCommands.suggestions("get a", CONSOLE).containsAll(List.of("ai", "ambush", "all")));

        assertFalse(AdminCommands.execute("reset ignore_bosses", CONSOLE).refused());
        assertTrue(MobSenses.settings().ignoreBosses());
    }

    @Test
    void suggestGetAndSetV170FovOptions() {
        List<String> keys = AdminCommands.suggestions("set ", CONSOLE);
        assertTrue(keys.contains("sight_fov_enabled"));
        assertTrue(keys.contains("sight_fov_degrees"));
        assertTrue(keys.contains("sight_back_sense_range"));

        assertEquals(List.of("true", "false"), AdminCommands.suggestions("set sight_fov_enabled ", CONSOLE));
        assertTrue(AdminCommands.suggestions("set sight_fov_degrees ", CONSOLE).containsAll(List.of("90", "150", "360")));
        assertTrue(AdminCommands.suggestions("set sight_back_sense_range ", CONSOLE).containsAll(List.of("0", "2", "4")));
        assertTrue(AdminCommands.suggestions("get f", CONSOLE).contains("fov"));

        assertFalse(AdminCommands.execute("set sight_fov_enabled true", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set sight_fov_degrees 120", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set sight_back_sense_range 1.5", CONSOLE).refused());

        assertTrue(MobSenses.settings().sightFovEnabled());
        assertEquals(120.0, MobSenses.settings().sightFovDegrees(), 1e-6);
        assertEquals(1.5, MobSenses.settings().sightBackSenseRange(), 1e-6);

        String fovCat = AdminCommands.execute("get fov", CONSOLE).toString();
        assertTrue(fovCat.contains("sight_fov_enabled"), fovCat);
        assertTrue(fovCat.contains("sight_fov_degrees"), fovCat);
        assertTrue(fovCat.contains("sight_back_sense_range"), fovCat);

        assertFalse(AdminCommands.execute("reset sight_fov_enabled", CONSOLE).refused());
        assertFalse(MobSenses.settings().sightFovEnabled());
    }

    @Test
    void suggestGetSetV180FlashlightAndVehicleOptionsAndVehicleGameEvents() {
        List<String> keys = AdminCommands.suggestions("set ", CONSOLE);
        assertTrue(keys.contains("flashlight_beam_enabled"));
        assertTrue(keys.contains("flashlight_beam_range"));
        assertTrue(keys.contains("flashlight_beam_angle"));
        assertTrue(keys.contains("vehicle_engine_range"));

        assertEquals(List.of("true", "false"), AdminCommands.suggestions("set flashlight_beam_enabled ", CONSOLE));
        assertTrue(AdminCommands.suggestions("set flashlight_beam_range ", CONSOLE).containsAll(List.of("0", "24", "48")));
        assertTrue(AdminCommands.suggestions("set flashlight_beam_angle ", CONSOLE).containsAll(List.of("10", "25", "60")));
        assertTrue(AdminCommands.suggestions("set vehicle_engine_range ", CONSOLE).containsAll(List.of("0", "24", "48")));
        assertTrue(AdminCommands.suggestions("get fl", CONSOLE).contains("flashlight"));
        assertTrue(AdminCommands.suggestions("get v", CONSOLE).contains("vehicles"));

        assertFalse(AdminCommands.execute("set flashlight_beam_enabled false", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set flashlight_beam_range 32", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set flashlight_beam_angle 18", CONSOLE).refused());
        assertFalse(AdminCommands.execute("set vehicle_engine_range 30", CONSOLE).refused());

        assertFalse(MobSenses.settings().flashlightBeamEnabled());
        assertEquals(32.0, MobSenses.settings().flashlightBeamRange(), 1e-6);
        assertEquals(18.0, MobSenses.settings().flashlightBeamAngle(), 1e-6);
        assertEquals(30.0, MobSenses.settings().vehicleEngineRange(), 1e-6);

        String flCat = AdminCommands.execute("get flashlight", CONSOLE).toString();
        assertTrue(flCat.contains("flashlight_beam_enabled"), flCat);
        assertTrue(flCat.contains("flashlight_beam_range"), flCat);
        assertTrue(flCat.contains("flashlight_beam_angle"), flCat);

        String vehCat = AdminCommands.execute("get vehicles", CONSOLE).toString();
        assertTrue(vehCat.contains("vehicle_engine_range"), vehCat);

        assertFalse(AdminCommands.execute("reset vehicle_engine_range", CONSOLE).refused());
        assertEquals(24.0, MobSenses.settings().vehicleEngineRange(), 1e-6);

        // Verify MobSenses.gameEvent handles Kind.VEHICLE + envMult + HUD reporting + 0 disable
        java.util.UUID driver = java.util.UUID.randomUUID();
        MobSenses.coalescer().clear();
        MobSenses.hud().reset();
        MobSenses.setLocalPlayerId(driver);
        try {
            double tankMult = NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ARMORED, 1.0);
            MobSenses.gameEvent("mobsenses:vehicle_engine", "minecraft:overworld", 8.0, 64.0, 8.0,
                    NoiseModel.Posture.WALKING, null, "superbwarfare:m_1a_2", true, tankMult, driver);
            List<NoiseCoalescer.CoalescedNoise> drained = MobSenses.coalescer().drainWorld("minecraft:overworld");
            assertEquals(1, drained.size());
            assertEquals(NoiseModel.Kind.VEHICLE, drained.get(0).kind());
            assertEquals(24.0 * 1.58, drained.get(0).range(), 1e-6);
            assertTrue(MobSenses.hud().audibleRangeBlocks() >= 37,
                    "Stealth HUD must reflect tank engine range: " + MobSenses.hud().audibleRangeBlocks());

            // Non-finite envMultiplier safely produces no event
            MobSenses.gameEvent("mobsenses:vehicle_engine", "minecraft:overworld", 8.0, 64.0, 8.0,
                    NoiseModel.Posture.WALKING, null, "superbwarfare:m_1a_2", true, Double.NaN, driver);
            assertTrue(MobSenses.coalescer().drainWorld("minecraft:overworld").isEmpty());

            // vehicle_engine_range=0 suppresses vehicle engine events
            assertFalse(AdminCommands.execute("set vehicle_engine_range 0", CONSOLE).refused());
            MobSenses.gameEvent("mobsenses:vehicle_engine", "minecraft:overworld", 8.0, 64.0, 8.0,
                    NoiseModel.Posture.WALKING, null, "superbwarfare:m_1a_2", true, tankMult, driver);
            assertTrue(MobSenses.coalescer().drainWorld("minecraft:overworld").isEmpty());
        } finally {
            MobSenses.setLocalPlayerId(null);
            MobSenses.hud().reset();
            MobSenses.coalescer().clear();
        }
    }

    @Test
    void blacklistIncrementalCommandsAndSuggestionsWork() {
        assertFalse(AdminCommands.execute("set blacklist +guardvillagers:guard", CONSOLE).refused());
        assertTrue(MobSenses.settings().isIgnoredMob("guardvillagers:guard"));

        assertFalse(AdminCommands.execute("set ignored_mobs +recruits:*", CONSOLE).refused());
        assertTrue(MobSenses.settings().isIgnoredMob("guardvillagers:guard"));
        assertTrue(MobSenses.settings().isIgnoredMob("recruits:recruit"));

        List<String> suggest = AdminCommands.suggestions("set ignored_mobs ", CONSOLE);
        assertTrue(suggest.contains("clear"));
        assertTrue(suggest.contains("-guardvillagers:guard"));
        assertTrue(suggest.contains("-recruits:*"));

        assertFalse(AdminCommands.execute("set ignored_mobs -guardvillagers:guard", CONSOLE).refused());
        assertFalse(MobSenses.settings().isIgnoredMob("guardvillagers:guard"));
        assertTrue(MobSenses.settings().isIgnoredMob("recruits:recruit"));
    }
}
