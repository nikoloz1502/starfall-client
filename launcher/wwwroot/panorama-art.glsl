// Starfall's procedural scenes, shared by WebGL (launcher) and OpenGL (Minecraft 1.21.11).
// p.x is centered and measured in screen heights. p.y runs from ground (0) to sky (1).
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
float sfFbm(vec2 p) {
    float v=0., a=.52;
    mat2 rot=mat2(.8,-.6,.6,.8);
    for(int i=0;i<4;i++){
        v+=a*sfNoise(p);
        p=rot*p*2.04+vec2(7.3,4.1);
        a*=.5;
    }
    return v;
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
    return mix(horizon,top,smoothstep(.15,1.0,p.y))+light*sfGlow(p,sun,radius);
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
    // Layer 1: fine twinkling colored stars
    vec2 g=p*58., id=floor(g);
    float rnd=sfHash(id);
    vec2 delta=fract(g)-vec2(sfHash(id+7.),sfHash(id+19.));
    float size=.028+rnd*.036;
    float star=(1.-smoothstep(size,size+.058,length(delta)))*step(rnd,density);
    float pulse=.38+.62*pow(.5+.5*sin(t*(1.4+rnd*18.)+rnd*70.),1.7);
    vec3 tint=mix(vec3(.74,.86,1.),vec3(1.,.90,.78),sfHash(id+31.));
    c+=tint*star*pulse;
    // Layer 2: sparse hero stars with crisp diffraction spikes
    vec2 g2=p*16., id2=floor(g2);
    float r2=sfHash(id2+53.);
    if(r2<density*.28){
        vec2 d2=fract(g2)-(.2+.6*vec2(sfHash(id2+11.),sfHash(id2+29.)));
        float core=exp(-dot(d2,d2)*260.);
        float crossH=exp(-abs(d2.y)*110.)*exp(-abs(d2.x)*14.);
        float crossV=exp(-abs(d2.x)*110.)*exp(-abs(d2.y)*14.);
        float tw=.55+.45*sin(t*(1.8+r2*8.)+r2*40.);
        vec3 hc=mix(vec3(.72,.90,1.),vec3(1.,.86,.95),sfHash(id2+71.));
        c+=hc*(core+(crossH+crossV)*.32)*tw*.85;
    }
    return c;
}
vec3 sfWater(vec2 p,float h,float t, vec3 deep,vec3 nearHorizon, float center, vec3 light) {
    float d=max(0.,h-p.y);
    float perspective=.13+sqrt(d)*1.9;
    float phase=d*98.-t*3.1+sin(p.x*(22./perspective)+d*46.+t*1.35)*1.55;
    float glint=pow(.5+.5*cos(phase),10.);
    float pattern=.5+.5*sin(p.x*19.+d*12.5+t*1.25);
    float shaft=exp(-abs(p.x-center+.042*sin(d*27.-t*1.7))/(.075+d*.72));
    return mix(nearHorizon,deep,smoothstep(0.,.52,d))+light*glint*(.14+shaft*.76)*pattern;
}

