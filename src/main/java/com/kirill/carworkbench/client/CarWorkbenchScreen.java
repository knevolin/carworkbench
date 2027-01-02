package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.menu.CarWorkbenchMenu;
import com.kirill.carworkbench.menu.WorkbenchLayout;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class CarWorkbenchScreen extends AbstractContainerScreen<CarWorkbenchMenu> {
	/** Окно шире 256 пикселей, поэтому размер текстуры указывается явно. */
	private static final int TEXTURE_WIDTH = 512;
	private static final int TEXTURE_HEIGHT = 256;

	private final ResourceLocation texture;

	public CarWorkbenchScreen(CarWorkbenchMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		WorkbenchLayout layout = menu.layout();
		texture = new ResourceLocation(CarWorkbenchMod.MOD_ID, "textures/gui/" + layout.texture + ".png");
		imageWidth = layout.imageWidth;
		imageHeight = layout.imageHeight;
		if (layout == WorkbenchLayout.LARGE) {
			// Высоты едва хватает, поэтому подпись инвентаря стоит слева от него, а не сверху.
			titleLabelY = 4;
			inventoryLabelX = titleLabelX;
			inventoryLabelY = layout.inventoryY;
		} else {
			inventoryLabelX = layout.inventoryX;
			inventoryLabelY = layout.inventoryY - 11;
		}
	}

	/** Вызывается при открытии и при каждом изменении размера окна игры. Если верстак не помещается, временно уменьшает масштаб интерфейса. */
	@Override
	protected void init() {
		Window window = minecraft.getWindow();
		int scale = (int) window.getGuiScale();
		while (scale > 1 && (window.getGuiScaledWidth() < imageWidth || window.getGuiScaledHeight() < imageHeight)) {
			window.setGuiScale(--scale);
		}
		width = window.getGuiScaledWidth();
		height = window.getGuiScaledHeight();
		super.init();
	}

	/** Окно закрыто: возвращает масштаб из настроек. */
	@Override
	public void removed() {
		super.removed();
		Window window = minecraft.getWindow();
		window.setGuiScale(window.calculateScale(minecraft.options.guiScale().get(), minecraft.isEnforceUnicode()));
	}

	/** В творческом режиме стопку можно протянуть по всей сетке, но больше 128 ячеек за раз сервер не примет. */
	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return quickCraftSlots.size() >= CarWorkbenchMenu.MAX_CHANGED_SLOTS || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, TEXTURE_WIDTH, TEXTURE_HEIGHT);
	}
}
