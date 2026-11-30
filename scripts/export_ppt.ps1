# 用本机 PowerPoint 导出 PPT：PDF + 逐页 PNG（slide01.png ...）
param(
  [Parameter(Mandatory = $true)][string]$Pptx,
  [Parameter(Mandatory = $true)][string]$PngDir,
  [string]$Pdf
)

$ErrorActionPreference = 'Stop'
$Pptx = (Resolve-Path $Pptx).Path
# PowerPoint 的 Export 只接受绝对路径
$PngDir = (New-Item -ItemType Directory -Force $PngDir).FullName
if ($Pdf) { $Pdf = [System.IO.Path]::GetFullPath($Pdf) }
Get-ChildItem $PngDir -Filter *.png -ErrorAction SilentlyContinue | Remove-Item -Force

$ppt = New-Object -ComObject PowerPoint.Application
$pres = $null
try {
  $pres = $ppt.Presentations.Open($Pptx, $true, $false, $false)
  if ($Pdf) {
    $pres.SaveAs($Pdf, 32)   # 32 = ppSaveAsPDF
    Write-Host "PDF 已导出：$Pdf"
  }
  $pres.Export($PngDir, 'PNG', 1280, 720)
  Get-ChildItem $PngDir -Filter *.PNG -ErrorAction SilentlyContinue |
    Sort-Object { [int]($_.BaseName -replace '\D', '') } |
    ForEach-Object -Begin { $i = 1 } -Process {
      $target = Join-Path $PngDir ('slide{0:D2}.png' -f $i)
      Move-Item $_.FullName $target -Force
      $i++
    }
  Write-Host ("PNG 已导出：{0} 页 -> {1}" -f (Get-ChildItem $PngDir -Filter *.png).Count, $PngDir)
}
finally {
  if ($pres) { $pres.Close() }
  $ppt.Quit()
  [System.Runtime.InteropServices.Marshal]::ReleaseComObject($ppt) | Out-Null
}
