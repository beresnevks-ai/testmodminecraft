package net.unicraft;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.sound.SoundEvent;
import net.minecraft.registry.Registry;
import net.minecraft.registry.Registries;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;




public class UniCraft implements ModInitializer {

    public static final String MODID = "unicraft";
    public static final String MOD_ID = "unicraft";

    // звук регистрации
    public static SoundEvent SOUND_CHARGE;
    public static SoundEvent SOUND_FIRE;
    public static SoundEvent SOUND_DRY;
    public static SoundEvent SOUND_HIT;

    @Override
    public void onInitialize() {
        registerSounds();
        registerLeftClickBlock();
        ModItems.register();

        ModItems.register();

        // серверный тик: обновляем FreezeManager
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            FreezeManager.tick(server);        // если уже есть
            ChargingManager.tick(server);      // добавляем тик для зарядки
        });

        // очистка при отключении игроков
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler.player != null) {
                FreezeManager.unfreeze(handler.player.getUuid());
                ChargingManager.unfreeze(handler.player.getUuid());
            }
        });
        // остальная инициализация (регистрация айтема, пакетов и т.д.) — оставь как есть
    }

    private void registerSounds() {
        SOUND_CHARGE = registerSound("blaster.charge");
        SOUND_FIRE   = registerSound("blaster.fire");
        SOUND_DRY    = registerSound("blaster.dry");
        SOUND_HIT    = registerSound("blaster.hit");
    }

    public static SoundEvent registerSound(String name) {
        Identifier id = new Identifier(MOD_ID, name);
        SoundEvent se = SoundEvent.of(id);
        return Registry.register(Registries.SOUND_EVENT, id, se);
    }


    private void registerLeftClickBlock() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            // запрещаем любую левую атаку, если в главной или в оффхенд — наш бластер
            if (player.getMainHandStack().getItem() instanceof BlasterItem || player.getOffHandStack().getItem() instanceof BlasterItem) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
    }
}
