/*
 * MK_note - Bloco de notas para arquivos .md (clone do Bloco de notas do Windows).
 *
 * Arquivo unico: contem a aplicacao inteira.
 *   MK_note            ponto de entrada (main)
 *   NotepadFrame       janela, menus, atalhos, barra de status, zoom, Ver formatado
 *   FallbackTextArea   area de texto que desenha emoji com fonte de reserva
 *   TextFile           leitura/gravacao: BOM, codificacao, CRLF/LF/CR
 *   MarkdownRenderer   Markdown -> HTML para a visualizacao formatada
 *   FindReplaceDialog  Localizar / Substituir
 *   FontDialog         dialogo Fonte
 *
 * Rodar sem compilar:  java MK_note.java
 * Compilar:            javac --release 17 -encoding UTF-8 -d build\classes MK_note.java
 */

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.text.BadLocationException;
import javax.swing.text.Caret;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import javax.swing.text.PlainView;
import javax.swing.text.Segment;
import javax.swing.text.TabExpander;
import javax.swing.text.Utilities;
import javax.swing.text.View;
import javax.swing.text.WrappedPlainView;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.UndoManager;

/**
 * Ponto de entrada do Bloco de notas em Java.
 *
 * Uso: {@code java -cp build mk.note.NotepadApp [arquivo.md]}
 */
public final class MK_note {

    private MK_note() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Sem o Look and Feel do sistema o Swing usa o padrão (Metal); o app continua funcionando.
            }
            NotepadFrame frame = new NotepadFrame();
            frame.setVisible(true);
            if (args.length > 0) {
                frame.openFile(Path.of(args[0]));
            }
        });
    }
}

/**
 * Janela principal: reproduz o Bloco de notas do Windows (menus, atalhos, barra de status,
 * zoom, quebra automática de linha) e lê/grava arquivos .md como texto simples.
 */
class NotepadFrame extends JFrame {

    private static final String APP_NAME = "MK_note";
    private static final DateTimeFormatter TIME_DATE_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final long MAX_FILE_SIZE = 128L * 1024 * 1024;
    private static final String UNTITLED = "Sem título";
    private static final String VIEW_TEXT = "texto";
    private static final String VIEW_FORMATTED = "formatado";
    private static final int MAX_PREVIEW_CHARS = 400_000;
    private static final String PREF_FORMATADO = "verFormatado";

    private final JTextArea textArea = new FallbackTextArea();
    private final JScrollPane scrollPane = new JScrollPane(textArea);
    private final UndoManager undoManager = new UndoManager();

    private final CardLayout centerLayout = new CardLayout();
    private final JPanel centerPanel = new JPanel(centerLayout);
    private final JEditorPane preview = new JEditorPane();
    private final JScrollPane previewScroll = new JScrollPane(preview);
    private final JCheckBox formatadoBox = new JCheckBox("Ver formatado");

    private final JLabel positionLabel = createStatusLabel();
    private final JLabel zoomStatusLabel = createStatusLabel();
    private final JLabel encodingStatusLabel = createStatusLabel();
    private final JLabel eolStatusLabel = createStatusLabel();
    private final JPanel statusBar = new JPanel(new BorderLayout());

    private final JCheckBoxMenuItem wrapItem = new JCheckBoxMenuItem("Quebra automática de linha");
    private final JCheckBoxMenuItem statusItem = new JCheckBoxMenuItem("Barra de status", true);
    private final JCheckBoxMenuItem formattedItem = new JCheckBoxMenuItem("Ver texto formatado");

    private final JMenuItem undoItem = new JMenuItem();
    private final JMenuItem redoItem = new JMenuItem();
    private final JMenuItem cutItem = new JMenuItem();
    private final JMenuItem copyItem = new JMenuItem();
    private final JMenuItem pasteItem = new JMenuItem();
    private final JMenuItem goToItem = new JMenuItem();

    private final Map<TextFile.Encoding, JRadioButtonMenuItem> encodingItems =
            new EnumMap<>(TextFile.Encoding.class);

    private Path currentFile;
    private TextFile.Encoding encoding = TextFile.Encoding.UTF_8;
    private String eol = TextFile.CRLF;
    private boolean textModified;
    private boolean loading;

    private Font baseFont;
    private int zoom = 100;
    private String codeFamily = "Monospaced";
    private boolean formattedMode;

    private FindReplaceDialog findReplaceDialog;

    public NotepadFrame() {
        super(APP_NAME);
        baseFont = preferredFont();
        codeFamily = monospaceFamily();

        configureTextArea();
        configurePreview();
        setJMenuBar(buildMenuBar());
        buildContent();
        installListeners();
        applyWordWrap();

        undoManager.setLimit(500);
        setIconImage(createIcon());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(440, 280));
        setSize(920, 640);
        setLocationRelativeTo(null);

        updateTitle();
        updateStatus();
        updateUndoState();

