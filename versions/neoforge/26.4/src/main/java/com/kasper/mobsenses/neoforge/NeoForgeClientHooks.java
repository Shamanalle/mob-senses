package com.kasper.mobsenses.neoforge;

import com.kasper.mobsenses.ExtractorCanvas;
import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.MobSensesScreen;
import com.kasper.mobsenses.ModLog;
import com.kasper.mobsenses.client.ClientHudCommand;
import com.kasper.mobsenses.client.ClientLink;
import com.kasper.mobsenses.client.SettingsKey;
import com.kasper.mobsenses.client.StealthHudOverlay;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Client hooks for NeoForge 26.4+ (supports both {@code RegisterHudLayersEvent} / {@code HudLayer}
 * and early 26.4 beta {@code RegisterGuiLayersEvent} / {@code GuiLayer}).
 */
final class NeoForgeClientHooks {

    private static KeyMapping settingsKey;

    private NeoForgeClientHooks() {
    }

    static void register(IEventBus modBus, ModContainer container) {
        MobSenses.initClient(FMLPaths.CONFIGDIR.get());
        ClientLink.setSettingsScreenFactory(MobSensesScreen::new);
        ClientLink.bindNetworking(NeoNetworking::sendHelloToServer, NeoNetworking::sendAdminToServer);
        settingsKey = SettingsKey.create();
        if (container != null) {
            container.registerExtensionPoint(IConfigScreenFactory.class,
                    (IConfigScreenFactory) (mod, parent) -> new MobSensesScreen(parent));
        }
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            if (settingsKey != null) {
                e.register(settingsKey);
            }
        });
        registerHudLayer(modBus);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) ->
                ClientLink.tick(Minecraft.getInstance(), settingsKey));
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) ->
                ClientHudCommand.register(e.getDispatcher()));
    }

    private static void registerHudLayer(IEventBus modBus) {
        if (!tryRegisterHudLayer(modBus,
                "net.neoforged.neoforge.client.event.RegisterHudLayersEvent",
                "net.neoforged.neoforge.client.gui.HudLayer")) {
            tryRegisterHudLayer(modBus,
                    "net.neoforged.neoforge.client.event.RegisterGuiLayersEvent",
                    "net.neoforged.neoforge.client.gui.GuiLayer");
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean tryRegisterHudLayer(IEventBus modBus, String eventClassName, String layerClassName) {
        try {
            Class<? extends Event> eventClass = (Class<? extends Event>) Class.forName(eventClassName);
            Class<?> layerInterface = Class.forName(layerClassName);
            Method registerAboveAll = eventClass.getMethod("registerAboveAll", Identifier.class, layerInterface);
            Object layer = Proxy.newProxyInstance(
                    layerInterface.getClassLoader(),
                    new Class<?>[]{layerInterface},
                    (proxy, method, args) -> {
                        if ("render".equals(method.getName()) && args != null && args.length >= 1
                                && args[0] instanceof GuiGraphicsExtractor graphics) {
                            Minecraft mc = Minecraft.getInstance();
                            if (mc != null && mc.font != null) {
                                StealthHudOverlay.render(new ExtractorCanvas(graphics, mc.font));
                            }
                            return null;
                        }
                        if ("toString".equals(method.getName()) && (args == null || args.length == 0)) {
                            return "MobSensesStealthHudLayer";
                        }
                        if ("hashCode".equals(method.getName()) && (args == null || args.length == 0)) {
                            return System.identityHashCode(proxy);
                        }
                        if ("equals".equals(method.getName()) && args != null && args.length == 1) {
                            return proxy == args[0];
                        }
                        return null;
                    });
            Identifier id = Identifier.fromNamespaceAndPath(MobSenses.MOD_ID, "stealth_hud");
            modBus.addListener(eventClass, event -> {
                try {
                    registerAboveAll.invoke(event, id, layer);
                } catch (Throwable t) {
                    ModLog.failure("Registering Mob Senses HUD layer", t);
                }
            });
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        } catch (Throwable t) {
            ModLog.failure("Binding Mob Senses HUD layer event", t);
            return false;
        }
    }
}
