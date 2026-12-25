from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np, math
W,H=1080,2400; D=3.0
def dp(x): return int(round(x*D))
def playfair(sz, weight='Black'):
    return ImageFont.truetype(f'/root/timefan-tools/fonts/PlayfairDisplay-{weight}.ttf', sz)
def sans(sz, weight='Regular'):
    f=ImageFont.truetype('/system/fonts/RobotoFlex-Regular.ttf', sz)
    try: f.set_variation_by_name(weight)
    except Exception: pass
    return f
def cjk(sz, weight='Regular'):
    f=ImageFont.truetype('/system/fonts/NotoSansCJK-Regular.ttc', sz)
    try: f.set_variation_by_name(weight)
    except Exception: pass
    return f

# paper background
yy,xx=np.mgrid[0:H,0:W]
t=np.clip((xx*0.5+yy*0.5)/(max(W,H)-1),0,1)
c1=np.array([247,245,238]); c2=np.array([233,230,221])
img=Image.fromarray((c1[None,None,:]*(1-t[...,None])+c2[None,None,:]*t[...,None]).astype(np.uint8),'RGB').convert('RGBA')
# soft light
glow=Image.new('RGBA',(W,H),(0,0,0,0)); gd=ImageDraw.Draw(glow)
gd.ellipse((dp(200),-dp(150),dp(520),dp(160)),fill=(255,255,255,60))
gd.ellipse((-dp(240),dp(520),dp(300),dp(900)),fill=(190,185,170,26))
glow=glow.filter(ImageFilter.GaussianBlur(dp(60))); img=Image.alpha_composite(img,glow)
# giant watermark T
d=ImageDraw.Draw(img,'RGBA')

# grain
rng=np.random.default_rng(9)
alpha=rng.integers(2,9,(H,W)).astype(np.uint8)
noise=np.zeros((H,W,4),dtype=np.uint8); noise[:,:,3]=alpha
img=Image.alpha_composite(img,Image.fromarray(noise,'RGBA'))
d=ImageDraw.Draw(img,'RGBA')

# header
left=dp(28); right=W-dp(28); top=dp(30)+dp(6); hh=dp(48)
word=playfair(dp(25),'SemiBold')
d.text((left,top+dp(20)),'TimeFan',font=word,fill=(20,20,18,255))
# settings glass button
sc=dp(44); sx=right-sc; sy=top+dp(2)
# backdrop crop for glass (approx sample)
crop=img.crop((sx,sy,sx+sc,sy+sc)).filter(ImageFilter.GaussianBlur(dp(4)))
mask=Image.new('L',(sc,sc),0); ImageDraw.Draw(mask).ellipse((0,0,sc,sc),fill=255)
glass=Image.new('RGBA',(sc,sc),(255,255,255,62)); img.paste(Image.alpha_composite(crop,glass),(sx,sy),mask)
d=ImageDraw.Draw(img,'RGBA')
cx,cy=sx+sc/2,sy+sc/2
for i,yy0 in enumerate([-dp(5),0,dp(5)]):
    d.line((cx-dp(6.5),cy+yy0,cx+dp(6.5),cy+yy0),fill=(20,20,18,255),width=dp(1.5))
    kx=cx+[-dp(2),dp(2.8),-dp(3)][i]
    d.ellipse((kx-dp(2.3),cy+yy0-dp(2.3),kx+dp(2.3),cy+yy0+dp(2.3)),fill=(239,237,229,255),outline=(20,20,18,255),width=dp(1.2))