        // lembra a escolha da ultima vez (texto puro ou formatado)
        if (preferenciaFormatado()) {
            setFormattedMode(true);
        }
    }

    // ------------------------------------------------------------------
    // Montagem da interface
    // ------------------------------------------------------------------

    private void configureTextArea() {
        textArea.setFont(baseFont);
        textArea.setMargin(new Insets(2, 4, 2, 4));
        textArea.setTabSize(8);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        textArea.getDocument().addUndoableEditListener(undoManager);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        // barras de rolagem só aparecem quando o conteúdo não cabe na janela
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
    }

    private void buildContent() {
        centerPanel.add(scrollPane, VIEW_TEXT);
        centerPanel.add(previewScroll, VIEW_FORMATTED);

        JPanel content = new JPanel(new BorderLayout());
        content.add(centerPanel, BorderLayout.CENTER);
        content.add(buildStatusBar(), BorderLayout.SOUTH);
        setContentPane(content);
    }

    private void configurePreview() {
        preview.setContentType("text/html");
        preview.setEditable(false);
        preview.setBackground(Color.WHITE);
        previewScroll.setBorder(BorderFactory.createEmptyBorder());
        previewScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        previewScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        preview.addHyperlinkListener(event -> {
            if (event.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
                openLink(event.getURL());
            }
        });
    }

    private JPanel buildStatusBar() {
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Separator.shadow")),
                BorderFactory.createEmptyBorder(1, 2, 1, 2)));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(statusField(positionLabel, 150));
        right.add(statusField(zoomStatusLabel, 60));
        right.add(statusField(eolStatusLabel, 130));
        right.add(statusField(encodingStatusLabel, 90));

        statusBar.add(right, BorderLayout.EAST);
        return statusBar;
    }

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, getWidth(), getHeight());
            }

            @Override
            protected void paintBorder(Graphics g) {
                // linha de 2 px abaixo dos menus, nas mesmas cores do Bloco de Notas do Windows
                g.setColor(new Color(0xF2F2F2));
                g.fillRect(0, getHeight() - 2, getWidth(), 1);
                g.setColor(new Color(0xF0F0F0));
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
        bar.add(buildFileMenu());
        bar.add(buildEditMenu());
        bar.add(buildFormatMenu());
        bar.add(buildViewMenu());
        bar.add(buildHelpMenu());

        // chave de selecao ao lado do menu Ajuda: alterna o Markdown formatado
        formatadoBox.setOpaque(false);
        formatadoBox.setFocusable(false);
        formatadoBox.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        formatadoBox.setToolTipText("Mostra o Markdown formatado (Ctrl+Shift+P)");
        formatadoBox.addActionListener(e -> setFormattedMode(formatadoBox.isSelected()));
        bar.add(formatadoBox);

        return bar;
    }

    private JMenu buildFileMenu() {
        JMenu menu = new JMenu("Arquivo");
        menu.setMnemonic(KeyEvent.VK_A);

        menu.add(menuItem("Novo", accel(KeyEvent.VK_N), e -> newFile()));
        menu.add(menuItem("Abrir...", accel(KeyEvent.VK_O), e -> openFileDialog()));
        menu.addSeparator();
        menu.add(menuItem("Salvar", accel(KeyEvent.VK_S), e -> save()));
        menu.add(menuItem("Salvar como...", accelShift(KeyEvent.VK_S), e -> saveAs()));
        menu.addSeparator();

        JMenu encodingMenu = new JMenu("Codificação");
        ButtonGroup group = new ButtonGroup();
        for (TextFile.Encoding value : TextFile.Encoding.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(value.label(), value == encoding);
            item.addActionListener(e -> changeEncoding(value));
            group.add(item);
            encodingMenu.add(item);
            encodingItems.put(value, item);
        }
        menu.add(encodingMenu);

        menu.addSeparator();
        menu.add(menuItem("Sair", null, e -> exitApplication()));
        return menu;
    }

    private JMenu buildEditMenu() {
        JMenu menu = new JMenu("Editar");
        menu.setMnemonic(KeyEvent.VK_E);

        configure(undoItem, "Desfazer", accel(KeyEvent.VK_Z), e -> undo());
        configure(redoItem, "Refazer", accel(KeyEvent.VK_Y), e -> redo());
        configure(cutItem, "Recortar", accel(KeyEvent.VK_X), e -> textArea.cut());
        configure(copyItem, "Copiar", accel(KeyEvent.VK_C), e -> textArea.copy());
        configure(pasteItem, "Colar", accel(KeyEvent.VK_V), e -> textArea.paste());
        configure(goToItem, "Ir para...", accel(KeyEvent.VK_G), e -> goToLine());

        menu.add(undoItem);
        menu.add(redoItem);
        menu.addSeparator();
        menu.add(cutItem);
        menu.add(copyItem);
        menu.add(pasteItem);
        menu.add(menuItem("Excluir", null, e -> textArea.replaceSelection("")));
        menu.addSeparator();
        menu.add(menuItem("Localizar...", accel(KeyEvent.VK_F), e -> showFindDialog(false)));
        menu.add(menuItem("Localizar próxima", KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0), e -> findNext()));
        menu.add(menuItem("Substituir...", accel(KeyEvent.VK_H), e -> showFindDialog(true)));
        menu.add(goToItem);
        menu.addSeparator();
        menu.add(menuItem("Selecionar tudo", accel(KeyEvent.VK_A), e -> textArea.selectAll()));
        menu.add(menuItem("Hora/data", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), e -> insertTimeDate()));

        menu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                refreshEditState();
            }

            @Override
            public void menuDeselected(MenuEvent e) {
            }

            @Override
            public void menuCanceled(MenuEvent e) {
            }
        });
        return menu;
    }

    private JMenu buildFormatMenu() {
        JMenu menu = new JMenu("Formatar");
        menu.setMnemonic(KeyEvent.VK_O);

        wrapItem.setSelected(false);
        wrapItem.addActionListener(e -> applyWordWrap());
        menu.add(wrapItem);
        menu.add(menuItem("Fonte...", null, e -> chooseFont()));
        return menu;
    }

    private JMenu buildViewMenu() {
        JMenu menu = new JMenu("Exibir");
        menu.setMnemonic(KeyEvent.VK_X);

        JMenu zoomMenu = new JMenu("Zoom");
        zoomMenu.add(menuItem("Ampliar", accel(KeyEvent.VK_EQUALS), e -> setZoom(zoom + 10)));
        zoomMenu.add(menuItem("Reduzir", accel(KeyEvent.VK_MINUS), e -> setZoom(zoom - 10)));
        zoomMenu.addSeparator();
        zoomMenu.add(menuItem("Restaurar zoom padrão", accel(KeyEvent.VK_0), e -> setZoom(100)));
        menu.add(zoomMenu);

        menu.addSeparator();
        formattedItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_P,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        formattedItem.addActionListener(e -> setFormattedMode(formattedItem.isSelected()));
        menu.add(formattedItem);

        menu.addSeparator();
        statusItem.addActionListener(e -> {
            statusBar.setVisible(statusItem.isSelected());
            revalidate();
        });
        menu.add(statusItem);
        return menu;
    }

    private JMenu buildHelpMenu() {
        JMenu menu = new JMenu("Ajuda");
        menu.setMnemonic(KeyEvent.VK_J);
        menu.add(menuItem("Sobre o MK_note", null, e -> showAbout()));
        return menu;
    }

    private void installListeners() {
        textArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                handleEdit();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                handleEdit();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                handleEdit();
            }
        });
        textArea.addCaretListener(e -> updateStatus());
        textArea.addMouseWheelListener(e -> {
            if (e.isControlDown()) {
                setZoom(zoom + (e.getWheelRotation() < 0 ? 10 : -10));
                e.consume();
                return;
            }
            // Sem Ctrl a roda precisa rolar o texto. Como o JTextArea tem MouseWheelListener
            // proprio, o AWT entrega o evento so a ele e nao sobe para o JScrollPane
            // (Component.dispatchEventImpl so retargeta a roda ao ancestral quando o
            // componente NAO tem eventos de roda habilitados), entao repassamos na mao.
            scrollPane.dispatchEvent(SwingUtilities.convertMouseEvent(textArea, e, scrollPane));
        });

        // Teclado numérico e sinônimos de zoom que não cabem em aceleradores de menu.
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_ADD, InputEvent.CTRL_DOWN_MASK), "zoom-in-numpad",
                e -> setZoom(zoom + 10));
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, InputEvent.CTRL_DOWN_MASK), "zoom-out-numpad",
                e -> setZoom(zoom - 10));
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, InputEvent.CTRL_DOWN_MASK), "zoom-in-plus",
                e -> setZoom(zoom + 10));

        new DropTarget(textArea, new DropTargetAdapter() {
            @Override
            public void drop(DropTargetDropEvent event) {
                try {
                    if (!event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        event.rejectDrop();
                        return;
                    }
                    event.acceptDrop(DnDConstants.ACTION_COPY);
                    Object data = event.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (data instanceof List<?> files && !files.isEmpty() && files.get(0) instanceof File file) {
                        event.dropComplete(true);
                        SwingUtilities.invokeLater(() -> openFile(file.toPath()));
                    } else {
                        event.dropComplete(false);
                    }
                } catch (Exception ex) {
                    event.dropComplete(false);
                }
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitApplication();
            }
        });
    }

    // ------------------------------------------------------------------
    // Arquivo
    // ------------------------------------------------------------------

    private void newFile() {
        if (!confirmDiscardChanges()) {
            return;
        }
        loadDocument("", TextFile.Encoding.UTF_8, TextFile.CRLF, null);
    }

    private void openFileDialog() {
        JFileChooser chooser = createFileChooser("Abrir");
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        openFile(chooser.getSelectedFile().toPath());
    }

    /** Abre o arquivo informado (usado pelo menu, linha de comando e arrastar-e-soltar). */
    public boolean openFile(Path path) {
        if (!Files.isRegularFile(path)) {
            error("Arquivo não encontrado:\n" + path);
            return false;
        }
        if (!confirmDiscardChanges()) {
            return false;
        }
        try {
            if (Files.size(path) > MAX_FILE_SIZE) {
                error("O arquivo é muito grande para ser aberto no MK_note.");
                return false;
            }
            TextFile.Content content = TextFile.read(path);
            loadDocument(content.text(), content.encoding(), content.eol(), path.toAbsolutePath());
            return true;
        } catch (TextFile.BinaryFileException ex) {
            error(ex.getMessage());
        } catch (IOException ex) {
            error("Não foi possível abrir o arquivo:\n" + ex.getMessage());
        }
        return false;
    }

    private boolean save() {
        if (currentFile == null) {
            return saveAs();
        }
        return writeFile(currentFile);
    }

    private boolean saveAs() {
        JFileChooser chooser = createFileChooser("Salvar como");
        chooser.setSelectedFile(currentFile != null
                ? currentFile.toFile()
                : new File(UNTITLED + ".md"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return false;
        }
        Path target = withMarkdownExtension(chooser.getSelectedFile().toPath());
        if (Files.exists(target)
                && !confirm("O arquivo " + target.getFileName() + " já existe.\n\nDeseja substituí-lo?")) {
            return false;
        }
        return writeFile(target);
    }

    private boolean writeFile(Path path) {
        try {
            TextFile.write(path, textArea.getText(), encoding, eol);
        } catch (IOException ex) {
            error("Não foi possível salvar o arquivo:\n" + ex.getMessage());
            return false;
        }
        currentFile = path;
        textModified = false;
        updateTitle();
        return true;
    }

    private void loadDocument(String text, TextFile.Encoding enc, String newline, Path file) {
        loading = true;
        try {
            textArea.setText(text);
            textArea.setCaretPosition(0);
            undoManager.discardAllEdits();
        } finally {
            loading = false;
        }
        currentFile = file;
        encoding = enc;
        eol = (newline == null || newline.isEmpty()) ? TextFile.CRLF : newline;
        textModified = false;
        updateEncodingSelection();
        updateUndoState();
        updateTitle();
        updateStatus();
        if (formattedMode) {
            refreshPreview();
        }
        textArea.requestFocusInWindow();
    }

    private void exitApplication() {
        if (!confirmDiscardChanges()) {
            return;
        }
        dispose();
        System.exit(0);
    }

    private void changeEncoding(TextFile.Encoding value) {
        encoding = value;
        if (!loading) {
            textModified = true;
            updateTitle();
        }
        updateStatus();
    }

    private void updateEncodingSelection() {
        for (Map.Entry<TextFile.Encoding, JRadioButtonMenuItem> entry : encodingItems.entrySet()) {
            entry.getValue().setSelected(entry.getKey() == encoding);
        }
    }

    private JFileChooser createFileChooser(String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setAcceptAllFileFilterUsed(true);
        FileNameExtensionFilter markdown =
                new FileNameExtensionFilter("Documentos Markdown (*.md, *.markdown)", "md", "markdown");
        chooser.addChoosableFileFilter(markdown);
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("Arquivos de texto (*.txt)", "txt"));
        chooser.setFileFilter(markdown);
        return chooser;
    }

    private static Path withMarkdownExtension(Path path) {
        String name = path.getFileName().toString();
        if (name.lastIndexOf('.') > 0) {
            return path;
        }
        return path.resolveSibling(name + ".md");
    }

    // ------------------------------------------------------------------
    // Editar
    // ------------------------------------------------------------------

    private void undo() {
        try {
            if (undoManager.canUndo()) {
                undoManager.undo();
            }
        } catch (CannotUndoException ignored) {
            // nada a desfazer
        }
    }

    private void redo() {
        try {
            if (undoManager.canRedo()) {
                undoManager.redo();
            }
        } catch (CannotRedoException ignored) {
            // nada a refazer
        }
    }

    private void insertTimeDate() {
        textArea.replaceSelection(LocalDateTime.now().format(TIME_DATE_FORMAT));
        textArea.requestFocusInWindow();
    }

    private void goToLine() {
        if (wrapItem.isSelected()) {
            return;
        }
        int lineCount = textArea.getLineCount();
        String input = JOptionPane.showInputDialog(this,
                "Número da linha (1 - " + lineCount + "):", "Ir para a linha", JOptionPane.PLAIN_MESSAGE);
        if (input == null) {
            return;
        }
        try {
            int line = Integer.parseInt(input.trim());
            if (line < 1 || line > lineCount) {
                error("O número da linha deve estar entre 1 e " + lineCount + ".");
                return;
            }
            Element root = textArea.getDocument().getDefaultRootElement();
            int start = root.getElement(line - 1).getStartOffset();
            int end = Math.min(root.getElement(line - 1).getEndOffset(), textArea.getDocument().getLength());
            if (end > start && textArea.getText().charAt(end - 1) == '\n') {
                end--;
            }
            textArea.setCaretPosition(start);
            textArea.moveCaretPosition(end);
            scrollTo(start);
            textArea.requestFocusInWindow();
        } catch (NumberFormatException ex) {
            error("\"" + input + "\" não é um número de linha válido.");
        }
    }

    private void refreshEditState() {
        boolean hasSelection = textArea.getSelectionStart() != textArea.getSelectionEnd();
        updateUndoState();
        cutItem.setEnabled(hasSelection);
        copyItem.setEnabled(hasSelection);
        pasteItem.setEnabled(clipboardHasText());
        goToItem.setEnabled(!wrapItem.isSelected());
    }

    private static boolean clipboardHasText() {
        try {
            return Toolkit.getDefaultToolkit().getSystemClipboard()
                    .isDataFlavorAvailable(DataFlavor.stringFlavor);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Localizar / Substituir
    // ------------------------------------------------------------------

    private void showFindDialog(boolean replaceMode) {
        if (formattedMode) {
            setFormattedMode(false);
        }
        if (findReplaceDialog == null) {
            findReplaceDialog = new FindReplaceDialog(this);
        }
        findReplaceDialog.setReplaceMode(replaceMode);
        String selected = textArea.getSelectedText();
        if (selected != null && !selected.isBlank() && !selected.contains("\n")) {
            findReplaceDialog.setFindText(selected);
        }
        findReplaceDialog.setVisible(true);
        findReplaceDialog.toFront();
        findReplaceDialog.findFieldFocus();
    }

    private void findNext() {
        if (formattedMode) {
            setFormattedMode(false);
        }
        if (findReplaceDialog == null) {
            showFindDialog(false);
            return;
        }
        if (!findReplaceDialog.isVisible()) {
            findReplaceDialog.setVisible(true);
            findReplaceDialog.toFront();
        }
        findReplaceDialog.findNext();
    }

    // ------------------------------------------------------------------
    // Formatar / Exibir
    // ------------------------------------------------------------------

    private void applyWordWrap() {
        boolean wrap = wrapItem.isSelected();
        textArea.setLineWrap(wrap);
        textArea.setWrapStyleWord(wrap);
        scrollPane.setHorizontalScrollBarPolicy(wrap
                ? ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
                : ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        goToItem.setEnabled(!wrap);
        textArea.revalidate();
        textArea.repaint();
    }

    private void chooseFont() {
        Font chosen = FontDialog.showDialog(this, baseFont);
        if (chosen != null) {
            baseFont = chosen;
            applyFont();
        }
    }

    private void setZoom(int value) {
        int clamped = Math.max(10, Math.min(500, value));
        if (clamped == zoom) {
            return;
        }
        zoom = clamped;
        applyFont();
        updateStatus();
    }

    private void applyFont() {
        textArea.setFont(baseFont.deriveFont(Math.max(4f, baseFont.getSize2D() * zoom / 100f)));
        if (formattedMode) {
            refreshPreview();
        }
    }

    // ------------------------------------------------------------------
    // Ver texto formatado (Markdown renderizado)
    // ------------------------------------------------------------------

    /** Alterna entre o texto puro (editável) e o Markdown formatado (somente leitura). */
    private void setFormattedMode(boolean on) {
        formattedMode = on;
        formatadoBox.setSelected(on);
        formattedItem.setSelected(on);
        textArea.setEditable(!on);
        salvarPreferenciaFormatado(on);
        if (on) {
            refreshPreview();
            centerLayout.show(centerPanel, VIEW_FORMATTED);
            preview.setCaretPosition(0);
        } else {
            centerLayout.show(centerPanel, VIEW_TEXT);
            textArea.requestFocusInWindow();
        }
        updateStatus();
    }

    /** Preferências do usuário (a escolha do modo sobrevive ao fechar o programa). */
    private static Preferences prefs() {
        try {
            return Preferences.userNodeForPackage(NotepadFrame.class);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void salvarPreferenciaFormatado(boolean ativo) {
        Preferences prefs = prefs();
        if (prefs == null) {
            return;
        }
        try {
            prefs.putBoolean(PREF_FORMATADO, ativo);
            prefs.flush();
        } catch (Exception ignored) {
            // sem permissão para gravar: o modo vale só nesta sessão
        }
    }

    private static boolean preferenciaFormatado() {
        Preferences prefs = prefs();
        if (prefs == null) {
            return false;
        }
        try {
            return prefs.getBoolean(PREF_FORMATADO, false);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void refreshPreview() {
        String text = textArea.getText();
        if (text.length() > MAX_PREVIEW_CHARS) {
            preview.setText("<html><body><p><i>Documento muito grande para a visualização formatada ("
                    + text.length() + " caracteres). Use a visualização de texto.</i></p></body></html>");
            return;
        }
        String baseHref = null;
        if (currentFile != null && currentFile.getParent() != null) {
            baseHref = currentFile.getParent().toUri().toString();
        }
        Font previewFont = baseFont.deriveFont(baseFont.getSize2D() * zoom / 100f * 3f / 4f);
        preview.setText(MarkdownRenderer.toHtml(text, previewFont, codeFamily, baseHref));
        preview.setCaretPosition(0);
    }

    private void openLink(URL url) {
        if (url == null || url.getProtocol() == null) {
            return;
        }
        String protocol = url.getProtocol().toLowerCase(Locale.ROOT);
        if (!protocol.equals("http") && !protocol.equals("https") && !protocol.equals("mailto")) {
            return; // links locais não são abertos por segurança
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            error("Não há navegador configurado para abrir:\n" + url);
            return;
        }
        try {
            Desktop.getDesktop().browse(url.toURI());
        } catch (Exception ex) {
            error("Não foi possível abrir o link:\n" + url);
        }
    }

    // ------------------------------------------------------------------
    // Estado (título, barra de status)
    // ------------------------------------------------------------------

    private void handleEdit() {
        updateStatus();
        updateUndoState();
        if (loading) {
            return;
        }
        if (!textModified) {
            textModified = true;
            updateTitle();
        }
        if (formattedMode) {
            refreshPreview();
        }
    }

    /** Mantém Desfazer/Refazer coerentes fora do menu, para os atalhos Ctrl+Z / Ctrl+Y funcionarem. */
    private void updateUndoState() {
        undoItem.setEnabled(undoManager.canUndo());
        redoItem.setEnabled(undoManager.canRedo());
    }

    private void updateTitle() {
        setTitle((textModified ? "*" : "") + documentName() + " - " + APP_NAME);
    }

    private String documentName() {
        return currentFile == null ? UNTITLED : currentFile.getFileName().toString();
    }

    private void updateStatus() {
        Element root = textArea.getDocument().getDefaultRootElement();
        int caret = textArea.getCaretPosition();
        int lineIndex = root.getElementIndex(caret);
        int lineStart = root.getElement(lineIndex).getStartOffset();
        positionLabel.setText("Ln " + (lineIndex + 1) + ", Col " + (caret - lineStart + 1));
        zoomStatusLabel.setText(zoom + "%");
        encodingStatusLabel.setText(encoding.label());
        eolStatusLabel.setText(TextFile.eolLabel(eol));
    }

    private void scrollTo(int position) {
        try {
            Rectangle2D rect = textArea.modelToView2D(position);
            if (rect != null) {
                textArea.scrollRectToVisible(rect.getBounds());
            }
        } catch (BadLocationException ignored) {
            // posição inválida: nada a rolar
        }
    }

    // ------------------------------------------------------------------
    // Diálogos auxiliares
    // ------------------------------------------------------------------

    private boolean confirmDiscardChanges() {
        if (!textModified) {
            return true;
        }
        Object[] options = { "Salvar", "Não salvar", "Cancelar" };
        int choice = JOptionPane.showOptionDialog(this,
                "Deseja salvar as alterações em " + documentName() + "?",
                APP_NAME, JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[0]);
        return switch (choice) {
            case 0 -> save();
            case 1 -> true;
            default -> false;
        };
    }

    private boolean confirm(String message) {
        return JOptionPane.showConfirmDialog(this, message, APP_NAME,
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, APP_NAME, JOptionPane.ERROR_MESSAGE);
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this,
                "MK_note (clone em Java Swing)\n\n"
                        + "Leitor e editor de texto simples para arquivos .md.\n"
                        + "O texto é exibido cru, como no Bloco de notas;\n"
                        + "o botão \"Ver formatado\" (Ctrl+Shift+P) mostra o Markdown renderizado.\n\n"
                        + "Atalhos: Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+F, Ctrl+H,\n"
                        + "Ctrl+G, F3, F5, Ctrl+= / Ctrl+- e Ctrl+roda do mouse.",
                "Sobre o MK_note", JOptionPane.INFORMATION_MESSAGE);
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    JTextArea area() {
        return textArea;
    }

    private void bindKey(KeyStroke keyStroke, String actionKey, ActionListener listener) {
        textArea.getInputMap().put(keyStroke, actionKey);
        textArea.getActionMap().put(actionKey, new javax.swing.AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                listener.actionPerformed(e);
            }
        });
    }

    private static void configure(JMenuItem item, String text, KeyStroke accelerator, ActionListener listener) {
        item.setText(text);
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
        item.addActionListener(listener);
        item.setEnabled(false);
    }

    private static JMenuItem menuItem(String text, KeyStroke accelerator, ActionListener listener) {
        JMenuItem item = new JMenuItem(text);
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
        item.addActionListener(listener);
        return item;
    }

    private static KeyStroke accel(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, InputEvent.CTRL_DOWN_MASK);
    }

    private static KeyStroke accelShift(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
    }

    /** Campo da barra de status: largura fixa e linha separadora à esquerda, como no Bloco de notas. */
    private static JLabel statusField(JLabel label, int width) {
        label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, UIManager.getColor("Separator.shadow")),
                BorderFactory.createEmptyBorder(0, 8, 0, 6)));
        label.setPreferredSize(new Dimension(width, 20));
        return label;
    }

    private static JLabel createStatusLabel() {
        JLabel label = new JLabel(" ");
        label.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
        return label;
    }

    private static String monospaceFamily() {
        List<String> installed = List.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT));
        for (String candidate : List.of("Consolas", "Cascadia Mono", "Courier New")) {
            if (installed.contains(candidate)) {
                return candidate;
            }
        }
        return "Monospaced";
    }

    private static Font preferredFont() {
        List<String> installed = List.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT));
        if (installed.contains("Consolas")) {
            return new Font("Consolas", Font.PLAIN, 15);
        }
        if (installed.contains("Cascadia Mono")) {
            return new Font("Cascadia Mono", Font.PLAIN, 15);
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, 17);
    }

    private static Image createIcon() {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRoundRect(5, 2, 22, 28, 5, 5);
        g.setColor(new Color(0x3A6EA5));
        g.drawRoundRect(5, 2, 22, 28, 5, 5);
        for (int i = 0; i < 6; i++) {
            g.drawLine(9, 8 + i * 4, 23, 8 + i * 4);
        }
        g.dispose();
        return image;
    }
}

