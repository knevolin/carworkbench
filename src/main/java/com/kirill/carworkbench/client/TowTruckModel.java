package com.kirill.carworkbench.client;

import com.kirill.carworkbench.entity.TowTruckEntity;

import org.joml.Vector3f;

/**
 * Форма эвакуатора по образцу LEGO Technic 42128. Собрана из тех же простых тел, что и легковая машина, перед в сторону +Z.
 * Без колёс лежит на земле. Плитки – из textures/entity/tow_truck.png.
 */
final class TowTruckModel {
	private static final int WHITE = 0, ORANGE = 1, DARK_ORANGE = 2, BLUE = 3, GRAY = 4, STEEL = 5, STEEL_DARK = 6, BLACK = 7;
	private static final int CHROME = 8, HEADLIGHT = 9, TAILLIGHT = 10, GRILLE = 11, STRIPES = 12, ART = 13, BEACON = 14, FLAMES = 15;

	/** Вокруг осей вырезы. */
	private static final float[] AXLES = axles();
	/** Высота середины колёс. */
	static final float HUB_Y = 0.3F;
	private static final float ARCH = 0.53F;

	static final CarModel BOTTOM = bottom();
	static final CarModel CHASSIS = chassis();
	/** Номера колёс те же, что в TowTruckEntity. */
	static final CarModel[] WHEELS = wheels();
	static final CarModel BODY = body();
	static final float HOOD_HINGE_Y = 1.66F, HOOD_HINGE_Z = 2.26F;
	static final CarModel HOOD = hood();
	static final CarModel ENGINE = engine();
	/** Середина руля. Сам руль и сиденья рисуются из CarModel, только крупнее. */
	static final Vector3f STEERING_CENTER = new Vector3f(TowTruckEntity.seatX(TowTruckEntity.DRIVER_SEAT), 1.46F, 1.80F);
	static final CarModel STEERING_COLUMN = steeringColumn();
	/** Подставки под сиденья: номера те же, что в TowTruckEntity. */
	static final float SEAT_BASE = 0.655F;
	static final CarModel[] SEAT_BASES = {seatBase(0), seatBase(1)};
	/** Стёкла. Цвет берётся из картинки легковой: в ней он прозрачный. */
	static final CarModel WINDSHIELD = windshield();
	static final CarModel[] SIDE_WINDOWS = {sideWindow(0), sideWindow(1)};
	static final CarModel BOOM = boom();
	/** Конец стрелы выдвигается вдоль неё на столько: вниз-вверх и назад. */
	static final float TIP_SLIDE_Y = 0.083F, TIP_SLIDE_Z = -0.95F;
	static final CarModel BOOM_TIP = boomTip();
	/** Верх цепи при задвинутой стреле и длина цепи у поднятого и опущенного крюка. */
	static final float CHAIN_Y = 3.08F, CHAIN_Z = -3.72F, CHAIN_SHORT = 0.86F, CHAIN_LONG = 2.75F, LINK = 0.11F;
	/** Звенья повёрнуты через одно. Звено и крюк нарисованы от своей верхней точки. */
	static final CarModel[] CHAIN_LINKS = {chainLink(true), chainLink(false)};
	static final CarModel HOOK = hook();

	private TowTruckModel() {
	}

	private static float[] axles() {
		float[] axles = new float[TowTruckEntity.AXLES_COUNT];
		for (int axle = 0; axle < axles.length; axle++) {
			axles[axle] = TowTruckEntity.axleZ(axle);
		}
		return axles;
	}

	private static CarModel[] wheels() {
		CarModel[] wheels = new CarModel[TowTruckEntity.WHEELS_COUNT];
		for (int wheel = 0; wheel < wheels.length; wheel++) {
			wheels[wheel] = wheel(wheel);
		}
		return wheels;
	}

	/** Борт от одного места до другого, но с вырезами под колёса. */
	private static void skirt(CarModel m, int tile, float x0, float x1, float y0, float y1, float back, float front) {
		float from = back;
		for (int i = AXLES.length - 1; i >= 0; i--) {
			if (AXLES[i] + ARCH <= from || AXLES[i] - ARCH >= front) {
				continue;
			}
			if (AXLES[i] - ARCH > from) {
				m.sides(tile, x0, x1, y0, y1, from, AXLES[i] - ARCH);
			}
			from = AXLES[i] + ARCH;
		}
		if (from < front) {
			m.sides(tile, x0, x1, y0, y1, from, front);
		}
	}

