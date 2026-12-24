import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Генератор модели гаусс-пушки для GeckoLib: геометрия (geo.json), текстура, слой свечения (glowmask)
 * и листы предпросмотра. Blockbench не нужен: модель описана кубами в коде, текстура красится по материалу куба.
 *
 * Запуск из корня репозитория (нужна Java 17+):
 *   java tools/models/GaussModel.java core/src/main/resources/assets/adept_core [папка_предпросмотра]
 *
 * Схема облика (docs/artifacts.md, «Прокачка по сегментам»): у сегмента кость {@code <сегмент>},
 * в ней варианты основы {@code <сегмент>_base0..3} (виден один — по ступени пути, который меняет основу),
 * навесные детали {@code <сегмент>_add1..3} (видны все до ступени второго пути) и вершина {@code <сегмент>_apex}.
 * Ядро прячет лишние кости по прогрессу игрока.
 *
 * Единицы: модель построена в двойном разрешении (1 единица = 1/32 блока, 1 тексель на единицу),
 * в игре уменьшается вдвое преобразованием показа. Ствол смотрит в −Z, верх +Y, модель симметрична по X
 * там, где это возможно. Узоры материалов симметричны, чтобы не зависеть от разворота граней box-UV.
 * Повёрнутых кубов нет: наклоны набраны ступеньками.
 */
public class GaussModel {
    // ---- палитры (tools/sprites/ComponentSprites.java), от блика к тени ----
    static final int[] GUNMETAL = {0x9A9FAB, 0x7C818D, 0x555964, 0x353740, 0x1E1F26, 0x121318};
    static final int[] STEEL = {0xD5DCE4, 0x9EA8B4, 0x6F7986, 0x4C5560, 0x333A43, 0x1C2026};
    static final int[] BRASS = {0xF6D488, 0xDCA850, 0xB47C36, 0x875828, 0x5E3B1E, 0x392313};
    static final int[] COPPER = {0xFBB08C, 0xE5825A, 0xBF5C3C, 0x91432E, 0x66302A, 0x3E1D1C};
    static final int[] LEATHER = {0x91432E, 0x7A3A2A, 0x66302A, 0x522622, 0x3E1D1C, 0x2A1414};
    static final int[] MANA = {0xE6F6FF, 0x7CC4FF, 0x2F8CFF, 0x153F9E};
    static final int[] ARC = {0xF2FFFF, 0xAAF5F0, 0x62DCDA, 0x32AAB4};
    static final int[] RED = {0xFF9A86, 0xF03A2C, 0x8E1418};
    static final int[] CREAM = {0xFFF8E2, 0xF4E6C2, 0xDCC898, 0xB09A6E, 0x7C6A4A};
    static final int[] FLAME = {0xFFF6B8, 0xFFCF4A, 0xFF9420, 0xD8501A};
    static final int[] BOARD = {0x2F6B4C, 0x1F4A36};
    /** Светлая краска корпуса: холодный серо-белый, в тени — в сторону стали. */
    static final int[] HULL = {0xE6EBEF, 0xCBD3DA, 0xAEB8C2, 0x858F9B, 0x606A76, 0x3F4751};
    /** Дерево — палитра спрайтов предметов (ItemSprites, «wood»). */
    static final int[] WOOD = {0xD9B27C, 0xB98A54, 0x946839, 0x6E4A28, 0x4C321C, 0x2C1C10};

    enum Face { UP, DOWN, EAST, NORTH, WEST, SOUTH }

    /** Материал куба: красит тексель по его месту в кубе. */
    enum Mat {
        GUNMETAL, STEEL, BRASS, COPPER, LEATHER,
        /** Сырая намотка: неровные витки меди. */
        COIL_RAW,
        /** Катушка: ровные витки поперёк оси Z. */
        COIL,
        /** Кристалл маны: светится целиком. */
        CRYSTAL,
        /** Рунное кольцо: латунь со светящимися насечками. */
        RUNE,
        /** Кожух с прорезями. */
        VENT,
        /** Синяя светящаяся трубка контура маны. */
        MANA_TUBE,
        /** Разрядник: голубое свечение. */
        ARC,
        /** Латунь с голубой светящейся полосой. */
        PULSE,
        /** Красная лампа. */
        LAMP,
        /** Тёмный металл с красными лампами в ряд. */
        LAMPS,
        /** Красная краска (рукоятки клапанов), не светится. */
        RED_PAINT,
        /** Ячейка аккумулятора: сталь, латунные торцы, окно с кристаллом. */
        CELL,
        /** Цельный корпус с окном сердечника. */
        CORE,
        /** Конденсатор: сталь с латунными торцами. */
        CAP,
        /** Короб магазина: сталь с окном, в окне иглы. */
        MAG,
        /** Труба прицела: тёмный металл, линзы на торцах. */
        SCOPE,
        /** Плата. */
        PCB,
        /** Силовое поле лезвия: светится целиком, середина ярче. */
        FIELD,
        /** Кромка поля: глубже по цвету, чем само поле. */
        FIELD_EDGE,
        /** Кристалл фокуса: палитра камня в {@code Cube.pal}, светится целиком. */
        FOCUS,
        /** Погасший кристалл фокуса (треснул): та же палитра на тон темнее, без свечения. */
        FOCUS_DULL,
        /** Сырое поле: неровное, с тёмными провалами. */
        FIELD_RAW,
        /** Манекен для предпросмотра брони, в модель не попадает. */
        DUMMY,
        /** Тёмное стекло забрала: блик наискось, светится только нижняя кромка. */
        GLASS,
        /** Светлая эмаль циферблата. */
        ENAMEL,
        /** Пламя: светится целиком, к верху краснее. */
        FLAME,
        /** Колбы с маной и с электролитом: жидкость светится, над ней пустое стекло. */
        FLASK_MANA, FLASK_RED,
        /** Доска вдоль Z: волокна полосами. */
        WOOD,
        /** Светлый крашеный корпус и тёмный металл без осветления (рельса). */
        HULL, DARK
    }

    static final class Cube {
        final String bone;
        final Mat mat;
        final double x, y, z;
        final int w, h, d;
        double inflate;
        /** Поворот вокруг центра куба: ось (0 — нет, 1 — X, 3 — Z) и угол в градусах, как в файле geo. */
        int axis;
        double deg;
        /** Часть восьмигранника: торцы красятся ровно, без обводки. */
        boolean round;
        /** Торцы смотрят вдоль X (диск поперёк оружия). */
        boolean capX;
        /** Торцы смотрят вдоль Y (диск вокруг вертикальной оси). */
        boolean capY;
        /** Дополнительный поворот вокруг Y после основного (градусы): наклонная плита, развёрнутая по кругу. */
        double yaw;
        int u, v;
        /** Палитра куба (кристаллы фокусов), тона от блика к тени. */
        int[] pal;

        Cube(String bone, Mat mat, double x, double y, double z, int w, int h, int d) {
            this.bone = bone;
            this.mat = mat;
            this.x = x;
            this.y = y;
            this.z = z;
            this.w = w;
            this.h = h;
            this.d = d;
        }

        Cube inflate(double v) {
            this.inflate = v;
            return this;
        }

        Cube rotX(double deg) {
            this.axis = 1;
            this.deg = deg;
            return this;
        }

        Cube rotY(double deg) {
            this.axis = 2;
            this.deg = deg;
            return this;
        }

        Cube yaw(double deg) {
            this.yaw = deg;
            return this;
        }

        Cube rotZ(double deg) {
            this.axis = 3;
            this.deg = deg;
            return this;
        }
    }

    record Bone(String name, String parent, double px, double py, double pz) {
    }

    static final Map<String, Bone> BONES = new LinkedHashMap<>();
    static final List<Cube> CUBES = new ArrayList<>();
    static String[] SEGMENTS = {"barrel", "coils", "cooler", "battery", "magazine", "scope"};

    /** Имя модели в файле geo; центр кадра предпросмотра. Другие артефакты (BladeModel) задают свои. */
    static String NAME = "gauss_gun";
    static double[] CENTER = {0, 18, -9};
    /** Масштаб координат в файле geo. Не 1 — у граней свои UV: текстура остаётся в разрешении кубов (броня на игроке). */
    static double GEO_SCALE = 1;
    /** Тон граней, смотрящих вперёд и назад. У брони перед — главный вид, он светлее. */
    static int FRONT_TONE = 3;
    /**
     * Раскраска плит брони: вместо тёмной обводки грани — свет по верхней кромке и тень по нижней,
     * заклёпки в углах крупных граней и редкая потёртость. Включает генератор брони.
     */
    static boolean PLATES = false;
    /** Светлая раскраска малых артефактов: металл на тон светлее, обводка граней мягкая — в слоте она дробила форму. */
    static boolean LIGHT = false;
    /** Вместе с LIGHT: сталь ещё на тон светлее (рельса — светлый корпус против тёмного гаусса). */
    static boolean STEEL_BRIGHT = false;