/**
 * Área de texto que troca de fonte por glifo ao desenhar.
 *
 * As fontes de código (Consolas, Cascadia Mono) não têm o desenho dos emoji e o Swing não
 * troca de fonte física sozinho — o caractere saía como a caixa de "código ausente" (o
 * "?" em um retângulo). Aqui cada trecho que a fonte do editor não desenha é passado para
 * uma fonte de reserva do sistema (Segoe UI Emoji, Segoe UI Symbol ou fonte lógica), sem
 * alterar o texto, o documento, o desfazer ou a quebra de linha.
 */
class FallbackTextArea extends JTextArea {

    private static final long serialVersionUID = 1L;

    /** Fontes consultadas, em ordem, quando a fonte do editor não tem o glifo. */
    private static final String[] RESERVE_FAMILIES = {
            "Segoe UI Emoji", "Segoe UI Symbol", "Segoe UI", Font.DIALOG, Font.SANS_SERIF
    };

    /** Cache código -> família de reserva ("" quando nenhuma fonte do sistema tem o glifo). */
    private static final Map<Integer, String> RESERVE_FAMILY = new ConcurrentHashMap<>();

    /** Até este código o glifo é considerado presente na fonte do editor (evita consultar). */
    private static final int OPTIMISTIC_LIMIT = 0x2000;