// =========================================================================
// IMPROVED: Deep Space (Ringed Planet & Event Horizon Black Hole)
// =========================================================================
vec3 sfSpace(vec2 p,float a,float t,bool black) {
    vec2 q=p-vec2(a*.165,.55);
    float b=black ? .148 : .188;
    vec3 c=black
        ? mix(vec3(.004,.006,.014),vec3(.018,.024,.052),sfGlow(p,vec2(a*.165,.55),.78))
        : sfSky(p,vec3(.014,.020,.072),vec3(.058,.048,.145),vec2(a*.30,.48),vec3(.20,.11,.34),.92);

    // Subtle diagonal Milky Way galactic dust ribbon
    float galDiag=(p.y-.48)-p.x*.34;
    float galBand=exp(-galDiag*galDiag*7.5);
    float galDust=sfFbm(p*4.4+vec2(t*.02,-t*.015));
    c+=(black ? vec3(.08,.16,.34) : vec3(.19,.14,.38))*galBand*smoothstep(.28,.82,galDust)*(black ? .55 : .72);
    c=sfStarSky(c,p,t,black?.18:.30);

    float arc=q.x*.20+q.y;
    vec2 ringP=vec2(q.x,arc*3.15);
    float phi=atan(ringP.y,ringP.x);
    float ring=length(ringP);
    float edge=smoothstep(b*1.12,b*1.20,ring)*(1.-smoothstep(b*2.12,b*2.26,ring));
    float filament=.46+.54*sin(ring*295.+2.2*sin(phi*5.-t*2.1));
    float swirl=.55+.45*cos(phi*3.-t*(black?2.8:1.5)+ring*14.);
    vec3 rim=black
        ? mix(vec3(.34,.74,1.),vec3(1.,.64,.30),smoothstep(b*1.2,b*2.05,ring))
        : mix(vec3(.66,.78,1.),vec3(.88,.68,.98),smoothstep(b*1.15,b*2.0,ring));
    vec3 rings=rim*edge*(.26+.52*filament)*swirl;

    // Gravitational lensing halo around black hole
    if (black) {
        float r=length(q);
        float lensHalo=exp(-abs(r-b*1.16)*42.)*(.55+.45*cos(atan(q.y,q.x)*2.-t*1.4));
        c+=vec3(.55,.82,1.)*lensHalo*.95;
        c+=vec3(.96,.62,.28)*exp(-abs(r-b*1.04)*65.)*.75;
    }

    c+=rings;
    if (!black) {
        vec2 moon=vec2(-a*.27,.72);
        float mMask=sfDisk(p,moon,.036);
        c+=vec3(.30,.46,.78)*sfGlow(p,moon,.11)*.42;
        c=mix(c,vec3(.68,.78,.96)*(1.-.58*smoothstep(-.022,.028,p.x-moon.x)),mMask);
    }

    float center=sfDisk(q,vec2(0),b);
    vec3 face=vec3(.003,.004,.010);
    if (!black) {
        float n1=sfFbm(vec2(q.x*5.5+t*.16,q.y*16.));
        float bands=.5+.5*sin(q.y*82.+n1*3.4);
        float shade=.26+.74*clamp(-q.x*2.5+q.y*.65+.72,0.,1.);
        vec3 baseCol=mix(vec3(.13,.19,.42),vec3(.52,.58,.92),bands*.82);
        baseCol=mix(baseCol,vec3(.84,.68,.96),smoothstep(.65,.92,n1)*.32);
        float fresnel=pow(clamp(length(q)/b,0.,1.),3.4);
        face=baseCol*shade+vec3(.45,.72,1.)*fresnel*.55;
    }
    c=mix(c,face,center);
    c+=rings*step(arc,0.)*center;
    // Crisp atmospheric/photon rim
    c+=rim*(1.-smoothstep(.0015,.009,abs(length(q)-b)))*(.18+.48*max(0.,cos(atan(q.y,q.x)+t*.42)));

    // Twin graceful shooting meteors
    for(int m=0;m<2;m++){
        float mf=fract(t*(.14+float(m)*.05)+float(m)*.47);
        vec2 tip=vec2(-a*.42+mf*a*.86,.86-float(m)*.14-mf*.24);
        c+=vec3(.85,.92,1.)*sfLine(p,tip-vec2(.115,-.034),tip,.0016)*sin(mf*PI)*.82;
    }
    return c;
}

