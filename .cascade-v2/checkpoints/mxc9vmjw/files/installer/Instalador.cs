using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using Microsoft.Win32;

[assembly: AssemblyTitle("MK_note - Instalador")]
[assembly: AssemblyDescription("Instalador do MK_note (Bloco de notas para arquivos .md)")]
[assembly: AssemblyProduct("MK_note")]
[assembly: AssemblyCompany("MK_note")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: AssemblyFileVersion("1.0.0.0")]

namespace MK_note
{
    /// <summary>
    /// Instalador do MK_note (por usuario, sem administrador).
    ///
    /// O que ele faz:
    ///   1. copia MK_note.exe + BlocoDeNotas.jar + icone para %LOCALAPPDATA%\Programs\MK_note;
    ///   2. registra o aplicativo e a associacao .md em HKCU (ProgID, OpenWithProgids,
    ///      Applications, Capabilities/RegisteredApplications e entrada de desinstalacao);
    ///   3. cria atalho no Menu Iniciar;
    ///   4. abre o seletor oficial do Windows para o usuario confirmar o app padrao.
    ///
    /// O Windows 10/11 protege a associacao padrao (chave UserChoice com hash):
    /// nenhum instalador pode virar padrao silenciosamente - a confirmacao e do usuario.
    ///
    /// Uso:
    ///   Instalador-MK_note.exe             instala (interativo)
    ///   Instalador-MK_note.exe /dry-run    mostra o plano sem alterar nada
    ///   Instalador-MK_note.exe /uninstall  desinstala
    /// </summary>
    internal static class Instalador
    {
        private const string AppName = "MK_note";
        private const string ProgId = "MK_note.md";
        private const string AppExeName = "MK_note.exe";
        private const string JarName = "BlocoDeNotas.jar";
        private const string IconName = "mk_note.ico";
        private const string SetupCopyName = "Instalador-MK_note.exe";
        private const string Version = "1.0.0";
        private const string DisplayName = "MK_note - Bloco de notas para .md";

        private const int OAIF_ALLOW_REGISTRATION = 0x00000001;
        private const int OAIF_REGISTER_EXT = 0x00000002;

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        private struct OPENASINFO
        {
            [MarshalAs(UnmanagedType.LPWStr)]
            public string pcszFile;

            [MarshalAs(UnmanagedType.LPWStr)]
            public string pcszClass;

            public int oaifInFlags;
        }