    @Override
    public void updateUI() {
        setUI(new FallbackUI());
    }

    /** Fonte que desenha o código informado: a do editor ou uma de reserva. */
    static Font glyphFont(Font editorFont, int codePoint) {
        if (codePoint < OPTIMISTIC_LIMIT || editorFont.canDisplay(codePoint)) {
            return editorFont;
        }
        String family = RESERVE_FAMILY.computeIfAbsent(codePoint, code -> {
            for (String candidate : RESERVE_FAMILIES) {
                if (new Font(candidate, Font.PLAIN, 12).canDisplay(code)) {
                    return candidate;
                }
            }
            return "";
        });
        if (family.isEmpty()) {
            return editorFont;
        }
        Font reserve = new Font(family, editorFont.getStyle(), editorFont.getSize());
        return editorFont.getSize2D() == editorFont.getSize()
                ? reserve
                : reserve.deriveFont(editorFont.getSize2D());
    }

    /** Desenha o trecho {@code p0..p1} trocando de fonte nos glifos que a fonte atual não tem. */
    static float drawText(Graphics g, float x, float y, int p0, int p1, View view)
            throws BadLocationException {
        JTextComponent host = (JTextComponent) view.getContainer();
        Font editorFont = host.getFont();
        Graphics2D g2 = g instanceof Graphics2D ? (Graphics2D) g : null;
        Object hintAA = host.getClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING);
        Object hintContraste = host.getClientProperty(RenderingHints.KEY_TEXT_LCD_CONTRAST);
        Object aaAnterior = null;
        Object contrasteAnterior = null;
        // O SwingUtilities2 aplica essas dicas porque conhece o componente; aqui desenhamos
        // com a API pública (sem componente), então aplicamos na mão para o texto não sair
        // sem antialiasing e ficar diferente do resto da janela.
        if (g2 != null && hintAA != null) {
            aaAnterior = g2.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
            if (hintAA.equals(aaAnterior)) {
                aaAnterior = null;
            } else {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, hintAA);
            }
            if (hintContraste != null) {
                contrasteAnterior = g2.getRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST);
                if (hintContraste.equals(contrasteAnterior)) {
                    contrasteAnterior = null;
                } else {
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST, hintContraste);
                }
            }
        }
        try {
            Segment buffer = new Segment();
            view.getDocument().getText(p0, p1 - p0, buffer);
            int last = buffer.offset + buffer.count;
            int index = buffer.offset;
            while (index < last) {
                int codePoint = Character.codePointAt(buffer.array, index, last);
                Font runFont = glyphFont(editorFont, codePoint);
                int start = index;
                index += Character.charCount(codePoint);
                while (index < last) {
                    int next = Character.codePointAt(buffer.array, index, last);
                    if (!glyphFont(editorFont, next).equals(runFont)) {
                        break;
                    }
                    index += Character.charCount(next);
                }
                x = drawRun(g, new Segment(buffer.array, start, index - start), runFont,
                        x, y, view, p0 + (start - buffer.offset));
            }
        } finally {
            if (aaAnterior != null) {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aaAnterior);
            }
            if (contrasteAnterior != null) {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST, contrasteAnterior);
            }
            g.setFont(editorFont);
        }
        return x;
    }

    /**
     * Desenha um trecho com a fonte indicada. Usa a API de coordenadas inteiras
     * (a mesma que o PlainView usa quando não há override) para o texto continuar
     * com a mesma aparência/pixel do JTextArea padrão.
     */
    @SuppressWarnings("deprecation")
    private static float drawRun(Graphics g, Segment run, Font font, float x, float y,
                                 View view, int offset) {
        g.setFont(font);
        return Utilities.drawTabbedText(run, (int) x, (int) y, g, (TabExpander) view, offset);
    }

    /** Cor do texto, igual à que o PlainView usa (normal ou da seleção). */
    private static Color textColor(JTextComponent host, boolean selected) {
        Color normal = host.isEnabled() ? host.getForeground() : host.getDisabledTextColor();
        if (!selected) {
            return normal;
        }
        Caret caret = host.getCaret();
        return caret != null && caret.isSelectionVisible() && host.getHighlighter() != null
                ? host.getSelectedTextColor()
                : normal;
    }

    /** Escolhe a view conforme a quebra automática de linha, como o BasicTextAreaUI faz. */
    private static final class FallbackUI extends BasicTextAreaUI {

        @Override
        public View create(Element elem) {
            if (!(getComponent() instanceof JTextArea area)) {
                return super.create(elem);
            }
            // O BasicTextAreaUI troca para PlainParagraph/GlyphView quando o documento tem
            // "i18n" ligado - e o AbstractDocument liga isso sozinho ao inserir um par
            // substituto (emoji). Como o GlyphView desenha sempre com a fonte do texto, sem
            // reserva, ficamos com PlainView/WrappedPlainView (que nós desenhamos) mesmo
            // nesse caso. Troca: texto RTL deixa de ser reordenado pelo layout complexo.
            return area.getLineWrap()
                    ? new Wrapped(elem, area.getWrapStyleWord())
                    : new Plain(elem);
        }
    }

    /** View de texto em uma linha (quebra automática desligada). */
    private static final class Plain extends PlainView {

        Plain(Element elem) {
            super(elem);
        }

        @Override
        protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), false));
            return drawText(g, x, y, p0, p1, this);
        }

        @Override
        protected float drawSelectedText(Graphics2D g, float x, float y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), true));
            return drawText(g, x, y, p0, p1, this);
        }

        @Override
        @SuppressWarnings("deprecation")
        protected int drawUnselectedText(Graphics g, int x, int y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), false));
            return (int) drawText(g, x, y, p0, p1, this);
        }

        @Override
        @SuppressWarnings("deprecation")
        protected int drawSelectedText(Graphics g, int x, int y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), true));
            return (int) drawText(g, x, y, p0, p1, this);
        }
    }

    /** View com quebra automática de linha. */
    private static final class Wrapped extends WrappedPlainView {

        Wrapped(Element elem, boolean wordWrap) {
            super(elem, wordWrap);
        }

        @Override
        protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), false));
            return drawText(g, x, y, p0, p1, this);
        }

        @Override
        protected float drawSelectedText(Graphics2D g, float x, float y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), true));
            return drawText(g, x, y, p0, p1, this);
        }

        @Override
        @SuppressWarnings("deprecation")
        protected int drawUnselectedText(Graphics g, int x, int y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), false));
            return (int) drawText(g, x, y, p0, p1, this);
        }

        @Override
        @SuppressWarnings("deprecation")
        protected int drawSelectedText(Graphics g, int x, int y, int p0, int p1)
                throws BadLocationException {
            g.setColor(textColor((JTextComponent) getContainer(), true));
            return (int) drawText(g, x, y, p0, p1, this);
        }
    }
}

