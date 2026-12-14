import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** Sonda descartavel: quais fontes do sistema desenham U+1F510 (cadeado) e como. */
public final class EmojiProbe {

    private static final int LOCK = 0x1F510;   // 🔐
    private static final int TOFU = 0x10FFFD;  // codigo sem glifo (para comparar a caixa)

    public static void main(String[] args) {
        String[] fixas = { "Consolas", "Cascadia Mono", "Segoe UI Emoji", "Segoe UI Symbol", "Segoe UI" };
        for (String familia : fixas) {
            Font f = new Font(familia, Font.PLAIN, 14);
            System.out.println(familia + " -> canDisplay(lock)=" + f.canDisplay(LOCK)
                    + " (familia resolvida: " + f.getFamily() + ")");
        }
        for (String logica : new String[] { Font.DIALOG, Font.MONOSPACED, Font.SANS_SERIF }) {
            Font f = new Font(logica, Font.PLAIN, 14);
            System.out.println(logica + " (logica) -> canDisplay(lock)=" + f.canDisplay(LOCK)
                    + " (familia resolvida: " + f.getFamily() + ")");
        }

        System.out.println();
        System.out.println("Familias instaladas que desenham o cadeado:");
        for (String familia : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            if (new Font(familia, Font.PLAIN, 14).canDisplay(LOCK)) {
                System.out.println("  " + familia);
            }
        }

        System.out.println();
        System.out.println("Rasterizacao (mesma assinatura do tofu = caiu na caixa de '?')");
        imprimir("Consolas", new Font("Consolas", Font.PLAIN, 14));
        imprimir("Monospaced (logica)", new Font(Font.MONOSPACED, Font.PLAIN, 14));
        imprimir("Segoe UI Emoji", new Font("Segoe UI Emoji", Font.PLAIN, 14));
    }

    private static void imprimir(String rotulo, Font fonte) {
        System.out.println(rotulo + " lock=" + assinatura(fonte, LOCK) + " | tofu=" + assinatura(fonte, TOFU));
    }

    /** Hash simples dos pixels: igual ao do codigo ausente significa que caiu na caixa de '?'. */
    private static String assinatura(Font fonte, int codigo) {
        BufferedImage img = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(fonte);
        g.drawString(new String(Character.toChars(codigo)), 4, 32);
        g.dispose();
        long hash = 7;
        int tinta = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int pixel = img.getRGB(x, y);
                hash = hash * 31 + pixel;
                if ((pixel >>> 24) != 0) {
                    tinta++;
                }
            }
        }
        return "px=" + tinta + " hash=" + Long.toHexString(hash).substring(0, 8);
    }
}
