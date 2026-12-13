package com.kasper.mobsenses.server;

import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.NoiseModel;
import com.kasper.mobsenses.Preset;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-dependency reflective bridge for third-party speaker, radio, TV, and portable audio player
 * mods so mobs react to active loudspeaker audio across **CineBloco**, **WATERFrAMES**, **Etched**,
 * **Simple Radio**, and generic modded speakers without requiring any compile-time mod dependencies.
 */
public final class AudioBlockCompat {

    private static final int CHUNK_SCAN_RADIUS = 4;
    private static final double MAX_SPEAKER_RANGE = 64.0;
    private static final double DEFAULT_SPEAKER_RANGE = 24.0;
    private static final double DEFAULT_SIMPLE_RADIO_RANGE = 28.0;

    // ---- CineBloco (dev.cinebloco.*) ----
    private static final Class<?> CB_SCREEN_BE_CLASS = loadClass("dev.cinebloco.block.ScreenBlockEntity");
    private static final Method CB_SCREEN_IS_ON = findMethod(CB_SCREEN_BE_CLASS, "isOn");
    private static final Method CB_SCREEN_IS_WALL_MEMBER = findMethod(CB_SCREEN_BE_CLASS, "isWallMember");
    private static final Method CB_SCREEN_SETTINGS = findMethod(CB_SCREEN_BE_CLASS, "settings");
    private static final Method CB_SCREEN_EFFECTIVE_PROGRAM = findMethod(CB_SCREEN_BE_CLASS, "effectiveProgram");
    private static final Method CB_SCREEN_CENTER = findMethod(CB_SCREEN_BE_CLASS, "screenCenter");

    private static final Class<?> CB_SETTINGS_CLASS = loadClass("dev.cinebloco.screen.ScreenSettings");
    private static final Field CB_SETTINGS_MUTED = findField(CB_SETTINGS_CLASS, "muted");
    private static final Field CB_SETTINGS_VOLUME = findField(CB_SETTINGS_CLASS, "volume");
    private static final Field CB_SETTINGS_AUDIO_RANGE = findField(CB_SETTINGS_CLASS, "audioRange");
    private static final Field CB_SETTINGS_ZONE = findField(CB_SETTINGS_CLASS, "zone");

    private static final Class<?> CB_ZONE_CLASS = loadClass("dev.cinebloco.screen.SoundZone");
    private static final Field CB_ZONE_CUSTOM = findField(CB_ZONE_CLASS, "custom");
    private static final Method CB_ZONE_REACH = findMethod(CB_ZONE_CLASS, "reach");

    private static final Class<?> CB_PROGRAM_CLASS = loadClass("dev.cinebloco.screen.MediaProgram");
    private static final Method CB_PROG_HAS_MEDIA = findMethod(CB_PROGRAM_CLASS, "hasMedia");
    private static final Method CB_PROG_IS_IMAGE = findMethod(CB_PROGRAM_CLASS, "isImage");
    private static final Method CB_PROG_CLOCK = findMethod(CB_PROGRAM_CLASS, "clock");
    private static final Method CB_PROG_FINISHED = findMethod(CB_PROGRAM_CLASS, "finished", long.class);

    private static final Class<?> CB_CLOCK_CLASS = loadClass("dev.cinebloco.screen.PlaybackClock");
    private static final Method CB_CLOCK_PLAYING = findMethod(CB_CLOCK_CLASS, "playing");

    private static final Class<?> CB_SERVER_CLOCK_CLASS = loadClass("dev.cinebloco.server.ServerClock");
    private static final Method CB_SERVER_CLOCK_NOW = findStaticMethod(CB_SERVER_CLOCK_CLASS, "now");

    private static final Class<?> CB_PORTABLE_MGR_CLASS = loadClass("dev.cinebloco.portable.PortableManager");
    private static final Method CB_PORTABLE_MGR_GET = findStaticMethod(CB_PORTABLE_MGR_CLASS, "get", MinecraftServer.class);
    private static final Method CB_PORTABLE_MGR_ACTIVE = findMethod(CB_PORTABLE_MGR_CLASS, "active", ServerPlayer.class);
    private static final Method CB_PORTABLE_MGR_BY_ID = findMethod(CB_PORTABLE_MGR_CLASS, "get", UUID.class);