        [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
        private static extern int SHOpenWithDialog(IntPtr hwndParent, ref OPENASINFO info);

        [DllImport("ole32.dll")]
        private static extern int CoInitializeEx(IntPtr pvReserved, uint dwCoInit);

        private static bool dryRun;
        private static string installDir;

        [STAThread]
        private static int Main(string[] args)
        {
            bool uninstall = false;
            bool setDefault = false;
            for (int i = 0; i < args.Length; i++)
            {
                if (string.Equals(args[i], "/uninstall", StringComparison.OrdinalIgnoreCase))
                {
                    uninstall = true;
                }
                else if (string.Equals(args[i], "/dry-run", StringComparison.OrdinalIgnoreCase))
                {
                    dryRun = true;
                }
                else if (string.Equals(args[i], "/set-default", StringComparison.OrdinalIgnoreCase))
                {
                    setDefault = true;
                }
            }

            installDir = Path.Combine(
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs"),
                AppName);

            try
            {
                if (setDefault)
                {
                    return DoSetDefault();
                }
                return uninstall ? DoUninstall() : DoInstall();
            }
            catch (Exception ex)
            {
                Console.WriteLine();
                Console.WriteLine("ERRO: " + ex.Message);
                return 1;
            }
        }

        // ------------------------------------------------------------------
        // Instalacao
        // ------------------------------------------------------------------

        private static int DoInstall()
        {
            Header();

            string javaw = FindJavaw();
            Console.WriteLine("[1/5] Java");
            if (javaw == null)
            {
                Console.WriteLine("      AVISO: nao encontrei o Java. Instale o Java 17+ (https://adoptium.net);");
                Console.WriteLine("      o MK_note nao abre sem ele.");
            }
            else
            {
                Console.WriteLine("      OK  " + javaw);
            }

            Console.WriteLine();
            Console.WriteLine("[2/5] Arquivos");
            Console.WriteLine("      destino: " + installDir);
            if (!dryRun && !Confirm("      Continuar com a instalacao? [S/n] "))
            {
                Console.WriteLine("Cancelado.");
                return 0;
            }

            CreateDirectory(installDir);
            EnsureTargetsAreWritable();
            ExtractResource(AppExeName, Path.Combine(installDir, AppExeName));
            ExtractResource(JarName, Path.Combine(installDir, JarName));
            ExtractResource(IconName, Path.Combine(installDir, IconName));
            WriteSampleFile(Path.Combine(installDir, "exemplo.md"));
            if (javaw != null)
            {
                WriteTextFile(Path.Combine(installDir, "java.txt"), javaw);
            }
            CopySelf(Path.Combine(installDir, SetupCopyName));

            Console.WriteLine();
            Console.WriteLine("[3/5] Registro do aplicativo e da associacao .md (HKEY_CURRENT_USER)");
            RegisterApp();
            RegisterAssociation();
            RegisterUninstallEntry();
            Console.WriteLine("      OK");

            Console.WriteLine();
            Console.WriteLine("[4/5] Atalho no Menu Iniciar");
            string shortcut = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName + ".lnk");
            CreateShortcut(shortcut);

            Console.WriteLine();
            Console.WriteLine("[5/5] Aplicativo padrao para .md");
            Console.WriteLine("      O Windows protege essa escolha (chave UserChoice): o instalador nao pode");
            Console.WriteLine("      definir sozinho. Ele abre o seletor oficial - escolha \"" + AppName + "\"");
            Console.WriteLine("      e marque \"Sempre usar este aplicativo para abrir arquivos .md\".");
            PromptForDefaultApp();

            Console.WriteLine();
            Console.WriteLine("=================================================");
            Console.WriteLine(dryRun ? " SIMULACAO CONCLUIDA (nada foi alterado)" : " INSTALACAO CONCLUIDA");
            Console.WriteLine("=================================================");
            if (!dryRun)
            {
                Console.WriteLine(" Abrir: Menu Iniciar > " + AppName + "  (ou clique com o botao direito em um .md)");
                Console.WriteLine(" Desinstalar: Configuracoes > Aplicativos > " + DisplayName);
                Console.WriteLine("              ou \"" + Path.Combine(installDir, SetupCopyName) + "\" /uninstall");
                Console.WriteLine();
                if (Confirm("Abrir o MK_note agora? [s/N] "))
                {
                    StartApp(Path.Combine(installDir, AppExeName));
                }
            }
            return 0;
        }

        private static void RegisterApp()
        {
            RegistryKey cu = Registry.CurrentUser;
            string appKey = "Software\\Classes\\Applications\\" + AppExeName;
            string command = "\"" + Path.Combine(installDir, AppExeName) + "\" \"%1\"";
            string icon = "\"" + Path.Combine(installDir, IconName) + "\",0";

            SetString(cu, appKey, "FriendlyAppName", DisplayName);
            SetString(cu, appKey + "\\DefaultIcon", "", icon);
            SetString(cu, appKey + "\\shell\\open\\command", "", command);
            SetString(cu, appKey + "\\SupportedTypes", ".md", "");

            SetString(cu, "Software\\" + AppName + "\\Capabilities", "ApplicationName", AppName);
            SetString(cu, "Software\\" + AppName + "\\Capabilities", "ApplicationDescription",
                "Bloco de notas em Java para arquivos Markdown (.md)");
            SetString(cu, "Software\\" + AppName + "\\Capabilities\\FileAssociations", ".md", ProgId);
            SetString(cu, "Software\\RegisteredApplications", AppName,
                "Software\\" + AppName + "\\Capabilities");
        }

        private static void RegisterAssociation()
        {
            RegistryKey cu = Registry.CurrentUser;
            string progKey = "Software\\Classes\\" + ProgId;
            string command = "\"" + Path.Combine(installDir, AppExeName) + "\" \"%1\"";
            string icon = "\"" + Path.Combine(installDir, IconName) + "\",0";

            SetString(cu, progKey, "", "Documento Markdown");
            SetString(cu, progKey, "FriendlyTypeName", "Documento Markdown (MK_note)");
            SetString(cu, progKey + "\\DefaultIcon", "", icon);
            SetString(cu, progKey + "\\shell\\open\\command", "", command);

            // Faz o MK_note aparecer no "Abrir com" e nas Configuracoes > Aplicativos padrao.
            SetNone(cu, "Software\\Classes\\.md\\OpenWithProgids", ProgId);
            SetString(cu, "Software\\Classes\\Applications\\" + AppExeName + "\\SupportedTypes", ".md", "");
        }