/**
 * Leitura e gravação de arquivos de texto como o Bloco de notas do Windows faz:
 * detecta BOM (UTF-8 / UTF-16), cai para ANSI (Windows-1252) quando o conteúdo não é
 * UTF-8 válido, detecta o fim de linha usado (CRLF, LF ou CR) e o preserva ao salvar.
 */
final class TextFile {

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

/**
 * Conversor de Markdown para HTML compatível com o {@code JEditorPane} do Swing (HTML 3.2).
 *
 * Cobre o subconjunto usado em documentos .md do dia a dia: títulos ATX e setext, listas
 * (com aninhamento simples), citações, blocos de código cercados, tabelas, ênfase,
 * código em linha, links, imagens, regras horizontais e escapes com barra invertida.
 */
final class MarkdownRenderer {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern SETEXT = Pattern.compile("^(=+|-+)$");
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^([-*_])(?:\\s*\\1){2,}$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$");
    private static final int MAX_INLINE_DEPTH = 16;

    private MarkdownRenderer() {
    }

    /**
     * Converte o Markdown em um documento HTML completo, já estilizado.
     *
     * @param bodyFont    fonte base do texto (família e tamanho usados no body)
     * @param codeFamily  família monoespaçada para código
     * @param baseHref    URL base para imagens/caminhos relativos (pode ser nula)
     */
    public static String toHtml(String markdown, Font bodyFont, String codeFamily, String baseHref) {
        String body = markdown == null || markdown.isBlank()
                ? "<p><i>Documento vazio — escreva algo ou abra um arquivo .md.</i></p>"
                : renderBlocks(normalize(markdown));
        return buildDocument(body, bodyFont, codeFamily, baseHref);
    }

    // ------------------------------------------------------------------
    // Blocos
    // ------------------------------------------------------------------