    /** Размер предмета в руке от первого лица, в пикселях: один у артефактов и частей брони, крупнее закрывает угол экрана. */
    static final double FIRST_PERSON = 6.5;

    static String cur;

    static void bone(String name, String parent, double px, double py, double pz) {
        BONES.put(name, new Bone(name, parent, px, py, pz));
        cur = name;
    }

    static void part(String segment, String suffix) {
        Bone s = BONES.get(segment);
        bone(segment + "_" + suffix, segment, s.px, s.py, s.pz);
    }

    /** Куб по углу с минимальными координатами. */
    static Cube box(Mat m, double x, double y, double z, int w, int h, int d) {
        Cube c = new Cube(cur, m, x, y, z, w, h, d);
        CUBES.add(c);
        return c;
    }

    /** Куб, центрированный по X. */
    static Cube c(Mat m, int w, double y, int h, double z, int d) {
        return box(m, -w / 2.0, y, z, w, h, d);
    }

    /** Одинаковые кубы слева и справа. */
    static void both(Mat m, double x, double y, double z, int w, int h, int d) {
        box(m, x, y, z, w, h, d);
        box(m, -x - w, y, z, w, h, d);
    }

    /**
     * Восьмигранник вдоль Z: четыре бруска D×a, повёрнутые на 0, 45, 90 и 135°. Для правильного
     * восьмигранника a ≈ 0,41·D: пары (3,1), (5,2), (7,3), (8,3), (10,4). Бруски сдвинуты на сотые,
     * чтобы торцы не лежали в одной плоскости.
     */
    static void oct(Mat m, int D, int a, double cx, double cy, double z, int len) {
        for (int k = 0; k < 4; k++) {
            Cube q = box(m, cx - D / 2.0, cy - a / 2.0, z + k * 0.01, D, a, len);
            q.round = true;
            if (k > 0) {
                q.rotZ(45 * k);
            }
        }
    }

    static void oct(Mat m, int D, int a, double cy, double z, int len) {
        oct(m, D, a, 0, cy, z, len);
    }

    /** Восьмигранник вокруг вертикальной оси (Y): высота h от y. */
    static void octY(Mat m, int D, int a, double cx, double y, double cz, int h) {
        for (int k = 0; k < 4; k++) {
            Cube q = box(m, cx - D / 2.0, y + k * 0.01, cz - a / 2.0, D, h, a);
            q.round = true;
            q.capY = true;
            if (k > 0) {
                q.rotY(45 * k);
            }
        }
    }

    /** Восьмигранный диск поперёк оружия (ось X): толщина t от x. */
    static void octX(Mat m, int D, int a, double x, double cy, double cz, int t) {
        for (int k = 0; k < 4; k++) {
            Cube q = box(m, x + k * 0.01, cy - a / 2.0, cz - D / 2.0, t, a, D);
            q.round = true;
            q.capX = true;
            if (k > 0) {
                q.rotX(45 * k);
            }
        }
    }

    // ================= модель =================
    // Зоны сегментов не пересекаются: ствол z −47…−22, катушки z −21…−7 вокруг оси, охладитель под ними
    // (y 7…14), магазин под коробкой z −6…2, прицел над коробкой (y от 24), аккумулятор под хребтом приклада.
    // Навесные детали стоят в зоне своего сегмента.

    static void build() {
        bone("gun", null, 0, 16, 4);
        // Рама: ствольная коробка со скошенным верхом, рукоять с наклоном, спуск, хребет приклада, затыльник.
        bone("frame", "gun", 0, 16, 4);
        c(Mat.GUNMETAL, 6, 15, 6, -6, 20);
        // Скос верха — брусок, повёрнутый на 45°: стопка сужающихся плит давала ступеньки.
        c(Mat.GUNMETAL, 4, 18.9, 4, -6, 20).inflate(0.12).rotZ(45);
        c(Mat.STEEL, 2, 23, 1, -6, 20);
        oct(Mat.BRASS, 7, 3, 20, -7, 1);
        oct(Mat.STEEL, 3, 1, 20, -22, 15);
        c(Mat.STEEL, 2, 14, 1, -21, 15);
        c(Mat.LEATHER, 4, 5, 10, 9, 4).rotX(15);
        c(Mat.STEEL, 2, 10, 1, 3, 7);
        c(Mat.STEEL, 2, 11, 4, 3, 1);
        c(Mat.BRASS, 2, 12, 3, 6, 1);
        c(Mat.GUNMETAL, 4, 16, 2, 14, 2);
        c(Mat.GUNMETAL, 4, 18, 3, 14, 13);
        c(Mat.STEEL, 4, 9, 13, 27, 1);
        c(Mat.LEATHER, 4, 10, 11, 28, 1);

        barrel();
        coils();
        cooler();
        battery();
        magazine();
        scope();
    }

    static void barrel() {
        bone("barrel", "gun", 0, 20, -22);
        // Прототип: тонкий стержень на рунных кольцах, кристаллы сверху.
        part("barrel", "base0");
        c(Mat.STEEL, 2, 19, 2, -38, 16).rotZ(45);
        for (int z : new int[]{-37, -32, -27}) {
            oct(Mat.RUNE, 5, 2, 20, z, 1);
        }
        c(Mat.CRYSTAL, 2, 22, 3, -35.5, 2);
        c(Mat.CRYSTAL, 2, 22, 3, -30.5, 2);
        c(Mat.LEATHER, 2, 19, 2, -24, 1).inflate(0.6);
        // Переход I: настоящий ствол, короткий кожух, руна на стыке.
        part("barrel", "base1");
        oct(Mat.STEEL, 5, 2, 20, -39, 17);
        oct(Mat.VENT, 7, 3, 20, -29, 7);
        oct(Mat.RUNE, 7, 3, 20, -30.5, 1);
        oct(Mat.BRASS, 7, 3, 20, -38.5, 1);
        // Переход II: кожух на всю длину, руна только у дула.
        part("barrel", "base2");
        oct(Mat.STEEL, 5, 2, 20, -40, 18);
        oct(Mat.VENT, 7, 3, 20, -36, 14);
        oct(Mat.RUNE, 7, 3, 20, -37.5, 1);
        oct(Mat.STEEL, 7, 3, 20, -39.5, 1);
        // Финал: длинный цельный ускоритель с латунными поясами и дульным тормозом.
        part("barrel", "base3");
        oct(Mat.STEEL, 5, 2, 20, -43, 21);
        oct(Mat.VENT, 7, 3, 20, -38, 16);
        for (double z : new double[]{-37.5, -30.5, -23.5}) {
            oct(Mat.BRASS, 8, 3, 20, z, 1);
        }
        oct(Mat.GUNMETAL, 7, 3, 20, -42, 3);
        // «Темп»: детали под стволом.
        part("barrel", "add1");                      // привод подачи
        c(Mat.BRASS, 3, 13.5, 3, -27, 5);
        c(Mat.STEEL, 1, 16.5, 3, -25, 1);
        part("barrel", "add2");                      // тяга и блок автоматики
        c(Mat.STEEL, 1, 14.5, 1, -36, 9);
        c(Mat.LAMPS, 3, 13.5, 3, -38, 2);
        c(Mat.STEEL, 1, 16.5, 3, -37.5, 1);
        part("barrel", "add3");                      // маховик раскрутки
        octX(Mat.BRASS, 5, 2, 1.5, 15, -24.5, 1);
        box(Mat.STEEL, 2.5, 14.5, -25, 1, 1, 1);
        // Вершина «Разрядная дуга»: хомут и вилка разрядника у дула.
        part("barrel", "apex");
        oct(Mat.BRASS, 10, 4, 20, -38.3, 1);
        both(Mat.STEEL, 4, 19, -46, 1, 2, 8);
        both(Mat.ARC, 4, 19, -47, 1, 2, 1);
    }