// =========================================================================
// IMPROVED: Midnight Lighthouse Ocean
// =========================================================================
vec3 sfMidnight(vec2 p,float a,float t) {
    vec2 moon=vec2(.27*a,.78);
    vec3 c=sfSky(p,vec3(.010,.024,.082),vec3(.135,.255,.410),moon,vec3(.22,.32,.48),.56);
    c=sfStarSky(c,p,t,.24);
    // Soft moonlit night clouds
    float cl=sfFbm(vec2(p.x*2.4+t*.035,p.y*5.2));
    c=mix(c,vec3(.16,.28,.45),smoothstep(.52,.82,cl)*smoothstep(.38,.66,p.y)*.42);
    if(p.y>.38) {
        c+=vec3(.30,.46,.72)*sfGlow(p,moon,.22)*.55;
        c=mix(c,vec3(.93,.96,1.),sfDisk(p,moon,.074));
        c=mix(c,vec3(.66,.75,.88),sfDisk(p,moon+vec2(.022,-.024),.020)*.38);
        c=mix(c,vec3(.70,.78,.90),sfDisk(p,moon+vec2(-.024,.016),.014)*.28);
    } else {
        c=sfWater(p,.38,t,vec3(.009,.042,.092),vec3(.078,.205,.345),moon.x,vec3(.42,.72,.96));
    }
    vec2 tower=vec2(a*.106,.48);
    float beamAngle=sin(t*1.05)*.82;
    vec2 dir=vec2(cos(beamAngle),sin(beamAngle)*.42);
    vec2 ray=p-tower;
    float beam=1.-smoothstep(.012,.045+length(ray)*.13,abs(ray.x*dir.y-ray.y*dir.x));
    float reach=(1.-smoothstep(0.,1.05,length(ray)))*smoothstep(0.,.032,dot(ray,dir));
    c+=vec3(.92,.68,.34)*beam*reach*.56;
    c+=vec3(1.,.78,.42)*sfGlow(p,tower,.10)*.58;
    // Tower silhouette & sunlit rim
    c=mix(c,vec3(.020,.042,.082),sfRect(p,tower+vec2(0,-.095),vec2(.021,.094)));
    c=mix(c,vec3(.34,.50,.66),sfRect(p,tower+vec2(-.009,-.087),vec2(.006,.082)));
    c=mix(c,vec3(1.,.82,.48),sfRect(p,tower,vec2(.023,.012)));
    c=mix(c,vec3(.026,.054,.095),sfRect(p,tower+vec2(0,.019),vec2(.029,.006)));
    float land=.31+.052*exp(-abs(p.x-tower.x)*7.8)+.012*sin(p.x*32.);
    c=mix(c,vec3(.018,.036,.068),step(p.y,land)*(1.-smoothstep(.15,.28,abs(p.x-tower.x))));
    return c;
}

// =========================================================================
// IMPROVED: Graphite Carbon Forge
// =========================================================================
vec3 sfGraphite(vec2 p, float t) {
    vec3 c=sfSky(p,vec3(.040,.048,.062),vec3(.135,.152,.175),vec2(.30,.46),vec3(.16,.17,.22),.80);
    // Diagonal brushed titanium + subtle carbon micro-weave
    vec2 q=p+vec2(p.y*.42,0);
    float panel=fract(q.x*3.4);
    float edge=smoothstep(.03,.22,panel)*(1.-smoothstep(.75,1.,panel));
    float weave=.94+.06*sin(p.x*160.+p.y*160.)*sin(p.x*160.-p.y*160.);
    c*=(.56+.42*edge)*weave;
    // Soft sweeping platinum sheen wave
    float sheen=exp(-abs(p.x*.65+p.y-.72-.22*sin(t*.55))*8.5);
    c+=vec3(.22,.27,.36)*sheen*.55;
    // Architectural beam & warm forge ember line
    c=mix(c,vec3(.068,.082,.100),sfRect(p,vec2(0,.24),vec2(2.,.038)));
    c+=vec3(.92,.44,.16)*sfGlow(p,vec2(.29,.29),.36)*(.58+.24*sin(t*2.5));
    c=mix(c,vec3(1.,.64,.32),sfRect(p,vec2(.31,.242),vec2(.24,.009)));
    for(int i=0;i<22;i++){
        float n=float(i), seed=sfHash(vec2(n,12.));
        float age=fract(seed+t*(.34+seed*.32));
        vec2 s=vec2(.32+(seed-.48)*age*.86,.26+age*(.26+seed*.46)-age*age*.17);
        c+=vec3(1.,.54,.18)*sfLine(p,s,s-vec2((seed-.48)*.022,.028),.0015)*(1.-age)*.92;
    }
    return c;
}

