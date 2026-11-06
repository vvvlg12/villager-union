# Draws the placeholder pictograms of the shop signs (0.4.1) over the words of the three sign textures.
# Each texture holds the CLOSED face in the upper panel (x 1..14, y 1..8) and the other face in the lower panel
# (x 1..14, y 11..18). Run from the repository root: powershell -File tools/DrawSignIcons.ps1
Add-Type -AssemblyName System.Drawing

$dir = Join-Path (Get-Location) "src\main\resources\assets\fairtrade\textures\block"
$back = [Drawing.Color]::FromArgb(255, 22, 22, 27)

function C($r, $g, $b) { [Drawing.Color]::FromArgb(255, $r, $g, $b) }

$emerald = @(
	"..oooo..",
	".oLLLMo.",
	"oLLMMMDo",
	"oLMMMDDo",
	"oMMMMDDo",
	".oMMDDo.",
	"..oDDo..",
	"...oo..."
)
$greenKey = @{ o = (C 10 70 35); L = (C 150 255 170); M = (C 45 205 95); D = (C 20 130 60) }
$greyKey = @{ o = (C 40 48 44); L = (C 120 135 125); M = (C 80 95 85); D = (C 55 66 60) }
$cross = @(
	"#......#",
	".#....#.",
	"..#..#..",
	"...##...",
	"...##...",
	"..#..#..",
	".#....#.",
	"#......#"
)
$arrow = @(
	"..#..",
	"...#.",
	"#####",
	"...#.",
	"..#.."
)
$moon = @(
	"..LL.",
	".LM..",
	"LM...",
	"LM...",
	"LM...",
	"LM...",
	".LM..",
	"..LL."
)
$zed = @(
	"###",
	".#.",
	"###"
)

function Clear-Panel($bmp, $top) {
	foreach ($y in 0..7) { foreach ($x in 0..13) { $bmp.SetPixel(1 + $x, $top + $y, $back) } }
}

function Stamp($bmp, $top, $left, $rows, $key, $single) {
	for ($y = 0; $y -lt $rows.Count; $y++) {
		for ($x = 0; $x -lt $rows[$y].Length; $x++) {
			$ch = [string]$rows[$y][$x]
			if ($ch -eq ".") { continue }
			$color = if ($key -ne $null) { $key[$ch] } else { $single }
			$bmp.SetPixel(1 + $left + $x, $top + $y, $color)
		}
	}
}

function Closed-Face($bmp) {
	Clear-Panel $bmp 1
	Stamp $bmp 1 3 $emerald $greyKey $null
	Stamp $bmp 1 3 $cross $null (C 225 60 50)
}

function Edit($name, $draw) {
	$path = Join-Path $dir $name
	$src = [Drawing.Bitmap]::FromFile($path)
	$bmp = New-Object Drawing.Bitmap $src.Width, $src.Height, ([Drawing.Imaging.PixelFormat]::Format32bppArgb)
	for ($y = 0; $y -lt $src.Height; $y++) { for ($x = 0; $x -lt $src.Width; $x++) { $bmp.SetPixel($x, $y, $src.GetPixel($x, $y)) } }
	$src.Dispose()
	Closed-Face $bmp
	Clear-Panel $bmp 11
	& $draw $bmp
	$bmp.Save($path, [Drawing.Imaging.ImageFormat]::Png)
	$bmp.Dispose()
}

Edit "shop_sign.png" { param($bmp) Stamp $bmp 11 3 $emerald $greenKey $null }
Edit "shop_sign_market.png" {
	param($bmp)
	Stamp $bmp 11 0 $emerald $greenKey $null
	Stamp $bmp 12 9 $arrow $null (C 255 230 120)
}
Edit "shop_sign_day_off.png" {
	param($bmp)
	Stamp $bmp 11 0 $moon @{ L = (C 170 210 255); M = (C 90 140 235) } $null
	Stamp $bmp 16 5 $zed $null (C 150 190 255)
	Stamp $bmp 14 8 $zed $null (C 150 190 255)
	Stamp $bmp 12 11 $zed $null (C 150 190 255)
}

# 0.4.1: a lunch break, a loaf of bread with steam over it (made from the day off texture's frame).
$bread = @(
	"..oooo..",
	".oLLLLo.",
	"oLMLMLMo",
	"oMMMMMMo",
	".oDDDDo."
)
$steam = @(
	".#..#.",
	"#..#..",
	".#..#."
)
$lunchPath = Join-Path $dir "shop_sign_lunch.png"
if (-not (Test-Path $lunchPath)) {
	Copy-Item (Join-Path $dir "shop_sign_day_off.png") $lunchPath
}

Edit "shop_sign_lunch.png" {
	param($bmp)
	Stamp $bmp 11 4 $steam $null (C 200 200 210)
	Stamp $bmp 14 3 $bread @{ o = (C 90 55 20); L = (C 235 190 105); M = (C 205 145 65); D = (C 150 95 35) } $null
}