	private static CarModel bottom() {
		CarModel m = new CarModel();
		m.box(STEEL_DARK, -0.92F, 0.92F, 0.12F, 0.26F, -3.95F, 3.95F);
		skirt(m, STEEL_DARK, 0.92F, 1.4F, 0.12F, 0.26F, -3.95F, 3.95F);
		// Две продольные балки и поперечины.
		m.sides(STEEL, 0.5F, 0.72F, 0, 0.12F, -3.95F, 3.95F);
		m.sides(STEEL, 0.5F, 0.72F, 0.26F, 0.34F, -3.95F, 3.95F);
		for (float z : new float[] {-3.9F, -2.72F, -1.57F, -0.3F, 1.0F, 2.25F, 3.7F}) {
			m.box(STEEL, -0.5F, 0.5F, 0.26F, 0.34F, z, z + 0.2F);
			m.sides(GRAY, 0.56F, 0.66F, 0.34F, 0.36F, z + 0.05F, z + 0.15F);
		}
		return m;
	}

	/** Вал вдоль машины и четыре оси посередине вырезов. На концах осей – ступицы для колёс. */
	private static CarModel chassis() {
		CarModel m = new CarModel();
		m.box(GRAY, -0.06F, 0.06F, HUB_Y - 0.06F, HUB_Y + 0.06F, AXLES[AXLES.length - 1], AXLES[0]);
		for (float z : AXLES) {
			m.box(GRAY, -1.26F, 1.26F, HUB_Y - 0.065F, HUB_Y + 0.065F, z - 0.065F, z + 0.065F);
			m.box(STEEL_DARK, -0.2F, 0.2F, HUB_Y - 0.13F, HUB_Y + 0.15F, z - 0.19F, z + 0.19F);
			m.sides(BLACK, 0.98F, 1.32F, HUB_Y - 0.14F, HUB_Y + 0.14F, z - 0.14F, z + 0.14F);
			m.sides(CHROME, 1.32F, 1.36F, HUB_Y - 0.07F, HUB_Y + 0.07F, z - 0.07F, z + 0.07F);
		}
		return m;
	}

	/** Широкая шина и светлый диск с восемью болтами. Низ шины на WHEELS_LIFT ниже рамы: поднятая машина стоит ровно на земле. */
	private static CarModel wheel(int wheel) {
		CarModel m = new CarModel();
		float side = Math.signum(TowTruckEntity.wheelX(wheel));
		float z = TowTruckEntity.wheelZ(wheel);
		m.cylinder(BLACK, side * 1.04F, side * 1.42F, HUB_Y, z, HUB_Y + TowTruckEntity.WHEELS_LIFT);
		m.cylinder(CHROME, side * 1.03F, side * 1.43F, HUB_Y, z, 0.31F);
		m.cylinder(STEEL_DARK, side * 1.42F, side * 1.445F, HUB_Y, z, 0.10F);
		for (int bolt = 0; bolt < 8; bolt++) {
			double angle = 2 * Math.PI * bolt / 8;
			float y = HUB_Y + 0.21F * (float) Math.cos(angle);
			float boltZ = z + 0.21F * (float) Math.sin(angle);
			m.box(STEEL_DARK, side * 1.42F, side * 1.44F, y - 0.028F, y + 0.028F, boltZ - 0.028F, boltZ + 0.028F);
		}
		return m;
	}

	private static CarModel body() {
		CarModel m = new CarModel();
		platform(m);
		cab(m);
		nose(m);
		return m;
	}

