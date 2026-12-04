if (-not (Test-Path out)) {
    Write-Host "尚未编译，请先运行 .\build.ps1" -ForegroundColor Yellow
    exit 1
}

chcp 65001 > $null
$OutputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$a = $args
if ($a.Count -eq 0) { $a = @("sim") }

java "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" -cp out io.github.deepyc.onboard.Main @a