// =========================================================================
// IMPROVED: Amethyst Cosmic Nebula
// =========================================================================
vec3 sfNebula(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.032,.014,.082),vec3(.105,.036,.165),vec2(.16*a,.52),vec3(.24,.08,.30),.92);
    float f1=sfFbm(p*3.1+vec2(-t*.11,t*.05));
    float f2=sfFbm(p*6.2+vec2(f1*1.9,-t*.13));
    float clouds=f1*.48+f2*.52;
    vec3 nebA=vec3(.22,.28,.72);
    vec3 nebB=vec3(.74,.20,.58);
    vec3 nebC=vec3(.96,.62,.42);
    vec3 nebCol=mix(nebA,nebB,smoothstep(.25,.75,f1));
    nebCol=mix(nebCol,nebC,smoothstep(.62,.92,f2)*.48);
    c+=nebCol*smoothstep(.26,.82,clouds)*.92;
    // Luminous plasma filaments
    float strand=sin(p.y*16.+p.x*5.2+f1*4.2-t*.75);
    c+=vec3(.48,.22,.78)*pow(.5+.5*strand,5.)*sfGlow(p,vec2(a*.12,.52),.88)*.52;
    c=sfStarSky(c,p,t,.28);
    return c;
}

// =========================================================================
// IMPROVED: Liquid Glass Waves (Vibrant iOS 26 refraction backdrop)
// =========================================================================
vec3 sfGlass(vec2 p,float a,float t) {
    vec3 c=mix(vec3(.055,.16,.34),vec3(.025,.075,.18),smoothstep(0.,1.,p.y));
    c+=vec3(.18,.56,.88)*sfGlow(p,vec2(-a*.28,.76),.88);
    c+=vec3(.44,.22,.76)*sfGlow(p,vec2(a*.30,.24),.82);
    c+=vec3(.14,.74,.78)*sfGlow(p,vec2(0.,.52),.65)*.55;
    for(int i=0;i<5;i++){
        float n=float(i);
        float fold=.18+n*.165+.09*sin(p.x*2.9+t*(.48+n*.08)+n*.85)+.03*cos(p.x*5.6-t*.35+n)+p.x*(.20-n*.025);
        float d=p.y-fold;
        vec3 tint=mix(vec3(.14,.58,.86),vec3(.68,.46,.96),n*.24);
        tint=mix(tint,vec3(.28,.86,.92),.5+.5*sin(p.x*2.2+t*.4+n));
        c=mix(c,tint,smoothstep(-.12,.02,d)*(1.-smoothstep(.02,.18,d))*.46);
        // Prismatic bright refraction edge along each silk wave
        float caustic=exp(-abs(d)*95.)*(.52+.34*sin(p.x*6.5+t*1.5+n));
        c+=mix(vec3(.65,.92,1.),vec3(1.,.86,.98),n*.22)*caustic;
    }
    return c;
}

// =========================================================================
// UNTOUCHED: Frutiger Aero (style == 7)
// =========================================================================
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

// =========================================================================
// IMPROVED: Dreamcore (God rays, lush clouds, luminous doorway & sparkles)
// =========================================================================
vec3 sfDream(vec2 p,float a,float t) {
    vec2 sun=vec2(-a*.26,.79);
    vec3 c=sfSky(p,vec3(.38,.56,.88),vec3(.96,.80,.86),sun,vec3(.22,.20,.26),.78);
    // Ethereal soft god rays fanning from upper sky
    float rayAng=atan(p.y-sun.y,p.x-sun.x);
    float rays=pow(.5+.5*sin(rayAng*14.+t*.22),4.)*sfGlow(p,sun,.85);
    c+=vec3(.26,.22,.28)*rays*.65;
    c=mix(c,vec3(1.,.96,.90),sfDisk(p,sun,.066));
    c=sfCloudDeck(c,p,a,t*.62,vec3(1.,.96,.96),vec3(.78,.76,.92),.50,.32);
    float h=.258+.022*sin(p.x*3.2);
    c=mix(c,mix(vec3(.32,.56,.52),vec3(.70,.78,.66),smoothstep(0.,.30,p.y)),step(p.y,h));
    c=mix(c,vec3(.96,.90,.92),exp(-abs(p.y-h)*34.)*.52);
    for(int i=0;i<12;i++){
        float f=float(i)/12.;
        vec2 x=vec2(a*(.091+f*.214),.264+f*.327);
        float w=.061-f*.030;
        c=mix(c,vec3(.82,.80,.93),sfRect(p,x,vec2(w,.011)));
        c=mix(c,vec3(1.,.97,.94),sfRect(p,x+vec2(0,.011),vec2(w,.004)));
    }
    vec2 door=vec2(a*.025,.32);
    c+=vec3(.36,.20,.28)*sfGlow(p,door,.16)*(.75+.25*sin(t*1.6));
    c=mix(c,vec3(.56,.28,.50),sfRect(p,door,vec2(.036,.066)));
    c=mix(c,vec3(1.,.76,.80),sfRect(p,door+vec2(-.004,.003),vec2(.027,.058)));
    c=mix(c,vec3(1.,.95,.84),sfRect(p,door+vec2(.014,0),vec2(.010,.056)));
    float mist=sfFbm(vec2(p.x*4.2+t*.32,p.y*16.))*exp(-abs(p.y-.30)*20.);
    c=mix(c,vec3(1.,.94,.95),mist*.52);
    c=sfStarSky(c,p,t,.10);
    return c;
}