	/** Оранжевая платформа, на которую потом встанет кран. */
	private static void platform(CarModel m) {
		m.sides(ORANGE, 1.38F, 1.46F, 0.98F, 1.40F, -3.74F, 0.40F);
		m.sides(DARK_ORANGE, 1.46F, 1.475F, 1.02F, 1.08F, -3.74F, 0.40F);
		skirt(m, ORANGE, 1.38F, 1.46F, 0.30F, 0.98F, -3.74F, 0.40F);
		m.box(STEEL_DARK, -1.38F, 1.38F, 1.30F, 1.39F, -3.88F, 0.40F);
		m.sides(WHITE, 1.34F, 1.48F, 1.40F, 1.46F, -3.9F, 0.40F);
		// Основание крана.
		m.box(STEEL, -0.55F, 0.55F, 1.39F, 1.46F, -1.05F, 0.05F);
		m.box(BLACK, -0.35F, 0.35F, 1.46F, 1.50F, -0.85F, -0.15F);
		// Зад: чёрно-жёлтые углы, фонари, бампер.
		m.sides(STRIPES, 1.22F, 1.49F, 0.30F, 1.40F, -3.95F, -3.73F);
		m.box(ORANGE, -1.22F, 1.22F, 0.62F, 1.40F, -3.94F, -3.88F);
		m.sides(TAILLIGHT, 0.86F, 1.14F, 0.86F, 1.16F, -3.97F, -3.94F);
		m.box(STEEL, -1.22F, 1.22F, 0.34F, 0.60F, -3.96F, -3.84F);
		button(m, TowTruckEntity.BUTTON_UP_Z, true);
		button(m, TowTruckEntity.BUTTON_DOWN_Z, false);
		// Ящики с инструментом перед задними колёсами.
		m.sides(BLACK, 1.46F, 1.47F, 0.40F, 0.92F, 0.0F, 0.02F);
		m.sides(CHROME, 1.46F, 1.485F, 0.64F, 0.70F, 0.08F, 0.24F);
	}

	/** Кабина с пустыми окнами и спальный отсек за ней. Внутри пусто: там будут сиденья. */
	private static void cab(CarModel m) {
		m.sides(ORANGE, 1.28F, 1.38F, 0.80F, 1.25F, 0.42F, 2.24F);
		m.sides(WHITE, 1.28F, 1.38F, 1.25F, 1.60F, 1.24F, 2.24F);
		m.sides(WHITE, 1.28F, 1.38F, 1.25F, 2.62F, 0.42F, 1.24F);
		m.sides(ART, 1.38F, 1.39F, 1.40F, 2.50F, 0.50F, 1.14F);
		m.sides(BLUE, 1.38F, 1.392F, 1.22F, 1.29F, 0.42F, 2.24F);
		// Стойка, верх над окном, щели двери и ручка.
		m.sides(WHITE, 1.28F, 1.38F, 1.60F, 2.62F, 2.12F, 2.24F);
		m.sides(WHITE, 1.28F, 1.38F, 2.46F, 2.62F, 1.24F, 2.12F);
		m.sides(BLACK, 1.38F, 1.394F, 0.82F, 1.60F, 1.36F, 1.385F);
		m.sides(BLACK, 1.38F, 1.394F, 0.82F, 1.60F, 2.14F, 2.165F);
		m.sides(CHROME, 1.38F, 1.41F, 1.42F, 1.47F, 1.44F, 1.62F);
		// Задняя стенка, перегородка к мотору и крыша.
		m.box(WHITE, -1.28F, 1.28F, 0.36F, 2.62F, 0.42F, 0.50F);
		m.box(BLACK, -1.28F, 1.28F, 0.36F, 1.60F, 2.16F, 2.24F);
		m.frustum(WHITE, 2.62F, 2.78F, new float[] {-1.38F, 1.38F, 0.42F, 2.26F}, new float[] {-1.26F, 1.26F, 0.50F, 2.10F});
		m.box(BLUE, -1.30F, 1.30F, 2.50F, 2.62F, 2.24F, 2.36F);
		// Середина лобового окна и зеркала.
		m.box(WHITE, -0.04F, 0.04F, 1.60F, 2.62F, 2.16F, 2.24F);
		m.sides(BLACK, 1.44F, 1.62F, 1.72F, 2.16F, 2.16F, 2.22F);
		m.sides(GRAY, 1.36F, 1.46F, 1.90F, 1.95F, 2.17F, 2.21F);
		// Маячки и гудки на крыше.
		m.box(GRAY, -0.80F, 0.80F, 2.78F, 2.82F, 0.80F, 1.06F);
		m.sides(BEACON, 0.22F, 0.74F, 2.82F, 2.94F, 0.84F, 1.02F);
		for (int side : new int[] {-1, 1}) {
			tube(m, CHROME, new Vector3f(side * 0.5F, 2.85F, 1.30F), new Vector3f(side * 0.5F, 2.85F, 1.98F), 0.055F);
			// Труба, её загнутый верх и топливный бак с хомутами.
			tube(m, GRAY, new Vector3f(side * 1.46F, 0.80F, 1.25F), new Vector3f(side * 1.46F, 2.98F, 1.25F), 0.085F);
			tube(m, STEEL, new Vector3f(side * 1.46F, 1.35F, 1.25F), new Vector3f(side * 1.46F, 2.10F, 1.25F), 0.105F);
			tube(m, GRAY, new Vector3f(side * 1.46F, 2.95F, 1.27F), new Vector3f(side * 1.46F, 3.06F, 1.08F), 0.08F);
			tube(m, GRAY, new Vector3f(side * 1.20F, 0.56F, 0.50F), new Vector3f(side * 1.20F, 0.56F, 2.20F), 0.235F);
			for (float z : new float[] {0.75F, 1.90F}) {
				tube(m, STEEL_DARK, new Vector3f(side * 1.20F, 0.56F, z), new Vector3f(side * 1.20F, 0.56F, z + 0.08F), 0.25F);
			}
		}
	}