    static void coils() {
        bone("coils", "gun", 0, 20, -14);
        // Прототип: три сырые намотки разного размера, провод поверху.
        part("coils", "base0");
        oct(Mat.COIL_RAW, 7, 3, 20, -20.5, 3);
        oct(Mat.COIL_RAW, 5, 2, 20, -15.5, 3);
        oct(Mat.COIL_RAW, 7, 3, 20, -10.5, 3);
        c(Mat.COPPER, 1, 23.5, 1, -18.5, 9);
        // Переход I: ровные катушки в латунных щёчках, руны на стыках.
        part("coils", "base1");
        for (int z : new int[]{-21, -16, -11}) {
            oct(Mat.BRASS, 8, 3, 20, z, 1);
            oct(Mat.COIL, 7, 3, 20, z + 1, 2);
            oct(Mat.BRASS, 8, 3, 20, z + 3, 1);
        }
        oct(Mat.RUNE, 5, 2, 20, -17, 1);
        oct(Mat.RUNE, 5, 2, 20, -12, 1);
        // Переход II: стальные щёчки, шина поверху, руна только на одном стыке.
        part("coils", "base2");
        for (int z : new int[]{-21, -16, -11}) {
            oct(Mat.STEEL, 8, 3, 20, z, 1);
            oct(Mat.COIL, 7, 3, 20, z + 1, 2);
            oct(Mat.STEEL, 8, 3, 20, z + 3, 1);
        }
        oct(Mat.RUNE, 5, 2, 20, -17, 1);
        oct(Mat.STEEL, 5, 2, 20, -12, 1);
        c(Mat.STEEL, 2, 24, 1, -21, 14);
        // Финал: единый блок, медные пояса в корпусе, шины по бокам.
        part("coils", "base3");
        oct(Mat.GUNMETAL, 8, 3, 20, -21, 1);
        oct(Mat.COIL, 7, 3, 20, -20, 2);
        oct(Mat.GUNMETAL, 8, 3, 20, -18, 3);
        oct(Mat.COIL, 7, 3, 20, -15, 2);
        oct(Mat.GUNMETAL, 8, 3, 20, -13, 3);
        oct(Mat.COIL, 7, 3, 20, -10, 2);
        oct(Mat.GUNMETAL, 8, 3, 20, -8, 1);
        c(Mat.STEEL, 2, 24, 1, -21, 14);
        both(Mat.STEEL, 4, 19.5, -21, 1, 1, 14);
        // «Экономия»: конденсаторы слева снизу, плата справа снизу.
        part("coils", "add1");
        oct(Mat.CAP, 3, 1, -5, 16.2, -20, 4);
        part("coils", "add2");
        oct(Mat.CAP, 3, 1, -5, 16.2, -13, 4);
        part("coils", "add3");
        box(Mat.PCB, 4.2, 15, -18, 1, 3, 8);
        box(Mat.LAMP, 5.2, 16, -12, 1, 1, 1);
        // Вершина «Импульс»: большое головное кольцо с голубой полосой.
        part("coils", "apex");
        oct(Mat.PULSE, 10, 4, 20, -22, 1);
    }

    static void cooler() {
        bone("cooler", "gun", 0, 12, -14);
        // Прототип: медная трубка на латунных хомутах, под ней ледяной кристалл.
        part("cooler", "base0");
        c(Mat.COPPER, 2, 12, 2, -21, 14).rotZ(45);
        c(Mat.BRASS, 4, 11, 3, -18, 1);
        c(Mat.BRASS, 4, 11, 3, -11, 1);
        c(Mat.CRYSTAL, 2, 8.5, 3, -16, 4);
        // Переход I: плита и пять рёбер.
        part("cooler", "base1");
        c(Mat.STEEL, 4, 13, 1, -21, 14);
        for (int z : new int[]{-20, -17, -14, -11, -8}) {
            c(Mat.STEEL, 4, 10, 3, z, 1);
        }
        // Переход II: шире, семь рёбер, медная тепловая трубка снизу.
        part("cooler", "base2");
        c(Mat.STEEL, 6, 13, 1, -21, 14);
        for (int i = 0; i < 7; i++) {
            c(Mat.STEEL, 6, 10, 3, -20.5 + i * 2, 1);
        }
        c(Mat.COPPER, 2, 9, 1, -21, 14);
        // Финал: закрытый кожух с прорезями и воздухозаборником.
        part("cooler", "base3");
        c(Mat.VENT, 6, 10, 4, -21, 14);
        c(Mat.GUNMETAL, 3, 8.6, 3, -20, 12).rotZ(45);
        c(Mat.BRASS, 2, 7.6, 1, -19, 3);
        // «Сброс»: клапан справа, сопла пара спереди, баллон слева.
        part("cooler", "add1");
        box(Mat.STEEL, 3, 10.5, -11, 2, 2, 3);
        box(Mat.RED_PAINT, 5, 11, -10, 1, 1, 1);
        part("cooler", "add2");
        both(Mat.BRASS, 3, 10.5, -20, 2, 2, 2);
        part("cooler", "add3");
        oct(Mat.CAP, 3, 1, -4.6, 11.5, -15, 6);
        // Вершина «Контур маны»: светящаяся трубка под охладителем с кристаллами на концах.
        part("cooler", "apex");
        c(Mat.MANA_TUBE, 1, 6.5, 1, -19, 10);
        c(Mat.CRYSTAL, 2, 6, 2, -21, 2);
        c(Mat.CRYSTAL, 2, 6, 2, -9, 2);
        c(Mat.BRASS, 1, 7.5, 3, -14.5, 1);
    }

    static void battery() {
        bone("battery", "gun", 0, 14, 20);
        // Прототип: кристалл в латунной клетке под хребтом приклада.
        part("battery", "base0");
        c(Mat.BRASS, 4, 10, 1, 16, 9);
        c(Mat.CRYSTAL, 2, 11, 6, 19, 3);
        both(Mat.STEEL, 1, 11, 16, 1, 7, 1);
        both(Mat.STEEL, 1, 11, 24, 1, 7, 1);
        // Переход I: круглая ячейка с окном.
        part("battery", "base1");
        oct(Mat.CELL, 7, 3, 14.5, 16, 9);
        // Переход II: ячейка длиннее, стальной поддон.
        part("battery", "base2");
        oct(Mat.CELL, 7, 3, 14.5, 15, 11);
        c(Mat.STEEL, 3, 10, 1, 16, 9);
        // Финал: цельный приклад-батарея, кристалл виден только в окне сердечника.
        part("battery", "base3");
        c(Mat.CORE, 6, 11, 7, 15, 12);
        c(Mat.GUNMETAL, 4, 9.1, 4, 15.5, 11).inflate(0.12).rotZ(45);
        // «Рекуперация»: шина и катушка-уловитель на хребте, кристалл преобразователя на борту.
        part("battery", "add1");
        c(Mat.BRASS, 2, 21, 1, 15, 10);
        part("battery", "add2");
        oct(Mat.COIL, 3, 1, 23.5, 17, 4);
        part("battery", "add3");
        box(Mat.CRYSTAL, 3.6, 13, 19, 1, 3, 3);
        box(Mat.BRASS, 2, 14, 20, 2, 1, 1);
        // Вершина «Шоковый разряд»: рамка разрядника вокруг затыльника.
        part("battery", "apex");
        c(Mat.BRASS, 6, 22.2, 1, 27.5, 1);
        c(Mat.BRASS, 6, 7.8, 1, 27.5, 1);
        both(Mat.BRASS, 3, 8.8, 27.5, 1, 13, 1);
        both(Mat.ARC, 3, 22.2, 27.5, 1, 1, 1);
        both(Mat.ARC, 3, 7.8, 27.5, 1, 1, 1);
    }

    static void magazine() {
        bone("magazine", "gun", 0, 15, -1.5);
        // Прототип: короткий короб на 30 игл с кожаной стяжкой.
        part("magazine", "base0");
        c(Mat.MAG, 4, 9, 6, -4, 5);
        c(Mat.LEATHER, 4, 10, 1, -4, 5).inflate(0.4);
        // Переход I: короб длиннее, латунная пятка.
        part("magazine", "base1");
        c(Mat.MAG, 4, 6, 9, -4, 5);
        c(Mat.BRASS, 4, 5, 1, -4, 5);
        // Переход II: ещё длиннее, широкая стальная пятка.
        part("magazine", "base2");
        c(Mat.MAG, 4, 3, 12, -4, 5);
        c(Mat.STEEL, 6, 2, 1, -5, 7);
        // Финал: барабан на 80 игл.
        part("magazine", "base3");
        c(Mat.MAG, 4, 12.5, 3, -4, 5);
        octX(Mat.STEEL, 8, 3, -3, 9, -1.5, 6);
        both(Mat.BRASS, 3.04, 8, -2.5, 1, 2, 2);
        // «Шаблон»: селектор слева, лампы режима справа, возвратный лоток сзади.
        part("magazine", "add1");
        box(Mat.BRASS, -3, 13, -3, 1, 2, 3);
        box(Mat.STEEL, -4, 13.5, -2, 1, 1, 1);
        part("magazine", "add2");
        box(Mat.LAMPS, 2, 13, -4, 1, 2, 5);
        part("magazine", "add3");
        c(Mat.BRASS, 2, 11, 4, 1, 1);
        // Вершина «Быстрая смена»: рычаг сброса перед магазином.
        part("magazine", "apex");
        c(Mat.BRASS, 2, 13.5, 1, -5.5, 2);
        c(Mat.BRASS, 2, 9.5, 4, -6, 1);
        c(Mat.ARC, 2, 8.5, 1, -6, 1);
    }

