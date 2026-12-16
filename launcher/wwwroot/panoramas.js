"use strict";

/* Artwork is drawn in height-normalized coordinates so it fills wide and narrow windows. */
const Panoramas = (() => {
  const TAU = 2 * Math.PI;
  const phase = (t, period) => ((t / period) % 1 + 1) % 1;
  const random = n => phase(Math.sin(n * 127.1 + 311.7) * 43758.5453, 1);
  function disc(g, x, y, r, color) {
    g.fillStyle = color; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill();
  }
  function glow(g, x, y, r, color) {
    const light = g.createRadialGradient(x, y, 0, x, y, r);
    light.addColorStop(0, color); light.addColorStop(1, 'transparent');
    g.fillStyle = light; g.fillRect(x-r,y-r,2*r,2*r);
  }
  function gradient(g, a, top, bottom, line = 1) {
    const fill = g.createLinearGradient(0,0,0,line);
    fill.addColorStop(0,top); fill.addColorStop(1,bottom);
    g.fillStyle=fill; g.fillRect(0,0,a,1);
  }
  function polygon(g, color, points) {
    g.fillStyle=color; g.beginPath(); g.moveTo(...points[0]);
    for (const p of points.slice(1)) g.lineTo(...p);
    g.closePath(); g.fill();
  }
  function segment(g, x, y, endX, endY, width, color) {
    g.lineWidth=width; g.strokeStyle=color; g.beginPath(); g.moveTo(x,y); g.lineTo(endX,endY); g.stroke();
  }
  function points(g, a, t, count, color) {
    for (let i=1;i<=count;i++) {
      g.globalAlpha=.22+.68*(.5+.5*Math.sin(t*(.48+random(i+64)*1.8)+i));
      disc(g,random(i+14)*a,random(i+77)*.69,.0007+random(i+309)*.002,color);
    }
    g.globalAlpha=1;
  }
  function terrain(g, a, y, scale, color, seed) {
    g.fillStyle=color; g.beginPath(); g.moveTo(0,1);
    for(let i=0;i<=38;i++) {
      const x=i/38;
      g.lineTo(x*a,y+Math.sin(x*7+seed)*scale*.45 + Math.sin(x*17+seed)*scale*.22 - random(i+seed)*scale*.26);
    }
    g.lineTo(a,1); g.fill();
  }
  function ripple(g,a,t,x,top,color,spread) {
    for(let i=0;i<20;i++) {
      const p=phase(t+i*.53,8.5), y=top+p*(1-top), half=(.018+p*spread)*(0.38+random(i+30));
      const cx=x+Math.sin(t*.55+i)*.012 + .14*(random(i+50)-.5)*p;
      g.globalAlpha=(1-p)*.58;
      segment(g,Math.max(0,cx-half),y,Math.min(a,cx+half),y,.001,color);
    }
    g.globalAlpha=1;
  }

  function observatory(g,a,t,o) {
    gradient(g,a,'#040815','#182540');
    glow(g,a*.48,.57,.85,'#31549980'); points(g,a,t,o.stars,'#c8e8ff');
    for(let i=0;i<7;i++) {
      const p=phase(t+i*1.23,8+i*.39), x=a*(.16+p*.90), y=.11+random(i+23)*.29+p*.26;
      if(p>.72) continue;
      const flare=g.createLinearGradient(x-.21,y-.105,x,y);
      flare.addColorStop(0,'#889efe00'); flare.addColorStop(1,'#bfefec');
      segment(g,x-.21,y-.105,x,y,.0027,flare); glow(g,x,y,.034,'#a0eced95');
    }
    terrain(g,a,.79,.126,'#0a1327',23); terrain(g,a,.90,.08,'#050a18',27);
    const x=a*.71; disc(g,x,.76,.073,'#121c30'); g.fillStyle='#121c30'; g.fillRect(x-.073,.756,.146,.115);
    segment(g,x-.024,.734,x+.026,.705,.014,'#57749e'); glow(g,x-.057,.80,.023,'#c3866244');
    g.fillStyle='#facf8e'; g.fillRect(x-.061,.797,.007,.010);
  }

  function lighthouse(g,a,t,o) {
    gradient(g,a,'#0b102a','#36628a'); points(g,a,t,Math.ceil(o.stars*.6),'#dceffc');
    const m=a*.69, x=a*.48; glow(g,m,.26,.29,'#94bafc73'); disc(g,m,.26,.087,'#cddcff');
    g.fillStyle='#132d48'; g.fillRect(0,.65,a,.35); ripple(g,a,t,m,.66,'#b8dafa',.20);
    const direction=Math.sin(t*.57);
    const beam=g.createLinearGradient(x,.50,x+direction*.82,.42);
    beam.addColorStop(0,'#ffdda096'); beam.addColorStop(1,'#ffeeaa00');
    polygon(g,beam,[[x,.49],[x+direction*.86,.35],[x+direction*.86,.56],[x,.506]]);
    polygon(g,'#080f23',[[x-.18,.74],[x-.09,.67],[x+.071,.647],[x+.17,.74]]);
    polygon(g,'#6289a3',[[x-.03,.68],[x-.018,.51],[x+.018,.51],[x+.033,.68]]);
    polygon(g,'#101c38',[[x-.025,.48],[x,.459],[x+.026,.48]]); glow(g,x,.497,.068,'#ffbd7ab5');
    g.fillStyle='#ffe5ae'; g.fillRect(x-.016,.485,.032,.022);
  }

  function eventHorizon(g,a,t,o) {
    gradient(g,a,'#000','#000'); points(g,a,t,Math.ceil(o.stars*.23),'#a4b2c7');
    const x=a*.58,y=.445; glow(g,x,y,.58,'#6196d22b');
    g.save(); g.translate(x,y); g.rotate(-.23); g.scale(1,.32);
    for(let i=0;i<18;i++) {
      const r=.245+i*.010, start=t*(.27+i*.004)+i*.55;
      g.strokeStyle=i%3===0?'#a1e3ff':'#536c9b'; g.globalAlpha=.54-i*.023;
      g.lineWidth=.003+i*.0005; g.beginPath(); g.arc(0,0,r,start,start+1.9+i*.10); g.stroke();
    }
    g.restore();g.globalAlpha=1; disc(g,x,y,.146,'#010104');
    g.strokeStyle='#607eaba0';g.lineWidth=.002;g.beginPath();g.arc(x,y,.15,.9,4.9);g.stroke();
  }

  function graphite(g,a,t) {
    gradient(g,a,'#171a20','#080a0e');
    for(let i=0;i<25;i++) {
      const x=(i/20)*a-a*.21,y=.14+random(i+35)*.64,w=.075+random(i+62)*.10;
      const tone=g.createLinearGradient(x,0,x+w,0);
      tone.addColorStop(0,'#16191f');tone.addColorStop(.80,'#46505c');tone.addColorStop(1,'#12151b');
      polygon(g,tone,[[x,y],[x+w,y-.06],[x+w,1],[x,1]]);
      for(let j=0;j<3;j++) {
        const sx=x+w*.71, sy=.29+phase(j*1.7+t*.55+i*.39,7.7)*.61;
        segment(g,sx-.016,sy,sx+.010,sy-.018,.002,'#84a0b1');
      }
    }
    const sweep=a*phase(t,14); glow(g,sweep,.46,.50,'#bdcbd031');
  }

  function amethyst(g,a,t,o) {
    gradient(g,a,'#0f0622','#311449'); glow(g,a*.52,.51,.60,'#d071ff55'); points(g,a,t,o.stars,'#ddb5ff');
    for(let i=0;i<21;i++) {
      const x=random(i+29)*a, base=.72+random(i+81)*.35, h=.095+random(i+34)*.29, w=.016+random(i+117)*.059;
      const tip=x+(random(i+178)-.5)*.12;
      polygon(g,'#4f257e',[[x-w,base],[tip,base-h],[x+w,base-h*.30],[x+w*.82,base]]);
      polygon(g,'#9a5ad0',[[x-w,base],[tip,base-h],[tip+.008,base-h*.31],[x+w*.13,base]]);
      polygon(g,'#de9cf0',[[tip,base-h],[x+w,base-h*.30],[tip+.008,base-h*.31]]);
      glow(g,tip,base-h,.036,`rgba(233,178,255,${.16+.19*Math.sin(t*1.9+i)**2})`);
    }
  }

  function rain(g,a,t,o) {
    gradient(g,a,'#0b172e','#313361');
    for(let i=0;i<19;i++) {
      const x=random(i+140)*a, y=.24+random(i+191)*.64;
      glow(g,x,y,.046+random(i+267)*.17,['#d174b985','#80caff7c','#30e4c694'][i%3]);
    }
    for(let i=0;i<42+o.level*12;i++) {
      const x=random(i+76)*a, p=phase(t*(.60+random(i+203)*.45)+i*.13,5), y=p*1.16-.12, h=.026+random(i+386)*.081;
      const drip=g.createLinearGradient(x,y-h,x,y);
      drip.addColorStop(0,'#ffffff00');drip.addColorStop(1,i%5?'#c4e3fc71':'#ffe5f2a8');
      segment(g,x-.016,y-h,x,y,.0025,drip);disc(g,x,y,.0021,'#eef8ffbe');
    }
  }

  function jellyfish(g,a,t,o) {
    gradient(g,a,'#65e5ee','#073368'); glow(g,a*.41,.05,.67,'#f1ffe6cb');
    for(let i=0;i<6;i++) {
      const x=a*(.1+random(i+44)*.8)+Math.sin(t*.47+i)*.035,y=.21+random(i+300)*.57+Math.cos(t*.67+i)*.038;
      const r=.041+random(i+27)*.038;
      glow(g,x,y,r*2.1,'#c2f7ff52');g.beginPath();g.fillStyle=i%2?'#fab4fcbb':'#d3f4ffc2';
      g.ellipse(x,y,r,r*.62,0,Math.PI,TAU);g.quadraticCurveTo(x,y+r*.28,x-r,y);g.fill();
      for(let j=0;j<5;j++) {
        const u=x+(j-2)*r*.34;
        g.strokeStyle='#e3ffffa0';g.lineWidth=.0018;g.beginPath();g.moveTo(u,y);g.quadraticCurveTo(u+Math.sin(t+i+j)*r*.45,y+r*.64,u-.012,y+r*(1.1+random(j+11)*.44));g.stroke();
      }
    }
    for(let i=0;i<18+o.level*8;i++) {
      const x=random(i+51)*a,y=1-phase(t+i*.28,5+random(i+412)*8),r=.004+random(i+71)*.013;
      g.strokeStyle='#d1fbfa89';g.lineWidth=.0012;g.beginPath();g.arc(x,y,r,0,TAU);g.stroke();disc(g,x-r*.33,y-r*.4,r*.19,'#efffffdc');
    }
  }

  function cloudDoors(g,a,t) {
    gradient(g,a,'#acc4ff','#ffdbdf');glow(g,a*.72,.37,.48,'#fff5dbcd');
    for(let i=0;i<22;i++) {
      const x=phase(random(i+161)*(a+.42)+t*(.006+i%3*.003),a+.42)*(a+.42)-.21,y=.42+random(i+184)*.49;
      glow(g,x,y,.12+random(i+212)*.21,i%3?'#f2f1ffbf':'#e5cefc9d');
    }
    for(let i=0;i<4;i++) {
      const x=a*(.19+i*.21)+Math.sin(t*.5+i)*.015,y=.33+random(i+57)*.30+Math.sin(t*.64+i)*.037;
      const h=.15+random(i+321)*.11,w=h*.49;
      g.save();g.translate(x,y);g.rotate(Math.sin(t*.29+i)*.046);glow(g,0,h*.29,w*1.7,'#fff7fadd');
      g.fillStyle=['#f4acbb','#9e9bdb','#d6adeb','#fceffb'][i];g.fillRect(-w*.52,-h/2,w*1.04,h);
      g.strokeStyle='#fff4ff';g.lineWidth=.006;g.strokeRect(-w*.52,-h/2,w*1.04,h);g.strokeRect(-w*.34,-h*.37,w*.62,h*.68);
      disc(g,w*.3,0,.0048,'#fff1b7');g.restore();
    }
  }

  function crt(g,a,t) {
    gradient(g,a,'#1b1b1a','#0c1616');
    for(let i=0;i<8;i++) {
      const x=a*(.08+.21*(i%5)),y=.24+Math.floor(i/5)*.30+random(i+4)*.12,w=.18,h=.127;
      glow(g,x,y,w*1.2,i%3?'#cf4e4542':'#7cb3a955');
      g.fillStyle='#252421';g.fillRect(x-w*.56,y-h*.66,w*1.12,h*1.30);g.fillStyle=i%3?'#351d22':'#183d3c';g.fillRect(x-w/2,y-h/2,w,h);
      const scan=y-h/2+phase(t+i*.14,2.9)*h;
      segment(g,x-w*.48,scan,x+w*.48,scan,.006,i%3?'#e3706993':'#73d3b7ab');
      g.strokeStyle=i%3?'#c36560':'#92cbb2';g.beginPath();g.ellipse(x,y,w*.28,h*.16,0,0,TAU);g.stroke();
      disc(g,x+Math.sin(t*.46+i)*.011,y,.012,'#bfa581');
    }
    for(let i=0;i<55;i++)segment(g,0,i/55,a,i/55,.001,'#00000021');
  }

  function islands(g,a,t) {
    gradient(g,a,'#394d64','#819d88');
    const size=.018;
    for(let i=0;i<11;i++) {
      const x=Math.floor((random(i+71)*a+Math.sin(t*.4+i)*.021)/size)*size,y=Math.floor((.23+random(i+32)*.48+Math.sin(t*.66+i)*.017)/size)*size;
      const blocks=3+Math.floor(random(i+37)*6);
      for(let j=0;j<blocks;j++) {
        const depth=1+Math.floor((1-Math.abs(j-(blocks-1)/2)/blocks*2)*4);
        g.fillStyle=j%2?'#85a958':'#99b65f';g.fillRect(x+j*size,y,size+.0002,size);
        g.fillStyle=j%2?'#51493d':'#635442';g.fillRect(x+j*size,y+size,size+.0002,size*depth);
      }
      if(i%3===0){g.fillStyle='#483632';g.fillRect(x+size,y-size*2,size,size*2);g.fillStyle='#678753';g.fillRect(x,y-size*4,size*3,size*2);}
    }
    for(let i=0;i<18;i++) {
      const x=phase(t*.023+i*.33,a+.29)*(a+.29)-.20,y=.09+random(i+743)*.8;
      g.fillStyle='#e3eee831';g.fillRect(Math.floor(x/size)*size,Math.floor(y/size)*size,.08+random(i+21)*.15,.015+size*(i%3));
    }
  }

  function winterTrain(g,a,t,o) {
    gradient(g,a,'#07172d','#285265');points(g,a,t,o.stars,'#e3faff');
    glow(g,a*.68,.25,.26,'#ffdfac64'); disc(g,a*.68,.25,.071,'#fff0d7');
    terrain(g,a,.70,.15,'#365868',42);terrain(g,a,.82,.18,'#7caaa9',35);
    for(let i=0;i<18;i++) {
      const x=random(i+59)*a,y=.75+random(i+69)*.26,h=.046+random(i+374)*.14;
      polygon(g,'#102d31',[[x-.037,y],[x,y-h],[x+.037,y]]);
      polygon(g,'#a1bec1',[[x-.026,y-h*.32],[x,y-h],[x+.026,y-h*.31],[x,y-h*.42]]);
    }
    segment(g,0,.77,a,.77,.004,'#253e4d');
    const train=phase(t,11)*(a+.94)-.44;
    for(let i=0;i<5;i++) {
      const x=train-i*.089;g.fillStyle=i?'#263c45':'#553f43';g.fillRect(x,.716,.080,.048);
      for(let j=0;j<3;j++){g.fillStyle='#fcd58d';g.fillRect(x+.012+j*.021,.727,.011,.012);}
    }
    glow(g,train+.081,.749,.062,'#ffe1a0b5');
    for(let i=0;i<35+o.level*17;i++) {
      const x=random(i+488)*a+Math.sin(t+i)*.017,y=phase(t+i*.17,3+random(i+53)*7);
      disc(g,x,y,.0008+random(i+963)*.003,'#d6ffffa2');
    }
  }

  function fjord(g,a,t,o) {
    gradient(g,a,'#03142b','#14594f');points(g,a,t,o.stars,'#b4f6df');
    for(let band=0;band<4;band++) {
      g.beginPath();g.lineWidth=.028-band*.004;g.strokeStyle=['#5cfcb750','#71e3e981','#b591ef7c','#bde9bc83'][band];
      for(let i=0;i<=56;i++) {
        const u=i/56,y=.16+band*.09+Math.sin(u*5.3-t*.43+band*.61)*.083+Math.sin(u*12+t*.50)*.030;
        if(i)g.lineTo(u*a,y);else g.moveTo(0,y);
      }
      g.stroke();
    }
    polygon(g,'#081b29',[[0,.67],[0,.43],[a*.14,.37],[a*.40,.70],[a*.65,.71],[a,.42],[a,.74]]);
    g.fillStyle='#102e38';g.fillRect(0,.708,a,.292);
    ripple(g,a,t,a*.53,.71,'#7fe2bf',.36);ripple(g,a,t,a*.71,.75,'#a58bfa',.23);
  }

  function sakuraGrove(g,a,t,o) {
    gradient(g,a,'#81669c','#f5b1b4');
    glow(g,a*.68,.47,.57,'#ffe0c1d5');
    disc(g,a*.68,.47,.109,'#ffe3d0aa');
    terrain(g,a,.57,.17,'#b16f92',12); terrain(g,a,.71,.22,'#8e537d',21); terrain(g,a,.86,.21,'#543758',30);
    for(let i=0;i<5;i++) {
      const x=a*i/4, side=i%2===0?1:-1, sway=.019*Math.sin(t*1.33+i);
      const crownX=x+side*a*.055+sway, crownY=.31+random(i+48)*.18;
      const forkX=x+side*a*.061, forkY=.58+random(i+38)*.07;
      segment(g,x+side*a*.025,1,forkX,forkY,.027,'#6e395a');
      segment(g,forkX,forkY,crownX+side*a*.077,crownY-.07,.019,'#763f5b');
      segment(g,forkX,forkY,crownX-side*a*.13,crownY+.021,.009,'#824863');
      for(let j=0;j<92;j++) {
        const seed=i*100+j, angle=random(seed+196)*TAU, spread=Math.sqrt(random(seed+248));
        const px=crownX+Math.cos(angle)*a*.205*spread, py=crownY+Math.sin(angle)*.182*spread;
        const colors=['#b5608b','#d480a2','#edadbb','#f8c4ce','#e997b6'];
        disc(g,px,py,.016+random(seed+81)*.044,colors[Math.floor(random(seed+19)*colors.length)]);
      }
    }
    glow(g,a*.67,.54,.51,'#ffbcbb55');
    for(let i=0;i<64+o.level*17;i++) {
      const depth=random(i+49), travel=phase(random(i+122)+t*(.09+depth*.15),1);
      const x=phase(random(i+9)*(a+.18)+t*(.056+depth*.12)+.032*Math.sin(4.3*travel+i),a+.18)*(a+.18)-.09;
      const r=.002+depth*.006, y=travel*1.12-.06;
      g.fillStyle=depth>.62?'#ffe5eddd':'#f5a8c4c2';
      g.beginPath();g.ellipse(x,y,r,r*(.40+.47*Math.abs(Math.cos(t*1.9+i))),Math.sin(t+i),0,TAU);g.fill();
    }
  }

  function sandstorm(g,a,t,o) {
    gradient(g,a,'#2f1c38','#de8a5a');glow(g,a*.70,.34,.59,'#ffc7739d');disc(g,a*.70,.34,.105,'#ffd397');
    terrain(g,a,.60,.13,'#a9644d',33);terrain(g,a,.72,.16,'#926047',81);terrain(g,a,.88,.092,'#5b3a39',74);
    for(let i=0;i<12;i++) {
      const x=phase(random(i+52)*(a+1.1)+t*(.10+random(i+32)*.075),a+1.1)*(a+1.1)-.55;
      const y=.53+random(i+73)*.42, width=.24+random(i+231)*.64;
      const light=g.createLinearGradient(x,y,x+width,y);
      light.addColorStop(0,'#ffe2b200');light.addColorStop(.47,'#ffd1a059');light.addColorStop(1,'#ffe2b200');
      segment(g,x,y,x+width,y+Math.sin(t+i)*.016,.006+random(i+45)*.008,light);
    }
    for(let i=0;i<49+o.level*14;i++) {
      const x=phase(random(i+518)*(a+.3)+t*(.15+random(i+241)*.23),a+.3)*(a+.3)-.15;
      const y=.53+random(i+327)*.47+.008*Math.sin(t*1.7+i);
      segment(g,x,y,x+.010+random(i+669)*.045,y-.004,.0017,'#ffcca69c');
    }
  }

  function iceCave(g,a,t,o) {
    gradient(g,a,'#142e55','#0a2245');const x=a*.55;glow(g,x,.46,.71,'#40e2f9a2');
    for(let i=0;i<20;i++) {
      const x=i/19*a,h=.14+random(i+221)*.37,w=.048+random(i+902)*.068;
      polygon(g,i%3?'#20436d':'#326394',[[x-w,0],[x+w,0],[x+w*.39,h*.60],[x+.008,h],[x-w*.29,h*.53]]);
      polygon(g,'#7dcee5a1',[[x-w*.16,0],[x+w*.34,0],[x+w*.13,h*.48],[x+.008,h]]);
    }
    terrain(g,a,.83,.15,'#164766',62);ripple(g,a,t,x,.74,'#97fbef',.325);
    g.save();g.translate(x,.53);g.scale(1,.29);
    for(let i=0;i<6;i++){g.strokeStyle='#79d3e970';g.lineWidth=.002;g.beginPath();g.arc(0,0,.13+phase(t+i*.88,6)*.45,.46,2.7);g.stroke();}
    g.restore();points(g,a,t,Math.ceil(o.stars*.32),'#aadeff');
  }

  const scenes = {space:observatory,midnight:lighthouse,oled:eventHorizon,graphite,
    nebula:amethyst,glass:rain,aero:jellyfish,dreamcore:cloudDoors,weirdcore:crt,mcweird:islands,
    newyear:winterTrain,aurora:fjord,sakura:sakuraGrove,dune:sandstorm,glacier:iceCave,
    sunset:sandstorm,stars:observatory};

  function israelFlight(g,a,t,index) {
    const time = (t + index*2.15) % (7.7 + index*.8);
    const endX = a*(index ? .892 : .425), endY = index ? .513 : .535;
    if (time < 3.4) {
      const startX = a*(index ? 1.03 : .11), startY = index ? .18 : .11;
      const u = time/3.4, progress = u*(.62 + .38*u);
      const dx = endX-startX, dy = endY-startY;
      g.save();
      g.translate(startX + dx*progress,startY + dy*progress);
      g.rotate(Math.atan2(dy,dx));
      g.globalAlpha = Math.min(1,time/.4);
      for (let i=4;i>=0;i--) glow(g,-.047-i*.039,Math.sin(t*4+i)*i*.002,.014+i*.004,`rgba(62,78,90,${.33-i*.064})`);
      glow(g,-.040,0,.022,'#f6782aab');
      polygon(g,'#26384c',[[.031,0],[.016,.009],[-.029,.045],[-.034,.045],[-.035,-.045],[-.029,-.045],[.016,-.009]]);
      segment(g,-.022,0,.026,0,.0027,'#b7ccd2');
      g.restore();
    } else if (time < 5.35) {
      const age = time-3.4, heat = Math.max(0,1-age/.70);
      g.save();
      g.globalAlpha = heat;
      glow(g,endX,endY,.09+age*.07,'#ffb24be0');
      disc(g,endX,endY,.022+age*.04,'#fff0c4');
      g.strokeStyle='#ffcb73';g.lineWidth=.004;g.beginPath();g.arc(endX,endY,.021+age*.193,0,TAU);g.stroke();
      for (let i=0;i<9;i++) {
        const angle=i*2.39996+index, dx=Math.cos(angle), dy=Math.sin(angle);
        const speed=.068+random(i+index*9)*.12;
        const sparkX=endX+dx*(.012+age*speed), sparkY=endY+dy*(.012+age*speed)+age*age*.028;
        g.globalAlpha=heat;
        segment(g,sparkX-dx*.013,sparkY-dy*.013,sparkX,sparkY,.0036,'#fa811c');
        g.globalAlpha=Math.min(1,age/.17)*Math.min(1,(1.95-age)/1.3);
        glow(g,endX+dx*(.016+age*.041),endY+dy*(.016+age*.041)-age*.032,.019+age*.023,'#424b5866');
      }
      g.restore();
    }
  }

  function israel(g,a,t) {
    gradient(g,a,'#387fbc','#d8eef3');
    g.fillStyle='#28648b';g.fillRect(0,.66,a,.34);
    ripple(g,a,t,a*.65,.67,'#abdbef',.30);
    const x=a*.676,y=.324-.021*Math.sin(t*1.32);
    for (const base of [.20,.45]) {
      g.beginPath();
      for (let i=0;i<=38;i++) {
        const px=a*i/38,py=base+.045*Math.sin(px*4-t*1.49);
        if(i)g.lineTo(px,py);else g.moveTo(px,py);
      }
      g.strokeStyle='#17599788';g.lineWidth=.022;g.stroke();
    }
    israelFlight(g,a,t,0);
    israelFlight(g,a,t,1);
    disc(g,x,y,.104,'#f1fbff');
    for (const d of [-1,1]) {
      g.beginPath();g.moveTo(x,y+d*.073);g.lineTo(x-.063,y-d*.0365);g.lineTo(x+.063,y-d*.0365);g.closePath();
      g.strokeStyle='#14467f';g.lineWidth=.007;g.stroke();
    }
  }

  const styles = {space:0, aurora:1, nebula:2, glass:15, aero:7, dreamcore:8, weirdcore:9,
    mcweird:10, newyear:11, midnight:12, oled:13, graphite:14, sakura:16, dune:17, glacier:18, israel:19};
  const ARTWORK_KEYS = new Set([
    "space", "midnight", "oled", "graphite", "nebula", "glass",
    "dreamcore", "weirdcore", "newyear", "aurora", "sakura", "dune", "glacier"
  ]);
  const artworkImages = new Map();
  const surface = document.createElement("canvas");
  let painter = null, revision = 0;
  const changeListeners = new Set();

  function notifyChange() {
    revision++;
    document.dispatchEvent(new Event("starfall:appearance"));
    for (const fn of [...changeListeners]) {
      try { if (fn() === false) changeListeners.delete(fn); } catch { changeListeners.delete(fn); }
    }
  }

  function ensureArtwork(key) {
    let entry = artworkImages.get(key);
    if (entry) return entry;
    const img = new Image();
    entry = { img, loaded: false, failed: false };
    artworkImages.set(key, entry);
    img.onload = () => {
      entry.loaded = true;
      notifyChange();
    };
    img.onerror = () => { entry.failed = true; };
    img.src = "wallpapers/" + key + ".jpg";
    return entry;
  }

  function paintArtwork(g, w, h, t, key, level) {
    const entry = ensureArtwork(key);
    if (!entry.loaded) return false;
    const img = entry.img;
    const iw = img.naturalWidth || 1600, ih = img.naturalHeight || 900;
    const isThumb = w < 320;
    // Gentle living Ken Burns motion on the full background (static centered on small thumbnails)
    const zoom = isThumb ? 1.0 : (1.055 + 0.022 * Math.sin(t * 0.16));
    const scale = Math.max(w / iw, h / ih) * zoom;
    const dw = iw * scale, dh = ih * scale;
    const driftX = isThumb ? 0 : Math.sin(t * 0.13) * (dw - w) * 0.36;
    const driftY = isThumb ? 0 : Math.cos(t * 0.105) * (dh - h) * 0.36;
    const dx = (w - dw) * 0.5 + driftX;
    const dy = (h - dh) * 0.5 + driftY;
    g.imageSmoothingEnabled = true;
    g.imageSmoothingQuality = "high";
    g.drawImage(img, dx, dy, dw, dh);

    // Subtle theme-tailored ambient floating particles so every wallpaper feels alive
    if (!isThumb && level > 0) {
      g.save();
      g.scale(h, h);
      const a = w / h;
      if (key === "newyear") {
        const count = 24 + level * 14;
        for (let i = 0; i < count; i++) {
          const x = random(i + 488) * a + Math.sin(t * 0.7 + i) * 0.018;
          const y = phase(t * 0.55 + i * 0.19, 3.5 + random(i + 53) * 5.5);
          disc(g, x, y, 0.001 + random(i + 963) * 0.0028, "rgba(235,248,255,0.62)");
        }
      } else if (key === "sakura") {
        const count = 18 + level * 10;
        for (let i = 0; i < count; i++) {
          const depth = random(i + 49);
          const travel = phase(random(i + 122) + t * (0.06 + depth * 0.09), 1);
          const x = phase(random(i + 9) * (a + 0.16) + t * (0.04 + depth * 0.07) + 0.026 * Math.sin(3.8 * travel + i), a + 0.16) * (a + 0.16) - 0.08;
          const y = travel * 1.1 - 0.05;
          const r = 0.002 + depth * 0.0045;
          g.fillStyle = depth > 0.55 ? "rgba(255,228,238,0.75)" : "rgba(248,176,204,0.60)";
          g.beginPath();
          g.ellipse(x, y, r, r * (0.42 + 0.42 * Math.abs(Math.cos(t * 1.6 + i))), Math.sin(t * 0.9 + i), 0, TAU);
          g.fill();
        }
      } else if (key === "graphite" || key === "dune") {
        const count = 14 + level * 8;
        const col = key === "graphite" ? "rgba(255,176,96,0.52)" : "rgba(255,216,158,0.42)";
        for (let i = 0; i < count; i++) {
          const x = phase(random(i + 211) * a + t * (key === "dune" ? 0.06 : 0.015), a);
          const y = key === "graphite" ? (1 - phase(t * 0.18 + i * 0.37, 5 + random(i + 81) * 4)) : (0.45 + random(i + 327) * 0.5 + 0.01 * Math.sin(t + i));
          disc(g, x, y, 0.001 + random(i + 73) * 0.0022, col);
        }
      } else {
        const count = 14 + level * 8;
        const col = key === "nebula" ? "rgba(232,190,255,0.55)" : (key === "aurora" || key === "glacier" ? "rgba(182,252,248,0.50)" : "rgba(225,240,255,0.48)");
        for (let i = 0; i < count; i++) {
          g.globalAlpha = 0.20 + 0.55 * (0.5 + 0.5 * Math.sin(t * (0.7 + random(i + 64) * 1.5) + i));
          disc(g, random(i + 14) * a, random(i + 77) * 0.92, 0.0008 + random(i + 309) * 0.0018, col);
        }
        g.globalAlpha = 1;
      }
      g.restore();
    }
    return true;
  }

  // Preload active/common artwork seamlessly in the background
  for (const k of ARTWORK_KEYS) ensureArtwork(k);

  const ready = (async () => {
    const gl = surface.getContext("webgl2", {alpha:false, antialias:false, depth:false, stencil:false});
    if (!gl) return false;
    const response = await fetch("panorama-art.glsl");
    if (!response.ok) throw new Error("Artwork unavailable (" + response.status + ")");
    const art = await response.text();
    const vertex = `#version 300 es
      out vec2 uv;
      void main() {
        vec2 p=vec2(gl_VertexID==1 ? 3. : -1., gl_VertexID==2 ? 3. : -1.);
        uv=(p+1.)*.5;
        gl_Position=vec4(p,0.,1.);
      }`;
    const fragment = `#version 300 es
      precision highp float;
      in vec2 uv;
      uniform float aspect;
      uniform float time;
      uniform int style;
      out vec4 result;
      ${art}
      void main() { result=vec4(paintStarfall(uv,aspect,time,style),1.); }`;
    const program = gl.createProgram();
    for (const [type,source] of [[gl.VERTEX_SHADER,vertex],[gl.FRAGMENT_SHADER,fragment]]) {
      const shader = gl.createShader(type);
      gl.shaderSource(shader,source);
      gl.compileShader(shader);
      if (!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(shader));
      gl.attachShader(program,shader);
      gl.deleteShader(shader);
    }
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program,gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(program));
    gl.useProgram(program);
    const params = Object.fromEntries(["aspect","time","style"].map(key=>[key,gl.getUniformLocation(program,key)]));
    painter = (target,w,h,t,style) => {
      if (surface.width!==w || surface.height!==h) { surface.width=w; surface.height=h; }
      gl.viewport(0,0,w,h);
      gl.uniform1f(params.aspect,w/h);
      gl.uniform1f(params.time,t);
      gl.uniform1i(params.style,style);
      gl.drawArrays(gl.TRIANGLES,0,3);
      target.drawImage(surface,0,0,w,h);
    };
    surface.addEventListener("webglcontextlost", () => { painter=null; revision++; });
    revision++;
    return true;
  })().catch(error => {
    console.warn("Starfall is using the canvas artwork",error);
    return false;
  });

  return {
    ready() { return ready; },
    revision() { return revision; },
    onChange(fn) { changeListeners.add(fn); },
    paint(g,w,h,t,key,level) {
      key = key==="sunset" ? "dune" : key==="stars" ? "space" : key;
      if (ARTWORK_KEYS.has(key) && paintArtwork(g, w, h, t, key, level)) {
        return;
      }
      if (painter) {
        painter(g,w,h,t,styles[key] ?? 0);
        return;
      }
      g.save();
      g.scale(h,h);
      g.lineCap="round";
      (key === "israel" ? israel : (scenes[key] || observatory))(g,w/h,t,{level,stars:Math.min(145,Math.round((24+28*level)*w/h))});
      g.restore();
    },
  };
})();
