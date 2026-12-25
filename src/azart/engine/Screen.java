package azart.engine;

/** A window of the game. */
public abstract class Screen {
    protected final Component title;
    protected int width, height;
    protected Font font;

    protected Screen(Component title) { this.title = title; }

    void open(int w, int h, Font f) {
        width = w;
        height = h;
        font = f;
    }

    public abstract void render(GuiGraphics g, int mouseX, int mouseY, float partial);

    /** Around the picture of the game. */
    protected void renderBackground(GuiGraphics g) { g.fill(0, 0, width, height, 0xFF0D0908); }

    public boolean mouseClicked(double x, double y, int button) { return false; }

    public boolean mouseReleased(double x, double y, int button) { return false; }

    public boolean mouseScrolled(double x, double y, double by) { return false; }

    /** Escape. */
    public void onClose() { Game.setScreen(null); }

    public void removed() {}
}
