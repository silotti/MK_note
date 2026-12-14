import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;

/** Sonda descartavel: o glifo do cadeado tem contorno real em cada familia? */
public final class GlyphProbe {

    private static final int LOCK = 0x1F510;

    public static void main(String[] args) {
        FontRenderContext frc = new FontRenderContext(null, false, false);
        String[] familias = { "Consolas", "Cascadia Mono", "Segoe UI Symbol", "Segoe UI Emoji",
                "Monospaced", "Dialog", "SansSerif" };
        for (String familia : familias) {
            Font f = new Font(familia, Font.PLAIN, 40);
            GlyphVector gv = f.createGlyphVector(frc, new String(Character.toChars(LOCK)));
            Rectangle2D bounds = gv.getVisualBounds();
            int codigo = gv.getNumGlyphs() > 0 ? gv.getGlyphCode(0) : -1;
            System.out.println((familia + "                      ").substring(0, 22)
                    + " canDisplay=" + f.canDisplay(LOCK)
                    + " numGlyphs=" + gv.getNumGlyphs()
                    + " glyphCode=" + codigo
                    + " contorno=" + (int) bounds.getWidth() + "x" + (int) bounds.getHeight()
                    + " avanco=" + (int) gv.getGlyphPosition(gv.getNumGlyphs()).getX());
        }
    }
}