        private static void RegisterUninstallEntry()
        {
            RegistryKey cu = Registry.CurrentUser;
            string key = "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + AppName;
            string icon = "\"" + Path.Combine(installDir, IconName) + "\",0";

            SetString(cu, key, "DisplayName", DisplayName);
            SetString(cu, key, "DisplayVersion", Version);
            SetString(cu, key, "Publisher", AppName);
            SetString(cu, key, "DisplayIcon", icon);
            SetString(cu, key, "InstallLocation", installDir);
            SetString(cu, key, "UninstallString",
                "\"" + Path.Combine(installDir, SetupCopyName) + "\" /uninstall");
            SetDword(cu, key, "NoModify", 1);
            SetDword(cu, key, "NoRepair", 1);
        }

        private static void PromptForDefaultApp()
        {
            string sample = Path.Combine(installDir, "exemplo.md");
            if (dryRun)
            {
                Console.WriteLine("      (dry-run) abriria SHOpenWithDialog para: " + sample);
                return;
            }
            if (!Confirm("      Abrir o seletor do Windows agora? [S/n] "))
            {
                Console.WriteLine("      Depois voce pode usar: botao direito no .md > Abrir com > Escolher outro aplicativo.");
                return;
            }

            OPENASINFO info = new OPENASINFO();
            info.pcszFile = sample;
            info.pcszClass = null;
            info.oaifInFlags = OAIF_ALLOW_REGISTRATION | OAIF_REGISTER_EXT;
            int hr = SHOpenWithDialog(IntPtr.Zero, ref info);
            if (hr != 0)
            {
                Console.WriteLine("      Nao foi possivel abrir o seletor (0x" + hr.ToString("X8") + ").");
                Console.WriteLine("      Use: Configuracoes > Aplicativos > Aplicativos padrao >");
                Console.WriteLine("      Escolher aplicativos padrao por tipo de arquivo > .md.");
                TryOpenDefaultAppsSettings();
            }
        }

        private static void TryOpenDefaultAppsSettings()
        {
            try
            {
                Process.Start(new ProcessStartInfo("ms-settings:defaultapps") { UseShellExecute = true });
            }
            catch (Exception)
            {
                // sem a pagina de configuracoes, as instrucoes acima bastam
            }
        }

        // ------------------------------------------------------------------
        // /set-default: so abre o seletor oficial do Windows (nao grava nada)
        // ------------------------------------------------------------------

        private static int DoSetDefault()
        {
            Header();
            Console.WriteLine("Abrindo o seletor oficial do Windows para arquivos .md.");
            Console.WriteLine();
            Console.WriteLine("Na janela que vai aparecer:");
            Console.WriteLine("  1) escolha \"" + AppName + "\" (se nao estiver na lista, use");
            Console.WriteLine("     \"Mais aplicativos\" e aponte para:");
            Console.WriteLine("     " + Path.Combine(installDir, AppExeName) + ")");
            Console.WriteLine("  2) marque \"Sempre usar este aplicativo para abrir arquivos .md\"");
            Console.WriteLine("  3) clique em OK");
            Console.WriteLine();
            Console.WriteLine("Quem grava a escolha e o proprio Windows - o instalador nao escreve nada.");
            Console.WriteLine();

            string sample = Path.Combine(installDir, "exemplo.md");
            if (!File.Exists(sample))
            {
                sample = Path.Combine(Path.GetTempPath(), "exemplo-mk_note.md");
                File.WriteAllText(sample,
                    "# Exemplo do MK_note\n\nArquivo temporario usado pelo seletor do Windows.\n",
                    new UTF8Encoding(true));
                Console.WriteLine("(usando arquivo temporario: " + sample + ")");
                Console.WriteLine();
            }

            try
            {
                // SHOpenWithDialog exige COM inicializado em STA (apartamento simples).
                CoInitializeEx(IntPtr.Zero, 0x2);
            }
            catch (Exception)
            {
                // sem COM, o fallback abaixo cobre
            }

            OPENASINFO info = new OPENASINFO();
            info.pcszFile = sample;
            info.pcszClass = null;
            info.oaifInFlags = OAIF_ALLOW_REGISTRATION | OAIF_REGISTER_EXT;

            Stopwatch watch = Stopwatch.StartNew();
            int hr = SHOpenWithDialog(IntPtr.Zero, ref info);
            watch.Stop();
            Console.WriteLine("(SHOpenWithDialog: 0x" + hr.ToString("X8") + " apos "
                + watch.ElapsedMilliseconds + " ms)");

            if (hr != 0 || watch.ElapsedMilliseconds < 700)
            {
                // Nao ficou aberto: deixa o proprio Windows abrir o .md, que e exatamente
                // o que acontece no duplo clique - a janela de escolha e a mesma.
                Console.WriteLine();
                Console.WriteLine("O seletor nao ficou aberto. Abrindo o .md como o Windows faria...");
                Process.Start(new ProcessStartInfo(sample) { UseShellExecute = true });
                Console.WriteLine("Na janela que aparecer: escolha \"" + AppName + "\" e marque");
                Console.WriteLine("\"Sempre usar este aplicativo para abrir arquivos .md\".");
                Console.WriteLine();
                Console.WriteLine("Pressione ENTER depois de concluir para conferir a escolha.");
                Console.ReadLine();
            }

            Console.WriteLine();
            string current = ReadUserChoice(".md");
            Console.WriteLine("UserChoice de .md agora: " + (current == null ? "(nenhum)" : current));
            if (current != null && current.Equals(ProgId, StringComparison.OrdinalIgnoreCase))
            {
                Console.WriteLine("OK: o MK_note e o aplicativo padrao para .md - o duplo clique abre direto.");
                return 0;
            }
            Console.WriteLine("O .md ainda nao aponta para o MK_note.");
            Console.WriteLine("Se voce marcou \"Sempre usar\", tente abrir um .md; o Windows pode levar");
            Console.WriteLine("alguns segundos para atualizar o cache. Senao, repita e marque a caixa.");
            return 3;
        }

