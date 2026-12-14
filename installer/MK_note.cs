using System;
using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Text;
using System.Windows.Forms;

[assembly: AssemblyTitle("MK_note")]
[assembly: AssemblyDescription("Bloco de notas em Java para arquivos .md")]
[assembly: AssemblyProduct("MK_note")]
[assembly: AssemblyCompany("MK_note")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: AssemblyFileVersion("1.0.0.0")]

namespace MK_note
{
    /// <summary>
    /// Pequeno iniciador nativo: abre o BlocoDeNotas.jar com javaw (sem janela de console)
    /// e repassa o arquivo .md recebido pela associação de arquivos.
    /// </summary>
    internal static class Launcher
    {
        private const string JarName = "BlocoDeNotas.jar";
        private const string ConfigName = "java.txt";

        [STAThread]
        private static int Main(string[] args)
        {
            string baseDir = AppDomain.CurrentDomain.BaseDirectory;
            string jar = Path.Combine(baseDir, JarName);

            if (!File.Exists(jar))
            {
                MessageBox.Show(
                    "Não encontrei " + JarName + " na pasta:\n\n" + baseDir +
                    "\n\nReinstale o MK_note (Instalador-MK_note.exe).",
                    "MK_note", MessageBoxButtons.OK, MessageBoxIcon.Error);
                return 2;
            }

            string javaw = ResolveJavaw(baseDir);
            if (javaw == null)
            {
                MessageBox.Show(
                    "O Java não foi encontrado neste computador.\n\n" +
                    "Instale o Java 17 ou superior (https://adoptium.net) e abra o MK_note novamente.\n" +
                    "Se o Java já estiver instalado, execute o instalador do MK_note de novo\n" +
                    "ou defina a variável JAVA_HOME.",
                    "MK_note — Java não encontrado", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return 3;
            }

            try
            {
                ProcessStartInfo info = new ProcessStartInfo();
                info.FileName = javaw;
                info.Arguments = "-jar \"" + jar + "\"" + BuildArguments(args);
                info.WorkingDirectory = baseDir;
                info.UseShellExecute = false;
                Process.Start(info);
                return 0;
            }
            catch (Exception ex)
            {
                MessageBox.Show("Não foi possível iniciar o MK_note:\n\n" + ex.Message,
                    "MK_note", MessageBoxButtons.OK, MessageBoxIcon.Error);
                return 4;
            }
        }

        private static string BuildArguments(string[] args)
        {
            if (args == null || args.Length == 0)
            {
                return string.Empty;
            }
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < args.Length; i++)
            {
                builder.Append(' ');
                builder.Append(Quote(args[i]));
            }
            return builder.ToString();
        }

        private static string Quote(string value)
        {
            if (value == null)
            {
                return "\"\"";
            }
            if (value.IndexOf(' ') < 0 && value.IndexOf('\t') < 0 && value.IndexOf('"') < 0)
            {
                return value;
            }
            return "\"" + value.Replace("\"", "\\\"") + "\"";
        }

        private static string ResolveJavaw(string baseDir)
        {
            // 1) caminho gravado pelo instalador
            string config = Path.Combine(baseDir, ConfigName);
            if (File.Exists(config))
            {
                string configured = File.ReadAllText(config).Trim();
                if (configured.Length > 0 && File.Exists(configured))
                {
                    return configured;
                }
            }

            // 2) JAVA_HOME
            string home = Environment.GetEnvironmentVariable("JAVA_HOME");
            if (!string.IsNullOrEmpty(home))
            {
                string candidate = Path.Combine(Path.Combine(home, "bin"), "javaw.exe");
                if (File.Exists(candidate))
                {
                    return candidate;
                }
            }

            // 3) javapath do Oracle/OpenJDK (sobrevive a atualizações do Java)
            string javapath = Path.Combine(
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonProgramFiles),
                    "Oracle\\Java\\javapath"),
                "javaw.exe");
            if (File.Exists(javapath))
            {
                return javapath;
            }

            // 4) PATH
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

            // 5) C:\Program Files\Java\jdk-*\bin\javaw.exe
            foreach (string root in new string[]
                {
                    Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles),
                    Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86)
                })
            {
                if (string.IsNullOrEmpty(root))
                {
                    continue;
                }
                string javaDir = Path.Combine(root, "Java");
                if (!Directory.Exists(javaDir))
                {
                    continue;
                }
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

        /// <summary>Só para testes: permite conferir a resolução do Java sem abrir o app.</summary>
        internal static string DebugResolveJavaw()
        {
            return ResolveJavaw(AppDomain.CurrentDomain.BaseDirectory) ?? "(nenhum)";
        }
    }
}