    private static String renderBlocks(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder html = new StringBuilder();
        StringBuilder paragraph = new StringBuilder();
        int i = 0;

        while (i < lines.length) {
            String line = lines[i].stripTrailing();
            String trimmed = line.strip();

            if (trimmed.isEmpty()) {
                flushParagraph(html, paragraph);
                i++;
                continue;
            }

            if (isFence(trimmed)) {
                flushParagraph(html, paragraph);
                String fence = trimmed.startsWith("```") ? "```" : "~~~";
                StringBuilder code = new StringBuilder();
                i++;
                while (i < lines.length && !lines[i].strip().startsWith(fence)) {
                    code.append(lines[i]).append('\n');
                    i++;
                }
                i++;
                html.append("<pre>").append(escapeHtml(code.toString())).append("</pre>");
                continue;
            }

            Matcher heading = HEADING.matcher(trimmed);
            if (heading.matches()) {
                flushParagraph(html, paragraph);
                int level = heading.group(1).length();
                html.append("<h").append(level).append('>')
                        .append(inline(heading.group(2).strip(), 0))
                        .append("</h").append(level).append('>');
                i++;
                continue;
            }

            if (i + 1 < lines.length && SETEXT.matcher(lines[i + 1].strip()).matches()) {
                flushParagraph(html, paragraph);
                int level = lines[i + 1].strip().startsWith("=") ? 1 : 2;
                html.append("<h").append(level).append('>')
                        .append(inline(trimmed, 0))
                        .append("</h").append(level).append('>');
                i += 2;
                continue;
            }

            if (HORIZONTAL_RULE.matcher(trimmed).matches()) {
                flushParagraph(html, paragraph);
                html.append("<hr>");
                i++;
                continue;
            }

            if (trimmed.startsWith(">")) {
                flushParagraph(html, paragraph);
                StringBuilder quote = new StringBuilder();
                while (i < lines.length && lines[i].strip().startsWith(">")) {
                    String content = lines[i].strip().substring(1);
                    if (content.startsWith(" ")) {
                        content = content.substring(1);
                    }
                    quote.append(content).append('\n');
                    i++;
                }
                html.append("<blockquote>").append(renderBlocks(quote.toString())).append("</blockquote>");
                continue;
            }

            if (trimmed.startsWith("|") && i + 1 < lines.length && isTableSeparator(lines[i + 1])) {
                flushParagraph(html, paragraph);
                i = renderTable(lines, i, html);
                continue;
            }

            if (line.indexOf('\t') >= 0 && isTabTableStart(lines, i)) {
                flushParagraph(html, paragraph);
                i = renderTabTable(lines, i, html);
                continue;
            }

            if (LIST_ITEM.matcher(line).matches()) {
                flushParagraph(html, paragraph);
                i = renderList(lines, i, html);
                continue;
            }

            if (paragraph.length() > 0) {
                paragraph.append(' ');
            }
            paragraph.append(trimmed);
            i++;
        }

        flushParagraph(html, paragraph);
        return html.toString();
    }

    private static void flushParagraph(StringBuilder html, StringBuilder paragraph) {
        if (paragraph.length() == 0) {
            return;
        }
        html.append("<p>").append(inline(paragraph.toString(), 0)).append("</p>");
        paragraph.setLength(0);
    }

    private static int renderList(String[] lines, int start, StringBuilder html) {
        List<int[]> stack = new ArrayList<>(); // {recuo, ordenada(0/1)}
        boolean itemOpen = false;
        int i = start;

        while (i < lines.length) {
            String line = lines[i];
            String stripped = line.strip();
            if (stripped.isEmpty()) {
                break;
            }
            Matcher item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                int indent = item.group(1).replace("\t", "    ").length();
                boolean ordered = Character.isDigit(item.group(2).charAt(0));

                while (!stack.isEmpty() && indent < stack.get(stack.size() - 1)[0]) {
                    if (itemOpen) {
                        html.append("</li>");
                    }
                    html.append(stack.remove(stack.size() - 1)[1] == 1 ? "</ol>" : "</ul>");
                    itemOpen = !stack.isEmpty();
                }
                if (stack.isEmpty() || indent > stack.get(stack.size() - 1)[0]) {
                    // sublista entra dentro do <li> atual, então ele não é fechado aqui
                    stack.add(new int[] { indent, ordered ? 1 : 0 });
                    if (ordered) {
                        String num = item.group(2).substring(0, item.group(2).length() - 1);
                        html.append(num.equals("1") || num.length() > 9 ? "<ol>" : "<ol start=\"" + num + "\">");
                    } else {
                        html.append("<ul>");
                    }
                } else if (itemOpen) {
                    html.append("</li>");
                }
                html.append("<li>").append(inline(item.group(3).strip(), 0));
                itemOpen = true;
                i++;
                continue;
            }
            if (itemOpen && (line.startsWith("  ") || line.startsWith("\t"))) {
                html.append(' ').append(inline(stripped, 0));
                i++;
                continue;
            }
            break;
        }

        while (!stack.isEmpty()) {
            if (itemOpen) {
                html.append("</li>");
            }
            html.append(stack.remove(stack.size() - 1)[1] == 1 ? "</ol>" : "</ul>");
            itemOpen = !stack.isEmpty();
        }
        return i;
    }

    private static int renderTable(String[] lines, int start, StringBuilder html) {
        List<String> header = splitRow(lines[start]);
        List<List<String>> rows = new ArrayList<>();
        int i = start + 2;
        while (i < lines.length && lines[i].strip().startsWith("|")) {
            rows.add(splitRow(lines[i]));
            i++;
        }

        emitTable(header, rows, html);
        return i;
    }

    /** Texto colado de uma tabela renderizada vem separado por TAB (sem barras "|"). */
    private static boolean isTabTableStart(String[] lines, int start) {
        int cols = splitTabs(lines[start]).size();
        if (cols < 2 || start + 1 >= lines.length) {
            return false;
        }
        return splitTabs(lines[start + 1]).size() == cols;
    }

    private static int renderTabTable(String[] lines, int start, StringBuilder html) {
        List<String> header = splitTabs(lines[start]);
        List<List<String>> rows = new ArrayList<>();
        int i = start + 1;
        while (i < lines.length && !lines[i].isBlank() && splitTabs(lines[i]).size() == header.size()) {
            rows.add(splitTabs(lines[i]));
            i++;
        }
        emitTable(header, rows, html);
        return i;
    }

    private static List<String> splitTabs(String line) {
        List<String> cells = new ArrayList<>();
        for (String cell : line.strip().split("\\t+", -1)) {
            cells.add(cell.strip());
        }
        return cells;
    }

