package com.kirill.carworkbench.recipe;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.kirill.carworkbench.item.ModItems;

import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/** Рецепт с формой до 20x8. Всё, что не больше 12x4, собирается на обоих верстаках, остальное – только на большом. */
public class CarCraftingRecipe implements Recipe<CraftingContainer> {
	public static final int MAX_WIDTH = 20;
	public static final int MAX_HEIGHT = 8;

	private final ResourceLocation id;
	private final int width;
	private final int height;
	private final NonNullList<Ingredient> ingredients;
	private final ItemStack result;

	public CarCraftingRecipe(ResourceLocation id, int width, int height, NonNullList<Ingredient> ingredients, ItemStack result) {
		this.id = id;
		this.width = width;
		this.height = height;
		this.ingredients = ingredients;
		this.result = result;
	}

	/** Шаблон можно выложить в любом месте сетки. */
	@Override
	public boolean matches(CraftingContainer grid, Level level) {
		for (int left = 0; left <= grid.getWidth() - width; left++) {
			for (int top = 0; top <= grid.getHeight() - height; top++) {
				if (matchesAt(grid, left, top)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Проверяет всю сетку: вне шаблона и в его пробелах должно быть пусто. */
	private boolean matchesAt(CraftingContainer grid, int left, int top) {
		for (int x = 0; x < grid.getWidth(); x++) {
			for (int y = 0; y < grid.getHeight(); y++) {
				int column = x - left;
				int row = y - top;
				boolean inside = column >= 0 && column < width && row >= 0 && row < height;
				Ingredient expected = inside ? ingredients.get(column + row * width) : Ingredient.EMPTY;
				if (!expected.test(grid.getItem(x + y * grid.getWidth()))) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
		return result.copy();
	}

	@Override
	public boolean canCraftInDimensions(int gridWidth, int gridHeight) {
		return gridWidth >= width && gridHeight >= height;
	}

	@Override
	public ItemStack getResultItem(RegistryAccess registries) {
		return result;
	}

	@Override
	public NonNullList<Ingredient> getIngredients() {
		return ingredients;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	/** Книга рецептов знает только ванильные виды крафта, поэтому эти рецепты в неё не попадают. */
	@Override
	public boolean isSpecial() {
		return true;
	}

	@Override
	public ItemStack getToastSymbol() {
		return new ItemStack(ModItems.CAR_WORKBENCH.get());
	}

	@Override
	public ResourceLocation getId() {
		return id;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return ModRecipes.CAR_CRAFTING_SERIALIZER.get();
	}

	@Override
	public RecipeType<?> getType() {
		return ModRecipes.CAR_CRAFTING.get();
	}

	/** Читает рецепт из JSON и передаёт его клиенту по сети. */
	public static class Serializer implements RecipeSerializer<CarCraftingRecipe> {
		private static final char EMPTY_CELL = ' ';

		@Override
		public CarCraftingRecipe fromJson(ResourceLocation id, JsonObject json) {
			Map<Character, Ingredient> key = readKey(GsonHelper.getAsJsonObject(json, "key"));
			String[] pattern = trim(readPattern(GsonHelper.getAsJsonArray(json, "pattern")));
			int width = pattern[0].length();
			int height = pattern.length;

			NonNullList<Ingredient> ingredients = NonNullList.withSize(width * height, Ingredient.EMPTY);
			Set<Character> unused = new HashSet<>(key.keySet());
			for (int cell = 0; cell < ingredients.size(); cell++) {
				char symbol = pattern[cell / width].charAt(cell % width);
				if (symbol == EMPTY_CELL) {
					continue;
				}
				Ingredient ingredient = key.get(symbol);
				if (ingredient == null) {
					throw new JsonSyntaxException("Pattern references symbol '" + symbol + "' but it's not defined in the key");
				}
				unused.remove(symbol);
				ingredients.set(cell, ingredient);
			}
			if (!unused.isEmpty()) {
				throw new JsonSyntaxException("Key defines symbols that aren't used in pattern: " + unused);
			}
			return new CarCraftingRecipe(id, width, height, ingredients, ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")));
		}

		private static Map<Character, Ingredient> readKey(JsonObject json) {
			Map<Character, Ingredient> key = new HashMap<>();
			for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
				String symbol = entry.getKey();
				if (symbol.length() != 1 || symbol.charAt(0) == EMPTY_CELL) {
					throw new JsonSyntaxException("Invalid key entry: '" + symbol + "' must be one character and not a space");
				}
				key.put(symbol.charAt(0), Ingredient.fromJson(entry.getValue(), false));
			}
			return key;
		}

		private static String[] readPattern(JsonArray json) {
			if (json.isEmpty() || json.size() > MAX_HEIGHT) {
				throw new JsonSyntaxException("Invalid pattern: must have 1 to " + MAX_HEIGHT + " rows");
			}
			String[] pattern = new String[json.size()];
			for (int row = 0; row < pattern.length; row++) {
				pattern[row] = GsonHelper.convertToString(json.get(row), "pattern[" + row + "]");
				if (pattern[row].length() > MAX_WIDTH) {
					throw new JsonSyntaxException("Invalid pattern: at most " + MAX_WIDTH + " columns are allowed");
				}
				if (pattern[row].length() != pattern[0].length()) {
					throw new JsonSyntaxException("Invalid pattern: each row must be the same width");
				}
			}
			return pattern;
		}

		/** Убирает пустые строки и столбцы по краям: иначе шаблон нельзя было бы сдвинуть вплотную к краю сетки. */
		private static String[] trim(String[] pattern) {
			int left = MAX_WIDTH;
			int right = -1;
			int top = MAX_HEIGHT;
			int bottom = -1;
			for (int row = 0; row < pattern.length; row++) {
				for (int column = 0; column < pattern[row].length(); column++) {
					if (pattern[row].charAt(column) != EMPTY_CELL) {
						left = Math.min(left, column);
						right = Math.max(right, column);
						top = Math.min(top, row);
						bottom = row;
					}
				}
			}
			if (bottom < 0) {
				throw new JsonSyntaxException("Invalid pattern: empty pattern not allowed");
			}
			String[] trimmed = new String[bottom - top + 1];
			for (int row = 0; row < trimmed.length; row++) {
				trimmed[row] = pattern[top + row].substring(left, right + 1);
			}
			return trimmed;
		}

		@Override
		public CarCraftingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
			int width = buffer.readVarInt();
			int height = buffer.readVarInt();
			NonNullList<Ingredient> ingredients = NonNullList.withSize(width * height, Ingredient.EMPTY);
			ingredients.replaceAll(empty -> Ingredient.fromNetwork(buffer));
			return new CarCraftingRecipe(id, width, height, ingredients, buffer.readItem());
		}

		@Override
		public void toNetwork(FriendlyByteBuf buffer, CarCraftingRecipe recipe) {
			buffer.writeVarInt(recipe.width);
			buffer.writeVarInt(recipe.height);
			recipe.ingredients.forEach(ingredient -> ingredient.toNetwork(buffer));
			buffer.writeItem(recipe.result);
		}
	}
}
