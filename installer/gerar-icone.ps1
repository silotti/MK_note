# Gera o icone do MK_note (.ico) usando System.Drawing, sem dependencias externas.
param(
    [Parameter(Position = 0)]
    [string]$OutPath = "mk_note.ico"
)

Add-Type -AssemblyName System.Drawing

$size = 32
$bmp = New-Object System.Drawing.Bitmap($size, $size)
$graphics = [System.Drawing.Graphics]::FromImage($bmp)
$graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$graphics.Clear([System.Drawing.Color]::Transparent)

$page = New-Object System.Drawing.Rectangle(5, 2, 22, 28)
$graphics.FillRectangle([System.Drawing.Brushes]::White, $page)

$border = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(58, 110, 165), 2)
$graphics.DrawRectangle($border, $page)

$line = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(58, 110, 165), 1)
for ($i = 0; $i -lt 6; $i++) {
    $y = 8 + ($i * 4)
    $graphics.DrawLine($line, 9, $y, 23, $y)
}

$graphics.Dispose()

$icon = [System.Drawing.Icon]::FromHandle($bmp.GetHicon())
$stream = [System.IO.File]::Create($OutPath)
$icon.Save($stream)
$stream.Close()
$icon.Dispose()
$bmp.Dispose()

Write-Host "Icone gerado: $OutPath"
