# Solo consultas autorizadas sobre un resumen local. La escritura usa un relevo humano.
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('\A[a-z0-9][a-z0-9-]{0,80}\z')]
    [string]$Name,

    [Parameter(Mandatory)]
    [ValidateSet('L', 'M', 'H')]
    [string]$Risk,

    [Parameter(Mandatory)]
    [ValidatePattern('\A[a-fA-F0-9]{64}\z')]
    [string]$ApprovedSha256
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
$bytes = [IO.File]::ReadAllBytes($promptPath)
$digest = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($bytes))
if ($bytes.Length -gt 32768 -or $digest -ne $ApprovedSha256) {
    throw 'La huella aprobada no coincide con los bytes de la consulta.'
}
$text = [Text.UTF8Encoding]::new($false, $true).GetString($bytes)
$profiles = @{
    'L' = @{ Model = 'claude-haiku-5-5'; Effort = 'medium' }
    'M' = @{ Model = 'claude-sonnet-5-6'; Effort = 'high' }
    'H' = @{ Model = 'claude-opus-5-6'; Effort = 'high' }
}
$profile = $profiles[$Risk]
$env:CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC = '1'
$claude = (Get-Command claude -CommandType Application).Source
$log = [IO.File]::Open($logPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
$writer = [IO.StreamWriter]::new($log, [Text.UTF8Encoding]::new($false))
Push-Location -LiteralPath ([IO.Path]::GetTempPath())
try {
    $text | & $claude -p --restricted --tools '' --strict-mcp-config --disable-slash-commands --no-session-persistence --model $profile.Model --effort $profile.Effort --output-format json |
        ForEach-Object { $writer.WriteLine($_) }
    $result = $LASTEXITCODE
} finally {
    Pop-Location
    $writer.Dispose()
}
exit $result
