import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Generates the original OVE-104 cone atlas. Four 64x64 cells per state row:
 * 0 upright, 1 airborne, 2 toppled/resting, 3 rolling. Every cell keeps a real alpha channel.
 *
 * <p>Run from the repository root: {@code java scripts/generate_cone_sprite_sheet.java}.
 */
public final class GenerateConeSpriteSheet {

    private static final int CELL = 64;
    private static final int COLUMNS = 4;
    private static final int ROWS = 4;
    private static final Color OUTLINE = new Color(52, 30, 12, 255);
    private static final Color ORANGE = new Color(235, 108, 28, 255);
    private static final Color ORANGE_DARK = new Color(183, 70, 16, 255);
    private static final Color WHITE = new Color(245, 243, 232, 255);
    private static final Color BASE = new Color(78, 72, 62, 255);

    private GenerateConeSpriteSheet() {
    }

    public static void main(String[] args) throws Exception {
        BufferedImage sheet = new BufferedImage(CELL * COLUMNS, CELL * ROWS,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = sheet.createGraphics();
        try {
            graphics.setComposite(java.awt.AlphaComposite.Clear);
            graphics.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
            graphics.setComposite(java.awt.AlphaComposite.SrcOver);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);

            for (int frame = 0; frame < COLUMNS; frame++) {
                drawUpright(cell(graphics, 0, frame));
                drawLying(cell(graphics, 1, frame), -20f + frame * 13f);
                drawLying(cell(graphics, 2, frame), new float[] {0f, 8f, -8f, 4f}[frame]);
                drawLying(cell(graphics, 3, frame), frame * 45f);
            }
        } finally {
            graphics.dispose();
        }
        File output = new File(
                "src/main/resources/assets/images/tracks/cone-sprite-sheet-v1.png");
        output.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", output);
        System.out.println("wrote " + output.getPath() + " ("
                + sheet.getWidth() + "x" + sheet.getHeight() + ")");
    }

    private static Graphics2D cell(Graphics2D graphics, int row, int column) {
        Graphics2D cell = (Graphics2D) graphics.create();
        cell.translate(column * CELL, row * CELL);
        return cell;
    }

    private static void drawUpright(Graphics2D g) {
        // Soft ground shadow, fully faded before the cell border so no square plate remains.
        drawSoftShadow(g, 33.5f, 35f, 24f, 0.30f);

        // Top view of a real cone: dark base rim, orange body, clear reflective band and orange cap.
        fillCircle(g, 32f, 32f, 22f, new Color(96, 51, 20, 255));
        fillCircle(g, 32f, 32f, 20.5f, ORANGE_DARK);
        fillCircle(g, 32f, 32f, 18.8f, ORANGE);
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(OUTLINE);
        g.draw(new Ellipse2D.Float(10f, 10f, 44f, 44f));

        // White band and orange cap; the centre stays orange, not a target-like dark hole.
        fillCircle(g, 32f, 32f, 15f, WHITE);
        fillCircle(g, 32f, 32f, 11.2f, ORANGE);
        fillCircle(g, 32f, 32f, 7.2f, new Color(244, 128, 44, 255));
        g.setColor(ORANGE_DARK);
        g.setStroke(new BasicStroke(1.1f));
        g.draw(new Ellipse2D.Float(24.8f, 24.8f, 14.4f, 14.4f));

        // Small top highlight keeps the plastic read at all zooms.
        g.setColor(new Color(255, 224, 181, 220));
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Arc2D.Float(19f, 19f, 26f, 26f, 35f, 55f,
                java.awt.geom.Arc2D.OPEN));
    }

    private static void drawLying(Graphics2D g, float degrees) {
        AffineTransform original = g.getTransform();
        g.rotate(Math.toRadians(degrees), 32f, 32f);
        drawSoftShadow(g, 31f, 34f, 23f, 0.24f);

        // Base at the left end, body pointing right.
        g.setColor(BASE);
        g.fill(new Ellipse2D.Float(8f, 19f, 15f, 26f));
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new Ellipse2D.Float(8f, 19f, 15f, 26f));

        Path2D.Float body = new Path2D.Float();
        body.moveTo(20f, 18f);
        body.lineTo(47f, 27f);
        body.lineTo(55f, 32f);
        body.lineTo(47f, 37f);
        body.lineTo(20f, 46f);
        body.closePath();
        g.setColor(ORANGE);
        g.fill(body);
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(body);

        Path2D.Float band = new Path2D.Float();
        band.moveTo(31f, 22f);
        band.lineTo(37f, 25f);
        band.lineTo(37f, 39f);
        band.lineTo(31f, 42f);
        band.closePath();
        g.setColor(WHITE);
        g.fill(band);

        Path2D.Float tip = new Path2D.Float();
        tip.moveTo(46f, 27f);
        tip.lineTo(55f, 32f);
        tip.lineTo(47f, 37f);
        tip.closePath();
        g.setColor(ORANGE_DARK);
        g.fill(tip);

        g.setColor(new Color(255, 205, 148, 200));
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(22f, 23f, 44f, 29f));

        g.setTransform(original);
    }

    private static void fillCircle(Graphics2D g, float centerX, float centerY, float radius,
            Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Float(centerX - radius, centerY - radius, radius * 2f, radius * 2f));
    }

    /** Radial shadow that reaches zero alpha well inside the cell border. */
    private static void drawSoftShadow(Graphics2D g, float centerX, float centerY, float radius,
            float alpha) {
        RadialGradientPaint paint = new RadialGradientPaint(
                new Point2D.Float(centerX, centerY), radius,
                new float[] {0f, 0.62f, 1f},
                new Color[] {
                    new Color(0f, 0f, 0f, alpha),
                    new Color(0f, 0f, 0f, alpha * 0.55f),
                    new Color(0f, 0f, 0f, 0f),
                },
                MultipleGradientPaint.CycleMethod.NO_CYCLE);
        g.setPaint(paint);
        g.fill(new Ellipse2D.Float(centerX - radius, centerY - radius,
                radius * 2f, radius * 2f));
    }
}
