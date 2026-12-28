package com.kirill.carworkbench.recipe;

import com.kirill.carworkbench.CarWorkbenchMod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
	private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, CarWorkbenchMod.MOD_ID);
	private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, CarWorkbenchMod.MOD_ID);

	/** Отдельный тип: обычный верстак ищет только minecraft:crafting, поэтому эти рецепты не видит, и наоборот. */
	public static final RegistryObject<RecipeType<CarCraftingRecipe>> CAR_CRAFTING = TYPES.register("car_crafting",
			() -> RecipeType.simple(new ResourceLocation(CarWorkbenchMod.MOD_ID, "car_crafting")));
	public static final RegistryObject<RecipeSerializer<CarCraftingRecipe>> CAR_CRAFTING_SERIALIZER = SERIALIZERS.register("car_crafting",
			CarCraftingRecipe.Serializer::new);

	private ModRecipes() {
	}

	public static void initialize(IEventBus modBus) {
		TYPES.register(modBus);
		SERIALIZERS.register(modBus);
	}
}
