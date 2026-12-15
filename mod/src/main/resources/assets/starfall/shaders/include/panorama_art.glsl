// Starfall's hand-drawn scene geometry, shared by WebGL and Minecraft.
// p.x is centered and measured in screen heights. p.y runs from ground to sky.
const float PI = 3.14159265;

float sfHash(vec2 p) {
    vec3 q=fract(vec3(p.xyx)*.1031);
    q+=dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}
float sfNoise(vec2 p) {
    vec2 i=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(sfHash(i),sfHash(i+vec2(1,0)),f.x),mix(sfHash(i+vec2(0,1)),sfHash(i+vec2(1,1)),f.x),f.y);
}
float sfDisk(vec2 p, vec2 center, float radius) {
    return 1.-smoothstep(radius-.0012,radius+.0012,length(p-center));
}
float sfRect(vec2 p, vec2 center, vec2 halfSize) {
    vec2 q=abs(p-center)-halfSize;
    return 1.-smoothstep(-.001,.001,max(q.x,q.y));
}
float sfLine(vec2 p, vec2 a, vec2 b, float w) {
    vec2 d=b-a;
    float h=clamp(dot(p-a,d)/dot(d,d),0.,1.);
    return 1.-smoothstep(w,w+.0015,length(p-a-h*d));
}
float sfGlow(vec2 p, vec2 c, float r) {
    return exp(-3.6*dot((p-c)/r,(p-c)/r));
}
vec3 sfSky(vec2 p, vec3 top, vec3 horizon, vec2 sun, vec3 light, float radius) {
    return mix(horizon,top,smoothstep(.25,1.0,p.y))+light*sfGlow(p,sun,radius);
}
float sfGround(vec2 p, float h, float a, float f, float id) {
    float edge=h+a*(sfNoise(vec2(p.x*f,id))-.48)+a*.21*sin(p.x*f*1.6+id);
    return 1.-smoothstep(edge-.0015,edge+.0015,p.y);
}
float sfCloud(vec2 d) {
    float cloud=sfDisk(d,vec2(-.077,0),.054);
    cloud=max(cloud,sfDisk(d,vec2(-.021,.011),.075));
    cloud=max(cloud,sfDisk(d,vec2(.049,.007),.061));
    cloud=max(cloud,sfDisk(d,vec2(.098,-.003),.042));
    return cloud*smoothstep(-.041,-.037,d.y);
}
vec3 sfCloudDeck(vec3 c, vec2 p, float a, float t, vec3 light, vec3 shade, float low, float variation) {
    for (int i=0;i<5;i++) {
        float n=float(i);
        float seed=sfHash(vec2(n,4.));
        float cx=(fract(n*.231+t*(.022+seed*.014)/a)*1.46-.73)*a;
        vec2 d=(p-vec2(cx,low+seed*variation))/vec2(.63+.89*seed,.63+.62*seed);
        d.x+=d.y*.25*(seed-.5);
        c=mix(c,mix(shade,light,smoothstep(-.045,.065,d.y)),sfCloud(d)*.95);
    }
    return c;
}
vec3 sfStarSky(vec3 c, vec2 p, float t, float density) {
    vec2 g=p*54., id=floor(g);
    float rnd=sfHash(id);
    vec2 delta=fract(g)-vec2(sfHash(id+7.),sfHash(id+19.));
    float size=.033+rnd*.037;
    float star=(1.-smoothstep(size,size+.063,length(delta)))*step(rnd,density);
    float pulse=.36+.64*pow(.5+.5*sin(t*(1.1+rnd*42.)+rnd*70.),1.8);
    return c+vec3(.77,.82,1.)*star*pulse;
}
vec3 sfWater(vec2 p,float h,float t, vec3 deep,vec3 nearHorizon, float center, vec3 light) {
    float d=max(0.,h-p.y);
    float perspective=.13+sqrt(d)*1.9;
    float phase=d*95.-t*3.2+sin(p.x*(22./perspective)+d*46.+t*1.35)*1.55;
    float glint=pow(.5+.5*cos(phase),10.);
    float pattern=.5+.5*sin(p.x*19.+d*12.5+t*1.25);
    float shaft=exp(-abs(p.x-center+.044*sin(d*27.-t*1.7))/(.08+d*.74));
    return mix(nearHorizon,deep,smoothstep(0.,.52,d))+light*glint*(.13+shaft*.71)*pattern;
}
vec3 sfSpace(vec2 p,float a,float t,bool black) {
    vec2 q=p-vec2(a*.175,.56);
    float b=black ? .157 : .188;
    vec3 c=black ? vec3(.009,.012,.023) : sfSky(p,vec3(.026,.034,.109),vec3(.085,.074,.182),vec2(a*.35,.47),vec3(.21,.105,.295),.96);
    c=sfStarSky(c,p,t,black?.12:.27);
    float arc=q.x*.22+q.y;
    vec2 ringP=vec2(q.x,arc*3.05);
    float phi=atan(ringP.y,ringP.x);
    float ring=length(ringP);
    float edge=smoothstep(b*1.1,b*1.16,ring)*(1.-smoothstep(b*1.94,b*2.01,ring));
    float filament=.50+.50*sin(ring*285. + 2.0*sin(phi*5.-t*2.25));
    float orbit=.59+.41*cos(phi*2.3-t*1.9);
    vec3 rim=black ? vec3(.27,.60,.96) : vec3(.74,.69,.94);
    vec3 rings=rim*edge*(.22+.40*filament)*orbit;
    c+=rings;
    if (!black) {
        vec2 moon=vec2(-a*.26,.69);
        c=mix(c,vec3(.54,.65,.85)*(1.-.53*smoothstep(-.02,.028,p.x-moon.x)),sfDisk(p,moon,.034));
    }
    float center=sfDisk(q,vec2(0),b);
    vec3 face=vec3(.008,.013,.035);
    if (!black) {
        float bands=.5+.5*sin(q.y*95.+sfNoise(vec2(q.x*6.+t*.6,q.y*31.))*2.2);
        float shade=.32+.68*clamp(-q.x*2.4+q.y*.5+.74,0.,1.);
        face=mix(vec3(.17,.21,.41),vec3(.48,.53,.82),bands*.76)*shade;
    }
    c=mix(c,face,center);
    c+=rings*step(arc,0.)*center;
    c+=rim*(1.-smoothstep(.0015,.008,abs(length(q)-b)))*(.10+.39*max(0.,cos(atan(q.y,q.x)+t*.48)));
    float f=fract(t*.174);
    vec2 tip=vec2(-a*.38+f*a*.78,.83-f*.24);
    c+=vec3(.82,.86,1.)*sfLine(p,tip-vec2(.105,-.033),tip,.0017)*sin(f*PI)*.72;
    return c;
}
vec3 sfMidnight(vec2 p,float a,float t) {
    vec2 moon=vec2(.27*a,.77);
    vec3 c=sfSky(p,vec3(.018,.037,.105),vec3(.202,.315,.443),moon,vec3(.16,.20,.28),.58);
    c=sfStarSky(c,p,t,.17);
    if(p.y>.38) {
        c=mix(c,vec3(.89,.93,1.),sfDisk(p,moon,.076));
        c=mix(c,vec3(.65,.74,.85),sfDisk(p,moon+vec2(.023,-.027),.018)*.4);
    } else c=sfWater(p,.38,t,vec3(.015,.057,.10),vec3(.087,.20,.31),moon.x,vec3(.32,.57,.78));
    vec2 tower=vec2(a*.106,.48);
    float beamAngle=sin(t*1.10)*.81;
    vec2 dir=vec2(cos(beamAngle),sin(beamAngle)*.44);
    vec2 ray=p-tower;
    float beam=1.-smoothstep(.015,.05+length(ray)*.14,abs(ray.x*dir.y-ray.y*dir.x));
    float reach=(1.-smoothstep(0.,.9,length(ray)))*smoothstep(0.,.036,dot(ray,dir));
    c+=vec3(.62,.43,.23)*beam*reach*.47;
    c=mix(c,vec3(.027,.052,.093),sfRect(p,tower+vec2(0,-.095),vec2(.021,.094)));
    c=mix(c,vec3(.29,.40,.50),sfRect(p,tower+vec2(-.009,-.087),vec2(.006,.082)));
    c=mix(c,vec3(.97,.73,.39),sfRect(p,tower,vec2(.023,.012)));
    c=mix(c,vec3(.033,.064,.101),sfRect(p,tower+vec2(0,.019),vec2(.029,.006)));
    float land=.31+.05*exp(-abs(p.x-tower.x)*8.)+.012*sin(p.x*32.);
    c=mix(c,vec3(.024,.045,.075),step(p.y,land)*(1.-smoothstep(.15,.27,abs(p.x-tower.x))));
    return c;
}
vec3 sfGraphite(vec2 p, float t) {
    vec3 c=sfSky(p,vec3(.052,.064,.08),vec3(.206,.231,.24),vec2(.33,.43),vec3(.22,.127,.067),.76);
    vec2 q=p+vec2(p.y*.42,0);
    float panel=fract(q.x*3.5);
    float edge=smoothstep(.03,.22,panel)*(1.-smoothstep(.75,1.,panel));
    c*=.51+.46*edge;
    c=mix(c,vec3(.085,.107,.122),sfRect(p,vec2(0,.25),vec2(2.,.036)));
    c+=vec3(.83,.37,.14)*sfGlow(p,vec2(.29,.30),.34)*(.57+.25*sin(t*2.8));
    c=mix(c,vec3(.97,.51,.25),sfRect(p,vec2(.31,.252),vec2(.227,.009)));
    for(int i=0;i<18;i++){
        float n=float(i), seed=sfHash(vec2(n,12.));
        float age=fract(seed+t*(.38+seed*.35));
        vec2 s=vec2(.33+(seed-.48)*age*.78,.28+age*(.22+seed*.43)-age*age*.18);
        c+=vec3(1.,.43,.109)*sfLine(p,s,s-vec2((seed-.48)*.024,.028),.0014)*(1.-age)*.85;
    }
    return c;
}
vec3 sfNebula(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.055,.028,.113),vec3(.136,.049,.177),vec2(.19*a,.51),vec3(.18,.06,.20),.9);
    float f=sfNoise(p*3.7+vec2(-t*.20,t*.071));
    float cloud=sfNoise(p*7.8+vec2(f*2.1,-t*.17))*.50+f*.50;
    c+=mix(vec3(.18,.20,.55),vec3(.63,.18,.46),f)*smoothstep(.29,.86,cloud);
    float strand=sin(p.y*19.+p.x*6.1+f*3.-t*.9);
    c+=vec3(.32,.13,.50)*pow(.5+.5*strand,6.)*sfGlow(p,vec2(a*.13,.50),.84)*.45;
    c=sfStarSky(c,p,t,.20);
    return c;
}
vec3 sfGlass(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.053,.126,.217),vec3(.137,.263,.388),vec2(-a*.27,.78),vec3(.14,.19,.29),.85);
    for(int i=0;i<4;i++){
        float n=float(i);
        float fold=.24+n*.17+.095*sin(p.x*3.3+t*(.55+n*.09)+n*.71)+p.x*(.24-n*.014);
        float d=p.y-fold;
        vec3 tint=mix(vec3(.094,.255,.40),vec3(.44,.68,.85),n*.28);
        c=mix(c,tint,smoothstep(-.11,.023,d)*(1.-smoothstep(.022,.19,d))*.49);
        c+=vec3(.39,.63,.80)*exp(-abs(d)*103.)*(.41+.26*sin(p.x*7.+t*1.7+n));
    }
    return c;
}
vec3 sfAero(vec2 p,float a,float t) {
    vec2 sun=vec2(-a*.28,.84);
    vec3 c=sfSky(p,vec3(.117,.53,.81),vec3(.62,.85,.84),sun,vec3(.26,.25,.097),.49);
    c=mix(c,vec3(1.,.97,.76),sfDisk(p,sun,.045));
    c=sfCloudDeck(c,p,a,t,vec3(.97,.996,1.),vec3(.66,.83,.91),.60,.29);
    float hill=.30+.07*sin(p.x*4.1-.65)+.023*sin(p.x*9.5);
    float hill2=.14+.106*sin(p.x*3.2-2.3)+.021*sin(p.x*10.);
    c=mix(c,vec3(.64,.77,.46),sfGround(p,.34,.09,8.,19.)*.74);
    float sunlit=sfNoise(vec2(p.x*4.1-t*.09,p.y*15.5));
    c=mix(c,mix(vec3(.24,.60,.29),vec3(.54,.77,.38),smoothstep(.03,.40,p.y))*(.85+.21*sunlit),1.-smoothstep(hill-.0015,hill+.0015,p.y));
    c=mix(c,mix(vec3(.13,.38,.25),vec3(.44,.69,.35),smoothstep(.01,.28,p.y))*(.89+.15*sunlit),1.-smoothstep(hill2-.0015,hill2+.0015,p.y));
    c+=vec3(.31,.52,.24)*exp(-abs(p.y-hill2)*77.)*.50;
    for(int i=0;i<9;i++){
        float ii=float(i), n=sfHash(vec2(ii,9.));
        vec2 b=vec2((sfHash(vec2(ii,2.))-.5)*a+.02*sin(t*1.22+ii),fract(n+t*(.088+.038*n))*1.24-.12);
        vec2 d=(p-b)/(.018+.039*n);
        float r=length(d);
        if(r>1.1)continue;
        vec3 rim=mix(vec3(.73,1.,.89),vec3(.95,.69,.90),smoothstep(-.7,.6,d.y));
        c=mix(c,rim,(1.-smoothstep(.054,.145,abs(r-1.)))*.71);
        c+=vec3(.65,.72,.72)*exp(-38.*dot(d-vec2(-.47,.55),d-vec2(-.47,.55)))*.71;
    }
    return c;
}
vec3 sfDream(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.44,.59,.84),vec3(.94,.80,.80),vec2(a*.26,.62),vec3(.12,.13,.15),.74);
    c=mix(c,vec3(.93,.90,.85),sfDisk(p,vec2(-a*.28,.78),.061));
    c=sfCloudDeck(c,p,a,t*.66,vec3(.98,.92,.91),vec3(.79,.75,.88),.49,.30);
    float h=.258+.022*sin(p.x*3.2);
    c=mix(c,mix(vec3(.33,.52,.47),vec3(.68,.74,.60),smoothstep(0.,.30,p.y)),step(p.y,h));
    c=mix(c,vec3(.93,.87,.84),exp(-abs(p.y-h)*35.)*.43);
    for(int i=0;i<12;i++){
        float f=float(i)/12.;
        vec2 x=vec2(a*(.091+f*.214),.264+f*.327);
        float w=.061-f*.030;
        c=mix(c,vec3(.80,.78,.89),sfRect(p,x,vec2(w,.011)));
        c=mix(c,vec3(.995,.958,.914),sfRect(p,x+vec2(0,.011),vec2(w,.004)));
    }
    vec2 door=vec2(a*.025,.32);
    c=mix(c,vec3(.59,.31,.48),sfRect(p,door,vec2(.035,.065)));
    c=mix(c,vec3(.97,.71,.73),sfRect(p,door+vec2(-.004,.003),vec2(.026,.057)));
    c=mix(c,vec3(.99,.91,.79),sfRect(p,door+vec2(.014,0),vec2(.009,.055)));
    float mist=sfNoise(vec2(p.x*5.+t*.48,p.y*28.))*exp(-abs(p.y-.308)*23.);
    c=mix(c,vec3(.98,.91,.89),mist*.44);
    c+=vec3(.11,.053,.032)*sfGlow(p,door+vec2(.03,-.036),.125)*(.78+.22*sin(t*1.71));
    return c;
}
vec3 sfWeird(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.25,.33,.35),vec3(.60,.60,.51),vec2(a*.18,.66),vec3(.07,.064,.059),.8);
    c=sfCloudDeck(c,p,a,t*.88,vec3(.70,.66,.57),vec3(.48,.48,.44),.53,.19);
    float grass=sfGround(p,.39,.032,4.,14.);
    c=mix(c,mix(vec3(.15,.22,.19),vec3(.43,.47,.34),smoothstep(.05,.39,p.y)),grass);
    c+=vec3(.094,.071,.037)*grass*pow(sfNoise(vec2(p.x*4.1-t*.57,p.y*23.)),1.8);
    vec2 previous=vec2(0);
    for(int i=0;i<7;i++){
        float n=float(i), shrink=pow(.66,n);
        float x=a*(.32-.47*shrink), base=.4-.25*shrink, peak=base+.49*shrink;
        float pole=sfLine(p,vec2(x,base),vec2(x,peak),.009*shrink+.0009);
        pole=max(pole,sfLine(p,vec2(x-.064*shrink,peak-.025*shrink),vec2(x+.064*shrink,peak-.025*shrink),.004*shrink));
        c=mix(c,vec3(.18,.22,.19),pole);
        vec2 post=vec2(x,peak-.021*shrink);
        if(i>0&&p.x>previous.x&&p.x<post.x){
            float f=(p.x-previous.x)/(post.x-previous.x);
            float bend=mix(previous.y,post.y,f)-sin(f*PI)*.024*shrink;
            c=mix(c,vec3(.20,.24,.20),1.-smoothstep(.001,.0024,abs(p.y-bend)));
        }
        previous=post;
    }
    vec2 s=vec2(a*.235,.25);
    float swing=sin(t*2.22)*.081;
    float frame=sfLine(p,s+vec2(-.09,0),s+vec2(-.06,.19),.0036);
    frame=max(frame,sfLine(p,s+vec2(.09,0),s+vec2(.058,.19),.0036));
    frame=max(frame,sfLine(p,s+vec2(-.06,.19),s+vec2(.058,.19),.0040));
    frame=max(frame,sfLine(p,s+vec2(-.030,.187),s+vec2(swing-.025,.037),.0017));
    frame=max(frame,sfLine(p,s+vec2(.030,.187),s+vec2(swing+.025,.037),.0017));
    c=mix(c,vec3(.17,.21,.19),frame);
    c=mix(c,vec3(.52,.22,.17),sfRect(p,s+vec2(swing,.036),vec2(.031,.005)));
    float scan=exp(-abs(p.y-fract(t*.39))*34.);
    return c*(.963+.037*cos(p.y*732.)) + vec3(.095,.083,.071)*scan;
}
vec3 sfBlocks(vec2 p,float a,float t) {
    vec2 q=floor(p*120.)/120.;
    vec3 c=sfSky(q,vec3(.31,.41,.67),vec3(.67,.71,.82),vec2(.29*a,.75),vec3(.037,.025,.06),.45);
    for(int i=0;i<5;i++){
        float n=float(i);
        float x=(fract(.235*n+t*(.071+.014*n)/a)*1.36-.68)*a;
        c=mix(c,vec3(.84,.86,.93),sfRect(q,vec2(x,.62+n*.054),vec2(.109+n*.017,.019))* .82);
    }
    vec2 sun=q-vec2(.30*a,.77+.020*sin(t*.90));
    float square=sfRect(sun,vec2(0),vec2(.042));
    vec3 check=mod(floor(sun.x*24.)+floor(sun.y*24.),2.)>0.5 ? vec3(.76,.21,.68) : vec3(.11,.08,.15);
    c=mix(c,check,square);
    float x=floor((q.x+.6)*19.)/19.;
    float hills=.29+.10*floor(4.*sfNoise(vec2(x*2.,5.)))/4.;
    c=mix(c,vec3(.42,.51,.49),step(q.y,hills+.072));
    float top=.17+.073*floor(5.*sfNoise(vec2(x*3.,2.)))/5.;
    float tile=sfHash(floor(q*39.));
    vec3 earth=mix(vec3(.22,.25,.19),vec3(.37,.33,.246),tile);
    c=mix(c,q.y>top-.028?mix(vec3(.26,.42,.25),vec3(.53,.63,.32),tile):earth,step(q.y,top));
    vec2 trunk=vec2(a*.21,.29);
    c=mix(c,vec3(.28,.25,.20),sfRect(q,trunk,vec2(.025,.086)));
    float leaf=max(sfRect(q,trunk+vec2(0,.124),vec2(.122,.061)),sfRect(q,trunk+vec2(.024,.200),vec2(.077,.038)));
    c=mix(c,mix(vec3(.23,.36,.24),vec3(.52,.61,.33),tile),leaf);
    float fog=sfNoise(vec2(q.x*4.-t*.63,q.y*9.))*exp(-abs(q.y-.285)*18.);
    c=mix(c,vec3(.58,.67,.71),fog*.25);
    return c;
}
vec3 sfAurora(vec2 p,float a,float t,float night) {
    float horizon=.32;
    vec3 c=sfSky(p,vec3(.019,.044,.109),vec3(.101,.213,.294),vec2(.23*a,.49),vec3(.045,.10,.13),.94);
    c=sfStarSky(c,p,t,.29);
    for(int i=0;i<3;i++){
        float n=float(i);
        float line=.55+n*.115+.075*sin(p.x*4.8+t*(.70+n*.13)+n*1.7)+.043*sin(p.x*8.2-t*.64+n);
        float y=p.y-horizon;
        float upper=y>0. ? p.y : horizon-y*.97;
        float d=upper-line;
        float fold=smoothstep(-.054,.002,d)*exp(-max(0.,d)*10.5);
        float fibers=.54+.46*sin(p.x*31.+sin(p.x*11.-t*1.5)*1.5+n);
        vec3 glow=mix(vec3(.13,.62,.41),vec3(.35,.27,.73),n*.47);
        c+=glow*fold*fibers*(y>0.? .81: .51)*night;
    }
    float ridge=sfGround(p,.348,.19,8.,9.)*smoothstep(.294,.321,p.y);
    c=mix(c,vec3(.052,.115,.176),ridge);
    if(p.y<horizon){
        vec3 lake=sfWater(p,horizon,t,vec3(.019,.052,.103),vec3(.078,.14,.23),.18*a,vec3(.17,.30,.34));
        c=mix(c,lake,.56);
    }
    return c;
}
vec3 sfWinter(vec2 p,float a,float t) {
    vec3 c=sfAurora(p,a,t,.26);
    vec2 moon=vec2(a*.23,.77);
    c=mix(c,vec3(.89,.90,.83),sfDisk(p,moon,.049));
    c=mix(c,vec3(.193,.274,.385),sfGround(p,.34,.14,5.,38.));
    c=mix(c,mix(vec3(.15,.25,.35),vec3(.50,.60,.65),smoothstep(.04,.35,p.y)),sfGround(p,.20,.065,6.,64.));
    for(int i=0;i<3;i++){
        float n=float(i);
        vec2 base=vec2(a*(.065+n*.107),.237+n*.034);
        c=mix(c,vec3(.149,.092,.108),sfRect(p,base,vec2(.058,.033)));
        float roof=step(p.y,base.y+.094-abs(p.x-base.x)*.93)*step(base.y+.027,p.y);
        c=mix(c,vec3(.74,.78,.80),roof);
        float win=max(sfRect(p,base+vec2(.027,-.001),vec2(.008,.010)),sfRect(p,base+vec2(-.025,-.001),vec2(.008,.010)));
        c=mix(c,vec3(1.,.67,.32)*(.82+.13*sin(t*1.52+n)),win);
    }
    vec2 tree=vec2(a*.304,.18);
    for(int i=0;i<4;i++){
        float n=float(i);
        vec2 d=p-tree-vec2(0,.07*n);
        float pine=step(0.,d.y)*step(d.y,.148-abs(d.x)*(1.45+n*.18));
        c=mix(c,vec3(.095,.217,.185)+vec3(.016,.023,.024)*n,pine);
        c+=vec3(.77,.46,.22)*sfGlow(p,tree+vec2(sin(n*2.7)*.057,.045+n*.071),.022)*(.39+.35*sin(t*3.+n));
    }
    for(int i=0;i<19;i++){
        float n=float(i), seed=sfHash(vec2(n,24.));
        vec2 flake=vec2((sfHash(vec2(n,5.))-.5)*a+.043*sin(n+t*.86),1.05-fract(seed+t*(.09+.14*seed))*1.1);
        c=mix(c,vec3(.86,.93,1.),sfDisk(p,flake,.0015+seed*.0047)*(.42+seed*.37));
    }
    return c;
}
float sfPetals(vec2 p,float t,float scale,float speed,float density) {
    vec2 grid=(p+vec2(-t*speed*.42,speed*t))*scale;
    grid.x+=.26*sin(grid.y*.7+t*.96);
    vec2 cell=floor(grid);
    float seed=sfHash(cell+vec2(scale,17.));
    vec2 d=fract(grid)-(.22+.56*vec2(seed,sfHash(cell+5.)));
    float tilt=t*(1.25+seed)+seed*16.;
    d=mat2(cos(tilt),-sin(tilt),sin(tilt),cos(tilt))*d;
    float flip=.44+.56*abs(cos(t*2.+seed*31.));
    return (1.-smoothstep(.046,.094,length(d*vec2(1.,1.9/flip))))*step(seed,density);
}
vec3 sfSakura(vec2 p,float a,float t) {
    vec2 sun=vec2(a*.19,.53);
    vec3 c=sfSky(p,vec3(.49,.40,.68),vec3(.97,.70,.71),sun,vec3(.18,.14,.091),.76);
    c=mix(c,vec3(.997,.88,.79),sfDisk(p,sun,.112)*.68);
    c=mix(c,vec3(.69,.43,.57),sfGround(p,.44,.22,5.,12.));
    c=mix(c,vec3(.59,.34,.52),sfGround(p,.31,.22,7.,21.));
    c=mix(c,vec3(.29,.19,.38),sfGround(p,.14,.27,5.,30.));
    float mistHeight=(p.y-.32+.027*sin(p.x*5.-t*.77))*8.;
    float haze=exp(-mistHeight*mistHeight);
    c=mix(c,vec3(.99,.70,.75),haze*.27);
    c=mix(c,vec3(.98,.75,.86),sfPetals(p,t,20.,.076,.70)*.53);

    for(int i=0;i<4;i++){
        float n=float(i), seed=sfHash(vec2(n,4.));
        float x=(n/3.-.5)*a;
        float side=mod(n,2.)<1. ? 1. : -1.;
        vec2 root=vec2(x+side*a*.05,-.06);
        vec2 fork=vec2(x+side*a*.085,.47+seed*.09);
        vec2 tip=vec2(x+side*a*.145+.015*sin(t*1.34+n),.72+seed*.14);
        vec2 twig=vec2(tip.x-side*a*.18,.75-seed*.10)+vec2(.012*sin(t*1.5+n),0.);
        float branch=max(sfLine(p,root,fork,.019+seed*.008),max(sfLine(p,fork,tip,.012),sfLine(p,fork,twig,.008)));
        c=mix(c,mix(vec3(.25,.125,.25),vec3(.46,.24,.35),seed),branch);
        vec2 crown=(p-mix(twig,tip,.55))/vec2(a*.22,.21+seed*.045);
        float petalNoise=sfNoise(p*34.+vec2(n*17.,sin(t*.87+n)*.36));
        float rim=length(crown)+.37*(petalNoise-.5)+.12*sin(crown.x*11.+crown.y*4.);
        float coverage=1.-smoothstep(.92,1.03,rim);
        float bloom=sfNoise(p*76.+vec2(n*11.,cos(t*1.2+n)*.23));
        vec3 petals=mix(vec3(.55,.24,.46),vec3(.99,.68,.80),smoothstep(.18,.91,bloom*.66+petalNoise*.37+crown.y*.15));
        petals=mix(petals,vec3(1.,.81,.86),smoothstep(.60,.94,petalNoise)*.62);
        c=mix(c,petals,coverage);
    }
    float sunlight=pow(max(0.,sin(atan(p.y-sun.y,p.x-sun.x)*17.+t*.23)),6.);
    c+=vec3(.17,.094,.085)*sunlight*sfGlow(p,sun,.64);
    c=mix(c,vec3(1.,.70,.83),sfPetals(p,t,11.,.161,.84)*.90);
    c=mix(c,vec3(1.,.89,.90),sfPetals(p+vec2(.13,.2),t,7.,.237,.60)*.84);
    return c;
}
vec3 sfDune(vec2 p,float a,float t) {
    vec2 sun=vec2(a*.259,.68);
    vec3 c=sfSky(p,vec3(.291,.195,.291),vec3(.92,.60,.38),sun,vec3(.15,.09,.065),.66);
    float shimmer=sin(p.y*164.+t*3.2)*sin(p.x*15.-t*1.91);
    vec2 air=p+vec2(shimmer*.009,shimmer*.0015)*sfGlow(p,vec2(sun.x,.43),.39);
    c+=vec3(.17,.10,.046)*sfGlow(p,sun,.39);
    c=mix(c,vec3(.99,.81,.53),sfDisk(air,sun,.093));
    float farDune=sfGround(air,.38,.22,3.2,2.);
    float midDune=sfGround(p,.26,.30,4.6,21.);
    c=mix(c,mix(vec3(.53,.28,.30),vec3(.79,.49,.36),smoothstep(.15,.48,p.y)),farDune);
    c=mix(c,mix(vec3(.53,.27,.25),vec3(.85,.50,.28),smoothstep(.06,.39,p.y)),midDune);
    float dune=sfGround(p,.17,.30,4.,36.);
    float wind=pow(.5+.5*sin(p.y*67.+p.x*8.+t*2.4+3.*sfNoise(p*8.+vec2(-t*.67,0))),13.);
    c=mix(c,mix(vec3(.40,.19,.20),vec3(.82,.47,.27),smoothstep(0.,.28,p.y))+vec3(.16,.08,.043)*wind,dune);
    float crest=clamp(farDune-sfGround(air+vec2(0.,.008),.38,.22,3.2,2.),0.,1.);
    c+=vec3(.23,.14,.063)*crest*(1.-midDune);
    float dust=sfNoise(p*vec2(4.,27.)-vec2(t*.77,0.))*.7+sfNoise(p*vec2(9.,67.)-vec2(t*1.5,0.))*.3;
    float banks=exp(-abs(p.y-.31-.053*sin(p.x*3.+1.))*9.);
    c=mix(c,vec3(.96,.65,.43),smoothstep(.44,.88,dust)*banks*.42);
    vec2 grains=(p+vec2(-t*.23,-t*.013))*vec2(19.,32.);
    vec2 cell=floor(grains);
    float seed=sfHash(cell);
    vec2 d=(fract(grains)-vec2(seed,sfHash(cell+9.)))*vec2(.42,3.7);
    float sparks=(1.-smoothstep(.047,.12,length(d)))*step(.35,seed);
    return c+vec3(.29,.18,.081)*sparks*(1.-smoothstep(.19,.60,p.y))*(.5+.5*banks);
}
vec3 sfGlacier(vec2 p,float a,float t) {
    vec2 origin=vec2(a*.18,.46);
    vec3 c=sfSky(p,vec3(.066,.169,.294),vec3(.171,.414,.53),origin,vec3(.20,.43,.48),.70);
    if(p.y<.42)c=sfWater(p,.42,t,vec3(.048,.145,.23),vec3(.191,.45,.50),origin.x,vec3(.40,.57,.59));
    vec2 d=p-origin;
    float opening=max(abs(d.x)*1.18+abs(d.y*.54),abs(d.y)*.89+abs(d.x*.32));
    vec2 tile=vec2(floor(d.x*8.+d.y*4.),floor(d.y*10.-d.x*2.));
    float crystal=smoothstep(.35,.53,opening+.084*sfHash(tile));
    vec3 face=mix(vec3(.059,.171,.314),vec3(.21,.49,.57),sfHash(tile+7.));
    face+=vec3(.075,.19,.22)*pow(.5+.5*sin(d.y*34.+d.x*14.+t*2.15),8.)*sfGlow(p,origin,.68);
    return mix(c,face,crystal);
}
float sfHexagram(vec2 p, vec2 center, float radius, float width) {
    vec2 q=p-center;
    vec2 a=vec2(0.,radius), b=vec2(-.866*radius,-.50*radius), c=vec2(.866*radius,-.50*radius);
    float triangle=max(sfLine(q,a,b,width),max(sfLine(q,b,c,width),sfLine(q,c,a,width)));
    return max(triangle,max(sfLine(q,-a,-b,width),max(sfLine(q,-b,-c,width),sfLine(q,-c,-a,width))));
}
vec3 sfIsraelFlight(vec3 c, vec2 p, float a, float t, float index) {
    float time=mod(t+index*2.15,7.7+index*.8);
    vec2 end=vec2(a*mix(-.075,.392,index),mix(.465,.487,index));
    vec2 start=vec2(a*mix(-.39,.53,index),mix(.89,.82,index));
    if(time<3.4) {
        float u=time/3.4;
        vec2 head=mix(start,end,u*(.62+.38*u));
        vec2 dir=normalize(end-start), side=vec2(-dir.y,dir.x);
        vec2 q=p-head;
        float x=dot(q,dir), y=abs(dot(q,side));
        if(x>-.24&&x<.045&&y<.061) {
            float opacity=smoothstep(.04,.40,time);
            for(int j=0;j<5;j++) {
                float fade=float(j)/4.;
                vec2 puff=head-dir*(.047+fade*.16)+side*sin(t*4.+fade*6.)*fade*.014;
                float haze=sfGlow(p,puff,.012+fade*.018)*(.29-.23*fade);
                c=mix(c,vec3(.30,.39,.45),haze*opacity);
            }
            float hull=sfRect(vec2(x,y),vec2(-.008,0.),vec2(.033,.008));
            float wings=step(-.032,x)*(1.-smoothstep(.0,.002,max(x-.022,y-.046+max(0.,x+.029)*.92)));
            c=mix(c,vec3(.123,.193,.275),max(hull,wings)*opacity);
            c=mix(c,vec3(.72,.80,.83),sfLine(p,head-dir*.022,head+dir*.028,.0014)*opacity*.82);
            c+=vec3(.63,.25,.06)*sfGlow(p,head-dir*.040,.018)*opacity;
        }
    } else if(time<5.35 && distance(p,end)<.29) {
        float s=time-3.4;
        vec2 q=p-end;
        float heat=1.-smoothstep(.05,.70,s);
        float ring=1.-smoothstep(.0015,.007,abs(length(q)-(.021+s*.193)));
        c+=vec3(.90,.47,.14)*sfGlow(p,end,.057+s*.06)*heat;
        c=mix(c,vec3(1.,.72,.34),ring*heat*.44);
        for(int j=0;j<9;j++) {
            float n=float(j);
            float angle=n*2.39996+index;
            vec2 dir=vec2(cos(angle),sin(angle));
            float seed=sfHash(vec2(n,index));
            vec2 mote=end+dir*(.012+s*(.068+seed*.12))-vec2(0.,s*s*.028);
            c+=vec3(1.,.51,.12)*sfLine(p,mote-dir*.013,mote,.0023)*heat;
            vec2 puff=end+dir*(.016+s*(.022+seed*.032))+vec2(0.,s*.032);
            float smoke=smoothstep(0.,.17,s)*(1.-smoothstep(.65,1.95,s));
            c=mix(c,vec3(.23,.27,.32),sfGlow(p,puff,.019+s*.023)*smoke*.21);
        }
        c=mix(c,vec3(1.,.91,.73),sfDisk(p,end,.022+s*.04)*heat*.94);
    }
    return c;
}
vec3 sfIsrael(vec2 p, float a, float t) {
    vec2 emblem=vec2(a*.176,.675+.021*sin(t*1.32));
    vec3 c=sfSky(p,vec3(.316,.607,.85),vec3(.89,.93,.92),vec2(-a*.22,.64),vec3(.09,.064,.016),.73);
    c=sfCloudDeck(c,p,a,t*.88,vec3(.98,.98,.96),vec3(.65,.78,.88),.63,.26);
    float shore=.34+.014*sin(p.x*6.);
    if(p.y<shore)c=sfWater(p,shore,t,vec3(.042,.221,.386),vec3(.29,.67,.73),emblem.x,vec3(.55,.44,.40));

    float coastal=1.-smoothstep(.0,.018,abs(p.y-shore));
    c=mix(c,vec3(.73,.79,.73),coastal*.39);
    for(int i=0;i<7;i++){
        float n=float(i), h=.018+.033*sfHash(vec2(n,7.));
        vec2 x=vec2(a*(.25+n*.033),.349+h);
        c=mix(c,vec3(.66,.61,.48)+vec3(.22,.24,.25)*sfHash(vec2(n,16.)),sfRect(p,x,vec2(.027,h)));
        c=mix(c,vec3(.88,.82,.68),sfRect(p,x+vec2(0.,h),vec2(.030,.0034)));
    }

    for(int i=0;i<2;i++){
        float n=float(i);
        float y=.55+.25*n+.047*sin(p.x*4.1-t*1.49+n*.43)+.027*sin(p.x*2.6+t*.97);
        float trail=1.-smoothstep(.014,.023,abs(p.y-y));
        vec3 ribbon=mix(vec3(.09,.34,.65),vec3(.39,.66,.87),.45+.45*sin(p.x*5.4-t*1.5+n));
        c=mix(c,ribbon,trail*(.13+.45*sfGlow(p,vec2(a*.12,y),a*.68)));
        c+=vec3(.13,.18,.22)*exp(-abs(p.y-y-.023)*160.)*.41;
    }
    c=sfIsraelFlight(c,p,a,t,0.);
    c=sfIsraelFlight(c,p,a,t,1.);
    c+=vec3(.075,.115,.16)*sfGlow(p,emblem,.252);
    c=mix(c,vec3(.95,.98,1.),sfDisk(p,emblem,.104)*.96);
    c=mix(c,vec3(.60,.77,.89),1.-smoothstep(.0012,.0039,abs(length(p-emblem)-.102)));
    c=mix(c,vec3(.06,.275,.578),sfHexagram(p,emblem,.073,.0040));
    return c;
}
vec3 paintStarfall(vec2 uv, float aspect, float t, int style) {
    vec2 p=vec2((uv.x-.5)*aspect,uv.y);
    vec3 c;
    if(style==1)c=sfAurora(p,aspect,t,1.);
    else if(style==2)c=sfNebula(p,aspect,t);
    else if(style==3||style==15)c=sfGlass(p,aspect,t);
    else if(style==4||style==17)c=sfDune(p,aspect,t);
    else if(style==7)c=sfAero(p,aspect,t);
    else if(style==8)c=sfDream(p,aspect,t);
    else if(style==9)c=sfWeird(p,aspect,t);
    else if(style==10)c=sfBlocks(p,aspect,t);
    else if(style==11)c=sfWinter(p,aspect,t);
    else if(style==12)c=sfMidnight(p,aspect,t);
    else if(style==13)c=sfSpace(p,aspect,t,true);
    else if(style==14)c=sfGraphite(p,t);
    else if(style==16)c=sfSakura(p,aspect,t);
    else if(style==18)c=sfGlacier(p,aspect,t);
    else if(style==19)c=sfIsrael(p,aspect,t);
    else c=sfSpace(p,aspect,t,false);
    float paper=sfHash(floor(vec2(p.x*530.,p.y*450.)))-.5;
    float vignette=1.-.16*smoothstep(.25,.78,length((uv-.5)*vec2(1.,.92)));
    return clamp(c*vignette+paper*.021,0.,1.);
}