	private static CarModel windshield() {
		CarModel m = new CarModel();
		for (int side : new int[] {-1, 1}) {
			// Две половины по сторонам от средней стойки.
			m.quad(CarModel.GLASS, new Vector3f(0, 2, 1), new Vector3f(side * 0.04F, 1.60F, 2.20F), new Vector3f(side * 1.28F, 1.60F, 2.20F), new Vector3f(side * 1.28F, 2.62F, 2.20F), new Vector3f(side * 0.04F, 2.62F, 2.20F));
		}
		return m;
	}

	private static CarModel sideWindow(int window) {
		CarModel m = new CarModel();
		float x = Math.signum(TowTruckEntity.seatX(window)) * 1.33F;
		m.quad(CarModel.GLASS, new Vector3f(0, 2, 1.5F), new Vector3f(x, 1.60F, 1.24F), new Vector3f(x, 1.60F, 2.12F), new Vector3f(x, 2.46F, 2.12F), new Vector3f(x, 2.46F, 1.24F));
		return m;
	}

	/** Капот: белый верх с синей полосой и боковины с молниями, между решёткой и кабиной. */
	private static CarModel hood() {
		CarModel m = new CarModel();
		m.sides(FLAMES, 0.84F, 0.92F, 1.23F, 1.60F, 2.25F, 3.83F);
		m.frustum(WHITE, 1.60F, 1.74F, new float[] {-0.92F, 0.92F, 2.25F, 3.83F}, new float[] {-0.78F, 0.78F, 2.25F, 3.80F});
		m.box(BLUE, -0.10F, 0.10F, 1.74F, 1.75F, 2.25F, 3.78F);
		return m;
	}

	/** Нос без капота, моторный отсек открыт сверху: решётка, широкие крылья, фары и бампер. */
	private static void nose(CarModel m) {
		m.sides(ORANGE, 0.84F, 0.92F, 0.36F, 1.22F, 2.24F, 3.84F);
		m.sides(BLUE, 0.92F, 0.93F, 1.17F, 1.22F, 2.24F, 3.84F);
		// Крыло над передним колесом: верх и два скоса.
		m.sides(ORANGE, 0.92F, 1.44F, 1.06F, 1.16F, 2.56F, 3.44F);
		for (int side : new int[] {-1, 1}) {
			fender(m, side, 2.56F, 2.26F);
			fender(m, side, 3.44F, 3.80F);
		}
		m.box(GRAY, -0.86F, 0.86F, 0.46F, 1.70F, 3.84F, 3.92F);
		m.decal(GRILLE, 0.74F, 0.54F, 1.62F, 3.925F);
		m.sides(GRAY, 0.92F, 1.32F, 0.66F, 1.02F, 3.70F, 3.86F);
		m.sides(HEADLIGHT, 0.97F, 1.27F, 0.71F, 0.97F, 3.86F, 3.88F);
		m.box(GRAY, -1.46F, 1.46F, 0.12F, 0.44F, 3.82F, 3.99F);
		m.sides(BEACON, 1.20F, 1.40F, 0.24F, 0.33F, 3.99F, 4.0F);
	}

	/** Скос крыла: от верха у колеса вниз. */
	private static void fender(CarModel m, int side, float top, float end) {
		Vector3f[] c = new Vector3f[8];
		for (int k = 0; k < 8; k++) {
			float x = side * (k < 4 ? 0.92F : 1.44F);
			boolean atTop = k % 4 == 0 || k % 4 == 3;
			boolean upper = k % 4 >= 2;
			c[k] = new Vector3f(x, (atTop ? 1.06F : 0.62F) + (upper ? 0.10F : 0), atTop ? top : end);
		}
		m.solid(ORANGE, c);
	}

