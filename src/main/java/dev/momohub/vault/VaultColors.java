package dev.momohub.vault;

/** Palette used by 宝库追踪 configuration; colors are stored as 0xRRGGBB. */
public final class VaultColors {
    public static final int RED = 0xFF3C3C;
    public static final int ORANGE = 0xFF9A3C;
    public static final int YELLOW = 0xFFD84A;
    public static final int GREEN = 0x00FF80;
    public static final int CYAN = 0x36D6E0;
    public static final int BLUE = 0x40A0FF;
    public static final int PURPLE = 0x9C7BFF;
    public static final int PINK = 0xFF7BC8;
    public static final int WHITE = 0xFFFFFF;

    private static final int[] RGB = {RED, ORANGE, YELLOW, GREEN, CYAN, BLUE, PURPLE, PINK, WHITE};
    public static final String[] LABELS = {"红", "橙", "黄", "绿", "青", "蓝", "紫", "粉", "白"};

    private VaultColors() {}

    public static int rgb(int index) {
        return RGB[Math.clamp(index, 0, RGB.length - 1)];
    }

    public static int index(int rgb) {
        int value = rgb & 0xFFFFFF;
        for (int i = 0; i < RGB.length; i++) if (RGB[i] == value) return i;
        return 0;
    }

    public static boolean contains(int rgb) {
        int value = rgb & 0xFFFFFF;
        for (int color : RGB) if (color == value) return true;
        return false;
    }

    public static int normalize(int rgb, int fallback) {
        return contains(rgb) ? rgb & 0xFFFFFF : fallback;
    }

    public static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
