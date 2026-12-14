# Utilitario temporario: consolida os fontes Java do MK_note em um unico arquivo (MK_note.java).
param(
    [string]$Projeto = "."
)

$ErrorActionPreference = 'Stop'
$srcDir = Join-Path $Projeto 'src\mk\note'
$saida = Join-Path $Projeto 'MK_note.java'

function Get-Corpo {
    param([string]$Caminho)
    $linhas = Get-Content -LiteralPath $Caminho -Encoding UTF8
    $resultado = @()
    foreach ($linha in $linhas) {
        if ($linha -match '^\s*package\s') { continue }
        if ($linha -match '^\s*import\s') { continue }
        $resultado += $linha
    }
    while ($resultado.Count -gt 0 -and $resultado[0].Trim() -eq '') { $resultado = $resultado[1..($resultado.Count - 1)] }
    while ($resultado.Count -gt 0 -and $resultado[$resultado.Count - 1].Trim() -eq '') { $resultado = $resultado[0..($resultado.Count - 2)] }
    return ($resultado -join "`r`n")
}

$arquivos = @(
    @{ Nome = 'NotepadApp.java';        RenomearPara = 'MK_note' },
    @{ Nome = 'NotepadFrame.java';      RenomearPara = $null },
    @{ Nome = 'TextFile.java';          RenomearPara = $null },
    @{ Nome = 'MarkdownRenderer.java';  RenomearPara = $null },
    @{ Nome = 'FindReplaceDialog.java'; RenomearPara = $null },
    @{ Nome = 'FontDialog.java';        RenomearPara = $null }
)

$imports = @(
    'import java.awt.BorderLayout;',
    'import java.awt.CardLayout;',
    'import java.awt.Color;',
    'import java.awt.Desktop;',
    'import java.awt.Dimension;',
    'import java.awt.FlowLayout;',
    'import java.awt.Font;',
    'import java.awt.Graphics2D;',
    'import java.awt.GraphicsEnvironment;',
    'import java.awt.GridBagConstraints;',
    'import java.awt.GridBagLayout;',
    'import java.awt.Image;',
    'import java.awt.Insets;',
    'import java.awt.RenderingHints;',
    'import java.awt.Toolkit;',
    'import java.awt.Window;',
    'import java.awt.datatransfer.DataFlavor;',
    'import java.awt.dnd.DnDConstants;',
    'import java.awt.dnd.DropTarget;',
    'import java.awt.dnd.DropTargetAdapter;',
    'import java.awt.dnd.DropTargetDropEvent;',
    'import java.awt.event.ActionEvent;',
    'import java.awt.event.ActionListener;',
    'import java.awt.event.InputEvent;',
    'import java.awt.event.KeyEvent;',
    'import java.awt.event.WindowAdapter;',
    'import java.awt.event.WindowEvent;',
    'import java.awt.geom.Rectangle2D;',
    'import java.awt.image.BufferedImage;',
    'import java.io.File;',
    'import java.io.IOException;',
    'import java.io.OutputStream;',
    'import java.net.URL;',
    'import java.nio.ByteBuffer;',
    'import java.nio.charset.CharacterCodingException;',
    'import java.nio.charset.Charset;',
    'import java.nio.charset.CharsetDecoder;',
    'import java.nio.charset.CodingErrorAction;',
    'import java.nio.charset.StandardCharsets;',
    'import java.nio.file.Files;',
    'import java.nio.file.Path;',
    'import java.time.LocalDateTime;',
    'import java.time.format.DateTimeFormatter;',
    'import java.util.ArrayList;',
    'import java.util.EnumMap;',
    'import java.util.List;',
    'import java.util.Locale;',
    'import java.util.Map;',
    'import java.util.regex.Matcher;',
    'import java.util.regex.Pattern;',
    '',
    'import javax.swing.BorderFactory;',
    'import javax.swing.ButtonGroup;',
    'import javax.swing.JButton;',
    'import javax.swing.JCheckBox;',
    'import javax.swing.JCheckBoxMenuItem;',
    'import javax.swing.JComboBox;',
    'import javax.swing.JDialog;',
    'import javax.swing.JEditorPane;',
    'import javax.swing.JFileChooser;',
    'import javax.swing.JFrame;',
    'import javax.swing.JLabel;',
    'import javax.swing.JList;',
    'import javax.swing.JMenu;',
    'import javax.swing.JMenuBar;',
    'import javax.swing.JMenuItem;',
    'import javax.swing.JOptionPane;',
    'import javax.swing.JPanel;',
    'import javax.swing.JRadioButton;',
    'import javax.swing.JRadioButtonMenuItem;',
    'import javax.swing.JScrollPane;',
    'import javax.swing.JTextArea;',
    'import javax.swing.JTextField;',
    'import javax.swing.JToggleButton;',
    'import javax.swing.JToolBar;',
    'import javax.swing.KeyStroke;',
    'import javax.swing.ListSelectionModel;',
    'import javax.swing.ScrollPaneConstants;',
    'import javax.swing.SwingUtilities;',
    'import javax.swing.UIManager;',
    'import javax.swing.event.DocumentEvent;',
    'import javax.swing.event.DocumentListener;',
    'import javax.swing.event.HyperlinkEvent;',
    'import javax.swing.event.MenuEvent;',
    'import javax.swing.event.MenuListener;',
    'import javax.swing.filechooser.FileNameExtensionFilter;',
    'import javax.swing.text.BadLocationException;',
    'import javax.swing.text.Element;',
    'import javax.swing.undo.CannotRedoException;',
    'import javax.swing.undo.CannotUndoException;',
    'import javax.swing.undo.UndoManager;'
)

