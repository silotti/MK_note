package mk.note;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Leitura e gravação de arquivos de texto como o Bloco de notas do Windows faz:
 * detecta BOM (UTF-8 / UTF-16), cai para ANSI (Windows-1252) quando o conteúdo não é
 * UTF-8 válido, detecta o fim de linha usado (CRLF, LF ou CR) e o preserva ao salvar.
 */
public final class TextFile {

    public static final String CRLF = "\r\n";
    public static final String LF = "\n";
    public static final String CR = "\r";

    /** Codificações oferecidas no menu "Codificação". */
    public enum Encoding {
        UTF_8("UTF-8", StandardCharsets.UTF_8, false),
        UTF_8_BOM("UTF-8 com BOM", StandardCharsets.UTF_8, true),
        WINDOWS_1252("ANSI", Charset.forName("windows-1252"), false),
        UTF_16_LE("UTF-16 LE", StandardCharsets.UTF_16LE, true),
        UTF_16_BE("UTF-16 BE", StandardCharsets.UTF_16BE, true);

        private final String label;
        private final Charset charset;
        private final boolean withBom;

        Encoding(String label, Charset charset, boolean withBom) {
            this.label = label;
            this.charset = charset;
            this.withBom = withBom;
        }

        public String label() {
            return label;
        }

        public Charset charset() {
            return charset;
        }

        public byte[] bom() {
            if (!withBom) {
                return new byte[0];
            }
            return switch (this) {
                case UTF_8_BOM -> new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
                case UTF_16_LE -> new byte[] { (byte) 0xFF, (byte) 0xFE };
                case UTF_16_BE -> new byte[] { (byte) 0xFE, (byte) 0xFF };
                default -> new byte[0];
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Conteúdo lido do disco: texto com quebras normalizadas em LF, codificação e EOL originais. */
    public record Content(String text, Encoding encoding, String eol) {
    }

    /** Arquivo que não é texto (possui bytes nulos), como o Bloco de notas recusa abrir. */
    public static final class BinaryFileException extends IOException {
        private static final long serialVersionUID = 1L;

        public BinaryFileException(String message) {
            super(message);
        }
    }

    private TextFile() {
    }

    public static Content read(Path path) throws IOException {
        byte[] data = Files.readAllBytes(path);

        Encoding encoding = null;
        int offset = 0;
        if (hasPrefix(data, 0xEF, 0xBB, 0xBF)) {
            encoding = Encoding.UTF_8_BOM;
            offset = 3;
        } else if (hasPrefix(data, 0xFF, 0xFE)) {
            encoding = Encoding.UTF_16_LE;
            offset = 2;
        } else if (hasPrefix(data, 0xFE, 0xFF)) {
            encoding = Encoding.UTF_16_BE;
            offset = 2;
        }

        String text;
        if (encoding != null) {
            text = new String(data, offset, data.length - offset, encoding.charset());
        } else if (looksBinary(data)) {
            throw new BinaryFileException("O arquivo \"" + path.getFileName()
                    + "\" parece ser binário e não pode ser exibido como texto.");
        } else {
            try {
                text = decodeStrict(data, StandardCharsets.UTF_8);
                encoding = Encoding.UTF_8;
            } catch (CharacterCodingException notUtf8) {
                text = new String(data, Encoding.WINDOWS_1252.charset());
                encoding = Encoding.WINDOWS_1252;
            }
        }

        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }

        String eol = detectEol(text);
        return new Content(normalize(text), encoding, eol);
    }

    public static void write(Path path, String text, Encoding encoding, String eol) throws IOException {
        String unified = normalize(text);
        String eolValue = (eol == null || eol.isEmpty()) ? CRLF : eol;
        String output = LF.equals(eolValue) ? unified : unified.replace(LF, eolValue);

        byte[] body = output.getBytes(encoding.charset());
        byte[] bom = encoding.bom();
        try (OutputStream out = Files.newOutputStream(path)) {
            if (bom.length > 0) {
                out.write(bom);
            }
            out.write(body);
        }
    }

    /** Texto amigável para a barra de status, igual ao Bloco de notas ("Windows (CRLF)"). */
    public static String eolLabel(String eol) {
        if (CRLF.equals(eol)) {
            return "Windows (CRLF)";
        }
        if (CR.equals(eol)) {
            return "Macintosh (CR)";
        }
        return "Unix (LF)";
    }

    private static String normalize(String text) {
        return text.replace(CRLF, LF).replace(CR, LF);
    }

    private static boolean hasPrefix(byte[] data, int... signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean looksBinary(byte[] data) {
        int limit = Math.min(data.length, 8000);
        for (int i = 0; i < limit; i++) {
            if (data[i] == 0) {
                return true;
            }
        }
        return false;
    }

    private static String decodeStrict(byte[] data, Charset charset) throws CharacterCodingException {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        return decoder.decode(ByteBuffer.wrap(data)).toString();
    }

    private static String detectEol(String text) {
        int crlf = 0;
        int lf = 0;
        int cr = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    crlf++;
                    i++;
                } else {
                    cr++;
                }
            } else if (ch == '\n') {
                lf++;
            }
        }
        if (crlf > 0 && crlf >= lf && crlf >= cr) {
            return CRLF;
        }
        if (lf > 0 && lf >= cr) {
            return LF;
        }
        if (cr > 0) {
            return CR;
        }
        return CRLF;
    }
}