    private static final Class<?> CB_MP3_STATE_CLASS = loadClass("dev.cinebloco.portable.Mp3State");
    private static final Field CB_MP3_PROGRAM = findField(CB_MP3_STATE_CLASS, "program");
    private static final Field CB_MP3_VOLUME = findField(CB_MP3_STATE_CLASS, "volume");
    private static final Field CB_MP3_MUTED = findField(CB_MP3_STATE_CLASS, "muted");
    private static final Field CB_MP3_SPEAKER = findField(CB_MP3_STATE_CLASS, "speaker");
    private static final Field CB_MP3_RANGE = findField(CB_MP3_STATE_CLASS, "range");
    private static final Field CB_MP3_AUTO_PAUSED = findField(CB_MP3_STATE_CLASS, "autoPaused");

    private static final Class<?> CB_OBJETO_CLASS = loadClass("dev.cinebloco.objeto.ObjetoPortatil");
    private static final Method CB_OBJETO_PILHA = findMethod(CB_OBJETO_CLASS, "pilha");
    private static final Class<?> CB_MP3_ITEM_CLASS = loadClass("dev.cinebloco.item.Mp3Item");
    private static final Method CB_MP3_ITEM_ID = findStaticMethod(CB_MP3_ITEM_CLASS, "id", ItemStack.class);

    // ---- WATERFrAMES (me.srrapero720.waterframes.*) ----
    private static final Class<?> WF_DISPLAY_TILE_CLASS = loadClass("me.srrapero720.waterframes.common.block.entity.DisplayTile");
    private static final Field WF_SESSIONS = findStaticField(WF_DISPLAY_TILE_CLASS, "SESSIONS");
    private static final Field WF_DATA = findField(WF_DISPLAY_TILE_CLASS, "data");

    private static final Class<?> WF_DATA_CLASS = loadClass("me.srrapero720.waterframes.common.block.data.DisplayData");
    private static final Field WF_ACTIVE = findField(WF_DATA_CLASS, "active");
    private static final Field WF_PAUSED = findField(WF_DATA_CLASS, "paused");
    private static final Field WF_MUTED = findField(WF_DATA_CLASS, "muted");
    private static final Field WF_VOLUME = findField(WF_DATA_CLASS, "volume");
    private static final Field WF_MAX_VOL_DIST = findField(WF_DATA_CLASS, "maxVolumeDistance");
    private static final Field WF_URL = findField(WF_DATA_CLASS, "url");
    private static final Field WF_PLAYLIST = findField(WF_DATA_CLASS, "playlist");

    // ---- Etched (gg.moonflower.etched.*) ----
    private static final Class<?> ETCHED_RADIO_CLASS = loadClass("gg.moonflower.etched.common.blockentity.RadioBlockEntity");
    private static final Class<?> ETCHED_ALBUM_CLASS = loadClass("gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity");
    private static final Method ETCHED_RADIO_PLAYING = findMethod(ETCHED_RADIO_CLASS, "isPlaying");
    private static final Method ETCHED_ALBUM_PLAYING = findMethod(ETCHED_ALBUM_CLASS, "isPlaying");

    // ---- Simple Radio (com.codinglitch.simpleradio.*) ----
    private static final Class<?> SR_SPEAKER_CLASS = loadClass("com.codinglitch.simpleradio.core.registry.blocks.SpeakerBlockEntity");
    private static final Class<?> SR_AUDITORY_CLASS = loadClass("com.codinglitch.simpleradio.central.AuditoryBlockEntity");
    private static final Field SR_ACTIVE = findField(SR_AUDITORY_CLASS, "active");
    private static final Field SR_SPEAKER = findField(SR_AUDITORY_CLASS, "speaker");
    private static final Class<?> SR_ROUTER_SPEAKER_CLASS = loadClass("com.codinglitch.simpleradio.routers.Speaker");
    private static final Method SR_ACTIVITY_TIME = findMethod(SR_ROUTER_SPEAKER_CLASS, "getActivityTime");

    // ---- Generic modded speaker fallback cache ----
    private static final Map<Class<?>, Optional<Method>> GENERIC_IS_PLAYING = new ConcurrentHashMap<>();

    private AudioBlockCompat() {
    }

