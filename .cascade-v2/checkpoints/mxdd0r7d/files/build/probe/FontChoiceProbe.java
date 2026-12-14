import java.awt.Font;

/** Sonda descartavel: confere a escolha de fonte de reserva. */
public final class FontChoiceProbe {

    public static void main(String[] args) {
        Font consolas = new Font("Consolas", Font.PLAIN, 15);
        for (int code : new int[] { 0x1F510, 0x10FFFD, 0x00E7, 0x1F600 }) {
            Font escolhida = FallbackTextArea.glyphFont(consolas, code);
            System.out.println("U+" + Integer.toHexString(code).toUpperCase()
                    + " -> " + escolhida.getFamily() + " size=" + escolhida.getSize2D()
                    + " canDisplay=" + escolhida.canDisplay(code));
        }
    }
}
