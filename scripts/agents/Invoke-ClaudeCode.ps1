# Solo consultas autorizadas sobre un resumen local. La escritura usa un relevo humano.
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('\A[a-z0-9][a-z0-9-]{0,80}\z')]
    [string]$Name,

    [ValidateSet('opus', 'sonnet')]
    [string]$Model = 'opus'
)

$ErrorActionPreference = 'Stop'
$repository = Get-Item -LiteralPath (Join-Path $PSScriptRoot '../..')
$buildDir = Join-Path $repository.FullName '.gradle'
$consultations = Join-Path $buildDir 'agent-consultations'
$promptPath = Join-Path $consultations "$Name.txt"
$logPath = Join-Path $consultations "$Name.json"

foreach ($directory in @($repository.FullName, $buildDir, $consultations)) {
    $item = Get-Item -LiteralPath $directory -Force
    if (-not $item.PSIsContainer -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        throw 'El directorio de consulta debe ser local y no atravesar enlaces.'
    }
}
$prompt = Get-Item -LiteralPath $promptPath -Force
if ($prompt.PSIsContainer -or ($prompt.Attributes -band [IO.FileAttributes]::ReparsePoint) -or $prompt.Length -gt 32768) {
    throw 'El resumen de consulta debe ser un archivo regular de hasta 32 KiB.'
}
$text = Get-Content -LiteralPath $promptPath -Raw -Encoding utf8
$claude = (Get-Command claude -CommandType Application).Source
$log = [IO.File]::Open($logPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
$writer = [IO.StreamWriter]::new($log, [Text.UTF8Encoding]::new($false))
Push-Location -LiteralPath ([IO.Path]::GetTempPath())
try {
    $text | & $claude -p --restricted --tools '' --strict-mcp-config --disable-slash-commands --no-session-persistence --model $Model --effort high --output-format json |
        ForEach-Object { $writer.WriteLine($_) }
    $result = $LASTEXITCODE
} finally {
    Pop-Location
    $writer.Dispose()
}
exit $result
