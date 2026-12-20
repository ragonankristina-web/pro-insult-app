// Original vector stickers for the Brainy keyboard. Run with Node and sharp from the project root.
const fs=require("fs"),path=require("path"),sharp=require("sharp")
const out='app/src/main/assets/stickers', preview=process.argv[2]
fs.mkdirSync(out,{recursive:true})
const ink='#321c4b',dark='#251534',milk='#fffafa',rose='#ff5587',aqua='#60f5dc',gold='#ffcf48'
const palettes={
 sky:['#cef8ff','#8bd7ff','#7598ed'], berry:['#ffcecf','#ff868e','#ed547b'],
 mint:['#d4fff0','#76ebd1','#37bcbe'], peach:['#ffe6c5','#ffbd97','#fe897b'],
 pink:['#ffe0f4','#ffabd5','#ef78bc'], lilac:['#f0e2ff','#cebaff','#9c82ed'],
 blue:['#dfe8ff','#adaff8','#8272d5'],sun:['#fff0c1','#ffcb79','#f9996a']
}
const el=(x,y,r,s=r,f=ink,w=0,c=ink)=>`<ellipse cx="${x}" cy="${y}" rx="${r}" ry="${s}" fill="${f}" stroke="${c}" stroke-width="${w}"/>`
const p=(d,f='none',w=6,c=ink)=>`<path d="${d}" fill="${f}" stroke="${c}" stroke-width="${w}"/>`
const g=(x,y,s,txt,r=0,sy=s)=>`<g transform="translate(${x} ${y}) rotate(${r}) scale(${s} ${sy})">${txt}</g>`
const rect=(x,y,w,h,r,f,z=5)=>`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${f}" stroke="${ink}" stroke-width="${z}"/>`
const shine=(x,y,s=1,c=milk)=>g(x,y,s,p("M0 -16 Q2 -2 14 0 Q2 2 0 16 Q-2 2 -14 0 Q-2 -2 0 -16",c,0))
const star=(x,y,s=1,c=gold,r=0)=>g(x,y,s,p("M0 -25 Q3 -26 9 -10 L24 -8 Q28 -7 14 6 L16 20 Q16 25 0 16 Q-17 26 -16 19 L-14 6 Q-28 -7 -23 -8 L-9 -10 Q-3 -26 0 -25Z",c,4)+p("M-12 -4 L-5 -5 L-2 -12", 'none',3,milk),r)
const heart=(x,y,s=1,r=0,c=rose)=>g(x,y,s,p("M0 19 C-47 -7 -15 -31 0 -15 C15 -31 47 -7 0 19Z",c,4)+el(-11,-9,4,3,milk),r)
const eyes=(l,r=l,y=126,x=41)=>g(128-x,y,1,l)+g(128+x,y,-1,r,0,1)
const grin=p('M102 154 Q128 160 154 154 C150 197 106 197 102 154Z',dark,5)+p('M110 172 Q126 161 146 171 Q129 194 110 172',rose,0)
const smile=p('M111 160 Q128 179 145 160')
const tiny=p('M118 157 Q128 165 138 157', 'none',5)
const closed=p('M-25 2 Q-6 -23 20 2','none',9)
const lash=p('M-25 -14 L13 1 L-23 13','none',10)
const gleam=(dx=0,dy=0)=>el(0,0,34,37,milk,5)+el(dx,dy,27,31,dark)+el(dx+2,dy+17,18,10,'#8053b9')+el(dx-10,dy-12,9,10,'white')+el(dx+11,dy-5,4,4,'white')+shine(dx+5,dy+15,.68,aqua)
const dot=(dx,dy=0)=>el(0,0,33,38,milk,5)+el(dx,dy,6,9)
const tired=p('M-28 -6 L25 -3 Q-2 40 -28 -6Z',milk,5)+p('M-10 -4 L14 -3 Q13 14 0 13 Q-10 11 -10 -4',ink,2)+p('M-29 -6 L26 -3','none',8)+p('M-18 17 Q-6 24 6 21','none',3,'#894471')
const sadB=eyes(p('M-21 -31 Q1 -31 15 -47','none',8),undefined,121,43)
const tears=(x,y,s=1)=>g(x,y,s,p('M0 -18 Q-28 17 0 19 Q24 17 0 -18Z','#5adeff',4)+el(-5,7,3,5,'white'))
const paw=(x,y,r=0,s=1)=>g(x,y,s,p('M-18 15 Q-29 1 -18 -9 Q-17 -23 -7 -19 Q1 -29 9 -19 Q23 -20 20 -4 Q31 7 15 18 Q2 26 -18 15Z','url(#skin)',5)+p('M-7 -18 l1 7 M10 -17 l-1 6','none',3.3),r)
const blush=eyes(el(-6,0,19,10,'#ff87a6')+p('M-15 2 l4 -5 M-6 3 l4 -5 M3 2 l4 -5','none',2.8,'#fff0ef'),undefined,155,62)
const face=(color,features,rot=0,h=1,s=.98)=>{let [a,b,c]=palettes[color]
let blob='M28 117 C28 55 73 28 127 28 C191 28 228 66 228 125 C228 186 184 218 123 218 Q105 218 88 213 Q73 226 48 226 Q41 225 45 217 Q53 205 53 193 Q26 169 28 117Z'
return `<defs><radialGradient id="skin" cx=".40" cy=".2" r=".82"><stop stop-color="${a}"/><stop offset=".75" stop-color="${b}"/><stop offset="1" stop-color="${c}"/></radialGradient></defs>`+
g(128,128,s,g(-128,-128,1,p(blob,'white',18,'white')+p(blob,'url(#skin)',7)+p('M62 67 Q74 54 94 50','none',8,'#ffffffaa')+el(105,47,4,4,'#ffffffbb')+blush+features),rot,h)}
const art=[]
function add(name,label,color,expression,props='',tilt=0,h=1,s=.98){art.push({name,label,code:face(color,expression,tilt,h,s)+props})}
const sob=el(0,0,30,30,dark)+el(-10,-10,8,7,'white')+el(8,-5,4,4,'white')+p('M-26 14 Q-9 5 1 11 Q18 18 27 9 Q23 30 1 30 Q-16 31 -26 14Z','#5adeff',2)+el(-7,17,6,3,'white')
add('sad','Грусть','sky',sadB+eyes(sob,undefined,125)+p('M112 175 Q128 158 144 175')+tears(69,166,.8)+tears(187,157,.56), '',-5)
const angry=p('M-30 -20 Q-14 -7 27 2 Q22 27 -3 24 Q-30 20 -30 -20Z',milk,5)+el(5,9,8,12)+p('M-33 -23 Q-5 -4 27 1','none',10)
add('angry','Злость','berry',eyes(angry,undefined,113)+p('M103 166 Q125 138 153 166 L154 178 Q130 164 101 178Z',milk,5)+p('M126 156 L129 170','none',3),paw(51,186,15)+paw(205,186,-15)+g(199,55,1,p('M-20 -6 Q-7 -6 -6 -19 M6 -19 Q8 -6 21 -6 M21 6 Q6 6 6 21 M-6 21 Q-6 6 -20 6','none',8,'white')+p('M-20 -6 Q-7 -6 -6 -19 M6 -19 Q8 -6 21 -6 M21 6 Q6 6 6 21 M-6 21 Q-6 6 -20 6','none',5,'#dc2359'),11),2,.93)
add('curious','Интерес','mint',p('M57 91 Q68 66 94 73')+g(81,121,.73,gleam(5,1))+el(117,166,9,10,dark)+el(184,123,49,49,aqua,7)+el(184,123,39,39,milk,4)+g(184,123,1.05,gleam(-2,2))+p('M215 163 L237 197','none',20)+p('M215 163 L237 197','none',9,'#a986fa'),paw(219,192,-28,.86)+star(198,45,.73,gold,-12)+shine(226,62,.76,rose),0)
add('happy','Восторг','pink',eyes(star(0,0,1.32,gold,9),undefined,114)+grin,paw(56,167,-25,1.14)+paw(200,167,25,1.14)+shine(33,67,1.28,'#ff559a')+shine(218,44,1.24,'#8960e9')+shine(235,63,.68,rose),-4)
add('shy','Смущение','peach',eyes(gleam(4,4),undefined,120,40)+tiny,heart(209,48,.85,15)+heart(231,83,.42,18)+g(128,207,1,rect(-39,-26,78,50,8,milk)+p('M-35 -19 L0 5 L35 -19','none',4)+heart(0,0,.51),-6)+paw(75,218,-32,.75)+paw(174,209,32,.75),6)
add('confused','Не понимаю','lilac',eyes(tired,undefined,119)+p('M60 86 L110 96 M151 93 L193 79')+p('M108 171 Q121 149 148 169Z',dark,5),g(198,54,1,Array.from({length:9},(_,i)=>g(0,0,1,p('M0 -19 V-29','none',9,['#fff','#f8efff','#eed5ff','#d7adff','#bd85ff','#9657ef','#7238c1','#56258c',ink][i]),40*i)).join('')),-7,.89)