$partes = New-Object System.Collections.Generic.List[string]

$cabecalho = @'
/*
 * MK_note - Bloco de notas para arquivos .md (clone do Bloco de notas do Windows).
 *
 * Arquivo unico: contem a aplicacao inteira.
 *   MK_note            ponto de entrada (main)
 *   NotepadFrame       janela, menus, atalhos, barra de status, zoom, Ver formatado
 *   TextFile           leitura/gravacao: BOM, codificacao, CRLF/LF/CR
 *   MarkdownRenderer   Markdown -> HTML para a visualizacao formatada
 *   FindReplaceDialog  Localizar / Substituir
 *   FontDialog         dialogo Fonte
 *
 * Rodar sem compilar:  java MK_note.java
 * Compilar:            javac --release 17 -encoding UTF-8 -d build\classes MK_note.java
 */
'@
$partes.Add($cabecalho.TrimEnd())
$partes.Add(($imports -join "`r`n"))

foreach ($item in $arquivos) {
    $caminho = Join-Path $srcDir $item.Nome
    if (-not (Test-Path -LiteralPath $caminho)) { throw "Fonte nao encontrado: $caminho" }
    $corpo = Get-Corpo -Caminho $caminho

    if ($item.RenomearPara) {
        $antigo = [System.IO.Path]::GetFileNameWithoutExtension($item.Nome)
        $corpo = $corpo.Replace("public final class $antigo", "public final class $($item.RenomearPara)")
        $corpo = $corpo.Replace("private $antigo(", "private $($item.RenomearPara)(")
    }

    $corpo = $corpo -replace '(?m)^public class ', 'class '
    $corpo = $corpo -replace '(?m)^public final class ', 'final class '
    $corpo = $corpo -replace '(?m)^public abstract class ', 'abstract class '
    $corpo = $corpo -replace '(?m)^final class MK_note', 'public final class MK_note'

    $partes.Add($corpo)
}

$conteudo = ($partes -join ("`r`n`r`n")) + "`r`n"
[System.IO.File]::WriteAllText($saida, $conteudo, (New-Object System.Text.UTF8Encoding($false)))
Write-Host ("Gerado: " + $saida)
