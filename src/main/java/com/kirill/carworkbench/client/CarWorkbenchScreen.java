package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.menu.CarWorkbenchMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class CarWorkbenchScreen extends AbstractContainerScreen<CarWorkbenchMenu> {
	private static final ResourceLocation TEXTURE = new ResourceLocation(CarWorkbenchMod.MOD_ID, "textures/gui/car_workbench.png");
	/** Окно шире 256 пикселей, поэтому размер текстуры указывается явно. */
	private static final int TEXTURE_WIDTH = 512;
	private static final int TEXTURE_HEIGHT = 256;

	public CarWorkbenchScreen(CarWorkbenchMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = CarWorkbenchMenu.IMAGE_WIDTH;
		imageHeight = CarWorkbenchMenu.IMAGE_HEIGHT;
		inventoryLabelX = CarWorkbenchMenu.INVENTORY_X;
		inventoryLabelY = CarWorkbenchMenu.INVENTORY_Y - 11;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(TEXTURE, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, TEXTURE_WIDTH, TEXTURE_HEIGHT);
	}
}