// =========================================================================
// IMPROVED: Weirdcore (Atmospheric liminal twilight + horizon glow & CRT)
// =========================================================================
vec3 sfWeird(vec2 p,float a,float t) {
    vec3 c=sfSky(p,vec3(.18,.26,.30),vec3(.56,.58,.48),vec2(a*.18,.64),vec3(.14,.10,.08),.82);
    float cl=sfFbm(vec2(p.x*2.2+t*.09,p.y*4.5));
    c=mix(c,vec3(.68,.65,.55),smoothstep(.45,.80,cl)*smoothstep(.38,.78,p.y)*.38);
    c=sfCloudDeck(c,p,a,t*.85,vec3(.74,.68,.58),vec3(.44,.46,.42),.53,.20);
    float grass=sfGround(p,.39,.032,4.,14.);
    c=mix(c,mix(vec3(.12,.19,.16),vec3(.42,.47,.32),smoothstep(.05,.39,p.y)),grass);
    c+=vec3(.11,.08,.04)*grass*pow(sfFbm(vec2(p.x*4.2-t*.45,p.y*18.)),1.7);
    // Eerie warm beacon pulsing softly on the distant horizon
    c+=vec3(.88,.42,.36)*sfGlow(p,vec2(-a*.16,.40),.14)*(.45+.35*sin(t*1.8));
    vec2 previous=vec2(0);
    for(int i=0;i<7;i++){
        float n=float(i), shrink=pow(.66,n);
        float x=a*(.32-.47*shrink), base=.4-.25*shrink, peak=base+.49*shrink;
        float pole=sfLine(p,vec2(x,base),vec2(x,peak),.009*shrink+.0009);
        pole=max(pole,sfLine(p,vec2(x-.064*shrink,peak-.025*shrink),vec2(x+.064*shrink,peak-.025*shrink),.004*shrink));
        c=mix(c,vec3(.14,.18,.16),pole);
        vec2 post=vec2(x,peak-.021*shrink);
        if(i>0&&p.x>previous.x&&p.x<post.x){
            float f=(p.x-previous.x)/(post.x-previous.x);
            float bend=mix(previous.y,post.y,f)-sin(f*PI)*.024*shrink;
            c=mix(c,vec3(.16,.20,.17),1.-smoothstep(.001,.0024,abs(p.y-bend)));
        }
        previous=post;
    }
    vec2 s=vec2(a*.235,.25);
    float swing=sin(t*2.1)*.082;
    float frame=sfLine(p,s+vec2(-.09,0),s+vec2(-.06,.19),.0036);
    frame=max(frame,sfLine(p,s+vec2(.09,0),s+vec2(.058,.19),.0036));
    frame=max(frame,sfLine(p,s+vec2(-.06,.19),s+vec2(.058,.19),.0040));
    frame=max(frame,sfLine(p,s+vec2(-.030,.187),s+vec2(swing-.025,.037),.0017));
    frame=max(frame,sfLine(p,s+vec2(.030,.187),s+vec2(swing+.025,.037),.0017));
    c=mix(c,vec3(.14,.18,.16),frame);
    c=mix(c,vec3(.68,.26,.22),sfRect(p,s+vec2(swing,.036),vec2(.031,.005)));
    float scan=exp(-abs(p.y-fract(t*.35))*38.);
    return c*(.965+.035*cos(p.y*720.))+vec3(.10,.08,.07)*scan;
}

// =========================================================================
// UNTOUCHED: Minecraft Weirdcore (style == 10)
// =========================================================================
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

