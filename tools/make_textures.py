"""Рисует текстуры мода. Запуск: python tools/make_textures.py"""
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/carworkbench/textures"
STEEL, LIGHT, DARK, EDGE = (128, 134, 142), (170, 176, 184), (88, 93, 101), (58, 62, 69)
RED, RED_DARK, YELLOW, BLACK = (178, 44, 38), (128, 28, 26), (226, 178, 44), (34, 34, 38)
BLUE, BLUE_DARK = (44, 92, 178), (26, 58, 124)


def plate(seed):
    """Стальной лист с лёгким шумом и рамкой."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            n = rnd.randint(-6, 6)
            img.putpixel((x, y), tuple(c + n for c in STEEL) + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), outline=EDGE)
    d.line((1, 1, 14, 1), fill=LIGHT)
    d.line((1, 1, 1, 14), fill=LIGHT)
    d.line((1, 14, 14, 14), fill=DARK)
    d.line((14, 1, 14, 14), fill=DARK)
    return img, d


def save(img, name):
    path = ROOT / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def top(name="car_workbench", accent=None):
    img, d = plate(1)
    if accent:
        d.rectangle((2, 2, 13, 13), outline=accent)
    # Колесо в центре.
    d.ellipse((4, 4, 11, 11), fill=BLACK)
    d.ellipse((6, 6, 9, 9), fill=LIGHT)
    d.point([(7, 7), (8, 8)], fill=EDGE)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), fill=EDGE)
    save(img, f"block/{name}_top")


def side(name="car_workbench", box=RED, box_dark=RED_DARK):
    img, d = plate(2)
    # Жёлто-чёрная кромка и красный ящик для инструментов, у большого верстака синий.
    for x in range(1, 15):
        for y in (2, 3):
            d.point((x, y), fill=YELLOW if (x + y) // 2 % 2 else BLACK)
    d.rectangle((3, 6, 12, 12), fill=box, outline=box_dark)
    d.line((3, 9, 12, 9), fill=box_dark)
    d.line((6, 7, 9, 7), fill=LIGHT)
    d.line((6, 11, 9, 11), fill=LIGHT)
    save(img, f"block/{name}_side")


def bottom(name="car_workbench"):
    img, d = plate(3)
    d.rectangle((4, 4, 11, 11), outline=DARK)
    save(img, f"block/{name}_bottom")


def wheel():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.ellipse((1, 1, 14, 14), fill=BLACK)
    # Блик и протектор на шине.
    d.arc((2, 2, 13, 13), 190, 260, fill=(74, 74, 80))
    for x, y in ((7, 1), (8, 14), (1, 8), (14, 7), (3, 3), (12, 12), (12, 3), (3, 12)):
        d.point((x, y), fill=(58, 58, 64))
    d.ellipse((4, 4, 11, 11), fill=STEEL, outline=LIGHT)
    d.line((7, 5, 7, 10), fill=DARK)
    d.line((8, 5, 8, 10), fill=DARK)
    d.line((5, 7, 10, 7), fill=DARK)
    d.line((5, 8, 10, 8), fill=DARK)
    d.rectangle((7, 7, 8, 8), fill=LIGHT)
    save(img, "item/wheel")


def item(name, draw, size=16):
    img = Image.new("RGBA", (size, size))
    draw(ImageDraw.Draw(img))
    save(img, f"item/{name}")


def engine(d):
    # Три цилиндра, блок, красная крышка и вентилятор.
    for x in (3, 7, 11):
        d.rectangle((x, 1, x + 2, 4), fill=LIGHT, outline=DARK)
    d.rectangle((2, 5, 14, 6), fill=RED, outline=RED_DARK)
    d.rectangle((2, 7, 14, 12), fill=STEEL, outline=EDGE)
    d.line((3, 8, 13, 8), fill=LIGHT)
    d.line((5, 10, 12, 10), fill=DARK)
    d.rectangle((4, 13, 12, 14), fill=DARK, outline=EDGE)
    d.rectangle((0, 7, 1, 12), fill=BLACK)
    d.point((1, 9), fill=YELLOW)


def steering_wheel(d):
    d.ellipse((1, 1, 14, 14), fill=BLACK)
    d.ellipse((3, 3, 12, 12), fill=(0, 0, 0, 0))
    d.arc((1, 1, 14, 14), 200, 300, fill=(84, 84, 92))
    d.rectangle((3, 7, 12, 8), fill=STEEL)
    d.rectangle((7, 8, 8, 12), fill=STEEL)
    d.rectangle((6, 6, 9, 9), fill=DARK, outline=EDGE)
    d.rectangle((7, 7, 8, 8), fill=RED)


def seat(d):
    brown, light, dark = (124, 74, 42), (156, 98, 60), (84, 48, 28)
    d.rectangle((3, 1, 6, 3), fill=light, outline=dark)
    d.rectangle((2, 4, 6, 11), fill=brown, outline=dark)
    d.line((4, 5, 4, 9), fill=light)
    d.rectangle((4, 9, 13, 12), fill=brown, outline=dark)
    d.line((6, 10, 12, 10), fill=light)
    d.rectangle((4, 13, 5, 14), fill=DARK)
    d.rectangle((11, 13, 12, 14), fill=DARK)


def crown_victoria(d):
    """Ford Crown Victoria сбоку, 32x32: на 16x16 его не узнать. Одна картинка у кузова и бока. Окна и колёсные арки сквозные, колёса – отдельная деталь."""
    empty = (0, 0, 0, 0)
    body, light, dark, edge = (158, 164, 172), (206, 211, 218), (118, 124, 132), (62, 66, 74)
    chrome, strip = (206, 212, 220), (40, 40, 46)

    def row(y, left, right, color):
        d.line((left, y, right, y), fill=color)

    # Крыша, наклонные стойки и два окна с хромом; задняя стойка толстая.
    row(8, 12, 20, edge)
    row(9, 11, 21, light)
    d.point([(10, 9), (22, 9)], fill=edge)
    for i in range(4):
        y, left, right = 10 + i, 9 - i, 23 + i
        row(y, left, right, body)
        d.point([(left, y), (right, y)], fill=edge)
        row(y, left + 2, 14, empty)
        row(y, 16, 21, empty)
        d.point((15, y), fill=edge)
        d.point((22, y), fill=chrome)
    row(10, 11, 21, chrome)
    d.point((15, 10), fill=edge)
    # Хром под окнами. Капота и багажника нет.
    row(14, 6, 22, chrome)
    row(14, 23, 25, body)
    # Корпус с чёрным молдингом, двери и ручки.
    for y, color in enumerate((light, body, body, strip, body, dark, edge), 15):
        row(y, 0, 31, color)
    for x in (10, 15, 21):
        d.line((x, 15, x, 20), fill=edge)
    d.point([(13, 16), (14, 16), (19, 16), (20, 16)], fill=chrome)
    # Фара с поворотником, задний фонарь, бамперы.
    d.rectangle((0, 15, 2, 16), fill=(255, 240, 190))
    d.point((3, 16), fill=(255, 160, 50))
    d.rectangle((29, 15, 31, 17), fill=(200, 34, 30))
    d.point((29, 16), fill=(255, 130, 110))
    d.line((0, 17, 0, 20), fill=edge)
    d.line((31, 18, 31, 20), fill=edge)
    # Колёсные арки.
    for x in (4, 22):
        row(17, x + 1, x + 4, edge)
        d.point([(x, 18), (x + 5, 18)], fill=edge)
        row(18, x + 1, x + 4, empty)
        d.rectangle((x, 19, x + 5, 21), fill=empty)
        d.line((x - 1, 19, x - 1, 21), fill=edge)
        d.line((x + 6, 19, x + 6, 21), fill=edge)


def iron_beam(d):
    """Длинный квадратный брус по диагонали, чтобы не путать его со слитком: светлый верх, тёмный бок, торец внизу слева."""
    white, front, shade, edge = (240, 240, 240), (204, 204, 204), (146, 146, 146), (72, 72, 72)
    # Сначала контур, затем сам брус: торец 4x4 сдвигается от дальнего конца к ближнему.
    for i in range(9, -1, -1):
        d.rectangle((i, 9 - i, i + 5, 14 - i), fill=edge)
    for i in range(9, -1, -1):
        d.rectangle((i + 1, 10 - i, i + 4, 13 - i), fill=shade)
        d.line((i + 1, 10 - i, i + 3, 10 - i), fill=white)
    d.rectangle((1, 10, 4, 13), fill=front)
    d.rectangle((2, 11, 3, 12), fill=(176, 176, 176))


def car_bottom(d):
    """Дно сверху, 32x32: железная рама той же формы, что в рецепте, с вырезами под колёса."""
    d.rectangle((1, 8, 30, 23), fill=DARK, outline=EDGE)
    # Продольные и поперечные балки.
    for y in (12, 17):
        d.rectangle((2, y, 29, y + 2), fill=STEEL)
        d.line((2, y, 29, y), fill=LIGHT)
    for x in (2, 11, 18, 27):
        d.rectangle((x, 9, x + 2, 22), fill=STEEL)
        d.line((x, 9, x, 22), fill=LIGHT)
    d.point([(3, 10), (28, 10), (3, 21), (28, 21), (12, 10), (19, 10), (12, 21), (19, 21)], fill=EDGE)
    for x in (5, 21):
        for top, edge in ((8, 11), (21, 20)):
            d.rectangle((x, top, x + 5, top + 2), fill=(0, 0, 0, 0))
            d.line((x - 1, edge, x + 6, edge), fill=EDGE)
            for side in (x - 1, x + 6):
                d.line((side, top, side, top + 2), fill=EDGE)


def lid(d, front, back, top, bottom):
    """Крышка в перспективе, 32x32: ближний край широкий и загнут вниз. front и back – отступы краёв от боков картинки."""
    light, body, dark, edge = (206, 211, 218), (158, 164, 172), (118, 124, 132), (62, 66, 74)
    d.polygon([(back, top), (31 - back, top), (31 - front, bottom), (front, bottom)], fill=light, outline=edge)
    d.line((back + 1, top + 1, 30 - back, top + 1), fill=(228, 232, 238))
    d.rectangle((front, bottom, 31 - front, bottom + 4), fill=body, outline=edge)
    d.line((front + 1, bottom + 3, 30 - front, bottom + 3), fill=dark)


def car_hood(d):
    """Капот: длинный, с двумя рёбрами и значком спереди."""
    lid(d, 1, 6, 5, 22)
    for x0, x1 in ((12, 9), (19, 22)):
        d.line((x0, 7, x1, 20), fill=(158, 164, 172))
    d.rectangle((14, 23, 17, 24), fill=(36, 78, 170))


def car_trunk(d):
    """Багажник: короткий, с замком, номером и красными фонарями по краям."""
    lid(d, 1, 4, 10, 20)
    d.line((6, 17, 25, 17), fill=(158, 164, 172))
    d.rectangle((2, 21, 5, 22), fill=(200, 34, 30))
    d.rectangle((26, 21, 29, 22), fill=(200, 34, 30))
    d.rectangle((12, 21, 19, 23), fill=(240, 242, 245))
    d.line((13, 22, 18, 22), fill=(60, 80, 140))
    d.rectangle((15, 18, 16, 18), fill=(62, 66, 74))


def windshield(d):
    """Лобовое стекло: кверху уже, железная рамка и голубое стекло, как в рецепте."""
    metal, light, edge = (158, 164, 172), (214, 219, 226), (52, 55, 62)
    d.polygon(((7, 6), (24, 6), (30, 25), (1, 25)), fill=metal, outline=edge)
    d.line((8, 7, 23, 7), fill=light)
    d.polygon(((9, 9), (22, 9), (26, 22), (5, 22)), fill=(176, 216, 232, 200), outline=edge)
    for x in (9, 12, 16):
        d.line((x, 21, x + 5, 10), fill=(236, 248, 255, 230))


def rear_window(d):
    """Заднее стекло: ниже лобового, с нитями обогрева, чтобы их не перепутать."""
    metal, light, edge = (158, 164, 172), (214, 219, 226), (52, 55, 62)
    d.polygon(((6, 9), (25, 9), (30, 23), (1, 23)), fill=metal, outline=edge)
    d.line((7, 10, 24, 10), fill=light)
    d.polygon(((8, 12), (23, 12), (26, 20), (5, 20)), fill=(176, 216, 232, 200), outline=edge)
    for y, x in ((14, 9), (16, 8), (18, 7)):
        d.line((x, y, 31 - x, y), fill=(122, 92, 84))


def front_side_window(d, mirror=False):
    """Боковое стекло: перед машины слева, поэтому скос слева, как в рецепте."""
    metal, light, edge = (158, 164, 172), (214, 219, 226), (52, 55, 62)
    at = (lambda *points: [(31 - x, y) for x, y in points]) if mirror else (lambda *points: list(points))
    d.polygon(at((17, 5), (29, 5), (29, 26), (2, 26)), fill=metal, outline=edge)
    d.line(at((18, 6), (28, 6)), fill=light)
    d.polygon(at((19, 8), (26, 8), (26, 23), (8, 23)), fill=(176, 216, 232, 200), outline=edge)
    for x in (13, 17, 20):
        d.line(at((x, 22), (x + 5, 14)), fill=(236, 248, 255, 230))


def rear_side_window(d):
    front_side_window(d, mirror=True)


def fuel_bucket(d):
    """Ведро с янтарным топливом."""
    d.arc((2, 0, 13, 9), 180, 360, fill=DARK)
    d.polygon(((2, 5), (13, 5), (11, 14), (4, 14)), fill=STEEL, outline=EDGE)
    d.line((4, 7, 5, 12), fill=LIGHT)
    d.ellipse((2, 3, 13, 7), fill=(214, 140, 28), outline=EDGE)
    d.line((5, 4, 9, 4), fill=(250, 198, 84))


def car_axles(d):
    """Оси с валом сверху, 32x32: вал вдоль машины, на концах осей ступицы."""
    metal, light, dark, edge = (158, 164, 172), (214, 219, 226), (104, 110, 118), (52, 55, 62)
    d.rectangle((6, 14, 25, 17), fill=metal, outline=edge)
    d.line((7, 15, 24, 15), fill=light)
    for x in (6, 25):
        d.rectangle((x - 2, 5, x + 1, 26), fill=metal, outline=edge)
        d.line((x - 1, 6, x - 1, 25), fill=light)
        d.rectangle((x - 4, 12, x + 3, 19), fill=dark, outline=edge)
        d.rectangle((x - 2, 14, x + 1, 17), fill=metal)
        for y in (2, 26):
            d.rectangle((x - 4, y, x + 3, y + 3), fill=BLACK, outline=edge)
            d.line((x - 2, y + 1, x + 1, y + 1), fill=light)


def car():
    """Текстура машины в мире: плитки 16x16, номера те же, что в CarModel."""
    img = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(img)
    silver, chrome = (158, 164, 172), (222, 227, 233)
    plain = [silver, (206, 211, 218), (118, 124, 132), STEEL, DARK, (40, 40, 46), chrome, (255, 244, 204), (200, 34, 30)]
    for tile, color in [*enumerate(plain), (11, (255, 160, 50)), (12, RED), (13, (124, 74, 42)), (14, (156, 98, 60))]:
        x, y = tile % 4 * 16, tile // 4 * 16
        d.rectangle((x, y, x + 15, y + 15), fill=color)
    # Фара и фонарь: блик сверху. Решётка со значком и номер.
    d.line((48, 17, 63, 17), fill=(255, 255, 245))
    d.line((0, 34, 15, 34), fill=(255, 130, 110))
    d.rectangle((16, 32, 31, 47), fill=(30, 31, 36), outline=chrome)
    for x in range(18, 30, 2):
        d.line((x, 34, x, 45), fill=(96, 100, 108))
    d.rectangle((22, 37, 25, 42), fill=(36, 78, 170), outline=chrome)
    d.rectangle((32, 32, 47, 47), fill=(240, 242, 245), outline=(120, 124, 132))
    d.rectangle((35, 37, 44, 42), fill=(60, 80, 140))
    # Стекло: полупрозрачное, с двумя бликами наискосок.
    d.rectangle((48, 48, 63, 63), fill=(190, 225, 240, 56))
    for x, width in ((52, 2), (57, 1)):
        d.line((x, 63, x + 6, 48), fill=(240, 250, 255, 96), width=width)
    d.rectangle((48, 48, 63, 63), outline=(150, 190, 210, 90))
    save(img, "entity/car")


def slot(d, x, y, size=18):
    """Углубление ячейки. x, y – его левый верхний угол."""
    e = size - 1
    d.rectangle((x, y, x + e, y + e), fill=(139, 139, 139))
    d.line((x, y, x + e - 1, y), fill=(55, 55, 55))
    d.line((x, y, x, y + e - 1), fill=(55, 55, 55))
    d.line((x + 1, y + e, x + e, y + e), fill=(255, 255, 255))
    d.line((x + e, y + 1, x + e, y + e), fill=(255, 255, 255))


def window(w, h, columns, rows, grid_y, inventory_x, inventory_y, hotbar_y):
    """Окно с ячейками. Размеры и координаты те же, что в WorkbenchLayout, но углы ячеек на 1 левее и выше."""
    img = Image.new("RGBA", (512, 256))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((0, 0, w - 1, h - 1), 3, fill=(198, 198, 198), outline=(0, 0, 0))
    d.rectangle((2, 1, w - 4, 2), fill=(255, 255, 255))
    d.rectangle((1, 2, 2, h - 4), fill=(255, 255, 255))
    d.rectangle((3, h - 3, w - 3, h - 2), fill=(85, 85, 85))
    d.rectangle((w - 3, 3, w - 2, h - 3), fill=(85, 85, 85))
    for row in range(rows):
        for column in range(columns):
            slot(d, 7 + column * 18, grid_y + row * 18)
    for row in range(3):
        for column in range(9):
            slot(d, inventory_x + column * 18, inventory_y + row * 18)
    for column in range(9):
        slot(d, inventory_x + column * 18, hotbar_y)
    return img, d


def gui():
    img, d = window(290, 184, 12, 4, 17, 64, 101, 159)
    slot(d, 256, 40, 26)
    # Стрелка между сеткой и результатом.
    d.rectangle((228, 51, 242, 54), fill=(139, 139, 139))
    for i in range(8):
        d.line((243 + i, 45 + i, 243 + i, 60 - i), fill=(139, 139, 139))
    save(img, "gui/car_workbench")


def large_gui():
    img, d = window(376, 240, 20, 8, 14, 107, 162, 219)
    slot(d, 310, 189, 26)
    # Стрелка вниз от сетки к результату.
    d.rectangle((321, 164, 324, 175), fill=(139, 139, 139))
    for i in range(8):
        d.line((315 + i, 176 + i, 330 - i, 176 + i), fill=(139, 139, 139))
    save(img, "gui/large_car_workbench")


if __name__ == "__main__":
    gui()
    large_gui()
    wheel()
    for part in (engine, steering_wheel, seat, iron_beam, fuel_bucket):
        item(part.__name__, part)
    for name in ("car_body", "car_side"):
        item(name, crown_victoria, 32)
    for part in (car_bottom, car_hood, car_trunk, windshield, rear_window, front_side_window, rear_side_window, car_axles):
        item(part.__name__, part, 32)
    car()
    top()
    side()
    bottom()
    top("large_car_workbench", BLUE)
    side("large_car_workbench", BLUE, BLUE_DARK)
    bottom("large_car_workbench")
