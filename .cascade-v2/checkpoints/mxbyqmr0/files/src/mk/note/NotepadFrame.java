package mk.note;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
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
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JEditorPane;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.UndoManager;

/**
 * Janela principal: reproduz o Bloco de notas do Windows (menus, atalhos, barra de status,
 * zoom, quebra automática de linha) e lê/grava arquivos .md como texto simples.
 */
public class NotepadFrame extends JFrame {

    private static final String APP_NAME = "Bloco de notas";
    private static final DateTimeFormatter TIME_DATE_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final long MAX_FILE_SIZE = 128L * 1024 * 1024;
    private static final String UNTITLED = "Sem título";
    private static final String VIEW_TEXT = "texto";
    private static final String VIEW_FORMATTED = "formatado";
    private static final int MAX_PREVIEW_CHARS = 400_000;

    private final JTextArea textArea = new JTextArea();
    private final JScrollPane scrollPane = new JScrollPane(textArea);
    private final UndoManager undoManager = new UndoManager();

    private final CardLayout centerLayout = new CardLayout();
    private final JPanel centerPanel = new JPanel(centerLayout);
    private final JEditorPane preview = new JEditorPane();
    private final JScrollPane previewScroll = new JScrollPane(preview);
    private final JToggleButton formattedButton = new JToggleButton("Ver formatado");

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
    }

    private void buildContent() {
        centerPanel.add(scrollPane, VIEW_TEXT);
        centerPanel.add(previewScroll, VIEW_FORMATTED);

        JPanel content = new JPanel(new BorderLayout());
        content.add(buildToolBar(), BorderLayout.NORTH);
        content.add(centerPanel, BorderLayout.CENTER);
        content.add(buildStatusBar(), BorderLayout.SOUTH);
        setContentPane(content);
    }

    private JToolBar buildToolBar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Separator.shadow")),
                BorderFactory.createEmptyBorder(3, 6, 3, 6)));

        formattedButton.setFocusable(false);
        formattedButton.setToolTipText("Mostra o Markdown formatado (Ctrl+Shift+P)");
        formattedButton.addActionListener(e -> setFormattedMode(formattedButton.isSelected()));
        bar.add(formattedButton);
        return bar;
    }

    private void configurePreview() {
        preview.setContentType("text/html");
        preview.setEditable(false);
        preview.setBackground(Color.WHITE);
        previewScroll.setBorder(BorderFactory.createEmptyBorder());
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

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(positionLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(zoomStatusLabel);
        right.add(encodingStatusLabel);
        right.add(eolStatusLabel);

        statusBar.add(left, BorderLayout.WEST);
        statusBar.add(right, BorderLayout.EAST);
        return statusBar;
    }

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();
        bar.add(buildFileMenu());
        bar.add(buildEditMenu());
        bar.add(buildFormatMenu());
        bar.add(buildViewMenu());
        bar.add(buildHelpMenu());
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

        wrapItem.setSelected(true);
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
        menu.add(menuItem("Sobre o Bloco de notas", null, e -> showAbout()));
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
            }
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
                error("O arquivo é muito grande para ser aberto no Bloco de notas.");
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
        formattedButton.setSelected(on);
        formattedItem.setSelected(on);
        textArea.setEditable(!on);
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
        preview.setText(MarkdownRenderer.toHtml(text, baseFont, codeFamily, baseHref));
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
                "Bloco de notas (clone em Java Swing)\n\n"
                        + "Leitor e editor de texto simples para arquivos .md.\n"
                        + "O texto é exibido cru, como no Bloco de notas;\n"
                        + "o botão \"Ver formatado\" (Ctrl+Shift+P) mostra o Markdown renderizado.\n\n"
                        + "Atalhos: Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+F, Ctrl+H,\n"
                        + "Ctrl+G, F3, F5, Ctrl+= / Ctrl+- e Ctrl+roda do mouse.",
                "Sobre o Bloco de notas", JOptionPane.INFORMATION_MESSAGE);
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
            return new Font("Consolas", Font.PLAIN, 11);
        }
        if (installed.contains("Cascadia Mono")) {
            return new Font("Cascadia Mono", Font.PLAIN, 11);
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, 12);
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