const salute=g(203,141,.9,p("M-21 26 Q-32 16 -30 3 L-31 -13 Q-29 -22 -21 -16 L-14 -7 L-14 -37 Q-8 -49 -2 -38 L0 -18 L5 -45 Q14 -53 17 -41 L15 -14 L23 -34 Q33 -38 34 -29 L29 -7 Q28 20 12 30 Q-9 37 -21 26Z","url(#skin)",6)+p("M-15 -6 Q-2 -12 7 3","none",4),14)
add('hi','Привет','mint',g(85,116,.85,gleam())+g(154,117,.8,closed)+grin,salute+p("M208 76 q13 0 20 11 M212 61 q22 2 31 18",'none',6,"#995bec"),-6)
add('thanks','Спасибо','peach',eyes(closed,undefined,112)+g(0,-11,1,tiny),g(0,198,1,eyes(p("M-21 16Q-24 8 -14 -7 L-6 -29 Q5 -40 9 -30 L10 12 Q6 27 -21 16Z","url(#skin)",5),undefined,0,10))+star(47,62,.85)+shine(203,61,1.3,rose),0,.92)
add('love','Люблю','pink',eyes(heart(0,0,1.3,-9),undefined,106)+tiny,heart(123,191,2.1,-6)+paw(76,190,-43,.89)+paw(173,184,31,.89)+heart(212,57,.58,-10),-6)
const glasses=g(133,167,1,g(-128,0,1,eyes(p('M-34 -12 Q-35 26 0 24 Q25 23 32 -10Z',dark,5)+p("M-21 -3 L-10 14 M-9 -4 L-2 7",'none',6,'#a28de0'),undefined,0,39))+p("M-8 -6 Q0 -11 8 -6"),11)
add('wow','Вот это да!','sky',g(91,106,1,dot(13,10))+g(166,112,.9,dot(-9,8))+el(122,193,10,9,dark),glasses+paw(47,148,21,.79)+p("M210 59 l9 -16 M222 70 l19 -6",'none',8,rose),5)
add('phone','Жду звонка','blue',eyes(tired,undefined,111)+p("M62 88 L104 92 M144 87 L188 89")+p("M93 163 Q105 154 124 162"),g(178,171,1,rect(-32,-48,66,103,10,aqua)+el(-19,-34,6)+el(-5,-34,6)+heart(1,8,.52),13)+paw(192,202,26,.88),6,.89)
add('kiss','Целую','pink',eyes(lash,undefined,112)+p("M116 142 q32 0 14 13 q20 10 -13 14"),heart(189,177,1,-11)+heart(220,137,.6,12)+heart(234,95,.35,22)+paw(143,196,-6,.82),-7)
const flame=p("M0 26 C-33 24 -19 0 -19 -9 Q-11 0 -9 -6 Q-6 -13 -10 -27 Q8 -18 8 -4 L17 -14 Q34 19 0 26Z",rose,2)+p("M0 23 Q-13 22 -6 5 L-2 11 L5 0 Q16 20 0 23",gold,0)
add('fire','Настрой','peach',eyes(el(0,0,35,34,dark)+flame,undefined,123)+eyes(p('M-22 -41 L25 -21','none',9),undefined,114)+p('M110 175L145 171'),shine(47,58,1.3,rose)+shine(220,157,1.36,gold),-3)
const mug=g(123,198,.96,el(42,1,19,17,milk,7)+p("M-42 -24 H42 V4 Q40 33 0 33 Q-40 33 -42 4Z",aqua,6)+el(0,-24,42,8,"#79434d",5)+heart(0,4,.55)+p("M-8 -39 q-9 -8 0 -17 t0 -17","none",5,"white"))
add('tired','Усталость','lilac',eyes(tired,undefined,125)+p("M66 109 Q91 104 100 93 M148 93 Q170 107 190 104"),mug+paw(70,199,-30,.83)+paw(177,208,32,.8),-5,.87)
const crown=g(152,48,1,p('M-38 17 L-55 -24 L-24 -9 L-3 -38 L18 -9 L52 -27 L40 17Z',gold,5)+heart(0,-3,.58)+el(-29,4,4)+el(28,4,4),12)
add('proud','Горжусь','pink',eyes(tired,undefined,121)+p("M60 100 Q75 82 96 87 M150 79 L195 89")+p("M99 164 Q129 183 155 150Z",dark,4),crown+star(46,68,.65,aqua)+paw(151,192,80,.82),-11,.87)
add('sick','Тошнит','mint',eyes(lash,undefined,117)+p("M94 163 q10 -12 18 0 t17 0 t17 0 t17 0","none",6,'#60522e'),paw(138,170,70,.93)+tears(59,83,.71)+tears(39,112,.46),-4,.9)
const thumb=p('M-19 18 L-25 -9 Q-4 -21 -5 -34 Q-4 -48 7 -42 Q16 -38 11 -16 L27 -16 Q41 -16 35 -2 L28 19 Q24 32 -19 18Z','url(#skin)',5)+p('M31 -3 h-11 M29 9 h-11','none',3)
add('ok','Хорошо','sky',g(85,117,.84,gleam())+g(167,121,.96,closed)+smile,g(207,163,1,thumb,10)+shine(219,91,1.3,'#8461ec'),-5)
const cash=rect(-42,-21,84,48,4,"#73e8b3")+rect(-42,-28,84,43,4,"#a7f9bc")+el(0,-6,16,16,'#55bc8a',3)+rect(-8,-28,18,53,2,'#fff2b0',3)
add('money','Зарплата','mint',eyes(heart(0,0,1,-13),undefined,109)+smile,g(95,197,1,cash,13)+g(160,198,.96,cash,-14)+paw(55,188,-25,.88)+paw(198,184,32,.92)+shine(226,61,1.3,rose),0)
add('wallet','Пустой кошелёк','blue',eyes(dot(-2,14),undefined,108)+p('M118 154 L134 154'),g(137,207,1,rect(-47,-22,94,50,5,'#c57375')+p('M-46 -17 Q0 -53 46 -17 Q0 3 -46 -17Z',dark,4)+p('M-40 14 h80','none',3,'#fead98'),8)+paw(82,198,-22,.75)+paw(190,202,19,.78)+p("M151 172 q35 -10 39 -33 q2 -25 28 -21","none",3)+g(222,108,.8,el(-8,-3,8,6,aqua,4)+el(9,-3,8,6,aqua,4)+el(0,4,5,8)),0)
add('ride','В дороге','lilac',eyes(el(0,0,28,29,milk,6)+el(1,0,5,9),undefined,129)+p("M79 168 Q126 198 174 169","none",17)+p("M79 168 Q126 198 174 169","none",6,aqua),g(57,42,1,p('M0 -27 V0 M0 -5 L-22 26 H22 L0 -5','none',12)+p('M0 -27 V0 M0 -5 L-22 26 H22 L0 -5','none',4,rose),10)+paw(50,74,-12,.85),2,.93)
add('back','Взаимно','peach',eyes(tired,undefined,116)+p("M65 85 L110 94 M148 95 Q163 66 191 82")+p("M93 154 Q113 170 142 154"),g(192,167,1,rect(-34,-50,68,99,10,'#ed4e92')+p("M-19 6 V-16 H12 L3 -25 M12 -16 L3 -7 M19 -6 V16 H-12 L-3 25 M-12 16 L-3 7",'none',6,milk),16)+paw(199,202,10,.79),-6)
add('flower','Для тебя','pink',eyes(closed,undefined,122)+smile,g(177,165,1,p("M0 55 Q0 7 0 -46",'none',7)+p('M0 17 Q-35 15 -35 -10 Q-7 -10 0 17 M0 3 Q7 -27 36 -20 Q34 -2 0 3','#70ecbd',4)+p("M0 -33 Q-31 -33 -30 -69 Q-18 -81 -8 -72 Q14 -90 31 -70 Q30 -31 0 -33Z",rose,5)+p("M-27 -68 Q8 -64 2 -35 M-1 -57 Q10 -70 27 -68",'none',4),25)+paw(164,199,0,.79)+heart(86,45,.62,-12),-6)
add('shock','В шоке','blue',eyes(el(0,0,26,32,'#fffaff',6),undefined,116)+rect(111,157,34,32,5,dark)+p('M86 46 V83 M103 37 V75 M120 43 V74','none',6,'#7859bf'),p("M208 52L228 28 M221 65l21 -6","none",8,rose),6)
add('laugh','Смешно','sun',eyes(lash,undefined,113)+g(128,167,1.4,g(-128,-167,1,grin)),g(37,149,.94,tears(0,0),45)+g(214,116,.92,tears(0,0),-57)+tears(228,153,.48),-12)
add('sleep','Спокойной ночи','blue',eyes(p('M-26 -5 Q-11 18 17 2','none',8),undefined,120)+el(126,161,9,10,dark),g(183,54,1,p("M14 -35 A37 37 0 1 0 36 15 Q-8 19 14 -35Z",gold,5),16)+star(221,38,.51,aqua)+rect(49,184,153,43,21,'#eadbff')+paw(82,189,-8,.85)+paw(171,187,12,.85),-5,.87)
add('hug','Обнимаю','peach',eyes(closed,undefined,121)+tiny,p("M58 162 Q62 213 122 199 M197 162 Q192 211 135 200",'none',32)+p("M58 162 Q62 213 122 199 M197 162 Q192 211 135 200",'none',22,'#ffb795')+heart(128,180,2)+paw(82,197,-35,.9)+paw(174,199,35,.9)+heart(209,53,.62,14)+heart(56,44,.53,-15),0,.94)
add('party','Поздравляю','mint',eyes(closed,undefined,124)+grin,g(169,61,1,p("M-33 17 L-1 -49 L31 17 Q0 29 -33 17Z",rose,5)+p("M-17 -10 L9 -21 M-24 7 L17 -5","none",7,milk)+el(-1,-47,9,9,gold,4),18)+star(50,77,.69)+star(221,156,.67,rose)+p("M32 113l-10 16 M86 38 L76 21 M219 94 L238 80",'none',7,'#8e51e5'),-6,.94)
add('worry','Волнуюсь','blue',sadB+eyes(g(0,0,.82,gleam(0,-1)),undefined,126)+p('M110 167 q8 -8 14 0 t13 0 t12 0','none',4),paw(104,196,13,.83)+paw(149,196,-13,.83)+tears(200,88,.78),5)
add('sorry','Прости','lilac',sadB+eyes(p("M-19 -5Q0 21 21 -5",'none',8),undefined,130)+p('M118 166Q128 154 138 166'),heart(127,203,1.34)+paw(93,201,-33,.6)+paw(162,201,33,.6)+tears(189,153,.63),-4,.88)
add('wait','Минутку','sky',eyes(tired,undefined,121)+p("M114 159 H134"),g(191,176,1,el(0,0,43,43,milk,6)+el(0,0,36,36,'#ffeaff',2)+p('M0 -23 V0 L21 12','none',7)+el(0,0,6,6,rose)+p('M-32 -31L-40 -41 M31 -31L40 -41','none',9),-6)+paw(219,204,21,.7),-4)
const svg=(body,w=512,h=512,box='0 0 256 256')=>Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="${box}" fill="none" stroke-linecap="round" stroke-linejoin="round">${body}</svg>`)
async function build(){
 let tiles=[]
 for(const [i,{name,label,code}] of art.entries()){
  const data=await sharp(svg(code)).png().toBuffer()
  fs.writeFileSync(out+'/'+name+'.png',data)
  let x=18+(i%3)*240,y=16+Math.floor(i/3)*225
  tiles.push({input:await sharp(data).resize(192).png().toBuffer(),left:x+24,top:y})
  tiles.push({input:svg(`<text x="120" y="21" font-family="Arial" font-weight="bold" font-size="18" fill="#382554" text-anchor="middle">${label}</text>`,240,30,"0 0 240 30"),left:x,top:y+185})
 }
 const height=Math.ceil(art.length/3)*225+32
 await sharp({create:{width:756,height,channels:4,background:'#f4f0ff'}}).composite(tiles).png().toFile(preview)
}
build().catch(e=>{console.error(e);process.exit(1)})