// =========================================================================
// IMPROVED: Polar Aurora & Arctic Mirror Lake
// =========================================================================
vec3 sfAurora(vec2 p,float a,float t,float night) {
    float horizon=.32;
    vec3 c=sfSky(p,vec3(.010,.032,.088),vec3(.078,.205,.285),vec2(.22*a,.49),vec3(.06,.16,.18),.92);
    c=sfStarSky(c,p,t,.32);
    for(int i=0;i<4;i++){
        float n=float(i);
        float line=.50+n*.10+.078*sin(p.x*4.4+t*(.62+n*.12)+n*1.6)+.042*sin(p.x*8.5-t*.56+n);
        float y=p.y-horizon;
        float upper=y>0. ? p.y : horizon-y*.96;
        float d=upper-line;
        float fold=smoothstep(-.052,.002,d)*exp(-max(0.,d)*9.2);
        float fibers=.50+.50*sin(p.x*34.+sin(p.x*10.-t*1.4)*1.7+n);
        vec3 col1=mix(vec3(.14,.90,.62),vec3(.22,.62,.95),n*.30);
        vec3 col2=vec3(.52,.28,.88);
        vec3 glow=mix(col1,col2,smoothstep(.04,.24,d));
        c+=glow*fold*fibers*(y>0.? .88 : .58)*night;
    }
    float farRidge=sfGround(p,.37,.16,6.5,4.)*smoothstep(.30,.325,p.y);
    float ridge=sfGround(p,.345,.19,8.5,9.)*smoothstep(.294,.321,p.y);
    c=mix(c,vec3(.042,.105,.168),farRidge);
    c=mix(c,vec3(.026,.068,.120),ridge);
    if(p.y<horizon){
        vec3 lake=sfWater(p,horizon,t,vec3(.012,.044,.095),vec3(.062,.155,.245),.16*a,vec3(.24,.64,.58));
        c=mix(c,lake,.54);
    }
    return c;
}

// =========================================================================
// IMPROVED: Festive Winter Village & Dual-Depth Snowfall
// =========================================================================
vec3 sfWinter(vec2 p,float a,float t) {
    vec3 c=sfAurora(p,a,t,.34);
    vec2 moon=vec2(a*.23,.78);
    c+=vec3(.32,.42,.62)*sfGlow(p,moon,.18)*.48;
    c=mix(c,vec3(.94,.95,.88),sfDisk(p,moon,.050));
    c=mix(c,vec3(.16,.25,.38),sfGround(p,.34,.14,5.,38.));
    c=mix(c,mix(vec3(.14,.24,.36),vec3(.58,.68,.78),smoothstep(.04,.35,p.y)),sfGround(p,.20,.065,6.,64.));
    for(int i=0;i<3;i++){
        float n=float(i);
        vec2 base=vec2(a*(.065+n*.107),.237+n*.034);
        c=mix(c,vec3(.14,.085,.105),sfRect(p,base,vec2(.058,.033)));
        float roof=step(p.y,base.y+.094-abs(p.x-base.x)*.93)*step(base.y+.027,p.y);
        c=mix(c,vec3(.82,.87,.92),roof);
        float win=max(sfRect(p,base+vec2(.027,-.001),vec2(.008,.010)),sfRect(p,base+vec2(-.025,-.001),vec2(.008,.010)));
        c+=vec3(1.,.72,.30)*sfGlow(p,base,.075)*.22;
        c=mix(c,vec3(1.,.74,.34)*(.86+.14*sin(t*1.6+n)),win);
    }
    vec2 tree=vec2(a*.304,.18);
    for(int i=0;i<4;i++){
        float n=float(i);
        vec2 d=p-tree-vec2(0,.07*n);
        float pine=step(0.,d.y)*step(d.y,.148-abs(d.x)*(1.45+n*.18));
        c=mix(c,vec3(.075,.215,.175)+vec3(.018,.026,.024)*n,pine);
        vec3 bulbCol=mod(n,2.)<1. ? vec3(1.,.78,.28) : vec3(1.,.36,.42);
        c+=bulbCol*sfGlow(p,tree+vec2(sin(n*2.7)*.057,.045+n*.071),.024)*(.55+.45*sin(t*3.2+n*1.7));
    }
    // Star topper on festive tree
    c+=vec3(1.,.90,.46)*sfGlow(p,tree+vec2(0.,.355),.032)*(.75+.25*sin(t*4.));
    for(int i=0;i<26;i++){
        float n=float(i), seed=sfHash(vec2(n,24.));
        vec2 flake=vec2((sfHash(vec2(n,5.))-.5)*a+.048*sin(n+t*.82),1.05-fract(seed+t*(.08+.15*seed))*1.12);
        c=mix(c,vec3(.92,.96,1.),sfDisk(p,flake,.0016+seed*.0052)*(.48+seed*.42));
    }
    return c;
}