    static void scope() {
        bone("scope", "gun", 0, 24, 3);
        // Прототип: диск-мушка с кристаллом и открытый целик.
        part("scope", "base0");
        c(Mat.STEEL, 4, 24, 1, 10, 1);
        both(Mat.STEEL, 1, 25, 10, 1, 1, 1);
        oct(Mat.BRASS, 5, 2, 27, -3, 1);
        c(Mat.CRYSTAL, 2, 26, 2, -3.5, 2);
        // Переход I: короткая труба на двух кронштейнах.
        part("scope", "base1");
        oct(Mat.SCOPE, 5, 2, 27.5, -2, 9);
        c(Mat.STEEL, 2, 24, 1, 0, 1);
        c(Mat.STEEL, 2, 24, 1, 5, 1);
        // Переход II: труба длиннее, бленда.
        part("scope", "base2");
        oct(Mat.SCOPE, 5, 2, 27.5, -5, 13);
        oct(Mat.STEEL, 7, 3, 27.5, -4.5, 2);
        c(Mat.STEEL, 2, 24, 1, 0, 1);
        c(Mat.STEEL, 2, 24, 1, 5, 1);
        // Финал: полная оптика с блендой, окуляром и барабанчиками.
        part("scope", "base3");
        oct(Mat.SCOPE, 5, 2, 27.5, -5, 15);
        oct(Mat.GUNMETAL, 7, 3, 27.5, -4.5, 3);
        oct(Mat.GUNMETAL, 7, 3, 27.5, 7.5, 2);
        c(Mat.BRASS, 2, 30, 1, 3.5, 2);
        box(Mat.BRASS, 2.5, 27, 3.5, 1, 1, 2);
        c(Mat.STEEL, 2, 24, 1, 0, 1);
        c(Mat.STEEL, 2, 24, 1, 5, 1);
        // «Сканер»: сенсор слева, антенна на нём, проектор справа.
        part("scope", "add1");
        box(Mat.GUNMETAL, -5.6, 26, 0, 2, 3, 4);
        box(Mat.ARC, -5.1, 27, -0.5, 1, 1, 1);
        box(Mat.STEEL, -3.6, 24, 1.5, 3, 2, 1);
        part("scope", "add2");
        box(Mat.STEEL, -5.1, 29, 3, 1, 5, 1);
        box(Mat.LAMP, -5.1, 34, 3, 1, 1, 1);
        part("scope", "add3");
        box(Mat.BRASS, 3.6, 26.5, -1, 2, 2, 4);
        box(Mat.ARC, 4.1, 27, -1.5, 1, 1, 1);
        box(Mat.STEEL, 0.6, 24, 0.2, 3, 2, 1);
        // Вершина «Метка»: излучатель над прицелом.
        part("scope", "apex");
        c(Mat.BRASS, 2, 30.2, 2, -3, 5);
        c(Mat.ARC, 1, 30.7, 1, -3.5, 1);
        c(Mat.STEEL, 1, 25, 6, 1, 1);
    }

    // ================= текстура =================

    static int tone(int[] pal, int i) {
        return pal[Math.max(0, Math.min(pal.length - 1, i))];
    }

    /** Торец бруска восьмигранника: грань поперёк его оси. */
    static boolean isCap(Cube q, Face f) {
        return q.capY ? (f == Face.UP || f == Face.DOWN)
                : q.capX ? (f == Face.EAST || f == Face.WEST) : (f == Face.NORTH || f == Face.SOUTH);
    }

    /** Поворот точки вокруг центра куба по правилам файла geo (как экспортирует Blockbench). */
    static double[] turn(Cube q, double x, double y, double z, boolean point) {
        double[] r = turnAxis(q, x, y, z, point);
        if (q.yaw == 0) {
            return r;
        }
        double cx = point ? q.x + q.w / 2.0 : 0, cz = point ? q.z + q.d / 2.0 : 0;
        double t = Math.toRadians(-q.yaw), c = Math.cos(t), s = Math.sin(t);
        double px = r[0] - cx, pz = r[2] - cz;
        return new double[]{px * c - pz * s + cx, r[1], px * s + pz * c + cz};
    }

    static double[] turnAxis(Cube q, double x, double y, double z, boolean point) {
        if (q.axis == 0) {
            return new double[]{x, y, z};
        }
        double cx = point ? q.x + q.w / 2.0 : 0, cy = point ? q.y + q.h / 2.0 : 0, cz = point ? q.z + q.d / 2.0 : 0;
        double t = Math.toRadians(-q.deg), c = Math.cos(t), s = Math.sin(t);
        x -= cx;
        y -= cy;
        z -= cz;
        if (q.axis == 1) {
            return new double[]{x + cx, y * c - z * s + cy, y * s + z * c + cz};
        }
        if (q.axis == 2) {
            // GeckoLib при загрузке меняет знак поворотов X и Y и зеркалит X: в координатах файла поворот Y идёт в обратную сторону.
            return new double[]{x * c - z * s + cx, y + cy, x * s + z * c + cz};
        }
        return new double[]{x * c - y * s + cx, x * s + y * c + cy, z + cz};
    }