    private static void emitTable(List<String> header, List<List<String>> rows, StringBuilder html) {
        html.append("<table width=\"100%\" border=\"0\" cellspacing=\"0\" cellpadding=\"8\">");
        html.append("<tr>");
        for (String cell : header) {
            html.append("<th align=\"left\">").append(inline(cell, 0)).append("</th>");
        }
        html.append("</tr>");
        for (List<String> row : rows) {
            html.append("<tr>");
            for (int c = 0; c < header.size(); c++) {
                html.append("<td>").append(inline(c < row.size() ? row.get(c) : "", 0)).append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table>");
    }

    private static List<String> splitRow(String line) {
        String value = line.strip();
        if (value.startsWith("|")) {
            value = value.substring(1);
        }
        if (value.endsWith("|")) {
            value = value.substring(0, value.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        for (String cell : value.split("\\|", -1)) {
            cells.add(cell.strip());
        }
        return cells;
    }

    private static boolean isTableSeparator(String line) {
        String value = line.strip();
        if (value.indexOf('|') < 0 || value.indexOf('-') < 0) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch != '|' && ch != '-' && ch != ':' && ch != ' ' && ch != '\t') {
                return false;
            }
        }
        return true;
    }

    private static boolean isFence(String trimmed) {
        return trimmed.startsWith("```") || trimmed.startsWith("~~~");
    }

    // ------------------------------------------------------------------
    // Trechos em linha
    // ------------------------------------------------------------------

    private static String inline(String text, int depth) {
        if (depth > MAX_INLINE_DEPTH) {
            return escapeHtml(text);
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);

            if (ch == '\\' && i + 1 < text.length() && isPunctuation(text.charAt(i + 1))) {
                out.append(escapeChar(text.charAt(i + 1)));
                i += 2;
                continue;
            }

            if (ch == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    out.append("<code>").append(escapeHtml(text.substring(i + 1, end))).append("</code>");
                    i = end + 1;
                    continue;
                }
            }

            if (ch == '<') {
                int end = text.indexOf('>', i + 1);
                if (end > i + 1) {
                    String candidate = text.substring(i + 1, end);
                    if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
                        out.append("<a href=\"").append(escapeAttribute(candidate)).append("\">")
                                .append(escapeHtml(candidate)).append("</a>");
                        i = end + 1;
                        continue;
                    }
                }
            }

            if (ch == '!' && i + 1 < text.length() && text.charAt(i + 1) == '[') {
                int close = text.indexOf(']', i + 2);
                if (close > 0 && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int paren = text.indexOf(')', close + 2);
                    if (paren > 0) {
                        String alt = text.substring(i + 2, close);
                        String src = stripTitle(text.substring(close + 2, paren));
                        out.append("<img src=\"").append(escapeAttribute(src))
                                .append("\" alt=\"").append(escapeAttribute(alt)).append("\">");
                        i = paren + 1;
                        continue;
                    }
                }
            }

            if (ch == '[') {
                int close = text.indexOf(']', i + 1);
                if (close > 0 && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int paren = text.indexOf(')', close + 2);
                    if (paren > 0) {
                        String label = text.substring(i + 1, close);
                        String href = stripTitle(text.substring(close + 2, paren));
                        out.append("<a href=\"").append(escapeAttribute(href)).append("\">")
                                .append(inline(label, depth + 1)).append("</a>");
                        i = paren + 1;
                        continue;
                    }
                }
            }

            if (text.startsWith("~~", i) && canOpen(text, i, 2)) {
                int end = text.indexOf("~~", i + 2);
                if (end > i + 2) {
                    out.append("<strike>").append(inline(text.substring(i + 2, end), depth + 1))
                            .append("</strike>");
                    i = end + 2;
                    continue;
                }
            }

            if ((text.startsWith("**", i) || text.startsWith("__", i)) && canOpen(text, i, 2)) {
                String marker = text.substring(i, i + 2);
                int end = text.indexOf(marker, i + 2);
                if (end > i + 2) {
                    out.append("<b>").append(inline(text.substring(i + 2, end), depth + 1)).append("</b>");
                    i = end + 2;
                    continue;
                }
            }

            if ((ch == '*' || ch == '_') && canOpen(text, i, 1)) {
                int end = text.indexOf(ch, i + 1);
                if (end > i + 1) {
                    out.append("<i>").append(inline(text.substring(i + 1, end), depth + 1)).append("</i>");
                    i = end + 1;
                    continue;
                }
            }

            out.append(escapeChar(ch));
            i++;
        }
        return out.toString();
    }

    private static boolean canOpen(String text, int index, int markerLength) {
        boolean previousOk = index == 0 || !Character.isLetterOrDigit(text.charAt(index - 1));
        int next = index + markerLength;
        boolean nextOk = next < text.length() && !Character.isWhitespace(text.charAt(next));
        return previousOk && nextOk;
    }

    private static String stripTitle(String target) {
        String value = target.trim();
        int space = value.indexOf(' ');
        if (space > 0 && (value.indexOf('"', space) > 0 || value.indexOf('\'', space) > 0)) {
            value = value.substring(0, space);
        }
        return value;
    }

    private static boolean isPunctuation(char ch) {
        return !Character.isLetterOrDigit(ch) && !Character.isWhitespace(ch);
    }

    // ------------------------------------------------------------------
    // Documento e escapes
    // ------------------------------------------------------------------

    private static String buildDocument(String body, Font bodyFont, String codeFamily, String baseHref) {
        int size = bodyFont == null ? 12 : bodyFont.getSize();
        String family = bodyFont == null ? "SansSerif" : bodyFont.getFamily();
        String code = codeFamily == null || codeFamily.isEmpty() ? "Monospaced" : codeFamily;

        StringBuilder html = new StringBuilder(body.length() + 512);
        html.append("<html><head>");
        if (baseHref != null && !baseHref.isEmpty()) {
            html.append("<base href=\"").append(escapeAttribute(baseHref)).append("\">");
        }
        html.append("<style type=\"text/css\">");
        html.append("body { font-family: \"").append(family).append("\"; font-size: ").append(size)
                .append("pt; color: #202020; }");
        html.append("h1 { font-size: ").append(size * 2).append("pt; color: #1f1f1f; }");
        html.append("h2 { font-size: ").append(Math.round(size * 1.55f)).append("pt; color: #1f1f1f; }");
        html.append("h3 { font-size: ").append(Math.round(size * 1.3f)).append("pt; color: #1f1f1f; }");
        html.append("h4 { font-size: ").append(size + 2).append("pt; color: #1f1f1f; }");
        html.append("h5 { font-size: ").append(size + 1).append("pt; color: #1f1f1f; }");
        html.append("h6 { font-size: ").append(size).append("pt; color: #1f1f1f; }");
        html.append("code { font-family: \"").append(code).append("\"; background-color: #f2f4f7; }");
        html.append("pre { font-family: \"").append(code).append("\"; background-color: #f2f4f7; }");
        html.append("blockquote { margin-left: 16pt; color: #4a4a4a; }");
        html.append("a { color: #1155cc; }");
        html.append("th { font-weight: bold; border-bottom: 2px solid #d0d0d0; }");
        html.append("td { border-bottom: 1px solid #e6e6e6; }");
        html.append("</style></head><body>");
        html.append(body);
        html.append("</body></html>");
        return html.toString();
    }

    private static String normalize(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String escapeHtml(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            out.append(escapeChar(text.charAt(i)));
        }
        return out.toString();
    }

    private static String escapeChar(char ch) {
        return switch (ch) {
            case '&' -> "&amp;";
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            default -> String.valueOf(ch);
        };
    }

    private static String escapeAttribute(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }
}

/**
 * Diálogo único de "Localizar" / "Substituir", no estilo do Bloco de notas:
 * direção da busca, diferenciar maiúsculas e busca circular.
 */