// =========================================================================
// IMPROVED: Sakura Blossom Dusk
// =========================================================================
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
    vec2 sun=vec2(a*.19,.54);
    vec3 c=sfSky(p,vec3(.34,.24,.56),vec3(.98,.66,.74),sun,vec3(.24,.15,.12),.78);
    c=sfStarSky(c,p,t,.10*smoothstep(.55,.95,p.y));
    c+=vec3(.30,.16,.20)*sfGlow(p,sun,.36);
    c=mix(c,vec3(1.,.90,.84),sfDisk(p,sun,.112)*.78);
    c=mix(c,vec3(.62,.37,.54),sfGround(p,.44,.22,5.,12.));
    c=mix(c,vec3(.50,.28,.48),sfGround(p,.31,.22,7.,21.));
    c=mix(c,vec3(.24,.15,.34),sfGround(p,.14,.27,5.,30.));
    float mistHeight=(p.y-.32+.027*sin(p.x*5.-t*.77))*8.;
    c=mix(c,vec3(1.,.74,.82),exp(-mistHeight*mistHeight)*.34);
    c=mix(c,vec3(.98,.76,.88),sfPetals(p,t,20.,.076,.70)*.58);

    for(int i=0;i<4;i++){
        float n=float(i), seed=sfHash(vec2(n,4.));
        float x=(n/3.-.5)*a;
        float side=mod(n,2.)<1. ? 1. : -1.;
        vec2 root=vec2(x+side*a*.05,-.06);
        vec2 fork=vec2(x+side*a*.085,.47+seed*.09);
        vec2 tip=vec2(x+side*a*.145+.015*sin(t*1.34+n),.72+seed*.14);
        vec2 twig=vec2(tip.x-side*a*.18,.75-seed*.10)+vec2(.012*sin(t*1.5+n),0.);
        float branch=max(sfLine(p,root,fork,.019+seed*.008),max(sfLine(p,fork,tip,.012),sfLine(p,fork,twig,.008)));
        c=mix(c,mix(vec3(.22,.10,.22),vec3(.42,.20,.32),seed),branch);
        vec2 crown=(p-mix(twig,tip,.55))/vec2(a*.22,.21+seed*.045);
        float petalNoise=sfNoise(p*34.+vec2(n*17.,sin(t*.87+n)*.36));
        float rim=length(crown)+.37*(petalNoise-.5)+.12*sin(crown.x*11.+crown.y*4.);
        float coverage=1.-smoothstep(.92,1.03,rim);
        float bloom=sfNoise(p*76.+vec2(n*11.,cos(t*1.2+n)*.23));
        vec3 petals=mix(vec3(.52,.20,.44),vec3(1.,.68,.84),smoothstep(.18,.91,bloom*.66+petalNoise*.37+crown.y*.15));
        petals=mix(petals,vec3(1.,.86,.92),smoothstep(.58,.92,petalNoise)*.68);
        c=mix(c,petals,coverage);
    }
    float sunlight=pow(max(0.,sin(atan(p.y-sun.y,p.x-sun.x)*17.+t*.23)),6.);
    c+=vec3(.22,.11,.12)*sunlight*sfGlow(p,sun,.68);
    c=mix(c,vec3(1.,.72,.86),sfPetals(p,t,11.,.161,.84)*.92);
    c=mix(c,vec3(1.,.91,.94),sfPetals(p+vec2(.13,.2),t,7.,.237,.60)*.86);
    return c;
}

