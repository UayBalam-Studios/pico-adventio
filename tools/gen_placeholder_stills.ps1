<#
.SYNOPSIS
Writes labeled placeholder stills (PH_<name>.jpg) for clips that have neither a video nor a thumbnail.

.DESCRIPTION
Adventio shows a clip's thumbnail as a still when the clip has no video (D-06), so a labeled PH_ still gives
every beat its own picture until the final clips arrive. ffmpeg isn't installed (the human's decision), so
this uses .NET System.Drawing, which ships with Windows; nothing is installed.

For every story in content/stories/ and every companion in content/companions.json it lists the expected
clip ids (FR-16: a story's intro, s1-s3, the 9 options and the epilogue; a companion's presentation, plus
rescue for GUARD and GAMBLE). For each id with no <name>.mp4/.mov, no PH_<name>.mp4 and no thumbnail, it
writes PH_<name>.jpg: 640x360, JPEG quality 85, the genre accent at 60% brightness (companions #7A6FB0 at
60%), a "PH" tag, the clip id, and "{BEAT} - loop|once - {target}s" with middle dots (beats and lengths from PRD section 6.5).
A final <name>.jpg or a real clip later wins over the still (FR-16). -Force rewrites existing PH_ stills.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File tools\gen_placeholder_stills.ps1
#>
param(
    [string]$Assets = "app/src/main/assets",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$CompanionAccent = "#7A6FB0"
$Dot = [char]0x00B7  # middle dot; kept out of the source so Windows PowerShell 5.1 reads this file as ASCII
$Width = 640
$Height = 360

function Read-Json([string]$Path) {
    Get-Content -Raw -Encoding UTF8 -Path $Path | ConvertFrom-Json
}

function Get-Dimmed([string]$Hex) {
    $r = [Convert]::ToInt32($Hex.Substring(1, 2), 16)
    $g = [Convert]::ToInt32($Hex.Substring(3, 2), 16)
    $b = [Convert]::ToInt32($Hex.Substring(5, 2), 16)
    [System.Drawing.Color]::FromArgb([int]($r * 0.6), [int]($g * 0.6), [int]($b * 0.6))
}

function Test-HasMedia([string]$Folder, [string]$Name) {
    foreach ($file in @("$Name.mp4", "$Name.mov", "PH_$Name.mp4", "$Name.jpg")) {
        if (Test-Path (Join-Path $Folder $file)) { return $true }
    }
    return $false
}

function Write-Still([string]$Folder, [string]$Name, [string]$ClipId, [string]$Label, [System.Drawing.Color]$Background) {
    $target = Join-Path $Folder "PH_$Name.jpg"
    if ((Test-HasMedia $Folder $Name) -or ((Test-Path $target) -and -not $Force)) { return $false }
    New-Item -ItemType Directory -Force -Path $Folder | Out-Null

    $bitmap = New-Object System.Drawing.Bitmap $Width, $Height
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $graphics.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $graphics.Clear($Background)

    $white = [System.Drawing.Brushes]::White
    $center = New-Object System.Drawing.StringFormat
    $center.Alignment = [System.Drawing.StringAlignment]::Center
    $center.LineAlignment = [System.Drawing.StringAlignment]::Center
    $tagFont = New-Object System.Drawing.Font("Segoe UI", 16, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    # The id shrinks until it fits between 32 px margins (long story ids would be cut otherwise).
    $idSize = 44
    $idFont = $null
    do {
        if ($idFont) { $idFont.Dispose() }
        $idFont = New-Object System.Drawing.Font("Segoe UI", $idSize, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
        $fits = $graphics.MeasureString($ClipId, $idFont).Width -le ($Width - 64)
        $idSize -= 2
    } while (-not $fits -and $idSize -ge 20)
    $labelFont = New-Object System.Drawing.Font("Segoe UI", 32, [System.Drawing.FontStyle]::Regular, [System.Drawing.GraphicsUnit]::Pixel)

    $tagBrush = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(110, 0, 0, 0))
    $graphics.FillRectangle($tagBrush, 16, 16, 44, 28)
    $graphics.DrawString("PH", $tagFont, $white, (New-Object System.Drawing.RectangleF 16, 16, 44, 28), $center)
    $graphics.DrawString($ClipId, $idFont, $white, (New-Object System.Drawing.RectangleF 0, 110, $Width, 70), $center)
    $graphics.DrawString($Label, $labelFont, $white, (New-Object System.Drawing.RectangleF 0, 190, $Width, 50), $center)

    $codec = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object { $_.MimeType -eq "image/jpeg" }
    $parameters = New-Object System.Drawing.Imaging.EncoderParameters 1
    $parameters.Param[0] = New-Object System.Drawing.Imaging.EncoderParameter ([System.Drawing.Imaging.Encoder]::Quality), ([long]85)
    $bitmap.Save((Resolve-Path -LiteralPath $Folder).Path + "\PH_$Name.jpg", $codec, $parameters)

    foreach ($disposable in @($tagBrush, $tagFont, $idFont, $labelFont, $center, $graphics, $bitmap)) { $disposable.Dispose() }
    Write-Host "wrote $target  ($Label)"
    return $true
}

$content = Join-Path $Assets "content"
$video = Join-Path $Assets "video"
$genres = @{}
foreach ($genre in (Read-Json (Join-Path $content "genres.json")).genres) { $genres[$genre.id] = $genre.accent }

$written = 0
foreach ($storyFile in Get-ChildItem (Join-Path $content "stories") -Filter *.json) {
    $story = Read-Json $storyFile.FullName
    $folder = Join-Path $video $story.id
    $accent = $genres[$story.genre]
    if (-not $accent) { $accent = $CompanionAccent }
    $background = Get-Dimmed $accent
    $clips = New-Object System.Collections.ArrayList
    [void]$clips.Add(@("intro", "SETTING $Dot loop $Dot 8s"))
    foreach ($scene in $story.scenes) { [void]$clips.Add(@($scene.id, "SCENARIO $Dot loop $Dot 6s")) }
    foreach ($scene in $story.scenes) {
        foreach ($option in $scene.options) {
            if ($option.losing) { [void]$clips.Add(@($option.id, "DANGER $Dot once $Dot 4s")) } else { [void]$clips.Add(@($option.id, "SAFE $Dot loop $Dot 6s")) }
        }
    }
    [void]$clips.Add(@("epilogue", "EPILOGUE $Dot loop $Dot 8s"))
    foreach ($clip in $clips) {
        if (Write-Still $folder $clip[0] "$($story.id)/$($clip[0])" $clip[1] $background) { $written++ }
    }
}

$companionBackground = Get-Dimmed $CompanionAccent
foreach ($companion in (Read-Json (Join-Path $content "companions.json")).companions) {
    $folder = Join-Path (Join-Path $video "companions") $companion.id
    if (Write-Still $folder "presentation" "companions/$($companion.id)/presentation" "PRESENTATION $Dot loop $Dot 6s" $companionBackground) { $written++ }
    if ($companion.ability.kind -eq "GUARD" -or $companion.ability.kind -eq "GAMBLE") {
        if (Write-Still $folder "rescue" "companions/$($companion.id)/rescue" "RESCUE $Dot once $Dot 4s" $companionBackground) { $written++ }
    }
}
Write-Output "placeholder stills written: $written"
