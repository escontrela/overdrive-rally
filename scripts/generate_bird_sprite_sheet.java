import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Generates the original OVE-110 top-down bird atlas.
 *
 * <p>One row of four 128x128 transparent cells, ordered as a wing cycle: fully extended, mid
 * down-stroke/swept back, folded and mid up-stroke/swept forward. The silhouette is authored here
 * from simple geometry; it is not copied from any other game. The head points up in the cell so
 * the renderer can rotate by the flight heading with the same convention as Astra.
 *
 * <p>Run from the repository root:
 * {@code java scripts/generate_bird_sprite_sheet.java}
 */
public final class GenerateBirdSpriteSheet {

    private static final int CELL = 128;
    private static final int FRAMES = 4;
    private static final Color OUTLINE = new Color(31, 22, 15, 255);
    private static final Color WING = new Color(88, 60, 39, 255);
    private static final Color WING_LIGHT = new Color(124, 91, 61, 255);
    private static final Color WING_DARK = new Color(60, 41, 28, 255);
    private static final Color BODY = new Color(70, 47, 31, 255);
    private static final Color BELLY = new Color(139, 105, 72, 255);
    private static final Color HEAD = new Color(56, 37, 24, 255);
    private static final Color BEAK = new Color(220, 164, 65, 255);
    private static final Color EYE = new Color(233, 220, 184, 255);

    private GenerateBirdSpriteSheet() {
    }

    public static void main(String[] args) throws Exception {
        BufferedImage sheet = new BufferedImage(CELL * FRAMES, CELL,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = sheet.createGraphics();
        try {
            graphics.setComposite(AlphaComposite.Clear);
            graphics.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
            graphics.setComposite(AlphaComposite.SrcOver);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);

            for (int frame = 0; frame < FRAMES; frame++) {
                Graphics2D cell = (Graphics2D) graphics.create();
                cell.translate(frame * CELL, 0);
                drawBird(cell, frame);
                cell.dispose();
            }
        } finally {
            graphics.dispose();
        }

        File output = new File(
                "src/main/resources/assets/images/ambient/bird-sprite-sheet-v1.png");
        output.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", output);
        System.out.println("wrote " + output.getPath() + " ("
                + sheet.getWidth() + "x" + sheet.getHeight() + ")");
    }

    private static void drawBird(Graphics2D g, int frame) {
        // Wings first; the body overlays the roots so every pose keeps one identity and size.
        drawWing(g, 1, frame);
        drawWing(g, -1, frame);
        drawBody(g);
    }

    private static void drawWing(Graphics2D g, int side, int frame) {
        AffineTransform original = g.getTransform();
        float rotate;
        float scale;
        switch (frame) {
            case 0 -> { rotate = 0f; scale = 1f; }          // fully extended
            case 1 -> { rotate = 15f; scale = 0.96f; }      // mid down-stroke, swept back
            case 2 -> { rotate = 56f; scale = 0.62f; }      // folded
            case 3 -> { rotate = -15f; scale = 0.94f; }     // mid up-stroke, swept forward
            default -> throw new IllegalArgumentException("unknown wing frame " + frame);
        }
        // Mirror around the body axis, then rotate/scale around the same cell centre.
        g.translate(64f, 64f);
        g.scale(side, 1f);
        g.rotate(Math.toRadians(rotate));
        g.scale(scale, scale);
        g.translate(-64f, -64f);

        Path2D.Float wing = extendedWing();
        g.setColor(WING_DARK);
        g.fill(wing);
        g.setColor(WING);
        g.fill(inset(wing));
        g.setColor(WING_LIGHT);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(70f, 56f, 112f, 59f));
        g.draw(new java.awt.geom.Line2D.Float(71f, 62f, 107f, 66f));

        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(wing);

        // Three primary-feather separations keep the pose readable at real game size.
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(100f, 71f, 106f, 78f));
        g.draw(new java.awt.geom.Line2D.Float(88f, 70f, 92f, 81f));
        g.draw(new java.awt.geom.Line2D.Float(77f, 68f, 79f, 78f));

        g.setTransform(original);
    }

    /** Right wing in the fully extended pose, with four notched primary feathers. */
    private static Path2D.Float extendedWing() {
        Path2D.Float wing = new Path2D.Float();
        wing.moveTo(58f, 52f);
        wing.lineTo(84f, 46f);
        wing.lineTo(121f, 56f);
        wing.lineTo(124f, 64f);
        wing.lineTo(115f, 70f);
        wing.lineTo(107f, 64f);
        wing.lineTo(104f, 77f);
        wing.lineTo(94f, 68f);
        wing.lineTo(90f, 82f);
        wing.lineTo(80f, 71f);
        wing.lineTo(74f, 84f);
        wing.lineTo(64f, 74f);
        wing.lineTo(59f, 79f);
        wing.closePath();
        return wing;
    }

    /** Slightly smaller copy of a polygon so a dark rim remains visible. */
    private static Path2D.Float inset(Path2D.Float source) {
        AffineTransform scale = new AffineTransform();
        scale.translate(64f, 64f);
        scale.scale(0.92, 0.92);
        scale.translate(-64f, -64f);
        return new Path2D.Float(scale.createTransformedShape(source));
    }

    private static void drawBody(Graphics2D g) {
        // Forked tail streamers behind the body.
        Path2D.Float tail = new Path2D.Float();
        tail.moveTo(58f, 86f);
        tail.lineTo(52f, 109f);
        tail.lineTo(60f, 102f);
        tail.lineTo(64f, 112f);
        tail.lineTo(68f, 102f);
        tail.lineTo(76f, 109f);
        tail.lineTo(70f, 86f);
        tail.closePath();
        g.setColor(WING_DARK);
        g.fill(tail);
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(tail);

        // Streamlined body and lighter belly stripe.
        g.setColor(BODY);
        g.fill(new Ellipse2D.Float(54f, 36f, 20f, 58f));
        g.setColor(BELLY);
        g.fill(new Ellipse2D.Float(59f, 50f, 10f, 38f));
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new Ellipse2D.Float(54f, 36f, 20f, 58f));

        // Head, beak and eye.
        g.setColor(HEAD);
        g.fill(new Ellipse2D.Float(54f, 21f, 20f, 22f));
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new Ellipse2D.Float(54f, 21f, 20f, 22f));

        Path2D.Float beak = new Path2D.Float();
        beak.moveTo(60f, 23f);
        beak.lineTo(64f, 13f);
        beak.lineTo(68f, 23f);
        beak.closePath();
        g.setColor(BEAK);
        g.fill(beak);
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(beak);

        g.setColor(EYE);
        g.fill(new Ellipse2D.Float(57.5f, 27f, 3.4f, 3.4f));
        g.fill(new Ellipse2D.Float(67.1f, 27f, 3.4f, 3.4f));
    }
}