    /** Цвет текселя; glow[0] — светится ли он. Координаты — место текселя в кубе. */
    static int paint(Cube q, Face f, int x, int y, int z, boolean[] glow) {
        int w = q.w, h = q.h, d = q.d;
        int base = switch (f) {
            case UP -> 1;
            case DOWN -> 4;
            case EAST, WEST -> 2;
            default -> FRONT_TONE;
        };
        // Повёрнутый брусок: тон по тому, куда грань смотрит на самом деле, а не по её имени.
        // Иначе «нижняя» грань бруска восьмигранника оказывается сбоку и даёт чёрные полосы в стыках.
        if ((q.axis != 0 || q.yaw != 0) && !(q.round && isCap(q, f))) {
            double[] n = switch (f) {
                case UP -> turn(q, 0, 1, 0, false);
                case DOWN -> turn(q, 0, -1, 0, false);
                case EAST -> turn(q, 1, 0, 0, false);
                case WEST -> turn(q, -1, 0, 0, false);
                case NORTH -> turn(q, 0, 0, -1, false);
                case SOUTH -> turn(q, 0, 0, 1, false);
            };
            base = LIGHT && Math.abs(n[2]) > 0.7 ? FRONT_TONE : n[1] > 0.9 ? 1 : n[1] > -0.3 ? 2 : n[1] > -0.9 ? 3 : 4;
        }
        // Место на грани: a — по горизонтали, b — по вертикали.
        int a, b, A, B;
        switch (f) {
            case UP, DOWN -> { a = x; b = z; A = w; B = d; }
            case EAST, WEST -> { a = z; b = y; A = d; B = h; }
            default -> { a = x; b = y; A = w; B = h; }
        }
        boolean capFace = q.round && (isCap(q, f));
        boolean edge = !q.round && q.axis == 0 && q.yaw == 0 && Math.min(A, B) >= 3 && (a == 0 || b == 0 || a == A - 1 || b == B - 1);
        // Обводка грани не темнее тона 4: тон 5 на стыках соседних деталей читался чёрными пикселями.
        int t = edge ? Math.min(4, base + 1) : base;
        boolean side = f != Face.UP && f != Face.DOWN;
        boolean midA = A % 2 == 1 ? a == A / 2 : (a == A / 2 || a == A / 2 - 1);
        boolean midB = B % 2 == 1 ? b == B / 2 : (b == B / 2 || b == B / 2 - 1);
        glow[0] = false;
        if (LIGHT) {
            int[] metal = switch (q.mat) {
                case GUNMETAL -> GUNMETAL;
                case STEEL -> STEEL;
                case BRASS -> BRASS;
                case COPPER -> COPPER;
                case HULL -> HULL;
                case DARK -> GUNMETAL;
                default -> null;
            };
            if (metal != null) {
                int up = f == Face.UP || q.mat == Mat.GUNMETAL || q.mat == Mat.BRASS || q.mat == Mat.HULL || STEEL_BRIGHT && q.mat == Mat.STEEL ? base - 1 : base;
                return edge ? mix(tone(metal, up), tone(metal, up + 1), 0.45) : tone(metal, up);
            }
        }
        switch (q.mat) {
            case GUNMETAL:
                return PLATES ? plate(q, GUNMETAL, base, side, a, b, A, B) : tone(GUNMETAL, t);
            case STEEL:
                return PLATES ? plate(q, STEEL, base, side, a, b, A, B) : tone(STEEL, t);
            case BRASS:
                return PLATES ? plate(q, BRASS, base, side, a, b, A, B) : tone(BRASS, t);
            case COPPER:
                return tone(COPPER, t);
            case LEATHER:
                return tone(LEATHER, base - 1 + (y % 2 == 0 ? 2 : 0));
            case COIL_RAW: {
                boolean tie = z == d / 2 && (x + y) % 4 == 0;
                return tie ? tone(LEATHER, base) : tone(COPPER, base + ((z + (x + y) / 3) % 2) * 2);
            }
            case COIL:
                return tone(COPPER, base - 1 + (z % 2) * 2);
            case CRYSTAL:
                glow[0] = true;
                if (f == Face.UP || (side && b == B - 1 && a == 0)) {
                    return MANA[0];
                }
                return MANA[side && b < B / 2 ? 2 : 1];
            case RUNE:
                if (side && !edge && Math.min(A, B) >= 3 && (a + b) % 2 == 0) {
                    glow[0] = true;
                    return MANA[1];
                }
                if (side && Math.min(A, B) < 3 && (A == 1 ? (B < 3 || midB) : (midB && a % 2 == 1))) {
                    glow[0] = true;
                    return MANA[1];
                }
                return tone(BRASS, t);
            case VENT:
                if (f != Face.DOWN && f != Face.NORTH && f != Face.SOUTH && !edge && z % 2 == 1
                        && (f == Face.UP ? midA : (b >= 2 && b <= B - 3))) {
                    return GUNMETAL[5];
                }
                return tone(GUNMETAL, t);
            case MANA_TUBE:
                glow[0] = true;
                return MANA[f == Face.UP ? 0 : f == Face.DOWN ? 2 : 1];
            case ARC:
                glow[0] = true;
                return ARC[f == Face.UP ? 1 : f == Face.DOWN ? 3 : 2];
            case PULSE:
                if (side && midB) {
                    glow[0] = true;
                    return ARC[2];
                }
                return tone(BRASS, t);
            case LAMP:
                glow[0] = true;
                return RED[f == Face.UP ? 0 : 1];
            case LAMPS:
                if (side && midB && !edge && a % 2 == 1) {
                    glow[0] = true;
                    return RED[1];
                }
                return tone(GUNMETAL, t);
            case RED_PAINT:
                return RED[f == Face.UP ? 1 : 2];
            case CELL:
                if (z == 0 || z == d - 1) {
                    return tone(BRASS, t);
                }
                if ((f == Face.EAST || f == Face.WEST) && midA && midB) {
                    glow[0] = true;
                    return MANA[1];
                }
                return tone(STEEL, t);
            case CORE:
                if ((f == Face.EAST || f == Face.WEST) && Math.abs(2 * a - (A - 1)) <= 3 && Math.abs(2 * b - (B - 1)) <= 3) {
                    glow[0] = true;
                    return Math.abs(2 * a - (A - 1)) <= 1 && Math.abs(2 * b - (B - 1)) <= 1 ? MANA[0] : MANA[2];
                }
                return tone(GUNMETAL, t);
            case CAP:
                return z == 0 || z == d - 1 ? tone(BRASS, base) : tone(STEEL, base + (y == 0 ? 1 : 0));
            case MAG:
                if ((f == Face.EAST || f == Face.WEST) && midA && b >= 1 && b <= B - 2) {
                    return b % 2 == 0 ? BRASS[1] : GUNMETAL[5];
                }
                return tone(STEEL, t + 1);
            case SCOPE:
                if ((f == Face.NORTH || f == Face.SOUTH) && !edge) {
                    glow[0] = true;
                    return ARC[2];
                }
                return tone(GUNMETAL, t);
            case GLASS:
                if (side && b == 0) {
                    glow[0] = true;
                    return ARC[2];
                }
                return a + b == B || a + b == B + 1 ? 0x4F7C96 : b >= B / 2 ? 0x24384A : 0x182634;
            case ENAMEL:
                return tone(CREAM, base);
            case FLAME:
                glow[0] = true;
                return FLAME[f == Face.UP ? 2 : b * 3 >= B * 2 ? 2 : b * 3 >= B ? 1 : 0];
            case FLASK_MANA, FLASK_RED: {
                if (f == Face.UP || b >= B * 4 / 5) {
                    return b == B - 1 ? 0xE4F0F4 : 0xBCD2DC;
                }
                glow[0] = true;
                int[] fluid = q.mat == Mat.FLASK_MANA ? new int[]{MANA[0], MANA[1], MANA[2]} : new int[]{0xFFC2B0, 0xFF6A54, RED[1]};
                return fluid[b == B * 4 / 5 - 1 ? 0 : b >= B / 2 ? 1 : 2];
            }
            case DUMMY:
                return f == Face.UP ? 0x6A6E7C : f == Face.DOWN ? 0x3A3D48 : side && (f == Face.EAST || f == Face.WEST) ? 0x555966 : 0x4A4E5A;
            case FIELD:
                glow[0] = true;
                // Белая сердцевина, голубое поле со светлыми перетяжками, тёмный край по толщине лезвия.
                if (f != Face.NORTH && f != Face.SOUTH) {
                    return ARC[3];
                }
                return ARC[midA ? 0 : y % 7 == 3 ? 1 : 2];
            case FOCUS:
                glow[0] = true;
                return q.pal[f == Face.UP || (side && b == B - 1 && a == 0) ? 1 : side && b < B / 2 ? 3 : 2];
            case FOCUS_DULL:
                return q.pal[f == Face.UP ? 2 : side && b < B / 2 ? 4 : 3];
            case FIELD_EDGE:
                glow[0] = true;
                return ARC[3];
            case FIELD_RAW:
                glow[0] = true;
                return ARC[(y + x) % 3 == 0 ? 3 : (f == Face.NORTH || f == Face.SOUTH) && midA ? 1 : 2];
            case HULL:
                return tone(HULL, t);
            case DARK:
                return tone(GUNMETAL, t);
            case WOOD:
                return tone(WOOD, base - 1 + ((f == Face.UP || f == Face.DOWN ? x : y) % 2));
            case PCB:
                if (side && midB && a % 3 == 1) {
                    return BRASS[1];
                }
                return BOARD[f == Face.UP ? 0 : 1];
            default:
                return 0xFF00FF;
        }
    }

    static int mix(int c1, int c2, double k) {
        int r = (int) Math.round(((c1 >> 16) & 255) * (1 - k) + ((c2 >> 16) & 255) * k);
        int g = (int) Math.round(((c1 >> 8) & 255) * (1 - k) + ((c2 >> 8) & 255) * k);
        int b = (int) Math.round((c1 & 255) * (1 - k) + (c2 & 255) * k);
        return (r << 16) | (g << 8) | b;
    }

    /** Тексель плиты брони: объём кромками, заклёпки, потёртость. a, b — место на грани, A, B — её размер. */
    static int plate(Cube q, int[] pal, int base, boolean side, int a, int b, int A, int B) {
        int color = tone(pal, base);
        int light = tone(pal, base - 1), dark = tone(pal, base + 1);
        if (!q.round && q.yaw == 0 && A >= 6 && B >= 6 && (a == 1 || a == A - 2) && (b == 1 || b == B - 2)) {
            return mix(color, dark, 0.8);
        }
        if (Math.min(A, B) >= 3) {
            if (b == B - 1) {
                return mix(color, light, side ? 0.7 : 0.4);
            }
            if (b == 0) {
                return mix(color, dark, side ? 0.7 : 0.4);
            }
            if (a == 0 || a == A - 1) {
                return mix(color, dark, 0.3);
            }
        }
        if (side && B >= 4) {
            // Плавный переход сверху вниз: плита читается выпуклой.
            color = mix(color, b * 2 >= B ? light : dark, 0.18 * Math.abs(2.0 * b / (B - 1) - 1));
        }
        int hash = (a * 73 + b * 151 + (int) Math.round(q.x * 7 + q.y * 13 + q.z * 29) * 31 + A * 17 + B * 5) & 0x7FFFFFFF;
        if (hash % 29 == 0) {
            return mix(color, light, 0.35);
        }
        if (hash % 37 == 0) {
            return mix(color, dark, 0.3);
        }
        return color;
    }

    /** Прямоугольник грани в развёртке box-UV: {u, v, ширина, высота}. */
    static int[] rect(Cube q, Face f) {
        int u = q.u, v = q.v, w = q.w, h = q.h, d = q.d;
        return switch (f) {
            case UP -> new int[]{u + d, v, w, d};
            case DOWN -> new int[]{u + d + w, v, w, d};
            case EAST -> new int[]{u, v + d, d, h};
            case NORTH -> new int[]{u + d, v + d, w, h};
            case WEST -> new int[]{u + d + w, v + d, d, h};
            case SOUTH -> new int[]{u + d + w + d, v + d, w, h};
        };
    }

