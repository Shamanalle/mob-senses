package com.kasper.mobsenses.forge;

import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.ModLog;
import com.kasper.mobsenses.server.MobSensesCommand;
import com.kasper.mobsenses.server.ServerBridge;
import com.kasper.mobsenses.server.ServerHearing;
import com.kasper.mobsenses.server.Slf4jLog;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.lang.reflect.Method;
import java.util.function.Consumer;

/**
 * Forge entrypoint for Minecraft 1.19 - 1.19.2.
 */
@Mod(MobSenses.MOD_ID)
public final class MobSensesForge {

    private static final String CHANGE_TARGET_EVENT =
            "net.minecraftforge.event.entity.living.LivingChangeTargetEvent";

    public MobSensesForge(FMLJavaModLoadingContext context) {
        ModLog.use(new Slf4jLog());
        ForgeNetworking.register();
        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent e) -> {
            ServerBridge.clear();
            MobSenses.start(
                    FMLPaths.CONFIGDIR.get(),
                    new MobSenses.Platform("Forge", FMLLoader.versionInfo().mcVersion()),
                    ModList.get().isLoaded("voicechat"));
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> ServerBridge.clear());
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() != null) {
                ServerBridge.onDisconnect(e.getEntity().getUUID());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> MobSensesCommand.register(e.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) {
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    ServerHearing.tickServer(server);
                    MobSenses.serverTick();
                    ForgeNetworking.tickServer(server);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener(MobSensesForge::gameEvent);
        MinecraftForge.EVENT_BUS.addListener(MobSensesForge::livingVisibility);
        registerTargetChangeListener();
        if (FMLEnvironment.dist.isClient()) {
            ForgeClientHooks.register(context);
        }
    }

    public MobSensesForge() {
        this(FMLJavaModLoadingContext.get());
    }

    private static void gameEvent(VanillaGameEvent e) {
        try {
            if (!(e.getLevel() instanceof ServerLevel level)) {
                return;
            }
            ResourceLocation id = Registry.GAME_EVENT.getKey(e.getVanillaEvent());
            Vec3 pos = e.getEventPosition();
            GameEvent.Context ctx = e.getContext();
            ServerHearing.onGameEvent(
                    level,
                    id == null ? "unknown" : id.toString(),
                    pos.x, pos.y, pos.z,
                    ctx == null ? e.getCause() : ctx.sourceEntity(),
                    ctx == null ? null : ctx.affectedState());
        } catch (Throwable t) {
            ModLog.failure("Reading a game event", t);
        }
    }

    private static void livingVisibility(LivingEvent.LivingVisibilityEvent e) {
        try {
            LivingEntity entity = e.getEntity();
            if (entity != null) {
                double mod = ServerHearing.visibilityModifierFor(entity, e.getLookingEntity());
                if (mod < 1.0) {
                    e.modifyVisibility(mod);
                }
            }
        } catch (Throwable t) {
            ModLog.failure("Computing entity visibility", t);
        }
    }

    /**
     * Registers a listener for {@code LivingChangeTargetEvent} when running on Forge 43.1+.
     * Forge 43.0.x lacks this event, so resolving it reflectively avoids {@code NoClassDefFoundError}
     * at startup and lets older builds fall back gracefully to {@code LivingVisibilityEvent} and
     * server-tick stealth checks.
     */
    @SuppressWarnings("unchecked")
    private static void registerTargetChangeListener() {
        Class<Event> eventClass;
        Method getEntity;
        Method getNewTarget;
        Method setCanceled;
        try {
            Class<?> raw = Class.forName(CHANGE_TARGET_EVENT);
            if (!Event.class.isAssignableFrom(raw)) {
                return;
            }
            eventClass = (Class<Event>) raw;
            getEntity = eventClass.getMethod("getEntity");
            getNewTarget = eventClass.getMethod("getNewTarget");
            setCanceled = eventClass.getMethod("setCanceled", boolean.class);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return;
        }
        Consumer<Event> listener = event -> {
            try {
                if (getEntity.invoke(event) instanceof Mob mob
                        && getNewTarget.invoke(event) instanceof LivingEntity newTarget
                        && ServerHearing.shouldVetoTargetChange(mob, newTarget)) {
                    setCanceled.invoke(event, true);
                }
            } catch (Throwable t) {
                ModLog.failure("Checking target change", t);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, eventClass, listener);
    }
}