        /// <summary>Somente leitura: descobre qual aplicativo e o padrao atual da extensao.</summary>
        private static string ReadUserChoice(string extension)
        {
            string path = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\FileExts\\"
                + extension + "\\UserChoice";
            using (RegistryKey key = Registry.CurrentUser.OpenSubKey(path, false))
            {
                if (key == null)
                {
                    return null;
                }
                object value = key.GetValue("ProgId");
                return value == null ? null : value.ToString();
            }
        }

        // ------------------------------------------------------------------
        // Desinstalacao
        // ------------------------------------------------------------------

        private static int DoUninstall()
        {
            Header();
            Console.WriteLine("Desinstalando o MK_note de: " + installDir);
            if (!dryRun && !Confirm("Confirmar desinstalacao? [S/n] "))
            {
                Console.WriteLine("Cancelado.");
                return 0;
            }

            RegistryKey cu = Registry.CurrentUser;
            DeleteKey(cu, "Software\\Classes\\" + ProgId);
            DeleteKey(cu, "Software\\Classes\\Applications\\" + AppExeName);
            DeleteKey(cu, "Software\\" + AppName);
            DeleteKey(cu, "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + AppName);
            DeleteValue(cu, "Software\\Classes\\.md\\OpenWithProgids", ProgId);
            DeleteValue(cu, "Software\\RegisteredApplications", AppName);
            Console.WriteLine("      registro limpo");

            string shortcut = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName + ".lnk");
            Log("  APAGAR " + shortcut);
            if (!dryRun && File.Exists(shortcut))
            {
                File.Delete(shortcut);
            }
            Console.WriteLine("      atalho removido");

            if (!dryRun && Directory.Exists(installDir))
            {
                string self = Path.GetFullPath(Assembly.GetExecutingAssembly().Location);
                string[] files = Directory.GetFiles(installDir);
                foreach (string file in files)
                {
                    if (string.Equals(Path.GetFullPath(file), self, StringComparison.OrdinalIgnoreCase))
                    {
                        continue; // nao consegue apagar o proprio executavel em execucao
                    }
                    Log("  APAGAR " + file);
                    try
                    {
                        File.Delete(file);
                    }
                    catch (Exception ex)
                    {
                        Console.WriteLine("      AVISO: nao foi possivel apagar " + file + " (" + ex.Message + ")");
                    }
                }
                Console.WriteLine("      arquivos removidos");
            }

            Console.WriteLine();
            Console.WriteLine("Pronto. Se algum .md ainda abrir no MK_note, escolha outro aplicativo em");
            Console.WriteLine("Configuracoes > Aplicativos > Aplicativos padrao.");
            return 0;
        }

        // ------------------------------------------------------------------
        // Registro
        // ------------------------------------------------------------------

        private static void SetString(RegistryKey root, string path, string name, string value)
        {
            Log("  REG " + path + " [" + (name.Length == 0 ? "(Default)" : name) + "] = " + value);
            if (dryRun)
            {
                return;
            }
            using (RegistryKey key = root.CreateSubKey(path))
            {
                if (key == null)
                {
                    throw new InvalidOperationException("Nao foi possivel criar a chave " + path);
                }
                key.SetValue(name, value, RegistryValueKind.String);
            }
        }

