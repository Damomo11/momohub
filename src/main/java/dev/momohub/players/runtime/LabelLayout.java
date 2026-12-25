package dev.momohub.players.runtime;

/** GUI coordinates, snapped to physical pixels to keep small bitmap glyphs legible. */
record LabelLayout(float center, float top, float scale) {
    static LabelLayout fit(float x, float bottom, int width, int height, int screenWidth, int screenHeight,
                           int guiScale, int percent) {
        int pixels = Math.max(2, Math.round(screenHeight * guiScale / 500f));
        float limit = Math.min((screenWidth - 8f) / width, screenHeight * 0.44f / height);
        // Shrinking should still work when a long tag already fills its available space at 100%.
        float baseline = Math.min(pixels / (float) guiScale, limit);
        float scale = Math.min(baseline * (percent / 100f), limit);
        float half = width * scale / 2;
        float center = Math.clamp(x, half + 2, screenWidth - half - 2);
        float top = Math.max(2, bottom - height * scale);
        return new LabelLayout(Math.round(center * guiScale) / (float) guiScale,
            Math.round(top * guiScale) / (float) guiScale, scale);
    }
}