    /** Место текселя (i, j) грани в кубе: {x, y, z}. */
    static int[] texel(Cube q, Face f, int i, int j) {
        return switch (f) {
            case UP -> new int[]{i, q.h - 1, j};
            case DOWN -> new int[]{i, 0, j};
            case EAST -> new int[]{q.w - 1, q.h - 1 - j, i};
            case WEST -> new int[]{0, q.h - 1 - j, i};
            case NORTH -> new int[]{i, q.h - 1 - j, 0};
            case SOUTH -> new int[]{i, q.h - 1 - j, q.d - 1};
        };
    }

    static int texW, texH;

    /** Раскладка развёрток полками, от высоких к низким. */
    static void pack() {
        List<Cube> order = new ArrayList<>(CUBES);
        order.sort((p, q) -> (q.d + q.h) - (p.d + p.h));
        for (int[] size : new int[][]{{128, 128}, {256, 128}, {256, 256}, {512, 256}, {512, 512}}) {
            int x = 0, y = 0, shelf = 0;
            boolean ok = true;
            for (Cube q : order) {
                int cw = 2 * (q.d + q.w), ch = q.d + q.h;
                if (x + cw > size[0]) {
                    x = 0;
                    y += shelf;
                    shelf = 0;
                }
                if (y + ch > size[1]) {
                    ok = false;
                    break;
                }
                q.u = x;
                q.v = y;
                x += cw;
                shelf = Math.max(shelf, ch);
            }
            if (ok) {
                texW = size[0];
                texH = size[1];
                return;
            }
        }
        throw new IllegalStateException("развёртка не помещается");
    }

    static BufferedImage texture, glowmask;

    /**
     * Доля цвета светящегося текселя в основной текстуре; остальное несёт glowmask. Слой свечения (RenderType.eyes)
     * прибавляется к основе, а не заменяет её: полный цвет в обоих слоях удваивался, и голубой выходил белым.
     * Сумма долей — 1, поэтому на свету видно ровно цвет палитры, в темноте тот же оттенок чуть тусклее.
     */
    static double GLOW_BASE = 0.25;

    /** У кристаллов фокусов свечение слабее: среди них есть светлые, а шейдерпак яркое выбеливает. */
    static double glowBase(Cube q) {
        return q.mat == Mat.FOCUS ? 0.5 : GLOW_BASE;
    }

    static void paintTextures() {
        texture = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
        glowmask = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
        boolean[] glow = new boolean[1];
        for (Cube q : CUBES) {
            for (Face f : Face.values()) {
                int[] r = rect(q, f);
                for (int j = 0; j < r[3]; j++) {
                    for (int i = 0; i < r[2]; i++) {
                        int[] p = texel(q, f, i, j);
                        int rgb = paint(q, f, p[0], p[1], p[2], glow);
                        texture.setRGB(r[0] + i, r[1] + j, 0xFF000000 | (glow[0] ? mul(rgb, glowBase(q)) : rgb));
                        if (glow[0]) {
                            glowmask.setRGB(r[0] + i, r[1] + j, 0xFF000000 | mul(rgb, 1 - glowBase(q)));
                        }
                    }
                }
            }
        }
    }

    // ================= анимации =================
    // Кости: gun — всё оружие (отдача, наклон), magazine — магазин (уходит вниз при перезарядке),
    // cooler — охладитель (дрожит при перегреве). Длительности совпадают с конфигом: перезарядка 2 с, перегрев 3 с.

    static final String ANIMATIONS = """
            {
              "format_version": "1.8.0",
              "animations": {
                "fire": {
                  "animation_length": 0.15,
                  "bones": {
                    "gun": {
                      "rotation": {"0.0": [0, 0, 0], "0.04": [-3, 0, 0], "0.15": [0, 0, 0]},
                      "position": {"0.0": [0, 0, 0], "0.04": [0, 0.3, 2], "0.15": [0, 0, 0]}
                    },
                    "coils": {
                      "scale": {"0.0": [1, 1, 1], "0.03": [1.06, 1.06, 1], "0.12": [1, 1, 1]}
                    }
                  }
                },
                "reload": {
                  "animation_length": 2.0,
                  "bones": {
                    "gun": {
                      "rotation": {"0.0": [0, 0, 0], "0.3": [8, 0, -22], "1.6": [8, 0, -22], "2.0": [0, 0, 0]}
                    },
                    "magazine": {
                      "position": {"0.0": [0, 0, 0], "0.3": [0, 0, 0], "0.6": [0, -12, 0], "1.1": [0, -12, 0], "1.45": [0, 0.6, 0], "1.55": [0, 0, 0]}
                    }
                  }
                },
                "overheat": {
                  "animation_length": 3.0,
                  "bones": {
                    "gun": {
                      "rotation": {"0.0": [0, 0, 0], "0.25": [7, 0, 0], "2.5": [7, 0, 0], "3.0": [0, 0, 0]}
                    },
                    "cooler": {
                      "position": {"0.0": [0, 0, 0], "0.1": [0.4, 0, 0], "0.2": [-0.4, 0, 0], "0.3": [0.4, 0, 0], "0.4": [-0.4, 0, 0],
                        "0.5": [0.3, 0, 0], "0.7": [-0.3, 0, 0], "0.9": [0.2, 0, 0], "1.2": [-0.2, 0, 0], "1.6": [0.1, 0, 0], "2.0": [0, 0, 0]},
                      "scale": {"0.0": [1, 1, 1], "0.3": [1.08, 1.08, 1], "2.4": [1.08, 1.08, 1], "3.0": [1, 1, 1]}
                    }
                  }
                }
              }
            }
            """;

    // ================= geo.json =================

    /** Число для файла geo: три знака после точки, без лишних нулей. Почти целые и почти нулевые — целыми (без «-0.»). */
    static String num(double v) {
        double r = Math.round(v * 1000) / 1000.0;
        if (r == Math.rint(r)) {
            return Long.toString((long) r);
        }
        return String.format(Locale.ROOT, "%.3f", r).replaceAll("0+$", "");
    }

    /** UV граней куба по отдельности — та же раскладка, что у box-UV; низ перевёрнут, как делает его GeckoLib. */
    static String faceUv(Cube q) {
        StringBuilder s = new StringBuilder("{");
        String[] names = {"up", "down", "east", "north", "west", "south"};
        Face[] faces = {Face.UP, Face.DOWN, Face.EAST, Face.NORTH, Face.WEST, Face.SOUTH};
        for (int i = 0; i < faces.length; i++) {
            int[] r = rect(q, faces[i]);
            boolean flip = faces[i] == Face.DOWN;
            s.append(i > 0 ? ", " : "").append("\"").append(names[i]).append("\": {\"uv\": [").append(r[0]).append(", ")
                    .append(flip ? r[1] + r[3] : r[1]).append("], \"uv_size\": [").append(r[2]).append(", ").append(flip ? -r[3] : r[3]).append("]}");
        }
        return s.append("}").toString();
    }

    static String geoJson() {
        double k = GEO_SCALE;
        StringBuilder s = new StringBuilder();
        s.append("{\n  \"format_version\": \"1.12.0\",\n  \"minecraft:geometry\": [\n    {\n");
        s.append("      \"description\": {\n        \"identifier\": \"geometry." + NAME + "\",\n");
        s.append("        \"texture_width\": ").append(texW).append(",\n        \"texture_height\": ").append(texH).append(",\n");
        s.append("        \"visible_bounds_width\": 6,\n        \"visible_bounds_height\": 4,\n        \"visible_bounds_offset\": [0, 1, 0]\n      },\n");
        s.append("      \"bones\": [\n");
        int n = 0;
        for (Bone b : BONES.values()) {
            s.append("        {\"name\": \"").append(b.name).append("\"");
            if (b.parent != null) {
                s.append(", \"parent\": \"").append(b.parent).append("\"");
            }
            s.append(", \"pivot\": [").append(num(b.px * k)).append(", ").append(num(b.py * k)).append(", ").append(num(b.pz * k)).append("]");
            List<Cube> own = CUBES.stream().filter(q -> q.bone.equals(b.name)).toList();
            if (!own.isEmpty()) {
                s.append(", \"cubes\": [\n");
                for (int i = 0; i < own.size(); i++) {
                    Cube q = own.get(i);
                    s.append("          {\"origin\": [").append(num(q.x * k)).append(", ").append(num(q.y * k)).append(", ").append(num(q.z * k))
                            .append("], \"size\": [").append(num(q.w * k)).append(", ").append(num(q.h * k)).append(", ").append(num(q.d * k)).append("]");
                    if (q.inflate != 0) {
                        s.append(", \"inflate\": ").append(num(q.inflate * k));
                    }
                    if (q.axis != 0 || q.yaw != 0) {
                        s.append(", \"pivot\": [").append(num((q.x + q.w / 2.0) * k)).append(", ").append(num((q.y + q.h / 2.0) * k)).append(", ")
                                .append(num((q.z + q.d / 2.0) * k)).append("], \"rotation\": [")
                                .append(q.axis == 1 ? num(q.deg) : "0").append(", ").append(num((q.axis == 2 ? q.deg : 0) + q.yaw)).append(", ").append(q.axis == 3 ? num(q.deg) : "0").append("]");
                    }
                    s.append(", \"uv\": ").append(k == 1 ? "[" + q.u + ", " + q.v + "]" : faceUv(q)).append("}")
                            .append(i < own.size() - 1 ? ",\n" : "\n");
                }
                s.append("        ]");
            }
            s.append("}").append(++n < BONES.size() ? ",\n" : "\n");
        }
        s.append("      ]\n    }\n  ]\n}\n");
        return s.toString();
    }