        private static void SetNone(RegistryKey root, string path, string name)
        {
            Log("  REG " + path + " [" + name + "] = <REG_NONE>");
            if (dryRun)
            {
                return;
            }
            using (RegistryKey key = root.CreateSubKey(path))
            {
                if (key == null)
                {
                    throw new InvalidOperationException("Nao foi possivel criar a chave " + path);
                }
                key.SetValue(name, new byte[0], RegistryValueKind.None);
            }
        }

        private static void SetDword(RegistryKey root, string path, string name, int value)
        {
            Log("  REG " + path + " [" + name + "] = " + value);
            if (dryRun)
            {
                return;
            }
            using (RegistryKey key = root.CreateSubKey(path))
            {
                if (key == null)
                {
                    throw new InvalidOperationException("Nao foi possivel criar a chave " + path);
                }
                key.SetValue(name, value, RegistryValueKind.DWord);
            }
        }

        private static void DeleteKey(RegistryKey root, string path)
        {
            Log("  APAGAR CHAVE " + path);
            if (!dryRun)
            {
                root.DeleteSubKeyTree(path, false);
            }
        }

        private static void DeleteValue(RegistryKey root, string path, string name)
        {
            Log("  APAGAR VALOR " + path + " [" + name + "]");
            if (dryRun)
            {
                return;
            }
            using (RegistryKey key = root.OpenSubKey(path, true))
            {
                if (key != null)
                {
                    key.DeleteValue(name, false);
                }
            }
        }

        // ------------------------------------------------------------------
        // Arquivos, atalho e utilitarios
        // ------------------------------------------------------------------

        /// <summary>
        /// Verifica se os arquivos ja instalados podem ser substituidos - o app aberto
        /// mantem o jar em uso. Aborta antes de copiar qualquer coisa.
        /// </summary>
        private static void EnsureTargetsAreWritable()
        {
            if (dryRun)
            {
                return;
            }
            string[] targets = new string[]
            {
                Path.Combine(installDir, AppExeName),
                Path.Combine(installDir, JarName),
                Path.Combine(installDir, IconName)
            };
            List<string> locked = new List<string>();
            foreach (string target in targets)
            {
                if (!File.Exists(target))
                {
                    continue;
                }
                try
                {
                    using (FileStream stream = new FileStream(target, FileMode.Open,
                        FileAccess.ReadWrite, FileShare.None))
                    {
                        stream.Flush();
                    }
                }
                catch (IOException)
                {
                    locked.Add(Path.GetFileName(target));
                }
                catch (UnauthorizedAccessException)
                {
                    locked.Add(Path.GetFileName(target));
                }
            }
            if (locked.Count > 0)
            {
                Console.WriteLine();
                Console.WriteLine("ATENCAO: estes arquivos estao em uso: " + string.Join(", ", locked.ToArray()));
                Console.WriteLine("Feche todas as janelas do " + AppName + " e execute o instalador de novo.");
                Console.WriteLine("(Se houver texto nao salvo, salve antes de fechar.)");
                throw new InvalidOperationException("Arquivos em uso - nada foi alterado.");
            }
            Console.WriteLine("      nenhum arquivo em uso");
        }

        private static void CreateDirectory(string path)
        {
            Log("  CRIAR PASTA " + path);
            if (!dryRun)
            {
                Directory.CreateDirectory(path);
            }
        }

        private static void ExtractResource(string resourceName, string target)
        {
            Log("  ARQUIVO " + target);
            if (dryRun)
            {
                return;
            }
            using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream(resourceName))
            {
                if (stream == null)
                {
                    throw new InvalidOperationException("Recurso embutido ausente: " + resourceName);
                }
                using (FileStream file = File.Create(target))
                {
                    stream.CopyTo(file);
                }
            }
        }

        private static void WriteTextFile(string target, string content)
        {
            Log("  ARQUIVO " + target + " (conteudo: " + content + ")");
            if (!dryRun)
            {
                File.WriteAllText(target, content, new UTF8Encoding(false));
            }
        }

