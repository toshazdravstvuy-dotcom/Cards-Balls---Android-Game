package azart.engine;

/** Flat drawing of the windows. A place with a larger z lies above. */
public final class GuiGraphics {
    private final PoseStack pose = new PoseStack();
    private float r = 1, g = 1, b = 1, a = 1;
    private final int width, height;

    public GuiGraphics(int width, int height) {
        this.width = width;
        this.height = height;
        Batch.flush();
        Gl.clearDepth();
        Gl.flat(width, height);
    }

    public PoseStack pose() { return pose; }

    public void setColor(float r, float g, float b, float a) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    private void corner(float x, float y, float u, float v, int c) {
        float a = (c >>> 24) / 255f;
        Batch.corner(pose.x(x, y, 0), pose.y(x, y, 0), pose.z(x, y, 0), u, v, (c >> 16 & 255) / 255f * a, (c >> 8 & 255) / 255f * a, (c & 255) / 255f * a, a);
    }

    public void fill(int x0, int y0, int x1, int y1, int color) { fillGradient(x0, y0, x1, y1, color, color); }

    public void fillGradient(int x0, int y0, int x1, int y1, int up, int down) {
        Batch.use("hall/white.png");
        corner(x0, y0, 0.5f, 0.5f, up);
        corner(x1, y0, 0.5f, 0.5f, up);
        corner(x1, y1, 0.5f, 0.5f, down);
        corner(x0, y1, 0.5f, 0.5f, down);
    }

    /** A part of a picture, in points of the picture. */
    public void blit(ResourceLocation what, int x, int y, int w, int h, float u, float v, int uw, int vh, int all, int high) {
        Batch.use(what.path());
        float u0 = u / all, v0 = v / high, u1 = (u + uw) / all, v1 = (v + vh) / high;
        float[] xs = {x, x + w, x + w, x}, ys = {y, y, y + h, y + h}, us = {u0, u1, u1, u0}, vs = {v0, v0, v1, v1};
        for (int i = 0; i < 4; i++) Batch.corner(pose.x(xs[i], ys[i], 0), pose.y(xs[i], ys[i], 0), pose.z(xs[i], ys[i], 0), us[i], vs[i], r * a, g * a, b * a, a);
    }

    public void drawString(Font f, String s, int x, int y, int color, boolean shadow) {
        // Without an alpha of its own a text is solid.
        if ((color & 0xFC000000) == 0) color |= 0xFF000000;
        if (shadow) f.draw(pose, s, x + 1, y + 1, 0, color & 0xFF000000 | (color & 0xFCFCFC) >> 2);
        f.draw(pose, s, x, y, 0.03f, color);
    }

    public void drawString(Font f, String s, int x, int y, int color) { drawString(f, s, x, y, color, true); }

    public void drawString(Font f, Component c, int x, int y, int color) { drawString(f, c.text(), x, y, color, true); }

    public void drawString(Font f, Component c, int x, int y, int color, boolean shadow) { drawString(f, c.text(), x, y, color, shadow); }

    public void drawString(Font f, FormattedCharSequence c, int x, int y, int color) { drawString(f, c.text(), x, y, color, true); }

    public void drawString(Font f, FormattedCharSequence c, int x, int y, int color, boolean shadow) { drawString(f, c.text(), x, y, color, shadow); }

    /** Only this part of the window is drawn until the end. */
    public void enableScissor(int x0, int y0, int x1, int y1) {
        Batch.flush();
        Gl.scissor(x0, height - y1, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
    }

    public void disableScissor() {
        Batch.flush();
        Gl.noScissor();
    }
}