final class FindReplaceDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final NotepadFrame owner;
    private final JTextField findField = new JTextField(28);
    private final JTextField replaceField = new JTextField(28);
    private final JCheckBox matchCase = new JCheckBox("Diferenciar maiúsculas de minúsculas");
    private final JCheckBox wrapAround = new JCheckBox("Fazer busca circular", true);
    private final JRadioButton up = new JRadioButton("Para cima");
    private final JRadioButton down = new JRadioButton("Para baixo", true);
    private final JLabel message = new JLabel(" ");

    private final JPanel replaceRow = new JPanel(new BorderLayout(8, 0));
    private final JButton findNextButton = new JButton("Localizar próximo");
    private final JButton replaceButton = new JButton("Substituir");
    private final JButton replaceAllButton = new JButton("Substituir tudo");

    public FindReplaceDialog(NotepadFrame owner) {
        super(owner, "Localizar", false);
        this.owner = owner;
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setContentPane(buildContent());
        setReplaceMode(false);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 0;
        form.add(new JLabel("Localizar:"), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(findField, c);

        replaceRow.add(new JLabel("Substituir por:"), BorderLayout.WEST);
        replaceRow.add(replaceField, BorderLayout.CENTER);
        c.gridx = 0;
        c.gridy = 1;
        c.gridwidth = 2;
        c.weightx = 0;
        form.add(replaceRow, c);
        c.gridwidth = 1;

        JPanel direction = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        direction.setBorder(BorderFactory.createTitledBorder("Direção"));
        ButtonGroup group = new ButtonGroup();
        group.add(up);
        group.add(down);
        direction.add(up);
        direction.add(down);
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        form.add(direction, c);

        c.gridy = 3;
        form.add(matchCase, c);
        c.gridy = 4;
        form.add(wrapAround, c);
        c.gridy = 5;
        form.add(message, c);

        findNextButton.addActionListener(e -> findNext());
        replaceButton.addActionListener(e -> replaceCurrent());
        replaceAllButton.addActionListener(e -> replaceAll());
        JButton cancelButton = new JButton("Cancelar");
        cancelButton.addActionListener(e -> setVisible(false));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
        buttons.add(findNextButton);
        buttons.add(replaceButton);
        buttons.add(replaceAllButton);
        buttons.add(cancelButton);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));
        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(findNextButton);
        return root;
    }

    void setReplaceMode(boolean replace) {
        boolean changed = replaceRow.isVisible() != replace;
        setTitle(replace ? "Substituir" : "Localizar");
        replaceRow.setVisible(replace);
        replaceButton.setVisible(replace);
        replaceAllButton.setVisible(replace);
        if (changed) {
            pack();
            setLocationRelativeTo(owner);
        }
    }

    void setFindText(String text) {
        findField.setText(text);
        findField.selectAll();
    }

    void findFieldFocus() {
        findField.requestFocusInWindow();
        findField.selectAll();
    }

    /** Localiza a próxima ocorrência e seleciona no editor, devolvendo o foco a ele. */
    void findNext() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }

        String haystack = area.getText();
        String hay = matchCase.isSelected() ? haystack : haystack.toLowerCase(Locale.ROOT);
        String needleCmp = matchCase.isSelected() ? needle : needle.toLowerCase(Locale.ROOT);

        int found = -1;
        if (down.isSelected()) {
            found = hay.indexOf(needleCmp, area.getSelectionEnd());
            if (found < 0 && wrapAround.isSelected()) {
                found = hay.indexOf(needleCmp);
            }
        } else {
            int from = area.getSelectionStart() - 1;
            if (from >= 0) {
                found = hay.lastIndexOf(needleCmp, from);
            }
            if (found < 0 && wrapAround.isSelected()) {
                found = hay.lastIndexOf(needleCmp);
            }
        }

        if (found < 0) {
            notFound(needle);
            return;
        }
        message.setText(" ");
        area.setCaretPosition(found);
        area.moveCaretPosition(found + needle.length());
        scrollTo(area, found);
        area.requestFocusInWindow();
    }

    private void replaceCurrent() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }
        String selected = area.getSelectedText();
        boolean matches = selected != null && (matchCase.isSelected()
                ? selected.equals(needle)
                : selected.equalsIgnoreCase(needle));
        if (matches) {
            area.replaceSelection(replaceField.getText());
            message.setText(" ");
        }
        findNext();
    }

    private void replaceAll() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }
        String replacement = replaceField.getText();
        String text = area.getText();
        String hay = matchCase.isSelected() ? text : text.toLowerCase(Locale.ROOT);
        String needleCmp = matchCase.isSelected() ? needle : needle.toLowerCase(Locale.ROOT);

        StringBuilder result = new StringBuilder(text.length());
        int cursor = 0;
        int count = 0;
        while (cursor <= hay.length()) {
            int found = hay.indexOf(needleCmp, cursor);
            if (found < 0) {
                break;
            }
            result.append(text, cursor, found).append(replacement);
            cursor = found + needle.length();
            count++;
        }
        result.append(text, cursor, text.length());

        if (count == 0) {
            notFound(needle);
            return;
        }
        int selection = area.getSelectionStart();
        area.setText(result.toString());
        area.setCaretPosition(Math.min(selection, result.length()));
        message.setText(count + (count == 1 ? " ocorrência substituída." : " ocorrências substituídas."));
    }

    private void notFound(String needle) {
        message.setText("Não é possível localizar \"" + needle + "\"");
        Toolkit.getDefaultToolkit().beep();
    }

    private static void scrollTo(JTextArea area, int position) {
        try {
            Rectangle2D rect = area.modelToView2D(position);
            if (rect != null) {
                area.scrollRectToVisible(rect.getBounds());
            }
        } catch (BadLocationException ignored) {
            // posição inválida: nada a rolar
        }
    }
}

/**
 * Diálogo "Fonte" do Bloco de notas: família, estilo e tamanho, com a prévia "AaBbYyZz".
 */
final class FontDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private static final String[] STYLE_NAMES = { "Normal", "Itálico", "Negrito", "Negrito itálico" };
    private static final int[] STYLE_VALUES = { Font.PLAIN, Font.ITALIC, Font.BOLD, Font.BOLD | Font.ITALIC };
    private static final Integer[] SIZE_VALUES = { 8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36, 48, 72 };

    private final JList<String> familyList;
    private final JComboBox<String> styleBox = new JComboBox<>(STYLE_NAMES);
    private final JComboBox<Integer> sizeBox = new JComboBox<>(SIZE_VALUES);
    private final JLabel preview = new JLabel("AaBbYyZz", JLabel.CENTER);

    private Font result;

    private FontDialog(Window owner, Font current) {
        super(owner, "Fonte", ModalityType.APPLICATION_MODAL);

        String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        familyList = new JList<>(families);
        familyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        familyList.setVisibleRowCount(12);
        familyList.setFixedCellWidth(230);
        familyList.setSelectedValue(current.getFamily(), true);

        styleBox.setSelectedIndex(styleIndex(current.getStyle()));
        sizeBox.setEditable(true);
        sizeBox.setSelectedItem(Integer.valueOf(current.getSize()));

        setContentPane(buildContent());
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
        updatePreview();
    }

    /** Mostra o diálogo e devolve a fonte escolhida, ou {@code null} se cancelado. */
    public static Font showDialog(Window owner, Font current) {
        FontDialog dialog = new FontDialog(owner, current);
        dialog.setVisible(true);
        return dialog.result;
    }

    private JPanel buildContent() {
        JScrollPane scroll = new JScrollPane(familyList);
        scroll.setPreferredSize(new Dimension(250, 260));

        JPanel options = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 2);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;

        c.gridy = 0;
        options.add(new JLabel("Estilo:"), c);
        c.gridy = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        options.add(styleBox, c);

        c.gridy = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        options.add(new JLabel("Tamanho:"), c);
        c.gridy = 3;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        options.add(sizeBox, c);

        preview.setOpaque(true);
        preview.setBackground(java.awt.Color.WHITE);
        preview.setBorder(BorderFactory.createEtchedBorder());
        preview.setPreferredSize(new Dimension(190, 64));
        c.gridy = 4;
        c.insets = new Insets(12, 2, 2, 2);
        options.add(preview, c);

        JPanel center = new JPanel(new BorderLayout(10, 0));
        center.add(scroll, BorderLayout.WEST);
        center.add(options, BorderLayout.CENTER);

        JButton okButton = new JButton("OK");
        okButton.addActionListener(e -> accept());
        JButton cancelButton = new JButton("Cancelar");
        cancelButton.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
        buttons.add(okButton);
        buttons.add(cancelButton);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        familyList.addListSelectionListener(e -> updatePreview());
        styleBox.addActionListener(e -> updatePreview());
        sizeBox.addActionListener(e -> updatePreview());
        getRootPane().setDefaultButton(okButton);
        return root;
    }

    private void updatePreview() {
        String family = familyList.getSelectedValue();
        if (family == null) {
            return;
        }
        int size = Math.min(Math.max(currentSize(), 8), 36);
        preview.setFont(new Font(family, currentStyle(), size));
    }

    private void accept() {
        String family = familyList.getSelectedValue();
        int size = currentSize();
        if (family == null) {
            return;
        }
        if (size <= 0) {
            JOptionPane.showMessageDialog(this, "Informe um tamanho de fonte válido (ex.: 11).",
                    "Fonte", JOptionPane.ERROR_MESSAGE);
            return;
        }
        result = new Font(family, currentStyle(), size);
        dispose();
    }

    private int currentStyle() {
        int index = Math.max(0, styleBox.getSelectedIndex());
        return STYLE_VALUES[index];
    }

    private int currentSize() {
        Object item = sizeBox.getSelectedItem();
        if (item instanceof Integer value) {
            return value;
        }
        try {
            return Integer.parseInt(String.valueOf(item).trim());
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static int styleIndex(int style) {
        for (int i = 0; i < STYLE_VALUES.length; i++) {
            if (STYLE_VALUES[i] == style) {
                return i;
            }
        }
        return 0;
    }
}