        private static void WriteSampleFile(string target)
        {
            Log("  ARQUIVO " + target);
            if (dryRun)
            {
                return;
            }
            string text =
                "# Exemplo do MK_note\n\n" +
                "Este arquivo foi criado pelo instalador.\n\n" +
                "- Abra com o MK_note (duplo clique, se ele for o padrao para .md)\n" +
                "- Use o botao **Ver formatado** (Ctrl+Shift+P) para ler o Markdown renderizado\n" +
                "- Acentuacao: acao, coracao, informacao\n";
            File.WriteAllText(target, text, new UTF8Encoding(true));
        }

        private static void CopySelf(string target)
        {
            string self = Assembly.GetExecutingAssembly().Location;
            Log("  COPIAR " + self + " -> " + target);
            if (!dryRun)
            {
                File.Copy(self, target, true);
            }
        }

        private static void CreateShortcut(string linkPath)
        {
            Log("  ATALHO " + linkPath);
            if (dryRun)
            {
                return;
            }
            Type shellType = Type.GetTypeFromProgID("WScript.Shell");
            if (shellType == null)
            {
                throw new InvalidOperationException("WScript.Shell indisponivel para criar o atalho.");
            }
            object shell = Activator.CreateInstance(shellType);
            object shortcut = shellType.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod,
                null, shell, new object[] { linkPath });
            Type shortcutType = shortcut.GetType();
            shortcutType.InvokeMember("TargetPath", BindingFlags.SetProperty, null, shortcut,
                new object[] { Path.Combine(installDir, AppExeName) });
            shortcutType.InvokeMember("WorkingDirectory", BindingFlags.SetProperty, null, shortcut,
                new object[] { installDir });
            shortcutType.InvokeMember("IconLocation", BindingFlags.SetProperty, null, shortcut,
                new object[] { Path.Combine(installDir, IconName) });
            shortcutType.InvokeMember("Description", BindingFlags.SetProperty, null, shortcut,
                new object[] { DisplayName });
            shortcutType.InvokeMember("Save", BindingFlags.InvokeMethod, null, shortcut, null);
        }

        private static void StartApp(string exePath)
        {
            try
            {
                ProcessStartInfo info = new ProcessStartInfo(exePath);
                info.UseShellExecute = true;
                info.WorkingDirectory = installDir;
                Process.Start(info);
            }
            catch (Exception ex)
            {
                Console.WriteLine("Nao foi possivel abrir o aplicativo: " + ex.Message);
            }
        }

        private static string FindJavaw()
        {
            string home = Environment.GetEnvironmentVariable("JAVA_HOME");
            if (!string.IsNullOrEmpty(home))
            {
                string candidate = Path.Combine(Path.Combine(home, "bin"), "javaw.exe");
                if (File.Exists(candidate))
                {
                    return candidate;
                }
            }

            string javapath = Path.Combine(
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonProgramFiles),
                    "Oracle\\Java\\javapath"),
                "javaw.exe");
            if (File.Exists(javapath))
            {
                return javapath;
            }

            string path = Environment.GetEnvironmentVariable("PATH");
            if (!string.IsNullOrEmpty(path))
            {
                string[] entries = path.Split(';');
                foreach (string entry in entries)
                {
                    if (entry.Trim().Length == 0)
                    {
                        continue;
                    }
                    string candidate = Path.Combine(entry.Trim(), "javaw.exe");
                    if (File.Exists(candidate))
                    {
                        return candidate;
                    }
                }
            }

            string javaDir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Java");
            if (Directory.Exists(javaDir))
            {
                string[] candidates = Directory.GetDirectories(javaDir, "jdk*");
                Array.Sort(candidates);
                Array.Reverse(candidates);
                foreach (string dir in candidates)
                {
                    string candidate = Path.Combine(Path.Combine(dir, "bin"), "javaw.exe");
                    if (File.Exists(candidate))
                    {
                        return candidate;
                    }
                }
            }
            return null;
        }

        private static bool Confirm(string prompt)
        {
            Console.Write(prompt);
            string answer = Console.ReadLine();
            if (answer == null)
            {
                return true;
            }
            answer = answer.Trim().ToLowerInvariant();
            return answer.Length == 0 || answer.StartsWith("s") || answer.StartsWith("y");
        }

        private static void Log(string line)
        {
            Console.WriteLine(line);
        }

        private static void Header()
        {
            Console.WriteLine("=================================================");
            Console.WriteLine(" " + DisplayName);
            Console.WriteLine(" versao " + Version + " - instalacao por usuario (sem administrador)");
            Console.WriteLine("=================================================");
            Console.WriteLine();
            if (dryRun)
            {
                Console.WriteLine("MODO SIMULACAO (/dry-run): nada sera alterado neste computador.");
                Console.WriteLine();
            }
        }
    }
}
