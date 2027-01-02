package com.kirill.carworkbench.client;

import java.util.ArrayList;
import java.util.List;

import com.kirill.carworkbench.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/**
 * Форма машины из простых тел. Единица – один блок, перед смотрит в сторону +Z.
 * Высоты записаны для машины на колёсах, а без них она лежит на земле: CarRenderer опускает её на GROUND.
 * Каждое тело красится одной плиткой 16x16 из textures/entity/car.png.
 */
final class CarModel {
	private static final int SILVER = 0, LIGHT = 1, DARK = 2, STEEL = 3, STEEL_DARK = 4, BLACK = 5, CHROME = 6, HEADLIGHT = 7;
	private static final int TAILLIGHT = 8, GRILLE = 9, PLATE = 10, AMBER = 11, RED = 12, LEATHER = 13, LEATHER_LIGHT = 14;
	/** Стёкла есть и у эвакуатора. */
	static final int GLASS = 15;
	/** Плиток в ряду текстуры. */
	private static final int TILES = 4;

	/** Низ рамы. */
	static final float GROUND = 0.2F;

	static final CarModel BOTTOM = bottom();
	static final CarModel AXLES = axles();
	/** Номера колёс те же, что в CarEntity. */
	static final CarModel[] WHEELS = {wheel(0), wheel(1), wheel(2), wheel(3)};
	/** Номера сидений те же, что в CarEntity. */
	static final CarModel[] SEATS = {seat(0), seat(1), seat(2), seat(3)};
	/** Руль вращается вокруг своей середины, ось наклонена к водителю. Перед смотрит в сторону +Z, значит левая сторона – это +X. */
	static final Vector3f STEERING_CENTER = new Vector3f(CarEntity.seatX(CarEntity.DRIVER_SEAT), 0.84F, 0.50F);
	private static final Tilted STEERING_PLANE = new Tilted(STEERING_CENTER, 30);
	static final Vector3f STEERING_AXIS = STEERING_PLANE.point(0, 0, 1).sub(STEERING_CENTER);
	static final CarModel STEERING_COLUMN = steeringColumn();
	static final CarModel STEERING_WHEEL = steeringWheel();
	/** Высота середины колёс. */
	static final float HUB_Y = 0.47F;
	static final CarModel ENGINE = engine();
	static final CarModel BODY = body();
	static final CarModel WINDSHIELD = windshield();
	static final CarModel REAR_WINDOW = rearWindow();
	/** Номера боковых стёкол те же, что в CarEntity. */
	static final CarModel[] SIDE_WINDOWS = {sideWindow(0), sideWindow(1), sideWindow(2), sideWindow(3)};
	/** Петли крышек у салона: высота и место по длине. */
	static final float HINGE_Y = 0.9F, HOOD_HINGE_Z = 0.78F, TRUNK_HINGE_Z = -1.12F;
	static final CarModel HOOD = lid(0.78F, 1.94F, 0.78F, 1.84F);
	static final CarModel TRUNK = lid(-1.94F, -1.12F, -1.86F, -1.12F);

	private record Quad(Vector3f[] corners, float[] u, float[] v, Vector3f normal) {
	}

	private final List<Quad> quads = new ArrayList<>();

	/** Ниже – общие заготовки: из них собран и эвакуатор, см. TowTruckModel. */
	CarModel() {
	}