	/** Большой двигатель над передней осью: блок, красная крышка, четыре цилиндра, как в рецепте, и вентилятор к решётке. Не выше закрытого капота. */
	private static CarModel engine() {
		CarModel m = new CarModel();
		m.box(STEEL_DARK, -0.34F, 0.34F, 0.34F, 0.58F, 2.46F, 3.50F);
		m.box(STEEL, -0.44F, 0.44F, 0.58F, 1.10F, 2.40F, 3.56F);
		m.box(TAILLIGHT, -0.38F, 0.38F, 1.10F, 1.24F, 2.44F, 3.52F);
		for (int cylinder = 0; cylinder < 4; cylinder++) {
			float z = 2.56F + cylinder * 0.28F;
			tube(m, CHROME, new Vector3f(0, 1.24F, z), new Vector3f(0, 1.44F, z), 0.11F);
			tube(m, STEEL_DARK, new Vector3f(0, 1.44F, z), new Vector3f(0, 1.48F, z), 0.07F);
			// Выпускные трубки по бокам блока.
			m.sides(GRAY, 0.44F, 0.56F, 0.92F, 1.0F, z - 0.04F, z + 0.04F);
		}
		m.sides(GRAY, 0.56F, 0.64F, 0.90F, 1.02F, 2.46F, 3.50F);
		m.box(STEEL_DARK, -0.06F, 0.06F, 0.84F, 0.96F, 3.56F, 3.66F);
		m.box(BLACK, -0.36F, 0.36F, 0.86F, 0.94F, 3.66F, 3.70F);
		m.box(BLACK, -0.04F, 0.04F, 0.54F, 1.26F, 3.665F, 3.705F);
		return m;
	}

	private static CarModel steeringColumn() {
		CarModel m = new CarModel();
		float x = STEERING_CENTER.x;
		tube(m, STEEL_DARK, new Vector3f(x, 0.34F, 2.08F), new Vector3f(x, 1.43F, 1.84F), 0.04F);
		return m;
	}

	private static CarModel seatBase(int seat) {
		CarModel m = new CarModel();
		float x = TowTruckEntity.seatX(seat);
		float z = TowTruckEntity.seatZ(seat);
		m.box(STEEL_DARK, x - 0.24F, x + 0.24F, 0.34F, SEAT_BASE, z - 0.24F, z + 0.24F);
		m.box(BLACK, x - 0.27F, x + 0.27F, 0.34F, 0.40F, z - 0.27F, z + 0.27F);
		return m;
	}

	/** Кран той же формы, что в рецепте: основание, колено, стрела назад и поршни. Выдвижной конец, цепь и крюк отдельно: они движутся. */
	private static CarModel boom() {
		CarModel m = new CarModel();
		tube(m, STEEL, new Vector3f(0, 1.47F, -0.5F), new Vector3f(0, 1.62F, -0.5F), 0.4F);
		m.box(BLUE, -0.24F, 0.24F, 1.62F, 2.0F, -0.78F, -0.24F);
		m.sides(STRIPES, 0.24F, 0.25F, 1.64F, 1.78F, -0.74F, -0.28F);
		beam(m, BLUE, 0.17F, 0.13F, 1.9F, -0.45F, 2.95F, -1.15F);
		m.cylinder(GRAY, -0.22F, 0.22F, 2.95F, -1.15F, 0.17F);
		beam(m, BLUE, 0.15F, 0.12F, 2.95F, -1.15F, 3.12F, -3.0F);
		// Поршни: цилиндр и светлый шток.
		for (int side : new int[] {-1, 1}) {
			float x = side * 0.11F;
			tube(m, BEACON, new Vector3f(x, 1.78F, -0.76F), new Vector3f(x, 2.25F, -1.0F), 0.065F);
			tube(m, CHROME, new Vector3f(x, 2.25F, -1.0F), new Vector3f(x, 2.75F, -1.22F), 0.035F);
		}
		tube(m, BEACON, new Vector3f(0, 2.45F, -0.98F), new Vector3f(0, 2.72F, -1.5F), 0.075F);
		tube(m, CHROME, new Vector3f(0, 2.72F, -1.5F), new Vector3f(0, 2.98F, -2.0F), 0.04F);
		return m;
	}