    /**
     * Polls active speaker, radio, cinema, and loudspeaker devices in loaded chunks around players and
     * emits {@code mobsenses:speaker_play} noise events for nearby mobs. Called once per second from
     * {@link ServerHearing#tickLevel}.
     */
    public static void tickLevel(ServerLevel level, String worldId) {
        if (level == null || worldId == null || level.players().isEmpty()) {
            return;
        }
        if (MobSenses.settings().presetOf(worldId) == Preset.OFF
                || !(MobSenses.settings().noteBlockRange() > 0.0)) {
            return;
        }
        try {
            Set<BlockPos> handledBlocks = new HashSet<>();
            Set<Long> scannedChunks = new HashSet<>();

            // 1. WATERFrAMES fast active sessions (avoids scanning if no other block entities need inspection)
            if (WF_DISPLAY_TILE_CLASS != null && WF_SESSIONS != null) {
                tickWaterframesSessions(level, worldId, handledBlocks);
            }

            // 2. Loaded chunks within +-4 chunks (~64 blocks) of active players
            ServerChunkCache chunkSource = level.getChunkSource();
            for (ServerPlayer player : level.players()) {
                if (player == null || !player.isAlive() || player.isSpectator()) {
                    continue;
                }
                int pcx = Mth.floor(player.getX()) >> 4;
                int pcz = Mth.floor(player.getZ()) >> 4;
                for (int dx = -CHUNK_SCAN_RADIUS; dx <= CHUNK_SCAN_RADIUS; dx++) {
                    for (int dz = -CHUNK_SCAN_RADIUS; dz <= CHUNK_SCAN_RADIUS; dz++) {
                        int cx = pcx + dx;
                        int cz = pcz + dz;
                        long chunkKey = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
                        if (!scannedChunks.add(chunkKey)) {
                            continue;
                        }
                        LevelChunk chunk = chunkSource.getChunkNow(cx, cz);
                        if (chunk == null) {
                            continue;
                        }
                        Map<BlockPos, BlockEntity> blockEntities = chunk.getBlockEntities();
                        if (blockEntities == null || blockEntities.isEmpty()) {
                            continue;
                        }
                        for (BlockEntity be : blockEntities.values()) {
                            if (be == null || be.isRemoved()) {
                                continue;
                            }
                            BlockPos pos = be.getBlockPos();
                            if (pos == null || handledBlocks.contains(pos)) {
                                continue;
                            }
                            if (handleAudioBlockEntity(level, worldId, be, pos)) {
                                handledBlocks.add(pos);
                            }
                        }
                    }
                }
            }

            // 3. CineBloco portable players (held loudspeaker mode + placed ObjetoPortatil props)
            if (CB_PORTABLE_MGR_CLASS != null) {
                tickCineBlocoPortable(level, worldId);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tickWaterframesSessions(ServerLevel level, String worldId, Set<BlockPos> handledBlocks) {
        try {
            Object rawSessions = WF_SESSIONS.get(null);
            if (!(rawSessions instanceof Collection<?>)) {
                return;
            }
            for (Object item : ((Collection<?>) rawSessions).toArray()) {
                if (!(item instanceof BlockEntity)) {
                    continue;
                }
                BlockEntity be = (BlockEntity) item;
                if (be.isRemoved() || be.getLevel() != level) {
                    continue;
                }
                BlockPos pos = be.getBlockPos();
                if (pos != null && !handledBlocks.contains(pos) && handleWaterframesTile(level, worldId, be, pos)) {
                    handledBlocks.add(pos);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean handleAudioBlockEntity(ServerLevel level, String worldId, BlockEntity be, BlockPos pos) {
        if (CB_SCREEN_BE_CLASS != null && CB_SCREEN_BE_CLASS.isInstance(be)) {
            return handleCineBlocoScreen(level, worldId, be, pos);
        }
        if (WF_DISPLAY_TILE_CLASS != null && WF_DISPLAY_TILE_CLASS.isInstance(be)) {
            return handleWaterframesTile(level, worldId, be, pos);
        }
        if (ETCHED_RADIO_CLASS != null && ETCHED_RADIO_CLASS.isInstance(be)) {
            if (Boolean.TRUE.equals(invoke(ETCHED_RADIO_PLAYING, be))) {
                emitSpeakerSound(level, worldId, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        DEFAULT_SPEAKER_RANGE, null);
                return true;
            }
            return false;
        }
        if (ETCHED_ALBUM_CLASS != null && ETCHED_ALBUM_CLASS.isInstance(be)) {
            if (Boolean.TRUE.equals(invoke(ETCHED_ALBUM_PLAYING, be))) {
                emitSpeakerSound(level, worldId, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        DEFAULT_SPEAKER_RANGE, null);
                return true;
            }
            return false;
        }
        if (SR_SPEAKER_CLASS != null && SR_SPEAKER_CLASS.isInstance(be)) {
            return handleSimpleRadioSpeaker(level, worldId, be, pos);
        }
        return handleGenericModSpeaker(level, worldId, be, pos);
    }

    private static boolean handleCineBlocoScreen(ServerLevel level, String worldId, BlockEntity be, BlockPos pos) {
        if (!Boolean.TRUE.equals(invoke(CB_SCREEN_IS_ON, be))) {
            return false;
        }
        if (Boolean.TRUE.equals(invoke(CB_SCREEN_IS_WALL_MEMBER, be))) {
            return false;
        }
        Object settings = invoke(CB_SCREEN_SETTINGS, be);
        if (settings == null) {
            return false;
        }
        if (readBoolean(CB_SETTINGS_MUTED, settings)) {
            return false;
        }
        double volume = readFloat(CB_SETTINGS_VOLUME, settings, 0.0f);
        if (!(volume > 0.01)) {
            return false;
        }
        Object program = invoke(CB_SCREEN_EFFECTIVE_PROGRAM, be);
        if (!isCineBlocoProgramPlaying(program)) {
            return false;
        }
        double audioRange = readInt(CB_SETTINGS_AUDIO_RANGE, settings, (int) DEFAULT_SPEAKER_RANGE);
        Object zone = readObject(CB_SETTINGS_ZONE, settings);
        if (zone != null && readBoolean(CB_ZONE_CUSTOM, zone)) {
            Object reachObj = invoke(CB_ZONE_REACH, zone);
            if (reachObj instanceof Number) {
                audioRange = Math.max(audioRange, ((Number) reachObj).doubleValue());
            }
        }
        double effectiveRange = audioRange * Math.max(0.0, Math.min(1.5, volume));
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        Object center = invoke(CB_SCREEN_CENTER, be);
        if (center instanceof Vec3) {
            Vec3 vec = (Vec3) center;
            x = vec.x;
            y = vec.y;
            z = vec.z;
        }
        emitSpeakerSound(level, worldId, x, y, z, effectiveRange, null);
        return true;
    }

    private static void tickCineBlocoPortable(ServerLevel level, String worldId) {
        MinecraftServer server = level.getServer();
        if (server == null || CB_PORTABLE_MGR_GET == null) {
            return;
        }
        Object mgr = invoke(CB_PORTABLE_MGR_GET, null, server);
        if (mgr == null) {
            return;
        }
        // 3a. Held players (loudspeaker mode only — headphones mode speaker=false stays silent)
        if (CB_PORTABLE_MGR_ACTIVE != null) {
            for (ServerPlayer player : level.players()) {
                if (player == null || !player.isAlive() || player.isSpectator()
                        || BypassPermission.hasBypass(player)) {
                    continue;
                }
                Object mp3State = invoke(CB_PORTABLE_MGR_ACTIVE, mgr, player);
                double speakerRange = cineBlocoMp3SpeakerRange(mp3State);
                if (speakerRange >= NoiseModel.MIN_AUDIBLE_RANGE) {
                    emitSpeakerSound(level, worldId, player.getX(), player.getEyeY(), player.getZ(),
                            speakerRange, player.getUUID());
                }
            }
        }
        // 3b. Placed portable speakers / phones / pods in the world (ObjetoPortatil)
        if (CB_OBJETO_CLASS != null && CB_OBJETO_PILHA != null && CB_MP3_ITEM_ID != null && CB_PORTABLE_MGR_BY_ID != null) {
            Set<Integer> handledObjects = new HashSet<>();
            for (ServerPlayer player : level.players()) {
                if (player == null || !player.isAlive() || player.isSpectator()) {
                    continue;
                }
                AABB scanBox = new AABB(
                        player.getX() - 48.0, player.getY() - 24.0, player.getZ() - 48.0,
                        player.getX() + 48.0, player.getY() + 24.0, player.getZ() + 48.0);
                for (Entity ent : level.getEntitiesOfClass(Entity.class, scanBox,
                        e -> e != null && e.isAlive() && CB_OBJETO_CLASS.isInstance(e))) {
                    if (!handledObjects.add(ent.getId())) {
                        continue;
                    }
                    Object stackObj = invoke(CB_OBJETO_PILHA, ent);
                    if (!(stackObj instanceof ItemStack)) {
                        continue;
                    }
                    Object podUuidObj = invoke(CB_MP3_ITEM_ID, null, (ItemStack) stackObj);
                    if (!(podUuidObj instanceof UUID)) {
                        continue;
                    }
                    Object mp3State = invoke(CB_PORTABLE_MGR_BY_ID, mgr, podUuidObj);
                    double speakerRange = cineBlocoMp3SpeakerRange(mp3State);
                    if (speakerRange >= NoiseModel.MIN_AUDIBLE_RANGE) {
                        emitSpeakerSound(level, worldId, ent.getX(), ent.getY() + 0.25, ent.getZ(),
                                speakerRange, null);
                    }
                }
            }
        }
    }

    private static boolean isCineBlocoProgramPlaying(Object program) {
        if (program == null) {
            return false;
        }
        if (!Boolean.TRUE.equals(invoke(CB_PROG_HAS_MEDIA, program))) {
            return false;
        }
        if (Boolean.TRUE.equals(invoke(CB_PROG_IS_IMAGE, program))) {
            return false;
        }
        Object clock = invoke(CB_PROG_CLOCK, program);
        if (clock == null || !Boolean.TRUE.equals(invoke(CB_CLOCK_PLAYING, clock))) {
            return false;
        }
        if (CB_SERVER_CLOCK_NOW != null && CB_PROG_FINISHED != null) {
            Object nowObj = invoke(CB_SERVER_CLOCK_NOW, null);
            if (nowObj instanceof Number) {
                long nowMs = ((Number) nowObj).longValue();
                if (Boolean.TRUE.equals(invoke(CB_PROG_FINISHED, program, Long.valueOf(nowMs)))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static double cineBlocoMp3SpeakerRange(Object mp3State) {
        if (mp3State == null) {
            return 0.0;
        }
        if (!readBoolean(CB_MP3_SPEAKER, mp3State)
                || readBoolean(CB_MP3_MUTED, mp3State)
                || readBoolean(CB_MP3_AUTO_PAUSED, mp3State)) {
            return 0.0;
        }
        double volume = readFloat(CB_MP3_VOLUME, mp3State, 0.0f);
        if (!(volume > 0.01)) {
            return 0.0;
        }
        Object program = readObject(CB_MP3_PROGRAM, mp3State);
        if (!isCineBlocoProgramPlaying(program)) {
            return 0.0;
        }
        int baseRange = readInt(CB_MP3_RANGE, mp3State, 12);
        return baseRange * Math.max(0.0, Math.min(1.5, volume));
    }

    private static boolean handleWaterframesTile(ServerLevel level, String worldId, BlockEntity be, BlockPos pos) {
        Object data = readObject(WF_DATA, be);
        if (data == null) {
            return false;
        }
        if (!readBoolean(WF_ACTIVE, data) || readBoolean(WF_PAUSED, data) || readBoolean(WF_MUTED, data)) {
            return false;
        }
        int volume = readInt(WF_VOLUME, data, 0);
        int maxDist = readInt(WF_MAX_VOL_DIST, data, 0);
        if (volume <= 0 || maxDist <= 0) {
            return false;
        }
        Object urlObj = readObject(WF_URL, data);
        boolean hasUrl = urlObj instanceof String && !((String) urlObj).isEmpty();
        Object playlistObj = readObject(WF_PLAYLIST, data);
        boolean hasPlaylist = playlistObj instanceof Collection<?> && !((Collection<?>) playlistObj).isEmpty();
        if (!hasUrl && !hasPlaylist) {
            return false;
        }
        double range = maxDist * Math.min(1.5, volume / 100.0);
        emitSpeakerSound(level, worldId, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, range, null);
        return true;
    }

    private static boolean handleSimpleRadioSpeaker(ServerLevel level, String worldId, BlockEntity be, BlockPos pos) {
        if (!readBoolean(SR_ACTIVE, be)) {
            return false;
        }
        Object speaker = readObject(SR_SPEAKER, be);
        if (speaker == null) {
            return false;
        }
        Object activityObj = invoke(SR_ACTIVITY_TIME, speaker);
        if (activityObj instanceof Number && ((Number) activityObj).longValue() >= 0L) {
            emitSpeakerSound(level, worldId, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    DEFAULT_SIMPLE_RADIO_RANGE, null);
            return true;
        }
        return false;
    }

    private static boolean handleGenericModSpeaker(ServerLevel level, String worldId, BlockEntity be, BlockPos pos) {
        Class<?> cls = be.getClass();
        String clsName = cls.getName();
        if (clsName.startsWith("net.minecraft.")) {
            return false;
        }
        String blockId = BlockAcoustics.blockId(be.getBlockState());
        if (blockId == null || blockId.isEmpty() || blockId.startsWith("minecraft:")) {
            return false;
        }
        String low = blockId.toLowerCase(Locale.ROOT);
        if (!(low.contains("speaker") || low.contains("radio") || low.contains("boombox")
                || low.contains("megaphone") || low.contains("siren") || low.contains("alarm")
                || low.contains("jukebox"))) {
            return false;
        }
        Optional<Method> isPlaying = GENERIC_IS_PLAYING.get(cls);
        if (isPlaying == null) {
            Method found = null;
            try {
                Method m = cls.getMethod("isPlaying");
                if (m.getParameterCount() == 0
                        && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                    found = m;
                }
            } catch (Throwable ignored) {
            }
            isPlaying = Optional.ofNullable(found);
            GENERIC_IS_PLAYING.put(cls, isPlaying);
        }
        if (isPlaying.isPresent() && Boolean.TRUE.equals(invoke(isPlaying.get(), be))) {
            emitSpeakerSound(level, worldId, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    DEFAULT_SPEAKER_RANGE, null);
            return true;
        }
        return false;
    }

    private static void emitSpeakerSound(
            ServerLevel level, String worldId,
            double x, double y, double z,
            double deviceRange, UUID sourcePlayerId) {
        double clampedRange = Math.max(0.0, Math.min(MAX_SPEAKER_RANGE, deviceRange));
        if (clampedRange < NoiseModel.MIN_AUDIBLE_RANGE) {
            return;
        }
        BlockPos pos = new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        double weatherMult = ServerHearing.weatherMultiplierAt(level, pos, MobSenses.settings());
        double scale = clampedRange / NoiseModel.Kind.NOTE_BLOCK.defaultRange();
        double envMult = weatherMult * scale;
        MobSenses.gameEvent(
                "mobsenses:speaker_play",
                worldId, x, y, z,
                NoiseModel.Posture.WALKING, null, null,
                sourcePlayerId != null,
                envMult,
                sourcePlayerId);
    }

    // ---- Reflection helpers (zero dependencies, cached) ----

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, AudioBlockCompat.class.getClassLoader());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findStaticMethod(Class<?> cls, String name, Class<?>... params) {
        Method m = findMethod(cls, name, params);
        return (m != null && Modifier.isStatic(m.getModifiers())) ? m : null;
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) {
            return null;
        }
        try {
            Method m = cls.getMethod(name, params);
            ensureAccessible(m);
            return m;
        } catch (Throwable ignored) {
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                ensureAccessible(m);
                return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Field findStaticField(Class<?> cls, String name) {
        Field f = findField(cls, name);
        return (f != null && Modifier.isStatic(f.getModifiers())) ? f : null;
    }

    private static Field findField(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                ensureAccessible(f);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object invoke(Method method, Object target, Object... args) {
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readObject(Field field, Object target) {
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean readBoolean(Field field, Object target) {
        if (field == null) {
            return false;
        }
        try {
            return field.getBoolean(target);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float readFloat(Field field, Object target, float fallback) {
        if (field == null) {
            return fallback;
        }
        try {
            return field.getFloat(target);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int readInt(Field field, Object target, int fallback) {
        if (field == null) {
            return fallback;
        }
        try {
            return field.getInt(target);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static void ensureAccessible(Method m) {
        if (m != null && (!Modifier.isPublic(m.getModifiers())
                || !Modifier.isPublic(m.getDeclaringClass().getModifiers()))) {
            try {
                m.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void ensureAccessible(Field f) {
        if (f != null && (!Modifier.isPublic(f.getModifiers())
                || !Modifier.isPublic(f.getDeclaringClass().getModifiers()))) {
            try {
                f.setAccessible(true);
            } catch (Throwable ignored) {
            }
        }
    }
}