	void render(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		for (Quad quad : quads) {
			for (int i = 0; i < 4; i++) {
				Vector3f corner = quad.corners[i];
				buffer.vertex(pose.pose(), corner.x, corner.y, corner.z).color(255, 255, 255, 255).uv(quad.u[i], quad.v[i])
						.overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), quad.normal.x, quad.normal.y, quad.normal.z).endVertex();
			}
		}
	}

	/** Железная рама той же формы, что в рецепте: с вырезами под четыре колеса. */
	private static CarModel bottom() {
		CarModel m = new CarModel();
		m.box(STEEL_DARK, -0.64F, 0.64F, 0.26F, 0.36F, -1.9F, 1.9F);
		for (float[] z : new float[][] {{-1.9F, -1.65F}, {-0.85F, 0.85F}, {1.65F, 1.9F}}) {
			m.sides(STEEL_DARK, 0.64F, 0.86F, 0.26F, 0.36F, z[0], z[1]);
		}
		// Балки снизу и сверху.
		m.sides(STEEL, 0.40F, 0.56F, GROUND, 0.26F, -1.9F, 1.9F);
		m.sides(STEEL, 0.40F, 0.56F, 0.36F, 0.42F, -1.9F, 1.9F);
		for (float z : new float[] {-1.86F, -0.6F, 0.44F, 1.7F}) {
			m.box(STEEL, -0.40F, 0.40F, 0.36F, 0.42F, z, z + 0.16F);
		}
		return m;
	}

	/** Две оси посередине вырезов под колёса и вал между ними. Лежат на балках дна, на концах осей – ступицы. */
	private static CarModel axles() {
		CarModel m = new CarModel();
		m.box(SILVER, -0.04F, 0.04F, 0.43F, 0.51F, -1.25F, 1.25F);
		for (float z : new float[] {-1.25F, 1.25F}) {
			m.box(SILVER, -0.80F, 0.80F, 0.425F, 0.515F, z - 0.045F, z + 0.045F);
			m.box(DARK, -0.13F, 0.13F, 0.42F, 0.60F, z - 0.13F, z + 0.13F);
			m.sides(BLACK, 0.76F, 0.85F, 0.36F, 0.58F, z - 0.11F, z + 0.11F);
			m.sides(CHROME, 0.85F, 0.88F, 0.42F, 0.52F, z - 0.05F, z + 0.05F);
		}
		return m;
	}

	/** Кожаное сиденье, как на картинке предмета: ножки, подушка, спинка с наклоном назад и подголовник. Задние не выходят за линию заднего окна. */
	private static CarModel seat(int seat) {
		CarModel m = new CarModel();
		float x = CarEntity.seatX(seat);
		float z = CarEntity.seatZ(seat);
		for (int side : new int[] {-1, 1}) {
			float leg = x + side * 0.165F;
			m.box(STEEL_DARK, leg - 0.015F, leg + 0.015F, 0.36F, 0.49F, z - 0.18F, z + 0.19F);
			// Светлые валики по краям подушки.
			float edge = x + side * 0.18F;
			m.box(LEATHER_LIGHT, edge - 0.025F, edge + 0.025F, 0.49F, 0.63F, z - 0.21F, z + 0.23F);
		}
		m.box(LEATHER, x - 0.18F, x + 0.18F, 0.48F, 0.60F, z - 0.22F, z + 0.24F);
		m.frustum(LEATHER, 0.50F, 0.92F, new float[] {x - 0.2F, x + 0.2F, z - 0.31F, z - 0.215F}, new float[] {x - 0.17F, x + 0.17F, z - 0.34F, z - 0.26F});
		m.box(CHROME, x - 0.05F, x + 0.05F, 0.91F, 0.96F, z - 0.31F, z - 0.29F);
		m.box(LEATHER_LIGHT, x - 0.1F, x + 0.1F, 0.95F, 1.04F, z - 0.335F, z - 0.265F);
		return m;
	}

	/** Руль перед левым передним сиденьем, как на картинке предмета: чёрный обод, три спицы и красный значок. */
	private static CarModel steeringWheel() {
		CarModel m = new CarModel();
		Tilted wheel = STEERING_PLANE;
		int sides = 12;
		for (int i = 0; i < sides; i++) {
			Vector3f[] c = new Vector3f[8];
			for (int k = 0; k < 8; k++) {
				double angle = 2 * Math.PI * (i + k / 4) / sides;
				float radius = k % 4 == 0 || k % 4 == 3 ? 0.105F : 0.135F;
				c[k] = wheel.point(radius * (float) Math.cos(angle), radius * (float) Math.sin(angle), k % 4 < 2 ? -0.015F : 0.015F);
			}
			m.solid(BLACK, c);
		}
		m.tilted(STEEL, wheel, -0.115F, 0.115F, -0.014F, 0.014F, -0.008F, 0.008F);
		m.tilted(STEEL, wheel, -0.014F, 0.014F, -0.115F, -0.014F, -0.008F, 0.008F);
		m.tilted(DARK, wheel, -0.035F, 0.035F, -0.035F, 0.035F, -0.02F, 0.018F);
		m.tilted(RED, wheel, -0.018F, 0.018F, -0.018F, 0.018F, 0.018F, 0.024F);
		return m;
	}

	/** Стойка руля от дна: с ней руль держится и без кузова. */
	private static CarModel steeringColumn() {
		CarModel m = new CarModel();
		float x = STEERING_CENTER.x;
		m.frustum(STEEL_DARK, 0.36F, 0.82F, new float[] {x - 0.025F, x + 0.025F, 0.60F, 0.65F}, new float[] {x - 0.02F, x + 0.02F, 0.515F, 0.555F});
		return m;
	}

	/** Плоскость с наклоном: верх отклонён вперёд, лицевая сторона смотрит на водителя. */
	private record Tilted(Vector3f center, float degrees) {
		/** Вправо-влево, вверх по плоскости и от неё к водителю. */
		private Vector3f point(float across, float up, float out) {
			float sin = (float) Math.sin(Math.toRadians(degrees));
			float cos = (float) Math.cos(Math.toRadians(degrees));
			return new Vector3f(center.x + across, center.y + up * cos + out * sin, center.z + up * sin - out * cos);
		}
	}

	private void tilted(int tile, Tilted plane, float x0, float x1, float y0, float y1, float out0, float out1) {
		Vector3f[] c = new Vector3f[8];
		for (int k = 0; k < 8; k++) {
			c[k] = plane.point(k % 4 == 1 || k % 4 == 2 ? x1 : x0, k % 4 >= 2 ? y1 : y0, k < 4 ? out0 : out1);
		}
		solid(tile, c);
	}

	/** Двигатель над передней осью, как на картинке предмета: блок, красная крышка, три цилиндра и вентилятор к решётке. Не выше закрытого капота. */
	private static CarModel engine() {
		CarModel m = new CarModel();
		m.box(DARK, -0.17F, 0.17F, 0.425F, 0.48F, 0.96F, 1.54F);
		m.box(STEEL, -0.22F, 0.22F, 0.48F, 0.68F, 0.92F, 1.58F);
		m.sides(SILVER, 0.22F, 0.29F, 0.58F, 0.64F, 0.98F, 1.52F);
		m.box(RED, -0.19F, 0.19F, 0.68F, 0.74F, 0.95F, 1.55F);
		for (float z : new float[] {1.05F, 1.25F, 1.45F}) {
			m.box(LIGHT, -0.08F, 0.08F, 0.74F, 0.81F, z - 0.06F, z + 0.06F);
		}
		m.box(STEEL_DARK, -0.04F, 0.04F, 0.58F, 0.66F, 1.58F, 1.62F);
		m.box(BLACK, -0.20F, 0.20F, 0.59F, 0.65F, 1.62F, 1.65F);
		m.box(BLACK, -0.03F, 0.03F, 0.45F, 0.79F, 1.625F, 1.655F);
		return m;
	}

	/** Круглая шина со светлым диском. Помещается в вырез борта, верх прячется за крылом. Низ на GROUND - WHEELS_LIFT: поднятая машина стоит ровно на земле. */
	private static CarModel wheel(int wheel) {
		CarModel m = new CarModel();
		float side = Math.signum(CarEntity.wheelX(wheel));
		float z = CarEntity.wheelZ(wheel);
		float y = HUB_Y;
		m.cylinder(BLACK, side * 0.65F, side * 0.855F, y, z, y - GROUND + CarEntity.WHEELS_LIFT);
		m.cylinder(SILVER, side * 0.64F, side * 0.865F, y, z, 0.23F);
		// Болты на диске: без них не видно, что колесо крутится.
		for (int bolt = 0; bolt < 5; bolt++) {
			double angle = 2 * Math.PI * bolt / 5;
			float boltY = y + 0.15F * (float) Math.cos(angle);
			float boltZ = z + 0.15F * (float) Math.sin(angle);
			m.box(DARK, side * 0.86F, side * 0.873F, boltY - 0.03F, boltY + 0.03F, boltZ - 0.03F, boltZ + 0.03F);
		}
		return m;
	}

	/** Цилиндр поперёк машины. Граней 16, одна пара смотрит ровно вниз. */
	void cylinder(int tile, float x0, float x1, float y, float z, float radius) {
		int sides = 16;
		// Радиус до граней, а не до углов: иначе низ колеса висел бы над землёй.
		double corner = radius / Math.cos(Math.PI / sides);
		Vector3f[][] rings = new Vector3f[2][sides];
		for (int i = 0; i < sides; i++) {
			double angle = Math.PI * (2 * i + 1) / sides;
			for (int end = 0; end < 2; end++) {
				rings[end][i] = new Vector3f(end == 0 ? x0 : x1, y - (float) (corner * Math.cos(angle)), z + (float) (corner * Math.sin(angle)));
			}
		}
		Vector3f center = new Vector3f((x0 + x1) / 2, y, z);
		for (int i = 0; i < sides; i++) {
			int next = (i + 1) % sides;
			quad(tile, center, rings[0][i], rings[0][next], rings[1][next], rings[1][i]);
		}
		for (Vector3f[] ring : rings) {
			for (int i = 0; i < sides; i += 2) {
				quad(tile, center, new Vector3f(ring[0].x, y, z), ring[i], ring[i + 1], ring[(i + 2) % sides]);
			}
		}
	}

	/** Седан по образцу Ford Crown Victoria. Окна пустые, как на картинке предмета. Капот и багажник – отдельные детали, без них отсеки открыты сверху. */
	private static CarModel body() {
		CarModel m = new CarModel();
		// Борта с вырезами под колёса.
		m.sides(SILVER, 0.86F, 0.92F, 0.72F, 0.80F, -1.94F, 1.94F);
		m.sides(LIGHT, 0.86F, 0.92F, 0.80F, 0.86F, -1.94F, 1.94F);
		for (float[] z : new float[][] {{-1.94F, -1.65F}, {-0.85F, 0.85F}, {1.65F, 1.94F}}) {
			m.sides(SILVER, 0.86F, 0.92F, 0.36F, 0.72F, z[0], z[1]);
			m.sides(DARK, 0.86F, 0.92F, 0.30F, 0.36F, z[0], z[1]);
			m.sides(BLACK, 0.92F, 0.935F, 0.52F, 0.57F, z[0], z[1]);
		}
		// Щели дверей, ручки и зеркала.
		for (float z : new float[] {-0.83F, -0.18F, 0.70F}) {
			m.sides(BLACK, 0.92F, 0.925F, 0.36F, 0.86F, z, z + 0.025F);
		}
		m.sides(CHROME, 0.92F, 0.945F, 0.74F, 0.775F, -0.74F, -0.62F);
		m.sides(CHROME, 0.92F, 0.945F, 0.74F, 0.775F, -0.12F, 0);
		m.sides(SILVER, 0.90F, 1.0F, 0.90F, 1.0F, 0.56F, 0.66F);
		// Перед и зад. Грани внутри отсеков не должны совпадать, иначе они мерцают.
		for (int end : new int[] {1, -1}) {
			m.box(SILVER, -0.86F, 0.86F, 0.36F, 0.86F, end * 1.86F, end * 1.94F);
			m.box(DARK, -0.93F, 0.93F, 0.32F, 0.47F, end * 1.87F, end * 1.98F);
			m.decal(PLATE, 0.2F, 0.34F, 0.45F, end * 1.985F);
		}
		m.sides(HEADLIGHT, 0.48F, 0.86F, 0.60F, 0.78F, 1.94F, 1.955F);
		m.sides(AMBER, 0.87F, 0.93F, 0.60F, 0.78F, 1.80F, 1.955F);
		m.decal(GRILLE, 0.42F, 0.58F, 0.80F, 1.95F);
		m.sides(TAILLIGHT, 0.46F, 0.93F, 0.58F, 0.78F, -1.955F, -1.87F);
		m.sides(TAILLIGHT, 0.87F, 0.93F, 0.58F, 0.78F, -1.87F, -1.80F);
		// Перегородки салона.
		m.box(BLACK, -0.86F, 0.86F, 0.44F, 0.91F, 0.66F, 0.80F);
		m.box(DARK, -0.86F, 0.86F, 0.44F, 0.91F, -1.16F, -1.10F);
		// Хром под окнами, крыша и стойки: задняя толстая.
		m.sides(CHROME, 0.86F, 0.935F, 0.86F, 0.885F, -1.12F, 0.78F);
		m.frustum(LIGHT, 1.42F, 1.5F, new float[] {-0.68F, 0.68F, -0.82F, 0.24F}, new float[] {-0.62F, 0.62F, -0.76F, 0.18F});
		m.pillar(0.72F, 0.80F, 0.14F, 0.22F);
		m.pillar(-0.22F, -0.12F, -0.22F, -0.12F);
		m.pillar(-1.14F, -0.84F, -0.80F, -0.50F);
		return m;
	}

	/** Плоское стекло от перегородки до крыши с тем же наклоном, что у передних стоек в body. Края чуть заходят в стойки, чтобы не было щелей. */
	private static CarModel windshield() {
		CarModel m = new CarModel();
		m.quad(GLASS, new Vector3f(0, 1, 0), new Vector3f(-0.83F, 0.91F, 0.709F), new Vector3f(0.83F, 0.91F, 0.709F), new Vector3f(0.62F, 1.42F, 0.19F), new Vector3f(-0.62F, 1.42F, 0.19F));
		return m;
	}

	/** Заднее стекло от перегородки багажника до крыши, с наклоном задних стоек. */
	private static CarModel rearWindow() {
		CarModel m = new CarModel();
		m.quad(GLASS, new Vector3f(0, 1, 0), new Vector3f(0.83F, 0.91F, -1.08F), new Vector3f(-0.83F, 0.91F, -1.08F), new Vector3f(-0.62F, 1.42F, -0.776F), new Vector3f(0.62F, 1.42F, -0.776F));
		return m;
	}

	/** Боковое стекло в плоскости стоек: переднее скошено вперёд вдоль лобового, заднее назад вдоль задней стойки. Края заходят в стойки. */
	private static CarModel sideWindow(int window) {
		CarModel m = new CarModel();
		float side = Math.signum(CarEntity.sideWindowX(window));
		// Передний и задний край внизу, потом вверху.
		float[] z = window < 2 ? new float[] {0.715F, -0.14F, 0.17F, -0.14F} : new float[] {-0.20F, -0.825F, -0.20F, -0.507F};
		m.quad(GLASS, new Vector3f(0, 1, 0), new Vector3f(side * 0.86F, 0.885F, z[1]), new Vector3f(side * 0.86F, 0.885F, z[0]), new Vector3f(side * 0.634F, 1.42F, z[2]), new Vector3f(side * 0.634F, 1.42F, z[3]));
		return m;
	}

	/** Крышка капота или багажника: края скошены. Сначала границы по длине снизу, потом сверху. */
	private static CarModel lid(float bottomFrom, float bottomTo, float topFrom, float topTo) {
		CarModel m = new CarModel();
		m.frustum(LIGHT, 0.86F, 0.92F, new float[] {-0.92F, 0.92F, bottomFrom, bottomTo}, new float[] {-0.84F, 0.84F, topFrom, topTo});
		return m;
	}

	private void pillar(float fromBottom, float toBottom, float fromTop, float toTop) {
		frustum(SILVER, 0.86F, 1.43F, new float[] {0.84F, 0.90F, fromBottom, toBottom}, new float[] {0.60F, 0.66F, fromTop, toTop});
		frustum(SILVER, 0.86F, 1.43F, new float[] {-0.90F, -0.84F, fromBottom, toBottom}, new float[] {-0.66F, -0.60F, fromTop, toTop});
	}

	/** Два одинаковых бруска: слева и справа. */
	void sides(int tile, float x0, float x1, float y0, float y1, float z0, float z1) {
		box(tile, x0, x1, y0, y1, z0, z1);
		box(tile, -x1, -x0, y0, y1, z0, z1);
	}

	void box(int tile, float x0, float x1, float y0, float y1, float z0, float z1) {
		float[] rect = {x0, x1, Math.min(z0, z1), Math.max(z0, z1)};
		frustum(tile, y0, y1, rect, rect);
	}

	/** Тело с разными прямоугольниками снизу и сверху: {x0, x1, z0, z1}. */
	void frustum(int tile, float y0, float y1, float[] bottom, float[] top) {
		Vector3f[] c = new Vector3f[8];
		for (int i = 0; i < 4; i++) {
			int x = i == 1 || i == 2 ? 1 : 0;
			int z = i >= 2 ? 3 : 2;
			c[i] = new Vector3f(bottom[x], y0, bottom[z]);
			c[i + 4] = new Vector3f(top[x], y1, top[z]);
		}
		solid(tile, c);
	}

	/** Тело из восьми углов: четыре по кругу с одной стороны и напротив них четыре с другой. */
	void solid(int tile, Vector3f[] c) {
		Vector3f center = new Vector3f();
		for (Vector3f corner : c) {
			center.add(corner.x / 8, corner.y / 8, corner.z / 8);
		}
		quad(tile, center, c[0], c[1], c[2], c[3]);
		quad(tile, center, c[4], c[5], c[6], c[7]);
		for (int i = 0; i < 4; i++) {
			int next = (i + 1) % 4;
			quad(tile, center, c[i], c[next], c[next + 4], c[i + 4]);
		}
	}

	/** Плоская картинка спереди (z больше нуля) или сзади. */
	void decal(int tile, float halfWidth, float y0, float y1, float z) {
		float left = z > 0 ? -halfWidth : halfWidth;
		quad(tile, new Vector3f(0, (y0 + y1) / 2, 0), new Vector3f(left, y0, z), new Vector3f(-left, y0, z), new Vector3f(-left, y1, z), new Vector3f(left, y1, z));
	}

	void quad(int tile, Vector3f center, Vector3f... corners) {
		Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[0])).normalize();
		// Нормаль наружу: от неё зависит освещение грани.
		if (new Vector3f(corners[0]).add(corners[2]).mul(0.5F).sub(center).dot(normal) < 0) {
			normal.negate();
		}
		float u = tile % TILES;
		float v = tile / TILES;
		quads.add(new Quad(corners, new float[] {u / TILES, (u + 1) / TILES, (u + 1) / TILES, u / TILES},
				new float[] {(v + 1) / TILES, (v + 1) / TILES, v / TILES, v / TILES}, normal));
	}
}