    // ================= предпросмотр =================

    /** Состояние прокачки: по сегментам — ступень пути основы (0–3), ступень пути деталей (0–3), вершина. */
    record Look(int[] base, int[] add, boolean[] apex) {
        static Look of(int base, int add, boolean apex) {
            int[] b = new int[6], a = new int[6];
            boolean[] x = new boolean[6];
            Arrays.fill(b, base);
            Arrays.fill(a, add);
            Arrays.fill(x, apex);
            return new Look(b, a, x);
        }

        Look with(int segment, int base, int add, boolean apex) {
            Look l = new Look(this.base.clone(), this.add.clone(), this.apex.clone());
            l.base[segment] = base;
            l.add[segment] = add;
            l.apex[segment] = apex;
            return l;
        }

        boolean visible(String bone) {
            for (int i = 0; i < SEGMENTS.length; i++) {
                String p = SEGMENTS[i] + "_";
                if (bone.startsWith(p)) {
                    String part = bone.substring(p.length());
                    if (part.startsWith("base")) {
                        return part.charAt(4) - '0' == base[i];
                    }
                    if (part.startsWith("add")) {
                        return part.charAt(3) - '0' <= add[i];
                    }
                    if (part.startsWith("crystal")) {
                        // Кристаллы фокусов: в предпросмотре — целые во всех открытых гнёздах.
                        int socket = part.charAt(7) - '0';
                        return socket <= base[i] && part.endsWith(new String[]{"_emerald", "_lapis", "_amethyst", "_diamond"}[socket]);
                    }
                    return apex[i];
                }
            }
            return true;
        }
    }

    /**
     * Поза для предпросмотра анимаций: кость → {поворот x, y, z, сдвиг x, y, z, масштаб x, y, z}; пусто — покой.
     * Порядок и знаки — как у GeckoLib: масштаб, повороты X, Y, Z вокруг опоры, сдвиг, затем то же у родителя.
     */
    static Map<String, double[]> POSE = Map.of();

    static double[] posed(String bone, double[] p) {
        for (Bone b = BONES.get(bone); b != null; b = b.parent == null ? null : BONES.get(b.parent)) {
            double[] v = POSE.get(b.name);
            if (v == null) {
                continue;
            }
            double x = (p[0] - b.px) * v[6], y = (p[1] - b.py) * v[7], z = (p[2] - b.pz) * v[8];
            double t = Math.toRadians(-v[0]), c = Math.cos(t), s = Math.sin(t);
            double y1 = y * c - z * s, z1 = y * s + z * c;
            t = Math.toRadians(-v[1]);
            c = Math.cos(t);
            s = Math.sin(t);
            double x2 = x * c - z1 * s, z2 = x * s + z1 * c;
            t = Math.toRadians(-v[2]);
            c = Math.cos(t);
            s = Math.sin(t);
            p = new double[]{x2 * c - y1 * s + b.px + v[3], x2 * s + y1 * c + b.py + v[4], z2 + b.pz + v[5]};
        }
        return p;
    }

