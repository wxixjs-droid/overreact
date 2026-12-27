"""Original 64x64 skin used by the offline studio contact sheet."""
from PIL import Image, ImageDraw
from pathlib import Path

image = Image.new("RGBA", (64,64))
draw = ImageDraw.Draw(image)
ink = '#24202f'
hair = '#352538'
red = '#dc4138'
cream = '#ffedca'
skin = '#e9a973'
shade = '#a53636'
blue = '#3a425d'
shoe = '#262436'

def rect(x,y,w,h,color):
    draw.rectangle((x,y,x+w-1,y+h-1),color)

rect(0,0,32,16,skin)
rect(0,0,32,11,hair)
rect(24,8,8,8,hair)
rect(0,11,8,3,hair)
rect(16,11,8,3,hair)
rect(8,10,2,2,hair)
rect(14,10,2,2,hair)
rect(10,10,1,1,hair)
rect(12,10,1,2,hair)
rect(9,12,2,1,cream)
rect(13,12,2,1,cream)
rect(10,12,1,2,ink)
rect(13,12,1,2,ink)
rect(11,14,2,1,'#bc6150')
rect(8,13,1,1,'#f77c72')
rect(15,13,1,1,'#f77c72')
rect(40,0,8,8,hair)
rect(32,8,32,2,hair)
rect(40,10,2,1,hair)
rect(44,10,3,1,hair)
rect(34,9,3,5,hair)
rect(52,9,3,5,hair)
rect(32,9,8,2,red)
rect(48,9,8,2,red)
rect(56,9,8,2,red)
rect(43,8,2,3,red)
for x,y in [(0,16),(16,48)]:
    rect(x,y,16,16,blue)
    rect(x,y+11,16,4,shoe)
    rect(x,y+13,16,1,red)
    rect(x,y+15,16,1,cream)
rect(16,16,24,16,red)
rect(16,20,24,2,shade)
rect(16,30,24,2,shade)
rect(21,21,6,1,ink)
rect(23,22,2,1,ink)
rect(22,22,1,4,cream)
rect(25,22,1,4,cream)
rect(21,27,6,2,shade)
rect(23,26,2,1,shade)
rect(32,22,8,6,shade)
rect(33,23,6,4,red)
for x,y in [(40,16),(32,48)]:
    rect(x,y,16,16,red)
    rect(x,y+7,16,1,shade)
    rect(x,y+8,16,1,cream)
    rect(x,y+9,16,3,red)
    rect(x,y+12,16,1,shade)
    rect(x,y+13,16,3,skin)
image.save(Path(__file__).resolve().parents[1]/'art/preview_skin.png')

