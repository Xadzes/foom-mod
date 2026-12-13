param([string]$Source='after')
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Drawing
$dir=Join-Path $PWD 'blockbench/individuality/gallery'
[void](New-Item $dir -ItemType Directory -Force)
$hostsList='Эфир','Огонь','Вода','Земля','Лёд','Молния','Тьма'
$colors='Лесной','Сумерки','Лазурь','Песок','Затмение','Аметист','Обсидиан','Бирюза'
$traits='Усики','Шипы','Маска','Гребень','Рога'
$ids='W01','W02','G01','G02','L01','D01','N01','N02','N03','N04','N05','N06','N07','B00','ARC','Крылья'
$poses='Седло, стойки, груз','После снятия','Малый','Крупный','Шаг','Бег','Прыжок','Сон','Моргание','Вода','Меню'
function Draw-Gallery([string]$name,[string]$title,$items,[int]$cols,[int]$w){
$h=[int]($w*.55)
$bmp=[Drawing.Bitmap]::new(32+$cols*($w+8),[int](94+[Math]::Ceiling($items.Count/$cols)*($h+46)))
$gr=[Drawing.Graphics]::FromImage($bmp)
$gr.Clear([Drawing.Color]::FromArgb(24,29,39))
$gr.InterpolationMode='HighQualityBicubic'
$gr.TextRenderingHint='AntiAliasGridFit'
$font=[Drawing.Font]::new('Segoe UI',13,[Drawing.FontStyle]::Bold)
$big=[Drawing.Font]::new('Segoe UI',21,[Drawing.FontStyle]::Bold)
$gr.DrawString("FOOM    /    $title",$big,[Drawing.Brushes]::White,16,19)
for($i=0;$i -lt $items.Count;$i++){
$n=$items[$i]
$which=$Source
$label=$hostsList[$n%7]
if($name -eq 'comparison'){
$which=if($i%2 -eq 0){'before'}else{$Source}
$label=@('Усики','Шипы','Маска','Гребень','Рога','Лесной','Крылья','Сканер','Экипировка')[[int][math]::Floor($i/2)] + $(if($i%2 -eq 0){'  /  0.9.450'}else{'  /  0.9.451'})
}elseif($n -ge 121){$label=$poses[$n-121]}
elseif($n -ge 114){$label=$hostsList[$n-114]}
elseif($n -ge 98){$label=$ids[$n-98]}
elseif($n -ge 42){$label=$hostsList[[math]::Floor(($n-42)/8)] + '  /  ' + $colors[($n-42)%8]}
elseif($n -ge 7){$label=$traits[[math]::Floor($n/7)-1]+'  /  '+$label}
$file="build/dev-runs/individual-$which/screenshots/ind-$n.png"
if(!(Test-Path $file)){$gr.Dispose();$bmp.Dispose();return}
$im=[Drawing.Image]::FromFile((Resolve-Path $file))
$x=[int](16+($i%$cols)*($w+8))
$y=[int](78+[math]::Floor($i/$cols)*($h+46))
$rect=[Drawing.Rectangle]::new($x,$y,$w,$h)
if($n -ge 121 -or $n -eq 113){$gr.DrawImage($im,$rect,0,0,1280,720,[Drawing.GraphicsUnit]::Pixel)}
else{$gr.DrawImage($im,$rect,215,58,850,468,[Drawing.GraphicsUnit]::Pixel)}
$gr.DrawString($label,$font,[Drawing.Brushes]::PaleTurquoise,$x,($y+$h+6))
$im.Dispose()
}
$bmp.Save("$dir/$name.jpg",[Drawing.Imaging.ImageFormat]::Jpeg)
$font.Dispose();$big.Dispose();$gr.Dispose();$bmp.Dispose()
}
Draw-Gallery base 'Семь стихий' (0..6) 2 630
Draw-Gallery traits 'Индивидуальные признаки' (7..41) 7 384
Draw-Gallery palettes 'Палитры' (42..97) 8 338
Draw-Gallery organs 'Мутации V5 и крылья' (98..113) 4 540
Draw-Gallery combinations 'Совместная посадка' (114..120) 2 630
Draw-Gallery motion 'Экипировка и движение' (121..131) 3 552
Draw-Gallery comparison 'До и после' @(7,7,15,15,23,23,31,31,39,39,42,42,113,113,114,114,121,121) 2 530
