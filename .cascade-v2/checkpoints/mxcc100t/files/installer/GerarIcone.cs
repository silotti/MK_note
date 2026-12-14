using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.IO;

/// <summary>
/// Gera um arquivo .ico valido e multi-tamanho para o MK_note.
///
/// Importante: System.Drawing.Icon.Save() a partir de um HICON gera arquivo invalido
/// (tipo=0 no cabecalho), e o Windows mostra icone em branco. Por isso o arquivo ICO
/// e montado aqui manualmente:
///   - 16, 24, 32, 48 e 64 px em DIB 32bpp (formato classico, sempre suportado);
///   - 128 e 256 px em PNG (formato usado pelo Windows Vista+ para icones grandes).
///
/// Uso: GerarIcone.exe caminho\saida.ico
/// </summary>
internal static class GerarIcone
{
    private static readonly int[] Tamanhos = { 16, 24, 32, 48, 64, 128, 256 };

    private static int Main(string[] args)
    {
        if (args.Length < 1)
        {
            Console.WriteLine("Uso: GerarIcone.exe <saida.ico>");
            return 1;
        }

        string saida = args[0];
        List<byte[]> imagens = new List<byte[]>();

        foreach (int tamanho in Tamanhos)
        {
            using (Bitmap bitmap = Desenhar(tamanho))
            {
                imagens.Add(tamanho >= 128 ? ParaPng(bitmap) : ParaDib(bitmap));
            }
        }

        string pasta = Path.GetDirectoryName(Path.GetFullPath(saida));
        if (!string.IsNullOrEmpty(pasta) && !Directory.Exists(pasta))
        {
            Directory.CreateDirectory(pasta);
        }

        using (FileStream arquivo = File.Create(saida))
        using (BinaryWriter escritor = new BinaryWriter(arquivo))
        {
            escritor.Write((ushort)0);              // reservado
            escritor.Write((ushort)1);              // tipo 1 = icone
            escritor.Write((ushort)imagens.Count);  // quantidade de imagens

            int deslocamento = 6 + (16 * imagens.Count);
            for (int i = 0; i < imagens.Count; i++)
            {
                int tamanho = Tamanhos[i];
                escritor.Write((byte)(tamanho >= 256 ? 0 : tamanho)); // largura (0 = 256)
                escritor.Write((byte)(tamanho >= 256 ? 0 : tamanho)); // altura
                escritor.Write((byte)0);            // cores da paleta
                escritor.Write((byte)0);            // reservado
                escritor.Write((ushort)1);          // planos
                escritor.Write((ushort)32);         // bits por pixel
                escritor.Write((uint)imagens[i].Length);
                escritor.Write((uint)deslocamento);
                deslocamento += imagens[i].Length;
            }

            foreach (byte[] imagem in imagens)
            {
                escritor.Write(imagem);
            }
        }

        Console.WriteLine("Icone gerado: " + saida + " (" + imagens.Count + " tamanhos)");
        return 0;
    }

    /// <summary>
    /// Desenha o documento do MK_note no tamanho pedido (base 32x32).
    /// Fundo azul solido com linhas brancas: garante contraste tanto no fundo branco do
    /// Explorer quanto no fundo escuro, e continua legivel em 16x16.
    /// </summary>
    private static Bitmap Desenhar(int tamanho)
    {
        Bitmap bitmap = new Bitmap(tamanho, tamanho, PixelFormat.Format32bppArgb);
        using (Graphics g = Graphics.FromImage(bitmap))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.Transparent);

            float escala = tamanho / 32f;
            float x = 4 * escala;
            float y = 2 * escala;
            float largura = 24 * escala;
            float altura = 28 * escala;

            // corpo do documento
            using (SolidBrush corpo = new SolidBrush(Color.FromArgb(58, 110, 165)))
            {
                g.FillRectangle(corpo, x, y, largura, altura);
            }
            // contorno mais escuro para separar do fundo claro
            using (Pen contorno = new Pen(Color.FromArgb(24, 56, 100), Math.Max(1f, 2 * escala)))
            {
                g.DrawRectangle(contorno, x, y, largura, altura);
            }
            // linhas de texto em branco (grossas para aparecer em 16x16)
            using (Pen linha = new Pen(Color.White, Math.Max(1f, 2 * escala)))
            {
                for (int i = 0; i < 5; i++)
                {
                    float linhaY = (9 + (i * 5)) * escala;
                    g.DrawLine(linha, 8 * escala, linhaY, 24 * escala, linhaY);
                }
            }
        }
        return bitmap;
    }

    private static byte[] ParaPng(Bitmap bitmap)
    {
        using (MemoryStream memoria = new MemoryStream())
        {
            bitmap.Save(memoria, ImageFormat.Png);
            return memoria.ToArray();
        }
    }

    /// <summary>Monta o DIB usado dentro do ICO: BITMAPINFOHEADER + pixels BGRA + mascara AND.</summary>
    private static byte[] ParaDib(Bitmap bitmap)
    {
        int largura = bitmap.Width;
        int altura = bitmap.Height;
        int tamanhoXor = largura * altura * 4;
        int bytesPorLinhaMascara = ((largura + 31) / 32) * 4;
        int tamanhoAnd = bytesPorLinhaMascara * altura;

        byte[] dados = new byte[40 + tamanhoXor + tamanhoAnd];

        EscreverInt(dados, 0, 40);           // biSize
        EscreverInt(dados, 4, largura);      // biWidth
        EscreverInt(dados, 8, altura * 2);   // biHeight (XOR + AND)
        EscreverShort(dados, 12, 1);         // biPlanes
        EscreverShort(dados, 14, 32);        // biBitCount

        int posicao = 40;
        for (int y = altura - 1; y >= 0; y--) // DIB e bottom-up
        {
            for (int x = 0; x < largura; x++)
            {
                Color cor = bitmap.GetPixel(x, y);
                dados[posicao++] = cor.B;
                dados[posicao++] = cor.G;
                dados[posicao++] = cor.R;
                dados[posicao++] = cor.A;

                if (cor.A < 128)
                {
                    int linhaMascara = altura - 1 - y;
                    int indice = 40 + tamanhoXor + (linhaMascara * bytesPorLinhaMascara) + (x / 8);
                    dados[indice] |= (byte)(0x80 >> (x % 8));
                }
            }
        }

        return dados;
    }

    private static void EscreverInt(byte[] destino, int posicao, int valor)
    {
        destino[posicao] = (byte)(valor & 0xFF);
        destino[posicao + 1] = (byte)((valor >> 8) & 0xFF);
        destino[posicao + 2] = (byte)((valor >> 16) & 0xFF);
        destino[posicao + 3] = (byte)((valor >> 24) & 0xFF);
    }

    private static void EscreverShort(byte[] destino, int posicao, int valor)
    {
        destino[posicao] = (byte)(valor & 0xFF);
        destino[posicao + 1] = (byte)((valor >> 8) & 0xFF);
    }
}