	private static CarModel boomTip() {
		CarModel m = new CarModel();
		beam(m, WHITE, 0.10F, 0.08F, 3.028F, -2.0F, 3.18F, -3.7F);
		m.cylinder(BLACK, -0.12F, 0.12F, 3.18F, CHAIN_Z, 0.12F);
		return m;
	}

	private static CarModel chainLink(boolean wide) {
		CarModel m = new CarModel();
		float x = wide ? 0.035F : 0.012F;
		float z = wide ? 0.012F : 0.035F;
		m.box(STEEL_DARK, -x, x, -LINK, 0, -z, z);
		return m;
	}

	private static CarModel hook() {
		CarModel m = new CarModel();
		m.box(ORANGE, -0.07F, 0.07F, -0.14F, 0, -0.07F, 0.07F);
		m.box(GRAY, -0.03F, 0.03F, -0.30F, -0.14F, -0.03F, 0.03F);
		m.box(GRAY, -0.03F, 0.03F, -0.36F, -0.30F, -0.17F, 0.03F);
		m.box(GRAY, -0.03F, 0.03F, -0.30F, -0.22F, -0.17F, -0.11F);
		return m;
	}

	/** Кнопка со стрелкой на обоих бортах. */
	private static void button(CarModel m, float z, boolean up) {
		float y = TowTruckEntity.BUTTONS_Y;
		m.sides(STEEL_DARK, 1.46F, 1.48F, y - 0.16F, y + 0.16F, z - 0.16F, z + 0.16F);
		m.sides(up ? BLUE : TAILLIGHT, 1.48F, 1.495F, y - 0.13F, y + 0.13F, z - 0.13F, z + 0.13F);
		float tip = up ? y + 0.09F : y - 0.09F;
		float base = up ? y - 0.07F : y + 0.07F;
		for (int side : new int[] {-1, 1}) {
			float x = side * 1.498F;
			m.quad(WHITE, new Vector3f(0, y, z), new Vector3f(x, base, z - 0.09F), new Vector3f(x, base, z + 0.09F), new Vector3f(x, tip, z), new Vector3f(x, tip, z));
		}
	}

	/** Наклонный брус посередине машины: половина ширины, половина толщины, высота и место по длине начала и конца. */
	private static void beam(CarModel m, int tile, float halfWidth, float half, float y0, float z0, float y1, float z1) {
		float length = (float) Math.hypot(y1 - y0, z1 - z0);
		float dy = -(z1 - z0) / length * half;
		float dz = (y1 - y0) / length * half;
		Vector3f[] c = new Vector3f[8];
		for (int k = 0; k < 8; k++) {
			boolean end = k % 4 == 1 || k % 4 == 2;
			int up = k % 4 >= 2 ? 1 : -1;
			c[k] = new Vector3f(k < 4 ? -halfWidth : halfWidth, (end ? y1 : y0) + up * dy, (end ? z1 : z0) + up * dz);
		}
		m.solid(tile, c);
	}

	/** Круглая труба между двумя точками, 12 граней. */
	private static void tube(CarModel m, int tile, Vector3f from, Vector3f to, float radius) {
		int sides = 12;
		Vector3f axis = new Vector3f(to).sub(from).normalize();
		Vector3f across = new Vector3f(1, 0, 0);
		Vector3f up = new Vector3f(axis).cross(across).normalize();
		Vector3f[][] rings = new Vector3f[2][sides];
		for (int i = 0; i < sides; i++) {
			double angle = 2 * Math.PI * i / sides;
			Vector3f offset = new Vector3f(across).mul(radius * (float) Math.cos(angle)).add(new Vector3f(up).mul(radius * (float) Math.sin(angle)));
			rings[0][i] = new Vector3f(from).add(offset);
			rings[1][i] = new Vector3f(to).add(offset);
		}
		Vector3f center = new Vector3f(from).add(to).mul(0.5F);
		for (int i = 0; i < sides; i++) {
			int next = (i + 1) % sides;
			m.quad(tile, center, rings[0][i], rings[0][next], rings[1][next], rings[1][i]);
		}
		for (int end = 0; end < 2; end++) {
			for (int i = 0; i < sides; i += 2) {
				m.quad(tile, center, new Vector3f(end == 0 ? from : to), rings[end][i], rings[end][i + 1], rings[end][(i + 2) % sides]);
			}
		}
	}
}