    /** Ортографический снимок модели: поворот вокруг Y (yaw) и наклон (pitch), градусы. */
    static BufferedImage render(Look look, double yaw, double pitch, double scale, int W, int H) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int g = 0x16 + (y * 0x0C) / H;
                img.setRGB(x, y, (g << 16) | (g << 8) | (g + 6));
            }
        }
        double[] depth = new double[W * H];
        Arrays.fill(depth, Double.NEGATIVE_INFINITY);
        double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw));
        double cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        boolean[] glow = new boolean[1];
        for (Cube q : CUBES) {
            if (!look.visible(q.bone)) {
                continue;
            }
            double k = q.inflate;
            for (Face f : Face.values()) {
                double[] nrm = switch (f) {
                    case UP -> new double[]{0, 1, 0};
                    case DOWN -> new double[]{0, -1, 0};
                    case EAST -> new double[]{1, 0, 0};
                    case WEST -> new double[]{-1, 0, 0};
                    case NORTH -> new double[]{0, 0, -1};
                    case SOUTH -> new double[]{0, 0, 1};
                };
                nrm = turn(q, nrm[0], nrm[1], nrm[2], false);
                if (!POSE.isEmpty()) {
                    double[] at = {q.x + q.w / 2.0, q.y + q.h / 2.0, q.z + q.d / 2.0};
                    double[] p0 = posed(q.bone, at), p1 = posed(q.bone, new double[]{at[0] + nrm[0], at[1] + nrm[1], at[2] + nrm[2]});
                    double len = Math.max(1e-6, Math.hypot(Math.hypot(p1[0] - p0[0], p1[1] - p0[1]), p1[2] - p0[2]));
                    nrm = new double[]{(p1[0] - p0[0]) / len, (p1[1] - p0[1]) / len, (p1[2] - p0[2]) / len};
                }
                double[] rn = rot(nrm[0], nrm[1], nrm[2], cy, sy, cp, sp);
                if (!EYE && rn[2] <= 0.001) {
                    continue;
                }
                double light = 0.62 + 0.38 * Math.max(0, rn[0] * -0.35 + rn[1] * 0.6 + rn[2] * 0.72);
                int[] r = rect(q, f);
                for (int j = 0; j < r[3]; j++) {
                    for (int i = 0; i < r[2]; i++) {
                        int[] p = texel(q, f, i, j);
                        int rgb = paint(q, f, p[0], p[1], p[2], glow);
                        rgb = mul(rgb, glow[0] ? glowBase(q) * light + 1 - glowBase(q) : light);
                        // Четыре угла текселя в координатах куба (0..размер), затем в мире с учётом inflate.
                        double[][] corners = new double[4][];
                        for (int cnr = 0; cnr < 4; cnr++) {
                            double da = (cnr == 1 || cnr == 2) ? 1 : 0, db = cnr >= 2 ? 1 : 0;
                            double lx, ly, lz;
                            switch (f) {
                                case UP -> { lx = p[0] + da; ly = q.h; lz = p[2] + db; }
                                case DOWN -> { lx = p[0] + da; ly = 0; lz = p[2] + db; }
                                case EAST -> { lx = q.w; ly = p[1] + db; lz = p[2] + da; }
                                case WEST -> { lx = 0; ly = p[1] + db; lz = p[2] + da; }
                                case NORTH -> { lx = p[0] + da; ly = p[1] + db; lz = 0; }
                                default -> { lx = p[0] + da; ly = p[1] + db; lz = q.d; }
                            }
                            double[] wp = turn(q, q.x - k + lx * (q.w + 2 * k) / q.w, q.y - k + ly * (q.h + 2 * k) / q.h,
                                    q.z - k + lz * (q.d + 2 * k) / q.d, true);
                            wp = posed(q.bone, wp);
                            double[] v = project(wp, cy, sy, cp, sp);
                            corners[cnr] = new double[]{W / 2.0 + v[0] * scale, H / 2.0 - v[1] * scale, v[2]};
                        }
                        fill(img, depth, corners, rgb);
                    }
                }
            }
        }
        return img;
    }

    /**
     * Точный вид из игры вместо поворота yaw/pitch: матрица 3×4 из координат файла в координаты кадра (зритель на +Z).
     * EYE — перспектива: зритель в начале координат смотрит в −Z, как камера от первого лица.
     */
    static double[] VIEW;
    static boolean EYE;

    /** Точка модели на кадре: {x, y, глубина}. */
    static double[] project(double[] p, double cy, double sy, double cp, double sp) {
        if (VIEW == null) {
            return rot(p[0] - CENTER[0], p[1] - CENTER[1], p[2] - CENTER[2], cy, sy, cp, sp);
        }
        double[] v = rot(p[0], p[1], p[2], cy, sy, cp, sp);
        for (int i = 0; i < 3; i++) {
            v[i] += VIEW[i * 4 + 3];
        }
        if (EYE) {
            double z = Math.max(1e-3, -v[2]);
            return new double[]{v[0] / z, v[1] / z, 1 / z};
        }
        return v;
    }

    static double[] rot(double x, double y, double z, double cy, double sy, double cp, double sp) {
        if (VIEW != null) {
            return new double[]{VIEW[0] * x + VIEW[1] * y + VIEW[2] * z, VIEW[4] * x + VIEW[5] * y + VIEW[6] * z,
                    VIEW[8] * x + VIEW[9] * y + VIEW[10] * z};
        }
        double x1 = x * cy + z * sy, z1 = -x * sy + z * cy;
        double y2 = y * cp - z1 * sp, z2 = y * sp + z1 * cp;
        return new double[]{x1, y2, z2};
    }

    static int mul(int rgb, double k) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * k), g = (int) Math.min(255, ((rgb >> 8) & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
        return (r << 16) | (g << 8) | b;
    }

    /** Заливка выпуклого четырёхугольника с буфером глубины (глубина линейна по экрану). */
    static void fill(BufferedImage img, double[] depth, double[][] c, int rgb) {
        int W = img.getWidth(), H = img.getHeight();
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] p : c) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        double ux = c[1][0] - c[0][0], uy = c[1][1] - c[0][1], uz = c[1][2] - c[0][2];
        double vx = c[3][0] - c[0][0], vy = c[3][1] - c[0][1], vz = c[3][2] - c[0][2];
        double det = ux * vy - uy * vx;
        if (Math.abs(det) < 1e-9) {
            return;
        }
        for (int y = (int) Math.floor(minY); y <= (int) Math.ceil(maxY); y++) {
            for (int x = (int) Math.floor(minX); x <= (int) Math.ceil(maxX); x++) {
                if (x < 0 || y < 0 || x >= W || y >= H) {
                    continue;
                }
                double px = x + 0.5 - c[0][0], py = y + 0.5 - c[0][1];
                double s = (px * vy - py * vx) / det, t = (ux * py - uy * px) / det;
                if (s < -0.02 || s > 1.02 || t < -0.02 || t > 1.02) {
                    continue;
                }
                double z = c[0][2] + s * uz + t * vz;
                if (z > depth[y * W + x]) {
                    depth[y * W + x] = z;
                    img.setRGB(x, y, rgb);
                }
            }
        }
    }

    record Shot(String label, Look look) {
    }

    /** Лист: строки — состояния, столбцы — вид в три четверти и сбоку. */
    static BufferedImage sheet(String title, List<Shot> shots) {
        int cw = 520, ch = 250, head = 34;
        BufferedImage out = new BufferedImage(cw * 2, head + ch * shots.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x1A1720));
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setColor(new Color(0xE8E0D0));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(title, 12, 23);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (int i = 0; i < shots.size(); i++) {
            Shot s = shots.get(i);
            int y = head + i * ch;
            g.drawImage(render(s.look, 215, 20, 6.2, cw - 2, ch - 2), 0, y, null);
            g.drawImage(render(s.look, 270, 0, 6.2, cw - 2, ch - 2), cw, y, null);
            g.setColor(new Color(0xB08D57));
            g.drawRect(0, y, cw - 2, ch - 2);
            g.drawRect(cw, y, cw - 2, ch - 2);
            g.setColor(new Color(0xE8E0D0));
            g.drawString(s.label, 10, y + 18);
        }
        g.dispose();
        return out;
    }

    /** Проверка: видимые одновременно кубы не должны иметь совпадающих граней в одной плоскости (мерцание в игре). */
    static void checkCoplanar() {
        int warn = 0;
        for (int i = 0; i < CUBES.size(); i++) {
            for (int j = i + 1; j < CUBES.size(); j++) {
                Cube p = CUBES.get(i), q = CUBES.get(j);
                if (!together(p.bone, q.bone) || p.axis != 0 || q.axis != 0 || p.yaw != 0 || q.yaw != 0 || p.round || q.round) {
                    continue;
                }
                double[] a = bounds(p), b = bounds(q);
                for (int axis = 0; axis < 3; axis++) {
                    int o1 = (axis + 1) % 3, o2 = (axis + 2) % 3;
                    double ov1 = Math.min(a[o1 + 3], b[o1 + 3]) - Math.max(a[o1], b[o1]);
                    double ov2 = Math.min(a[o2 + 3], b[o2 + 3]) - Math.max(a[o2], b[o2]);
                    if (ov1 <= 1e-6 || ov2 <= 1e-6) {
                        continue;
                    }
                    for (int side = 0; side < 2; side++) {
                        if (Math.abs(a[axis + side * 3] - b[axis + side * 3]) < 1e-6) {
                            System.out.println("  грани в одной плоскости: " + p.bone + " " + p.mat + " и " + q.bone + " " + q.mat
                                    + " (ось " + "xyz".charAt(axis) + (side == 0 ? "−" : "+") + ")");
                            warn++;
                        }
                    }
                }
            }
        }
        System.out.println("Проверка граней: " + (warn == 0 ? "совпадений нет" : warn + " совпадений"));
    }

    static double[] bounds(Cube q) {
        double k = q.inflate;
        return new double[]{q.x - k, q.y - k, q.z - k, q.x + q.w + k, q.y + q.h + k, q.z + q.d + k};
    }

    /** Могут ли две кости быть видны одновременно: разные варианты основы одного сегмента — нет. */
    static boolean together(String a, String b) {
        // Подкладка прототипа брони видна только вместе с основой 0.
        if (a.contains("_item") && b.matches(".*_base[123].*") || b.contains("_item") && a.matches(".*_base[123].*")) {
            return false;
        }
        if (a.contains("_crystal") && b.contains("_crystal") && !a.equals(b) && a.charAt(13) == b.charAt(13)) {
            return false;
        }
        for (String s : SEGMENTS) {
            if (a.startsWith(s + "_base") && b.startsWith(s + "_base")) {
                return a.equals(b);
            }
        }
        return true;
    }

    /** Анимации пишутся только в первый раз: дальше их правят в самом файле, генератор правок не затирает. */
    static void writeNew(Path file, String text) throws IOException {
        if (Files.notExists(file)) {
            Files.writeString(file, text, StandardCharsets.UTF_8);
        }
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        Path preview = args.length > 1 ? Path.of(args[1]) : null;
        build();
        pack();
        paintTextures();
        checkCoplanar();
        Files.createDirectories(assets.resolve("geo/item"));
        Files.createDirectories(assets.resolve("textures/artifact"));
        Files.writeString(assets.resolve("geo/item/gauss_gun.geo.json"), geoJson(), StandardCharsets.UTF_8);
        Files.createDirectories(assets.resolve("animations/item"));
        writeNew(assets.resolve("animations/item/gauss_gun.animation.json"), ANIMATIONS);
        ImageIO.write(texture, "png", assets.resolve("textures/artifact/gauss_gun.png").toFile());
        ImageIO.write(glowmask, "png", assets.resolve("textures/artifact/gauss_gun_glowmask.png").toFile());
        System.out.println("Кубов: " + CUBES.size() + ", костей: " + BONES.size() + ", текстура " + texW + "×" + texH);
        if (preview != null) {
            Files.createDirectories(preview);
            Look proto = Look.of(0, 0, false);
            ImageIO.write(sheet("Гаусс-пушка: облик по ступеням (все сегменты разом)", List.of(
                    new Shot("Прототип — сегменты не тронуты", proto),
                    new Shot("Оба пути I — переход, первая деталь", Look.of(1, 1, false)),
                    new Shot("Оба пути II — переход, две детали", Look.of(2, 2, false)),
                    new Shot("Оба пути III и вершины — финал", Look.of(3, 3, true)))),
                    "png", preview.resolve("gauss-stages.png").toFile());
            ImageIO.write(sheet("Гаусс-пушка: пути по отдельности", List.of(
                    new Shot("Только пути основы III — детали не тронуты", Look.of(3, 0, false)),
                    new Shot("Только пути деталей III — основа прототипа", Look.of(0, 3, false)),
                    new Shot("Прототип с вершинами", Look.of(0, 0, true)),
                    new Shot("Частичная прокачка: ствол III/I, катушки I/III, прицел II/II, остальное — прототип",
                            proto.with(0, 3, 1, true).with(1, 1, 3, false).with(5, 2, 2, false)))),
                    "png", preview.resolve("gauss-mix.png").toFile());
            ImageIO.write(texture, "png", preview.resolve("gauss-texture.png").toFile());
        }
    }
}