// =========================================================================
// IMPROVED: Golden Desert Dunes
// =========================================================================
vec3 sfDune(vec2 p,float a,float t) {
    vec2 sun=vec2(a*.255,.69);
    vec3 c=sfSky(p,vec3(.22,.14,.28),vec3(.96,.58,.34),sun,vec3(.22,.12,.06),.70);
    c=sfStarSky(c,p,t,.12*smoothstep(.60,.96,p.y));
    float shimmer=sin(p.y*164.+t*3.2)*sin(p.x*15.-t*1.91);
    vec2 air=p+vec2(shimmer*.008,shimmer*.0014)*sfGlow(p,vec2(sun.x,.43),.40);
    c+=vec3(.24,.14,.05)*sfGlow(p,sun,.44);
    c=mix(c,vec3(1.,.86,.56),sfDisk(air,sun,.095));
    float farDune=sfGround(air,.38,.22,3.2,2.);
    float midDune=sfGround(p,.26,.30,4.6,21.);
    c=mix(c,mix(vec3(.48,.24,.28),vec3(.82,.50,.34),smoothstep(.15,.48,p.y)),farDune);
    c=mix(c,mix(vec3(.46,.22,.22),vec3(.88,.52,.26),smoothstep(.06,.39,p.y)),midDune);
    float dune=sfGround(p,.17,.30,4.,36.);
    float wind=pow(.5+.5*sin(p.y*67.+p.x*8.+t*2.4+3.*sfFbm(p*6.+vec2(-t*.55,0))),12.);
    c=mix(c,mix(vec3(.34,.15,.17),vec3(.86,.49,.26),smoothstep(0.,.28,p.y))+vec3(.20,.10,.05)*wind,dune);
    float crest=clamp(farDune-sfGround(air+vec2(0.,.008),.38,.22,3.2,2.),0.,1.);
    c+=vec3(.28,.17,.07)*crest*(1.-midDune);
    float dust=sfFbm(p*vec2(4.,22.)-vec2(t*.65,0.));
    float banks=exp(-abs(p.y-.31-.053*sin(p.x*3.+1.))*9.);
    c=mix(c,vec3(.98,.68,.44),smoothstep(.42,.85,dust)*banks*.46);
    vec2 grains=(p+vec2(-t*.23,-t*.013))*vec2(19.,32.);
    vec2 cell=floor(grains);
    float seed=sfHash(cell);
    vec2 d=(fract(grains)-vec2(seed,sfHash(cell+9.)))*vec2(.42,3.7);
    float sparks=(1.-smoothstep(.047,.12,length(d)))*step(.32,seed);
    return c+vec3(.34,.22,.09)*sparks*(1.-smoothstep(.19,.62,p.y))*(.5+.5*banks);
}

// =========================================================================
// IMPROVED: Arctic Crystal Glacier Cave
// =========================================================================
vec3 sfGlacier(vec2 p,float a,float t) {
    vec2 origin=vec2(a*.18,.47);
    vec3 c=sfSky(p,vec3(.036,.125,.255),vec3(.14,.42,.56),origin,vec3(.24,.52,.60),.74);
    c=sfStarSky(c,p,t,.20*smoothstep(.45,.90,p.y));
    if(p.y<.42)c=sfWater(p,.42,t,vec3(.028,.115,.21),vec3(.16,.46,.55),origin.x,vec3(.48,.76,.86));
    vec2 d=p-origin;
    float opening=max(abs(d.x)*1.16+abs(d.y*.52),abs(d.y)*.88+abs(d.x*.30));
    vec2 tile=vec2(floor(d.x*8.+d.y*4.),floor(d.y*10.-d.x*2.));
    float crystal=smoothstep(.34,.52,opening+.085*sfHash(tile));
    vec3 face=mix(vec3(.042,.15,.30),vec3(.22,.56,.68),sfHash(tile+7.));
    float caustic=pow(.5+.5*sin(d.y*34.+d.x*14.+t*2.0),7.);
    face+=vec3(.14,.34,.42)*caustic*sfGlow(p,origin,.72);
    // Shimmering translucent ice edge along cave opening
    float rimGlow=exp(-abs(opening-.41)*32.);
    c=mix(c,face,crystal)+vec3(.45,.86,1.)*rimGlow*.42;
    return c;
}

// =========================================================================
// UNTOUCHED: Israel Mode (style == 19)
// =========================================================================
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
    return clamp(c+paper*.018,0.,1.);
}
