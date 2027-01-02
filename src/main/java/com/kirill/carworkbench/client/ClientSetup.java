package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.entity.ModEntities;
import com.kirill.carworkbench.menu.ModMenus;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Загружается только на клиенте: на выделенном сервере классов экрана нет. */
@Mod.EventBusSubscriber(modid = CarWorkbenchMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
	private ClientSetup() {
	}

	@SubscribeEvent
	public static void onClientSetup(FMLClientSetupEvent event) {
		event.enqueueWork(() -> {
			MenuScreens.register(ModMenus.CAR_WORKBENCH.get(), CarWorkbenchScreen::new);
			MenuScreens.register(ModMenus.LARGE_CAR_WORKBENCH.get(), CarWorkbenchScreen::new);
		});
	}

	@SubscribeEvent
	public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerEntityRenderer(ModEntities.CAR.get(), CarRenderer::new);
		event.registerEntityRenderer(ModEntities.TOW_TRUCK.get(), TowTruckRenderer::new);
	}
}
