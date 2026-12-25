package dev.miron.cosmicfx;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

public class CosmicFx implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Меню Cosmic FX", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_DELETE, "Cosmic FX"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new MenuScreen());
            }
            if (client.world == null) Effects.clear();
            else if (!client.isPaused()) Effects.tick();
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient && !player.isSpectator() && entity instanceof LivingEntity living) {
                Effects.hit(living);
            }
            return ActionResult.PASS; // сам удар не меняем
        });

        WorldRenderEvents.AFTER_ENTITIES.register(Effects::render);
    }
}
