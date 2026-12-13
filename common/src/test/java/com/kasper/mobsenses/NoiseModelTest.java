package com.kasper.mobsenses;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NoiseModelTest {

    @Test
    void classifiesEveryNoiseKindAndIgnoresUnrelatedEvents() {
        assertEquals(NoiseModel.Kind.STEP, NoiseModel.classifyEvent("minecraft:step"));
        assertEquals(NoiseModel.Kind.STEP, NoiseModel.classifyEvent("swim"));
        assertEquals(NoiseModel.Kind.BLOCK_BREAK, NoiseModel.classifyEvent("minecraft:block_destroy"));
        assertEquals(NoiseModel.Kind.BLOCK_PLACE, NoiseModel.classifyEvent("minecraft:block_place"));
        assertEquals(NoiseModel.Kind.DOOR, NoiseModel.classifyEvent("minecraft:block_open"));
        assertEquals(NoiseModel.Kind.DOOR, NoiseModel.classifyEvent("minecraft:block_close"));
        assertEquals(NoiseModel.Kind.CONTAINER, NoiseModel.classifyEvent("minecraft:container_open"));
        assertEquals(NoiseModel.Kind.COMBAT, NoiseModel.classifyEvent("minecraft:entity_damage"));
        assertEquals(NoiseModel.Kind.PROJECTILE, NoiseModel.classifyEvent("minecraft:projectile_land"));
        assertEquals(NoiseModel.Kind.EXPLOSION, NoiseModel.classifyEvent("minecraft:explode"));
        assertEquals(NoiseModel.Kind.BELL, NoiseModel.classifyEvent("minecraft:bell_ring"));
        assertEquals(NoiseModel.Kind.NOTE_BLOCK, NoiseModel.classifyEvent("minecraft:note_block_play"));
        assertEquals(NoiseModel.Kind.EAT, NoiseModel.classifyEvent("minecraft:eat"));
        assertNull(NoiseModel.classifyEvent("minecraft:sculk_sensor_tendrils_clicking"));
        assertNull(NoiseModel.classifyEvent(""));
        assertNull(NoiseModel.classifyEvent(null));
    }

    @Test
    void stepRangeRespectsPostureAndBlockMaterial() {
        double walkStone = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.WALKING, AcousticMaterial.STONE, "minecraft:stone");
        double sprintStone = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.SPRINTING, AcousticMaterial.STONE, "minecraft:stone");
        double sneakStone = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.SNEAKING, AcousticMaterial.STONE, "minecraft:stone");
        double walkWool = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.WALKING, AcousticMaterial.WOOL, "minecraft:white_wool");
        double walkGravel = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.WALKING, AcousticMaterial.EARTH, "minecraft:gravel");
        double sneakWool = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.SNEAKING, AcousticMaterial.WOOL, "minecraft:white_carpet");

        assertTrue(sprintStone > walkStone, "Sprinting must be louder than walking");
        assertTrue(walkStone > sneakStone, "Walking must be louder than sneaking");
        assertTrue(walkGravel > walkStone, "Gravel crunches louder than smooth stone");
        assertTrue(walkWool < walkStone * 0.3, "Wool muffles footsteps dramatically");
        assertTrue(sneakWool < NoiseModel.MIN_AUDIBLE_RANGE, "Sneaking on wool/carpet falls below audible threshold");
    }

    @Test
    void blockBreakingAndPlacingScaleWithMaterialAndPreset() {
        double breakStone = NoiseModel.baseRange(
                "minecraft:block_destroy", NoiseModel.Posture.WALKING, AcousticMaterial.STONE, "minecraft:stone");
        double breakWool = NoiseModel.baseRange(
                "minecraft:block_destroy", NoiseModel.Posture.WALKING, AcousticMaterial.WOOL, "minecraft:white_wool");
        double placeStone = NoiseModel.baseRange(
                "minecraft:block_place", NoiseModel.Posture.WALKING, AcousticMaterial.STONE, "minecraft:stone");

        assertTrue(breakStone > placeStone, "Breaking a block is louder than placing one");
        assertTrue(breakStone > breakWool, "Breaking stone is louder than breaking wool");

        double defaultBreak = NoiseModel.effectiveRange(breakStone, Preset.DEFAULT, 1.0);
        double hardcoreBreak = NoiseModel.effectiveRange(breakStone, Preset.HARDCORE, 1.0);
        assertTrue(hardcoreBreak > defaultBreak);
        assertEquals(0.0, NoiseModel.effectiveRange(breakStone, Preset.OFF, 1.0));
    }

    @Test
    void wallOcclusionAttenuatesAudibleRange() {
        double base = 16.0;
        assertEquals(base, NoiseModel.audibleRange(base, 0.0), 1e-9);
        double oneStoneWall = NoiseModel.audibleRange(base, AcousticMaterial.STONE.wallWeight());
        double twoStoneWalls = NoiseModel.audibleRange(base, 2.0 * AcousticMaterial.STONE.wallWeight());
        assertTrue(oneStoneWall < base && oneStoneWall > twoStoneWalls);
        assertTrue(twoStoneWalls > 0.0);
        assertEquals(0.0, NoiseModel.audibleRange(base, RayBundle.MAX_RAY_THICKNESS));
    }

    @Test
    void firearmAndTaCZGunshotsAreLoudWhileSuppressorsMuffleThem() {
        assertTrue(NoiseModel.isFirearmItem("tacz:modern_kinetic_gun"));
        assertTrue(NoiseModel.isFirearmItem("pointblank:glock17"));
        assertTrue(NoiseModel.isFirearmItem("cgm:assault_rifle"));
        assertTrue(NoiseModel.isFirearmItem("scguns:iron_musket"));
        assertTrue(NoiseModel.isFirearmItem("superbwarfare:m4a1"));
        assertTrue(NoiseModel.isFirearmItem("sbw:rpg_7"));
        assertTrue(NoiseModel.isFirearmItem("jeg:combat_rifle"));
        assertFalse(NoiseModel.isFirearmItem("minecraft:gunpowder"));
        assertFalse(NoiseModel.isFirearmItem("tacz:ammo"));
        assertFalse(NoiseModel.isFirearmItem("tacz:gun_smith_table"));
        assertFalse(NoiseModel.isFirearmItem("superbwarfare:tactical_vest"));
        assertFalse(NoiseModel.isFirearmItem("superbwarfare:combat_helmet"));
        assertFalse(NoiseModel.isFirearmItem("superbwarfare:wrench"));
        assertFalse(NoiseModel.isFirearmItem("superbwarfare:drone"));
        assertFalse(NoiseModel.isFirearmItem("jeg:gunmetal_ingot"));
        assertFalse(NoiseModel.isFirearmItem("jeg:scrap"));
        assertFalse(NoiseModel.isFirearmItem("jeg:rifle_part"));
        assertFalse(NoiseModel.isFirearmItem("minecraft:bow"));

        assertTrue(NoiseModel.isBulletEntity("tacz:bullet"));
        assertTrue(NoiseModel.isBulletEntity("tacz:kinetic_bullet"));
        assertTrue(NoiseModel.isBulletEntity("cgm:projectile"));
        assertTrue(NoiseModel.isBulletEntity("superbwarfare:projectile"));
        assertTrue(NoiseModel.isBulletEntity("sbw:mortar_shell"));
        assertTrue(NoiseModel.isBulletEntity("jeg:projectile"));
        assertFalse(NoiseModel.isBulletEntity("superbwarfare:apc"));
        assertFalse(NoiseModel.isBulletEntity("minecraft:arrow"));
        assertFalse(NoiseModel.isBulletEntity("minecraft:zombie"));

        assertTrue(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{AttachmentMUZZLE:{id:\"tacz:muzzle_silence_phantom_s1\"}}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{AttachmentMUZZLE:{id:\"tacz:muzzle_brake_cthulhu\"}}"));

        assertEquals(NoiseModel.Kind.GUNSHOT, NoiseModel.classifyEvent("mobsenses:gunshot"));
        assertEquals(NoiseModel.Kind.GUNSHOT, NoiseModel.classifyEvent("mobsenses:gunshot_silenced"));
        assertEquals(NoiseModel.Kind.GUNSHOT, NoiseModel.classifyEvent("mobsenses:bullet_impact"));

        double gunshot = NoiseModel.baseRange("mobsenses:gunshot", NoiseModel.Posture.WALKING, null, null);
        double silenced = NoiseModel.baseRange("mobsenses:gunshot_silenced", NoiseModel.Posture.WALKING, null, null);
        double impact = NoiseModel.baseRange("mobsenses:bullet_impact", NoiseModel.Posture.WALKING, null, null);
        double bow = NoiseModel.baseRange("minecraft:projectile_shoot", NoiseModel.Posture.WALKING, null, null);

        assertEquals(44.0, gunshot, 1e-6);
        assertEquals(16.0, silenced, 1e-6);
        assertEquals(20.0, impact, 1e-6);
        assertTrue(gunshot > silenced * 2.5);
        assertTrue(gunshot > bow * 3.0);
    }

    @Test
    void scorchedGuns2AirGunsAndIntegrallySilencedGunsCountAsSilencedAndNonGunsExcluded() {
        // Non-gun scguns items must not trigger firearm tracking
        assertTrue(NoiseModel.isFirearmItem("scguns:scratches"));
        assertTrue(NoiseModel.isFirearmItem("scguns:niami"));
        assertFalse(NoiseModel.isFirearmItem("scguns:iron_bayonet"));
        assertFalse(NoiseModel.isFirearmItem("scguns:speedloader"));
        assertFalse(NoiseModel.isFirearmItem("scguns:respirator"));
        assertFalse(NoiseModel.isFirearmItem("scguns:anthralite_gas_mask"));
        assertFalse(NoiseModel.isFirearmItem("scguns:shotgun_shell"));
        assertFalse(NoiseModel.isFirearmItem("scguns:air_canister"));

        // Scorched Guns 2 air guns (no suppressor slot -> naturally quiet)
        for (String airGun : new String[]{
                "scguns:scratches", "scguns:gale", "scguns:umax_pistol",
                "scguns:venturi", "scguns:niami", "scguns:crusader"}) {
            assertTrue(NoiseModel.isSilencedFirearm(airGun, "{}"), "Expected air gun silenced: " + airGun);
            assertTrue(NoiseModel.isSilencedFirearm(airGun, "{IsSilenced:0b}"), airGun);
        }

        // Integrally silenced Scorched Guns 2 firearms
        for (String quietGun : new String[]{
                "scguns:valora", "scguns:mokova", "scguns:whispers",
                "scguns:sculk_resonator", "scguns:echoes_2", "scguns:forlorn_hope"}) {
            assertTrue(NoiseModel.isSilencedFirearm(quietGun, "{}"), "Expected integrally silenced: " + quietGun);
        }

        // Explicit false NBT/component tags must not match naive "silence" substring
        assertFalse(NoiseModel.isSilencedFirearm("tacz:ak47", "{IsSilenced:0b, silenced:false}"));
        assertTrue(NoiseModel.isSilencedFirearm("tacz:ak47", "{IsSilenced:1b}"));
    }

    @Test
    void crossModNonGunExclusionsQuietWeaponsAndProjectiles() {
        // Non-gun items across TaCZ, Scorched Guns 2, Superb Warfare, PointBlank, and JEG must return false
        String[] nonGuns = {
                "tacz:target", "tacz:statue", "tacz:ammo_box",
                "scguns:anthralite_pickaxe", "scguns:anthralite_sword", "scguns:frag_grenade",
                "scguns:molotov_cocktail", "scguns:choke_bomb", "scguns:basic_turret",
                "scguns:macerator", "scguns:mold", "scguns:air_tank",
                "superbwarfare:crowbar", "superbwarfare:knife", "superbwarfare:claymore",
                "superbwarfare:c4_bomb", "superbwarfare:tm_62", "superbwarfare:hand_grenade",
                "superbwarfare:m67", "superbwarfare:flash_grenade", "superbwarfare:smoke_grenade",
                "superbwarfare:laser_designator", "superbwarfare:artillery_indicator",
                "superbwarfare:binoculars", "superbwarfare:dog_tag", "superbwarfare:perk_ap",
                "superbwarfare:medical_kit", "superbwarfare:charging_station", "superbwarfare:container",
                "pointblank:printer", "pointblank:processor", "pointblank:internals",
                "jeg:holosight", "jeg:red_dot", "jeg:compensator", "jeg:flash_hider",
                "jeg:recycler", "jeg:schematic", "jeg:flare", "jeg:grenade"
        };
        for (String id : nonGuns) {
            assertFalse(NoiseModel.isFirearmItem(id), "Expected non-gun excluded: " + id);
        }

        // Tricky real firearm IDs must STILL count as firearms
        String[] realGuns = {
                "tacz:modern_kinetic_gun",
                "scguns:bomb_lance", "scguns:iron_javelin", "scguns:iron_spear",
                "scguns:shard_culler", "scguns:stiletto", "scguns:jackhammer", "scguns:scrapper",
                "scguns:laser_musket", "cgm:grenade_launcher", "superbwarfare:m79_launcher",
                "superbwarfare:bocek", "superbwarfare:taser", "pointblank:glock17", "ava:m4a1"
        };
        for (String id : realGuns) {
            assertTrue(NoiseModel.isFirearmItem(id), "Expected real firearm recognized: " + id);
        }

        // Integrally silenced weapons across TaCZ GunIds & addons + suppressor model tokens
        assertTrue(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{GunId:\"tacz:vss\"}"));
        assertTrue(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{GunId:\"lradd:as_val\"}"));
        assertTrue(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{GunId:\"tacz:mp5sd\"}"));
        assertTrue(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{GunId:\"emx:honey_badger\"}"));
        assertTrue(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{AttachmentMUZZLE:{id:\"tacz:muzzle_pbs_1\"}}"));
        assertFalse(NoiseModel.isSilencedFirearm("tacz:modern_kinetic_gun", "{GunId:\"tacz:ak47\"}"));

        // Superb Warfare quiet weapons (compound bow + taser) & legacy integer Barrel:2 suppressor
        assertTrue(NoiseModel.isSilencedFirearm("superbwarfare:bocek", "{}"));
        assertTrue(NoiseModel.isSilencedFirearm("superbwarfare:taser", "{}"));
        assertTrue(NoiseModel.isSilencedFirearm("superbwarfare:m4a1", "{Attachment:{Barrel:2,Scope:1}}"));
        assertFalse(NoiseModel.isSilencedFirearm("superbwarfare:m4a1", "{Attachment:{Barrel:1,Scope:1}}"));
        assertFalse(NoiseModel.isSilencedFirearm("superbwarfare:m4a1", "{Attachment:{Barrel:20}}"));

        // Non-firearm projectiles must never be mistaken for gunfire when holding an offhand gun
        assertTrue(NoiseModel.isNonFirearmProjectile("minecraft:snowball"));
        assertTrue(NoiseModel.isNonFirearmProjectile("minecraft:ender_pearl"));
        assertTrue(NoiseModel.isNonFirearmProjectile("minecraft:arrow"));
        assertTrue(NoiseModel.isNonFirearmProjectile("minecraft:trident"));
        assertTrue(NoiseModel.isNonFirearmProjectile("minecraft:fishing_bobber"));
        assertFalse(NoiseModel.isNonFirearmProjectile("tacz:bullet"));
        assertFalse(NoiseModel.isNonFirearmProjectile("scguns:projectile"));
    }

    @Test
    void decoyLandingScalesWithSurfaceAndItemMaterial() {
        assertEquals(NoiseModel.Kind.PROJECTILE, NoiseModel.classifyEvent("mobsenses:decoy_land"));
        double metalOnStone = NoiseModel.baseRange(
                "mobsenses:decoy_land", NoiseModel.Posture.WALKING, AcousticMaterial.STONE, "minecraft:iron_ingot");
        double woolOnWool = NoiseModel.baseRange(
                "mobsenses:decoy_land", NoiseModel.Posture.WALKING, AcousticMaterial.WOOL, "minecraft:white_wool");
        double onAirFallback = NoiseModel.baseRange(
                "mobsenses:decoy_land", NoiseModel.Posture.WALKING, AcousticMaterial.AIR, "minecraft:iron_ingot");

        assertTrue(metalOnStone > woolOnWool * 3.0);
        assertTrue(onAirFallback > 5.0);
    }

    @Test
    void ironsArmsAndArtificeFirearmsSuppressorsProjectilesAndMagazinesSupported() {
        // All 7 firearms (including flintlock, six_shooter, arquebus) must count as guns
        for (String gun : new String[]{
                "irons_artifice:flintlock",
                "irons_artifice:musket",
                "irons_artifice:blunderbuss",
                "irons_artifice:blackpowder_revolver",
                "irons_artifice:six_shooter",
                "irons_artifice:arquebus",
                "irons_artifice:clockwork_rifle"
        }) {
            assertTrue(NoiseModel.isFirearmItem(gun), "Expected firearm recognized: " + gun);
        }

        // Modifiers, hats, ammunition and crafting parts must not count as firearms
        for (String nonGun : new String[]{
                "irons_artifice:suppressor_attachment_modifier",
                "irons_artifice:bayonet_attachment_modifier",
                "irons_artifice:mechanical_repeater_modifier",
                "irons_artifice:gun_oil_modifier",
                "irons_artifice:cowboy_hat",
                "irons_artifice:tricorne",
                "irons_artifice:blackpowder",
                "irons_artifice:bullet",
                "irons_artifice:bullet_box",
                "irons_artifice:simple_mechanical_components",
                "irons_artifice:mechanical_components",
                "irons_artifice:clockwork_components",
                "irons_artifice:illificer_spawn_egg",
                "minecraft:repeater",
                "minecraft:comparator"
        }) {
            assertFalse(NoiseModel.isFirearmItem(nonGun), "Expected non-gun excluded: " + nonGun);
        }

        // Bullet entities vs non-bullet entities
        assertTrue(NoiseModel.isBulletEntity("irons_artifice:bullet"));
        assertFalse(NoiseModel.isBulletEntity("irons_artifice:illificer"));
        assertFalse(NoiseModel.isBulletEntity("irons_artifice:soul"));

        // Suppressor detection across 1.20.1 NBT and 1.21.1+ DataComponents
        assertTrue(NoiseModel.isSilencedFirearm(
                "irons_artifice:flintlock",
                "{irons_artifice:attachment=>AttachmentMap[attachments={muzzle=irons_artifice:suppressor}]}"));
        assertTrue(NoiseModel.isSilencedFirearm(
                "irons_artifice:musket",
                "{Items:[{id:\"irons_artifice:suppressor_attachment_modifier\"}]}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "irons_artifice:six_shooter",
                "{irons_artifice:attachment=>AttachmentMap[attachments={underbarrel=irons_artifice:bayonet}]}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "irons_artifice:arquebus",
                "{Items:[{id:\"irons_artifice:scope_attachment_modifier\"}]}"));

        // Magazine ammo parsing across modern records, 1.20.1 NBT, and legacy gun mods
        assertEquals(5, NoiseModel.extractFirearmAmmo("{irons_artifice:magazine=>MagazineContents[count=5]}"));
        assertEquals(0, NoiseModel.extractFirearmAmmo("{irons_artifice:magazine=>MagazineContents[count=0]}"));
        assertEquals(6, NoiseModel.extractFirearmAmmo("{\"irons_artifice:magazine\":6}"));
        assertEquals(0, NoiseModel.extractFirearmAmmo("{irons_artifice:magazine:0}"));
        assertEquals(29, NoiseModel.extractFirearmAmmo("{GunId:\"tacz:ak47\",GunCurrentAmmoCount:29}"));
        assertEquals(11, NoiseModel.extractFirearmAmmo("{AmmoCount:11}"));
    }

    @Test
    void vehicleEventsTiersThrottleScalingAndPerWeaponOverridesWork() {
        assertEquals(24.0, NoiseModel.Kind.VEHICLE.defaultRange(), 1e-9);
        assertFalse(NoiseModel.Kind.VEHICLE.requiresPlayerSource());

        assertEquals(NoiseModel.Kind.VEHICLE, NoiseModel.classifyEvent("mobsenses:vehicle_engine"));
        assertEquals(NoiseModel.Kind.VEHICLE, NoiseModel.classifyEvent("mobsenses:vehicle_horn"));
        assertEquals(NoiseModel.Kind.GUNSHOT, NoiseModel.classifyEvent("mobsenses:vehicle_cannon"));
        assertEquals(NoiseModel.Kind.GUNSHOT, NoiseModel.classifyEvent("mobsenses:vehicle_laser"));

        ServerSettings settings = new ServerSettings(null);
        assertEquals(24.0, NoiseModel.baseRange("mobsenses:vehicle_engine", NoiseModel.Posture.WALKING, null, null, settings), 1e-6);
        assertEquals(38.0, NoiseModel.baseRange("mobsenses:vehicle_horn", NoiseModel.Posture.WALKING, null, null, settings), 1e-6);
        assertEquals(56.0, NoiseModel.baseRange("mobsenses:vehicle_cannon", NoiseModel.Posture.WALKING, null, "superbwarfare:m_1a_2", settings), 1e-6);
        assertEquals(32.0, NoiseModel.baseRange("mobsenses:vehicle_laser", NoiseModel.Posture.WALKING, null, "superbwarfare:prism_tank", settings), 1e-6);

        // Scaling with gunshot_range and preserving per-weapon gun.<id>.range overrides via blockId
        settings.setGunshotRange(88.0);
        assertEquals(112.0, NoiseModel.baseRange("mobsenses:vehicle_cannon", NoiseModel.Posture.WALKING, null, "superbwarfare:t_90a", settings), 1e-6);
        assertEquals(64.0, NoiseModel.baseRange("mobsenses:vehicle_laser", NoiseModel.Posture.WALKING, null, "superbwarfare:prism_tank", settings), 1e-6);

        settings.setGunRange("superbwarfare:t_90a", 75.0);
        settings.setGunRange("superbwarfare:prism_tank", 40.0);
        assertEquals(75.0, NoiseModel.baseRange("mobsenses:vehicle_cannon", NoiseModel.Posture.WALKING, null, "superbwarfare:t_90a Main", settings), 1e-6);
        assertEquals(40.0, NoiseModel.baseRange("mobsenses:vehicle_laser", NoiseModel.Posture.WALKING, null, "superbwarfare:prism_tank Laser", settings), 1e-6);

        // vehicle_engine_range=0 disables vehicle engine & horn
        settings.setVehicleEngineRange(0.0);
        assertEquals(0.0, NoiseModel.baseRange("mobsenses:vehicle_engine", NoiseModel.Posture.WALKING, null, null, settings), 1e-6);
        assertEquals(0.0, NoiseModel.baseRange("mobsenses:vehicle_horn", NoiseModel.Posture.WALKING, null, null, settings), 1e-6);
        assertEquals(0.0, NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.AIRCRAFT, 1.0, settings), 1e-6);

        settings.setVehicleEngineRange(24.0);
        // VehicleTier classification across all SBW categories + tricky exceptions
        for (String id : new String[]{
                "superbwarfare:turret_wreck", "superbwarfare:vehicle_assembling_table", "superbwarfare:air_sheep",
                "superbwarfare:mortar", "superbwarfare:type_63", "superbwarfare:mk_42", "superbwarfare:mle_1934",
                "superbwarfare:bl_132", "superbwarfare:annihilator", "superbwarfare:hpj_11",
                "superbwarfare:laser_tower", "superbwarfare:waveforce_tower", "superbwarfare:tow"}) {
            assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier(id, null), id);
        }
        // Special SBW exceptions overriding sbwVehicleTypeName
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier("superbwarfare:vehicle_assembling_table", "CAR"));
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier("superbwarfare:air_sheep", "AIRSHIP"));
        assertEquals(NoiseModel.VehicleTier.ELECTRIC, NoiseModel.classifyVehicleTier("superbwarfare:wheel_chair", "CAR"));
        assertEquals(NoiseModel.VehicleTier.ELECTRIC, NoiseModel.classifyVehicleTier("superbwarfare:drone", "RC"));
        assertEquals(NoiseModel.VehicleTier.ELECTRIC, NoiseModel.classifyVehicleTier("superbwarfare:fpv_drone", "RC"));
        assertEquals(NoiseModel.VehicleTier.LIGHT, NoiseModel.classifyVehicleTier("superbwarfare:tom_6", "AIRPLANE"));
        assertEquals(NoiseModel.VehicleTier.LIGHT, NoiseModel.classifyVehicleTier("superbwarfare:kv_16", "AIRPLANE"));
        assertEquals(NoiseModel.VehicleTier.LIGHT, NoiseModel.classifyVehicleTier("superbwarfare:happiest_ghast", "AIRSHIP"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("superbwarfare:kirov", "AIRSHIP"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("superbwarfare:plz_05", "ARTILLERY"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("superbwarfare:fh_77bw", "ARTILLERY"));

        for (String id : new String[]{
                "superbwarfare:sodayo_pick_up", "superbwarfare:sodayo_pick_up_hmg",
                "superbwarfare:sodayo_pick_up_rocket", "superbwarfare:sodayo_pick_up_tow",
                "superbwarfare:truck", "superbwarfare:speedboat", "superbwarfare:tiny_speedboat",
                "minecraft:minecart", "automobility:automobile"}) {
            assertEquals(NoiseModel.VehicleTier.LIGHT, NoiseModel.classifyVehicleTier(id, null), id);
        }
        for (String id : new String[]{
                "superbwarfare:lav_150", "superbwarfare:lav_25", "superbwarfare:lav_ad",
                "superbwarfare:bmp_2", "superbwarfare:bradley", "superbwarfare:ztz_99a",
                "superbwarfare:t_90a", "superbwarfare:m_1a_2", "superbwarfare:yx_100",
                "superbwarfare:prism_tank"}) {
            assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier(id, null), id);
        }
        for (String id : new String[]{
                "superbwarfare:ah_6", "superbwarfare:mi_28", "superbwarfare:a_10a",
                "superbwarfare:j_16", "superbwarfare:ju_87", "superbwarfare:ac_130h"}) {
            assertEquals(NoiseModel.VehicleTier.AIRCRAFT, NoiseModel.classifyVehicleTier(id, null), id);
        }

        // Datapack fallback via sbwVehicleTypeName
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier("datapack:gun", "DEFENSE"));
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier("datapack:gun", "ARTILLERY"));
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier("datapack:bench", "EMPTY"));
        assertEquals(NoiseModel.VehicleTier.ELECTRIC, NoiseModel.classifyVehicleTier("datapack:micro_rc", "RC"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("datapack:leopard2", "TANK"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("datapack:btr", "APC"));
        assertEquals(NoiseModel.VehicleTier.ARMORED, NoiseModel.classifyVehicleTier("datapack:gepard", "AA"));
        assertEquals(NoiseModel.VehicleTier.AIRCRAFT, NoiseModel.classifyVehicleTier("datapack:apache", "HELICOPTER"));
        assertEquals(NoiseModel.VehicleTier.AIRCRAFT, NoiseModel.classifyVehicleTier("datapack:f16", "AIRPLANE"));
        assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier(null, null));

        // Silent vanilla mounts vs motorized boats/minecarts
        for (String mount : new String[]{
                "minecraft:boat", "minecraft:chest_boat", "minecraft:oak_boat", "minecraft:oak_chest_boat",
                "minecraft:bamboo_raft", "minecraft:bamboo_chest_raft", "minecraft:horse", "minecraft:donkey",
                "minecraft:mule", "minecraft:skeleton_horse", "minecraft:zombie_horse", "minecraft:camel",
                "minecraft:pig", "minecraft:strider", "minecraft:llama", "minecraft:trader_llama",
                "minecraft:happy_ghast"}) {
            assertTrue(NoiseModel.isSilentVanillaMount(mount), mount);
            assertEquals(NoiseModel.VehicleTier.SILENT, NoiseModel.classifyVehicleTier(mount, null), mount);
        }
        assertFalse(NoiseModel.isSilentVanillaMount("minecraft:minecart"));
        assertFalse(NoiseModel.isSilentVanillaMount("superbwarfare:speedboat"));
        assertFalse(NoiseModel.isSilentVanillaMount("superbwarfare:tiny_speedboat"));
        assertFalse(NoiseModel.isSilentVanillaMount("superbwarfare:happiest_ghast"));

        // Multiplier bounds & throttle clamping
        assertEquals(0.0, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.SILENT, 1.0), 1e-9);
        assertEquals(0.0, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ARMORED, 0.0), 1e-9);
        assertEquals(0.0, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ARMORED, -0.5), 1e-9);
        assertEquals(0.0, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ARMORED, Double.NaN), 1e-9);
        assertEquals(0.58, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ELECTRIC, 1.0), 1e-9);
        assertEquals(1.08, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.LIGHT, 1.0), 1e-9);
        assertEquals(1.58, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.ARMORED, 1.0), 1e-9);
        assertEquals(2.33, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.AIRCRAFT, 1.0), 1e-9);
        assertEquals(2.33, NoiseModel.vehicleEngineMultiplier(NoiseModel.VehicleTier.AIRCRAFT, 1.35), 1e-9);

        double elecLow = NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.ELECTRIC, 0.01, settings);
        double elecHigh = NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.ELECTRIC, 1.0, settings);
        double lightHigh = NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.LIGHT, 1.0, settings);
        double armorHigh = NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.ARMORED, 1.0, settings);
        double airHigh = NoiseModel.vehicleEngineRange(NoiseModel.VehicleTier.AIRCRAFT, 1.0, settings);
        assertTrue(elecLow >= 6.0 && elecHigh <= 14.0, elecLow + ".." + elecHigh);
        assertTrue(lightHigh > 24.0 && lightHigh <= 26.5, "light=" + lightHigh);
        assertTrue(armorHigh > 36.0 && armorHigh <= 38.5, "armored=" + armorHigh);
        assertTrue(airHigh > 54.0 && airHigh <= 56.5, "aircraft=" + airHigh);
    }

    @Test
    void allSuperbWarfareOrdnanceEntitiesMatchedWhileDecoysMinesAndVehiclesStayExcluded() {
        // All 15 previously missing SBW ordnance IDs must match isBulletEntity
        String[] sbwOrdnance = {
                "superbwarfare:agm_65",
                "superbwarfare:kh_39",
                "superbwarfare:mk_82",
                "superbwarfare:mk_84",
                "superbwarfare:sc_250",
                "superbwarfare:sc_50",
                "superbwarfare:bor_57",
                "superbwarfare:mini_bomb",
                "superbwarfare:melon_bomb",
                "superbwarfare:food_rain_atom_bomb",
                "superbwarfare:smelly_boy",
                "superbwarfare:grapeshot",
                "superbwarfare:swarm_drone",
                "superbwarfare:reforging_gravity_ball",
                "superbwarfare:reforging_lightning_ball"
        };
        for (String id : sbwOrdnance) {
            assertTrue(NoiseModel.isBulletEntity(id), "Expected SBW ordnance recognized: " + id);
        }

        // Decoys, placed mines, utility items, melee waves, and SBW vehicles MUST stay excluded
        String[] sbwExcluded = {
                "superbwarfare:flare_decoy",
                "superbwarfare:smoke_decoy",
                "superbwarfare:claymore",
                "superbwarfare:blu_43",
                "superbwarfare:tm_62",
                "superbwarfare:ptkm_1r",
                "superbwarfare:sea_mine",
                "superbwarfare:c4",
                "superbwarfare:edd",
                "superbwarfare:medical_kit",
                "superbwarfare:food_rain_item",
                "superbwarfare:sword_wave",
                "superbwarfare:mortar",
                "superbwarfare:laser_tower",
                "superbwarfare:sodayo_pick_up_rocket",
                "superbwarfare:drone",
                "superbwarfare:fpv_drone"
        };
        for (String id : sbwExcluded) {
            assertFalse(NoiseModel.isBulletEntity(id), "Expected SBW non-bullet excluded: " + id);
        }

        // Heavy ordnance vs laser ordnance vs standard bullets/autocannons
        for (String heavy : new String[]{
                "superbwarfare:cannon_shell", "superbwarfare:mortar_shell", "superbwarfare:grapeshot",
                "superbwarfare:agm_65", "superbwarfare:kh_39", "superbwarfare:mk_82", "superbwarfare:mk_84",
                "superbwarfare:sc_250", "superbwarfare:sc_50", "superbwarfare:bor_57",
                "superbwarfare:mini_bomb", "superbwarfare:melon_bomb", "superbwarfare:food_rain_atom_bomb",
                "superbwarfare:smelly_boy", "superbwarfare:swarm_drone", "superbwarfare:medium_rocket",
                "superbwarfare:javelin_missile"}) {
            assertTrue(NoiseModel.isHeavyOrdnanceEntity(heavy), "Expected heavy ordnance: " + heavy);
            assertFalse(NoiseModel.isLaserOrdnanceEntity(heavy), "Heavy ordnance must not be laser: " + heavy);
        }
        for (String laser : new String[]{
                "superbwarfare:high_energy_laser", "superbwarfare:reforging_laser", "superbwarfare:laser",
                "superbwarfare:prismatic_bolt", "superbwarfare:reforging_gravity_ball",
                "superbwarfare:reforging_lightning_ball"}) {
            assertTrue(NoiseModel.isLaserOrdnanceEntity(laser), "Expected laser ordnance: " + laser);
            assertFalse(NoiseModel.isHeavyOrdnanceEntity(laser), "Laser ordnance must not be heavy: " + laser);
        }
        assertFalse(NoiseModel.isHeavyOrdnanceEntity("superbwarfare:small_cannon_shell"));
        assertFalse(NoiseModel.isHeavyOrdnanceEntity("superbwarfare:projectile"));
        assertFalse(NoiseModel.isHeavyOrdnanceEntity("superbwarfare:mortar"));
        assertFalse(NoiseModel.isHeavyOrdnanceEntity("superbwarfare:sodayo_pick_up_rocket"));
        assertFalse(NoiseModel.isHeavyOrdnanceEntity("minecraft:firework_rocket"));
        assertFalse(NoiseModel.isLaserOrdnanceEntity("superbwarfare:laser_tower"));
    }

    @Test
    void crawlingPostureReducesStepAndEatNoiseBelowSneaking() {
        ServerSettings cfg = new ServerSettings(null);
        assertEquals(0.15, NoiseModel.Posture.CRAWLING.factor(), 1e-9);

        double crawlStone = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.STONE, "minecraft:stone", cfg);
        double sneakStone = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.SNEAKING, AcousticMaterial.STONE, "minecraft:stone", cfg);
        double crawlGravel = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.EARTH, "minecraft:gravel", cfg);
        double crawlWood = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.WOOD, "minecraft:oak_planks", cfg);
        double crawlSoft = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.SOFT, "minecraft:moss_block", cfg);
        double crawlWool = NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.WOOL, "minecraft:white_wool", cfg);

        assertEquals(1.2, crawlStone, 1e-6);
        assertEquals(1.8, crawlGravel, 1e-6);
        assertEquals(1.26, crawlWood, 1e-6);
        assertTrue(crawlStone < sneakStone, "Crawling must be quieter than sneaking");
        assertTrue(crawlSoft < NoiseModel.MIN_AUDIBLE_RANGE, "Crawling on soft surfaces falls below audible threshold");
        assertTrue(crawlWool < NoiseModel.MIN_AUDIBLE_RANGE, "Crawling on wool falls below audible threshold");
        assertTrue(crawlStone * cfg.weatherMultiplier(true, false) < NoiseModel.MIN_AUDIBLE_RANGE,
                "Crawling on stone in rain falls below audible threshold");
        assertTrue(crawlStone * (1.0 - cfg.featherFallingMuffling()) < NoiseModel.MIN_AUDIBLE_RANGE,
                "Crawling on stone with Feather Falling falls below audible threshold");

        // Custom sneak_step_multiplier: crawling scales at 0.60x and is never louder than sneaking
        assertTrue(cfg.setOption("sneak_step_multiplier", "0.50"));
        assertEquals(2.4, NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.STONE, "minecraft:stone", cfg), 1e-6);
        assertTrue(cfg.setOption("sneak_step_multiplier", "0.10"));
        assertEquals(0.48, NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.STONE, "minecraft:stone", cfg), 1e-6);
        assertTrue(cfg.setOption("sneak_step_multiplier", "0.0"));
        assertEquals(0.0, NoiseModel.baseRange(
                "minecraft:step", NoiseModel.Posture.CRAWLING, AcousticMaterial.STONE, "minecraft:stone", cfg), 1e-6);

        // Eating while crawling gets the same 0.6x muffling as sneaking
        double eatWalk = NoiseModel.baseRange("minecraft:eat", NoiseModel.Posture.WALKING, null, null, cfg);
        double eatSneak = NoiseModel.baseRange("minecraft:eat", NoiseModel.Posture.SNEAKING, null, null, cfg);
        double eatCrawl = NoiseModel.baseRange("minecraft:eat", NoiseModel.Posture.CRAWLING, null, null, cfg);
        assertEquals(eatSneak, eatCrawl, 1e-9);
        assertEquals(eatWalk * 0.6, eatCrawl, 1e-9);
    }

    @Test
    void anvilRenamedFirearmsAndLoreCannotSpoofSuppressors() {
        // Pre-1.20.5 SNBT display:{Name:..., Lore:[...]}
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{display:{Name:'{\"text\":\"Silenced AK-47\"}'},GunId:\"tacz:ak47\"}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{display:{Name:\"{\\\"text\\\":\\\"Suppressor VSS\\\"}\",Lore:['{\"text\":\"subsonic pbs_1\"}']},GunId:\"tacz:ak47\"}"));

        // MC 1.20.5+ DataComponentMap custom_name & lore
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{minecraft:custom_name=>literal{Silenced AK}, minecraft:custom_data=>CustomData[{GunId:\"tacz:ak47\"}]}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{minecraft:custom_name=>empty[siblings=[literal{Suppressor}]], minecraft:lore=>ItemLore[lines=[literal{vss subsonic}], styledLines=[literal{vss subsonic}]], minecraft:custom_data=>CustomData[{GunId:\"tacz:ak47\"}]}"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "[minecraft:custom_name='\"Silenced\"',minecraft:lore=['\"Suppressor\"'],minecraft:custom_data={GunId:\"tacz:ak47\"}]"));
        assertFalse(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{custom_name=Silenced, lore=[\"as_val\",\"pbs_1\"], GunId:\"tacz:ak47\"}"));

        // SBW anvil rename attempting to spoof legacy Barrel:2 suppressor
        assertFalse(NoiseModel.isSilencedFirearm(
                "superbwarfare:m4a1",
                "{minecraft:custom_name=>literal{Barrel:2 Silenced}, Attachment:{Barrel:1}}"));

        // Real suppressors STILL work even when the weapon is renamed with quotes/apostrophes in an anvil
        assertTrue(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{display:{Name:'{\"text\":\"Loud Boomer\"}'},AttachmentMUZZLE:{id:\"tacz:muzzle_silence_phantom_s1\"}}"));
        assertTrue(NoiseModel.isSilencedFirearm(
                "tacz:modern_kinetic_gun",
                "{minecraft:custom_name=>literal{Bob's \"Silenced\" Rifle}, minecraft:custom_data=>CustomData[{AttachmentMUZZLE:{id:\"tacz:muzzle_silence_phantom_s1\"}}]}"));
        assertTrue(NoiseModel.isSilencedFirearm(
                "superbwarfare:m4a1",
                "{minecraft:custom_name=>literal{Loud Rifle}, Attachment:{Barrel:2}}"));
    }

    @Test
    void elytraGlideAndTeleportIgnoreStepPostureAndFloorSurface() {
        ServerSettings cfg = new ServerSettings(null);
        for (String ev : new String[]{"minecraft:elytra_glide", "minecraft:teleport"}) {
            assertEquals(NoiseModel.Kind.STEP, NoiseModel.classifyEvent(ev));
            assertEquals(8.0, NoiseModel.baseRange(ev, NoiseModel.Posture.SNEAKING, AcousticMaterial.WOOL, "minecraft:white_wool", cfg), 1e-6);
            assertEquals(8.0, NoiseModel.baseRange(ev, NoiseModel.Posture.CRAWLING, AcousticMaterial.WOOL, "minecraft:white_carpet", cfg), 1e-6);
            assertEquals(8.0, NoiseModel.baseRange(ev, NoiseModel.Posture.SPRINTING, AcousticMaterial.EARTH, "minecraft:gravel", cfg), 1e-6);
            assertEquals(8.0, NoiseModel.baseRange(ev, NoiseModel.Posture.WALKING, AcousticMaterial.STONE, "minecraft:stone", cfg), 1e-6);
        }
        assertTrue(cfg.setOption("step_range", "0"));
        assertEquals(0.0, NoiseModel.baseRange("minecraft:elytra_glide", NoiseModel.Posture.WALKING, null, null, cfg), 1e-6);
        assertEquals(0.0, NoiseModel.baseRange("minecraft:teleport", NoiseModel.Posture.WALKING, null, null, cfg), 1e-6);
    }

    @Test
    void speakerPlayClassifiesAsNoteBlockScalesWithNoteBlockRangeAndDisablesAtZero() {
        assertEquals(NoiseModel.Kind.NOTE_BLOCK, NoiseModel.classifyEvent("mobsenses:speaker_play"));
        assertFalse(NoiseModel.Kind.NOTE_BLOCK.requiresPlayerSource());

        ServerSettings cfg = new ServerSettings(null);
        assertEquals(28.0, NoiseModel.baseRange("mobsenses:speaker_play", NoiseModel.Posture.WALKING, null, null, cfg), 1e-6);

        assertTrue(cfg.setOption("note_block_range", "14"));
        assertEquals(14.0, NoiseModel.baseRange("mobsenses:speaker_play", NoiseModel.Posture.WALKING, null, null, cfg), 1e-6);

        assertTrue(cfg.setOption("note_block_range", "0"));
        assertEquals(0.0, NoiseModel.baseRange("mobsenses:speaker_play", NoiseModel.Posture.WALKING, null, null, cfg), 1e-6);
    }
}