# segmented glass bar
sy=top+dp(48+24); sh=dp(46)
crop=img.crop((left,sy,right,sy+sh)).filter(ImageFilter.GaussianBlur(dp(5)))
mask=Image.new('L',(right-left,sh),0); ImageDraw.Draw(mask).rounded_rectangle((0,0,right-left-1,sh-1),radius=sh//2,fill=255)
tint=Image.new('RGBA',(right-left,sh),(255,255,255,58))
img.paste(Image.alpha_composite(crop,tint),(left,sy),mask)
d=ImageDraw.Draw(img,'RGBA')
segw=(right-left)/3
for i,label in enumerate(['专注','短休息','长休息']):
    f=cjk(dp(12.5),'Medium' if i==0 else 'Regular')
    tw=d.textlength(label,font=f); x=left+segw*(i+0.5)
    d.text((x-tw/2,sy+dp(15)),label,font=f,fill=(20,20,18,255) if i==0 else (118,114,104,255))

# layout ring
ring=dp(304); rx=(W-ring)/2
header_bottom=top+dp(48); seg_bottom=sy+sh
avail_top=seg_bottom; avail_bottom=H-dp(36)
# fixed: ring + primary 58 + 10 gap; remaining split
primary_h=dp(58); gap_bottom=dp(10)
remaining=(avail_bottom-primary_h-gap_bottom)-avail_top-ring
ring_y=int(avail_top+remaining/2)
cx=rx+ring//2; cy=int(ring_y+ring/2)
rr=ring/2-dp(3.6)/2-dp(304*0.055)
stroke=dp(3.6)
# glass primary backdrop later; ring track
d.ellipse((cx-rr,cy-rr,cx+rr,cy+rr),outline=(222,218,208,255),width=int(stroke))
progress=0.34; start=-90; end=start+360*progress
gl=Image.new('RGBA',(W,H),(0,0,0,0)); gd=ImageDraw.Draw(gl)
gd.arc((cx-rr,cy-rr,cx+rr,cy+rr),start,end,fill=(20,20,18,22),width=int(stroke*2.4))
gl=gl.filter(ImageFilter.GaussianBlur(dp(6))); img=Image.alpha_composite(img,gl); d=ImageDraw.Draw(img,'RGBA')
arc=Image.new('L',(W,H),0); ImageDraw.Draw(arc).arc((cx-rr,cy-rr,cx+rr,cy+rr),start,end,fill=255,width=int(stroke))
grad=Image.new('RGBA',(W,H),(0,0,0,0)); gdr=ImageDraw.Draw(grad)
for i in range(160):
    a=start+(end-start)*i/159; v=int(75-75*i/159)
    gdr.arc((cx-rr,cy-rr,cx+rr,cy+rr),a-0.7,a+0.7,fill=(v,v,v,255),width=int(stroke))
img.paste(grad,(0,0),arc); d=ImageDraw.Draw(img,'RGBA')
ang=math.radians(end); kx=cx+rr*math.cos(ang); ky=cy+rr*math.sin(ang); kr=dp(5.5)
d.ellipse((kx-kr,ky-kr,kx+kr,ky+kr),fill=(239,237,229,255),outline=(20,20,18,255),width=dp(1.2))
# time, monospaced cells
f=playfair(dp(71),'SemiBold'); text='25:00'
cell=f.getlength('0'); colon=cell*0.54; total=4*cell+colon
x=cx-total/2
asc,desc=f.getmetrics(); baseline=cy+(asc-desc)/2-dp(3)
for ch in text:
    w=colon if ch==':' else cell
    gw=f.getlength(ch); d.text((x+(w-gw)/2,baseline),ch,font=f,fill=(20,20,18,255),anchor='ls')
    x+=w

# primary glass pill
py=H-dp(36)-primary_h-dp(2); pw=dp(232); px=(W-pw)//2
crop=img.crop((px,py,px+pw,py+primary_h)).filter(ImageFilter.GaussianBlur(dp(7)))
mask=Image.new('L',(pw,primary_h),0); ImageDraw.Draw(mask).rounded_rectangle((0,0,pw-1,primary_h-1),radius=primary_h//2,fill=255)
tint=Image.new('RGBA',(pw,primary_h),(255,255,255,58))
img.paste(Image.alpha_composite(crop,tint),(px,py),mask)
d=ImageDraw.Draw(img,'RGBA')
f=cjk(dp(15),'Medium'); label='开始'; tw=d.textlength(label,font=f)
d.text(((W-tw)/2,py+primary_h/2-dp(10)),label,font=f,fill=(20,20,18,255))
# status bar
d.text((dp(18),dp(8)),'12:30',font=sans(dp(11),'SemiBold'),fill=(20,20,18,255))
for i in range(4): d.rounded_rectangle((W-dp(45)+i*dp(5),dp(13)-i*dp(2),W-dp(42)+i*dp(5),dp(17)),radius=1,fill=(20,20,18,230))
d.rounded_rectangle((W-dp(18),dp(11),W-dp(10),dp(18)),radius=2,outline=(20,20,18,230),width=1); d.rectangle((W-dp(9),dp(13),W-dp(7),dp(16)),fill=(20,20,18,230))
img.convert('RGB').save('docs/preview-main.png',quality=95)
print('saved')
