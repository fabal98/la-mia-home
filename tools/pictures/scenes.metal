#include <metal_stdlib>
using namespace metal;
// Scenes of the home screen, path traced. SCENE (0..10) and LIGHT (0/1) are put in front by app.sh: 0 console 1 handheld 2 cinema 3 play 4 anime 5 starry 6 screens 7 football 8 equalizer 9 vinyl 10 shield.
struct R { uint s; float n(){ s = s*747796405u+2891336453u; uint w=((s>>((s>>28)+4))^s)*277803737u; w=(w>>22)^w; return float(w)/4294967296.0; } };
float3x3 rot(float3 a){ float3 c=cos(a), s=sin(a);
  return float3x3(float3(c.z,s.z,0),float3(-s.z,c.z,0),float3(0,0,1))*float3x3(float3(c.y,0,-s.y),float3(0,1,0),float3(s.y,0,c.y))*float3x3(float3(1,0,0),float3(0,c.x,s.x),float3(0,-s.x,c.x)); }
float3 turn(float3 p,float3 at,float3 a){ return transpose(rot(a))*(p-at); }
float seg(float2 p,float2 a,float2 b){ float2 d=b-a; return length(p-a-d*clamp(dot(p-a,d)/dot(d,d),0.,1.)); }
float smin(float a,float b,float k){ float h=max(k-abs(a-b),0.)/k; return min(a,b)-h*h*k*.25; }
float ext(float d,float z,float h,float r){ float2 w=float2(d+r,abs(z)-h+r); return min(max(w.x,w.y),0.)+length(max(w,0.))-r; } // outline pulled up, round edges
float box2(float2 p,float2 b,float r){ float2 q=abs(p)-b+r; return length(max(q,0.))+min(max(q.x,q.y),0.)-r; }
float tri2(float2 p,float s,float r){ p.x+=s*.12; float2 a=float2(-.62,-.95)*s,b=float2(1.02,0)*s,c=float2(-.62,.95)*s; float d=min(seg(p,a,b),min(seg(p,b,c),seg(p,c,a)));
  float in=min(p.x-a.x,-dot(float2(abs(p.y),0)-float2(0,0),float2(1,0))+0.); (void)in; float e=dot(float2(p.x,abs(p.y))-b,normalize(float2(.95,1.64))); bool I=p.x>a.x&&e<0; return (I?-d:d)-r; }
float star2(float2 p,float r,float rf){ float2 k1=float2(.809016994375,-.587785252292),k2=float2(-k1.x,k1.y); p.x=abs(p.x); p-=2.*max(dot(k1,p),0.)*k1; p-=2.*max(dot(k2,p),0.)*k2; p.x=abs(p.x); p.y-=r;
  float2 ba=rf*float2(-k1.y,k1.x)-float2(0,1); float h=clamp(dot(p,ba)/dot(ba,ba),0.,r); return length(p-ba*h)*sign(p.y*ba.x-p.x*ba.y); }
#define PUT(D,I) { float dd=(D); if(dd<best){best=dd;id=I;} }
constant float TW=.215;
float tube(float d2,float z){ float2 q=abs(float2(d2,z))-float2(TW-.12,.13); return length(max(q,0.))+min(max(q.x,q.y),0.)-.12; }
constant float G=1.618034;
float2 ball(float3 n){ // truncated icosahedron: nearest and second nearest face
  float b1=-9,b2=-9; float kind=0; float3 a=abs(n);
  float il=1./sqrt(1.+G*G);
  for(int s=0;s<8;s++){ float3 q=n*float3(s&1?-1:1,s&2?-1:1,s&4?-1:1);
    if(s<4){ float3 w=float3(s&1?-1:1,s&2?-1:1,1); float v[3]={dot(n,float3(0,w.x,G*w.y)),dot(n,float3(w.x,G*w.y,0)),dot(n,float3(G*w.y,0,w.x))};
      for(int i=0;i<3;i++){ float f=v[i]*il/2.3274; if(f>b1){b2=b1;b1=f;kind=1;} else if(f>b2) b2=f; }
      float u[3]={dot(n,float3(0,w.x/G,G*w.y)),dot(n,float3(w.x/G,G*w.y,0)),dot(n,float3(G*w.y,0,w.x/G))}; u[0]=dot(n,float3(0,G*w.x,w.y/G)); u[1]=dot(n,float3(G*w.x,w.y/G,0)); u[2]=dot(n,float3(w.y/G,0,G*w.x));
      for(int i=0;i<3;i++){ float f=u[i]*.57735/2.2673; if(f>b1){b2=b1;b1=f;kind=0;} else if(f>b2) b2=f; } }
    float f=(q.x+q.y+q.z)*.57735/2.2673; if(f>b1){b2=b1;b1=f;kind=0;} else if(f>b2) b2=f; }
  (void)a; return float2(b1-b2,kind); }
float2 beads(float3 p,float best,int id,int n){
  const float4 B[11]={float4(-.1,2.15,.6,.10),float4(2.35,1.75,-1.2,.13),float4(2.65,-.35,.9,.09),float4(-2.45,.25,1.2,.12),float4(-2.2,1.1,-1.4,.06),float4(2.25,-1.9,.8,.14),float4(-.75,-2.15,-.8,.09),float4(-2.35,1.95,-.9,.08),float4(2.05,-1.1,1.5,.05),float4(-1.6,2.3,.6,.045),float4(-2.5,-1.9,-1.,.07)};
  for(int i=0;i<11;i++){ float d=length(p-B[i].xyz)-B[i].w; if(d<best){best=d;id=n+(i&1);} } return float2(best,id); }

#if SCENE==0  // PlayStation 5
constant int KIND[4]={0,0,0,0}; constant float3 TINT[4]={float3(.05,.86,.50),float3(1.,.13,.13),float3(.22,.50,1.),float3(.95,.25,.66)};
constant float3 A=float3(.010,.060,.33),A2=float3(.105,.03,.27),SL=float3(.12,.42,1.),SR=float3(.42,.30,1.);
float2 map(float3 p){ float best=1e9; int id=0;
  { float3 q=turn(p,float3(-1.22,1.10,.1),float3(-.30,.42,.20)); float2 a=float2(0,.86),b=float2(.80,-.52),c=float2(-.80,-.52); PUT(tube(min(seg(q.xy,a,b),min(seg(q.xy,b,c),seg(q.xy,c,a))),q.z),0) }
  { float3 q=turn(p,float3(1.30,.78,-.55),float3(.35,-.45,0)); PUT(tube(abs(length(q.xy)-.74),q.z),1) }
  { float3 q=turn(p,float3(-1.42,-1.18,.55),float3(.32,.38,-.16)); PUT(tube(smin(seg(q.xy,float2(-.62),float2(.62)),seg(q.xy,float2(-.62,.62),float2(.62,-.62)),.08),q.z),2) }
  { float3 q=turn(p,float3(.86,-1.36,-.1),float3(-.28,-.42,.26)); PUT(tube(abs(box2(q.xy,float2(.60),0.)),q.z),3) }
  return beads(p,best,id,2); }
#elif SCENE==1  // Switch 2
constant int KIND[6]={1,4,1,1,1,0}; constant float3 TINT[6]={float3(.018,.019,.024),float3(1),float3(.03,.33,.85),float3(.92,.045,.05),float3(.012,.013,.016),float3(1.,.35,.30)};
constant float3 A=float3(.19,.010,.016),A2=float3(.015,.07,.30),SL=float3(.15,.5,1.),SR=float3(1.,.22,.18);
float2 map(float3 p){ float best=1e9; int id=0; float3 q=turn(p,float3(0,0,0),float3(-.20,.42,.13));
  PUT(ext(box2(q.xy,float2(1.42,.98),.10),q.z,.13,.05),0)
  PUT(ext(box2(q.xy,float2(1.30,.84),.05),q.z-.10,.045,.02),1)
  for(int s=0;s<2;s++){ float k=s?1:-1; float3 w=q-float3(k*1.76,0,.0); float2 e=w.xy; e.x*=k;
    float o=e.x>0?box2(e,float2(.33,.98),.31):box2(e,float2(.33,.98),.05); float d=ext(o,w.z,.17,.09); PUT(smin(d,1e3,.01),2+s)
    float sy=s?-.22:.48, by=s?.42:-.24;
    { float3 v=w-float3(0,sy,.17); float r=length(v.xy); PUT(max(r-.075,abs(v.z-.07)-.09),4) float l=length(float2(max(r-.12,0.),v.z-.17)); PUT(l-.045,4) }
    for(int i=0;i<4;i++){ float2 c=float2(i==0?.13:i==1?-.13:0,i==2?.13:i==3?-.13:0); float3 v=w-float3(c.x,by+c.y,.175); PUT(ext(length(v.xy)-.058,v.z,.035,.018),4) }
    { float3 v=w-float3(-k*.16,.80,.175); PUT(ext(box2(v.xy,float2(.06,.018),.01),v.z,.02,.008),4) } }
  { float2 bb=beads(p,best,id,4); if(bb.x<best){best=bb.x;id=5;} } return float2(best,id); }
#elif SCENE==2  // Films: two reels
constant int KIND[4]={0,3,0,0}; constant float3 TINT[4]={float3(1.,.07,.07),float3(.95,.90,.88),float3(1.,.12,.10),float3(1.,.10,.10)};
constant float3 A=float3(.17,.006,.010),A2=float3(.15,.022,.010),SL=float3(1.,.24,.20),SR=float3(1.,.20,.12);
float reel(float3 q,float R0){ float r=length(q.xy); float a=atan2(q.y,q.x),k=6.2832/5.; float b=(fract(a/k+.5)-.5)*k; float2 c=r*float2(cos(b),sin(b)); float hole=length(c-float2(R0*.56,0))-R0*.265; float d=max(max(r-R0,-hole),.0-(r-R0*.105)); return d; }
float2 map(float3 p){ float best=1e9; int id=0;
  { float3 q=turn(p,float3(-.45,.18,.35),float3(-.12,.55,.10)); PUT(ext(reel(q,1.62),abs(q.z)-.27,.085,.05),0) float r=length(q.xy); PUT(ext(max(r-1.30,1.24-r)+0.,q.z,.18,.01)-.012,1) PUT(max(r-.30,abs(q.z)-.19)-.02,1) PUT(max(abs(r-.235)-.035,abs(q.z)-.40)-.01,1) }
  { float3 q=turn(p,float3(1.42,-.98,-.75),float3(.10,.62,.42)); PUT(ext(reel(q,1.05),abs(q.z)-.20,.07,.04),2) float r=length(q.xy); PUT(max(r-.2,abs(q.z)-.14)-.02,1) }
  return beads(p,best,id,2); }
#elif SCENE==3  // Play
constant int KIND[4]={0,0,0,0}; constant float3 TINT[4]={float3(1.,.08,.10),float3(1.,.11,.20),float3(1.,.16,.36),float3(1.,.12,.14)};
constant float3 A=float3(.17,.006,.016),A2=float3(.16,.012,.075),SL=float3(1.,.30,.28),SR=float3(1.,.25,.55);
float2 map(float3 p){ float best=1e9; int id=0;
  for(int i=0;i<3;i++){ float3 q=turn(p,float3(-.95+i*1.02,.02+i*.06,.75-i*.95),float3(-.10,.46,.03)); float s=1.12-i*.13; PUT(ext(tri2(q.xy,s,.24),q.z,.24,.14),i) }
  return beads(p,best,id,2); }
#elif SCENE==4  // Anime: torii and sun
constant int KIND[4]={1,2,1,1}; constant float3 TINT[4]={float3(.62,.022,.024),float3(3.1,1.05,.26),float3(.030,.020,.022),float3(.95,.38,.46)};
constant float3 A=float3(.32,.062,.010),A2=float3(.24,.018,.09),SL=float3(1.,.5,.2),SR=float3(1.,.35,.45);
float2 map(float3 p){ float best=1e9; int id=0; float3 w=turn(p,float3(0,-.1,.4),float3(-.03,.34,0));
  float cy=w.y-1.52-.085*w.x*w.x; float hw=2.05+.12*(w.y-1.5); PUT((max(max(abs(cy)-.10,abs(w.z)-.24),abs(w.x)-hw)-.03)*.8,2)
  float c2=w.y-1.24-.075*w.x*w.x; PUT((max(max(abs(c2)-.13,abs(w.z)-.17),abs(w.x)-1.86)-.03)*.8,0)
  PUT(ext(box2(w.xy-float2(0,.62),float2(1.66,.12),.03),w.z,.11,.03),0) PUT(ext(box2(w.xy-float2(0,.95),float2(.13,.26),.02),w.z,.09,.02),0)
  for(int s=0;s<2;s++){ float k=s?1:-1; float x=k*(1.14+.055*(1.2-w.y)); float2 c=float2(w.x-x,w.z); PUT(max(length(c)-.155,abs(w.y+.42)-1.62)*.95-.01,0) PUT(max(length(c)-.215,abs(w.y+1.90)-.20)*.95-.03,2) PUT(max(length(c)-.195,abs(w.y-1.04)-.035)-.02,2) }
  PUT(length(p-float3(.1,.25,-2.6))-1.78,1)
  for(int i=0;i<16;i++){ float f=float(i); float3 c=float3(fract(f*.618+.13)*5.4-2.7,fract(f*.387+.41)*4.4-2.2,fract(f*.271)*2.6-.4); float3 q=turn(p,c,float3(f*1.7,f*2.3,f)); float2 e=q.xy; e.x+=.5*e.y*e.y*4.; float s=.085+.055*fract(f*.77); float d=(length(float3(e.x/1.,e.y/.62,(q.z-.9*e.x*e.x/s*.5)/.16)/s)-1.)*s*.13; if(length(q)<s*2.2){ PUT(d,3) } else PUT(length(q)-s*1.8,3) }
  return float2(best,id); }
#elif SCENE==5  // Star with its arc
constant int KIND[4]={0,3,0,0}; constant float3 TINT[4]={float3(.20,.90,1.),float3(.62,.93,1.),float3(.25,.55,1.),float3(.35,1.,.90)};
constant float3 A=float3(.006,.13,.17),A2=float3(.018,.035,.26),SL=float3(.2,.9,1.),SR=float3(.25,.40,1.);
float2 map(float3 p){ float best=1e9; int id=0;
  { float3 q=turn(p,float3(.95,-.10,.35),float3(-.12,-.42,-.20)); float w=star2(q.xy,1.12,.50); PUT(ext(w-.16,q.z,.27-.0*w,.15)*.9,0) }
  { float3 q=turn(p,float3(-.10,-.75,-.25),float3(-.30,.25,-.12)); float r=length(q.xy),a=atan2(q.y,q.x); float t=clamp((a-.35)/2.45,0.,1.); float w=.075*sqrt(max(1.-t,0.))+.012; float2 e=float2(cos(clamp(a,.35,2.8)),sin(clamp(a,.35,2.8)))*2.05; (void)r; PUT((length(float3(q.xy-e,q.z))-w)*.85,1) }
  const float4 S[5]={float4(-1.55,-.55,.6,.26),float4(-.75,-1.65,-.3,.17),float4(2.15,1.35,-.8,.20),float4(-.35,.55,-.9,.13),float4(1.95,-1.70,.5,.13)};
  for(int i=0;i<5;i++){ float3 q=turn(p,S[i].xyz,float3(.2*i,.5-.3*i,.4*i)); float s=S[i].w; PUT(ext(star2(q.xy,s,.5)-s*.16,q.z,s*.27,s*.14)*.9,2+(i&1)) }
  return beads(p,best,id,2); }
#elif SCENE==6  // Screens
constant int KIND[4]={0,0,0,1}; constant float3 TINT[4]={float3(.20,.55,1.),float3(.16,.70,1.),float3(.25,.90,1.),float3(.92,.95,1.)};
constant float3 A=float3(.008,.085,.35),A2=float3(.008,.14,.17),SL=float3(.2,.55,1.),SR=float3(.15,.9,1.);
float2 map(float3 p){ float best=1e9; int id=0;
  for(int i=0;i<3;i++){ float3 q=turn(p,float3(-.62+i*.72,-.52+i*.60,.95-i*1.05),float3(-.05,.50,0)); q.z-=.075*q.x*q.x; float s=1.-.10*i; PUT(ext(box2(q.xy,float2(1.62,.93)*s,.17),q.z,.085,.06)*.93,i)
    if(i==0){ float3 v=q-float3(0,0,.27); PUT(ext(tri2(v.xy,.36,.09),v.z,.11,.07)*.93,3) } }
  return beads(p,best,id,0); }
#elif SCENE==7  // Football
constant int KIND[4]={1,1,2,0}; constant float3 TINT[4]={float3(.80,.81,.80),float3(.012,.013,.015),float3(2.6,2.9,.22),float3(.85,1.,.12)};
constant float3 A=float3(.12,.135,.012),A2=float3(.07,.085,.09),SL=float3(.9,1.,.25),SR=float3(.8,.95,1.);
float2 map(float3 p){ float best=1e9; int id=0; float3 c=p-float3(0,.28,0); float r=length(c);
  if(r>1.85) PUT(r-1.75,0) else { float3 n=transpose(rot(float3(.42,.30,.12)))*(c/max(r,.001)); float2 f=ball(n); float g=smoothstep(0.,.022,f.x); PUT((r-1.60+.034*(1.-g)*(1.-g))*.75,f.y>.5&&f.x>.006?1:0) }
  { float3 q=p-float3(0,-1.75,0); PUT(length(float2(length(q.xz)-2.05,q.y))-.032,2) PUT(length(float2(length(q.xz)-1.45,q.y))-.016,2) }
  { float2 b=beads(p,best,id,3); if(b.x<best){best=b.x;id=3;} } return float2(best,id); }
#elif SCENE==8  // Equalizer
constant int KIND[4]={0,0,0,0}; constant float3 TINT[4]={float3(.12,1.,.38),float3(.10,.95,.55),float3(.20,1.,.42),float3(.10,.95,.62)};
constant float3 A=float3(.004,.12,.034),A2=float3(.006,.12,.16),SL=float3(.25,1.,.5),SR=float3(.15,.85,1.);
float2 map(float3 p){ float best=1e9; int id=0; const float H[9]={.26,.5,.34,.78,1.,.62,.86,.44,.3}; float3 q=turn(p,float3(.0,.05,0),float3(-.05,.52,.05));
  for(int i=0;i<9;i++){ float3 v=q-float3((i-4)*.60,0,.20*sin(i*1.3)); float h=1.72*H[i]; v.y-=clamp(v.y,-h,h); PUT(length(v)-.215,i&1) }
  return beads(p,best,id,2); }
#elif SCENE==9  // Record
constant int KIND[4]={1,0,3,0}; constant float3 TINT[4]={float3(.010,.009,.011),float3(1.,.09,.26),float3(1.,.80,.86),float3(1.,.22,.42)};
constant float3 A=float3(.20,.009,.056),A2=float3(.11,.022,.30),SL=float3(1.,.25,.45),SR=float3(.55,.3,1.);
float2 map(float3 p){ float best=1e9; int id=0; float3 q=turn(p,float3(.05,.02,0),float3(-.42,.52,0)); float r=length(q.xy);
  float gr=(r>.80&&r<1.95)?.0045*(.5+.5*cos(r*125.))*(smoothstep(.80,.84,r)-smoothstep(1.91,1.95,r))*(1.-smoothstep(.0,.012,.016-abs(r-1.36))):0.;
  PUT(ext(r-2.05,q.z,.055-gr,.02)*.7,0) PUT(ext(r-.70,q.z-.04,.085,.05),1) PUT(ext(max(r-.13,.07-r),q.z-.10,.10,.02),2)
  { float2 b=beads(p,best,id,3); if(b.x<best){best=b.x;id=3;} } return float2(best,id); }
#else  // Shield
constant int KIND[4]={0,1,0,0}; constant float3 TINT[4]={float3(.20,.34,1.),float3(.90,.93,1.),float3(.25,.60,1.),float3(.40,.35,1.)};
constant float3 A=float3(.018,.045,.36),A2=float3(.008,.13,.26),SL=float3(.3,.45,1.),SR=float3(.2,.75,1.);
float shield2(float2 p){ float x=abs(p.x); float up=p.y-(1.12-.26*smoothstep(0.,1.1,x)); float side=x-1.08; float2 c=float2(x+.95,p.y-.15); float low=length(c)-2.03; float d=p.y>.15?max(up,side):max(low,-1e3); return d; }
float2 map(float3 p){ float best=1e9; int id=0; float3 q=turn(p,float3(.05,.12,.1),float3(-.08,.46,.03));
  { float d=shield2(q.xy*.92)/.92; PUT(ext(d,q.z,.30,.16)*.8,0) }
  { float3 v=q-float3(0,.05,.42); float d=min(seg(v.xy,float2(-.46,.02),float2(-.12,-.34)),seg(v.xy,float2(-.12,-.34),float2(.52,.42))); PUT(ext(d-.125,v.z,.11,.08),1) }
  { float3 w=turn(p,float3(.05,.0,.1),float3(1.25,.25,0)); PUT(length(float2(length(w.xy)-2.15,w.z))-.022,3) w=turn(p,float3(.05,.0,.1),float3(1.1,-.75,.4)); PUT(length(float2(length(w.xy)-2.3,w.z))-.016,2) }
  return beads(p,best,id,2); }
#endif

float3 nor(float3 p){ float2 e=float2(.0008,-.0008); return normalize(e.xyy*map(p+e.xyy).x+e.yyx*map(p+e.yyx).x+e.yxy*map(p+e.yxy).x+e.xxx*map(p+e.xxx).x); }
float box(float3 d,float3 c,float3 u,float3 v,float a,float b,float soft){ float k=dot(d,c); if(k<=0) return 0; float2 q=float2(dot(d,u),dot(d,v))/k; q=abs(q)/float2(a,b); return smoothstep(1.,1.-soft,q.x)*smoothstep(1.,1.-soft,q.y); }
float3 studio(float3 d){
#if LIGHT
  float3 c=mix(float3(.62),float3(1.25,1.27,1.32),smoothstep(-.8,.8,d.y))*mix(float3(1),.25+.75*A/max(A.x,max(A.y,A.z)),.45); float g=.8;
#else
  float3 c=mix(A*.07+.003,A*.33+.008,smoothstep(-.7,.9,d.y)); float g=1.;
#endif
  float3 k=normalize(float3(-.45,.85,.45)),u=normalize(cross(k,float3(0,0,1))),v=cross(k,u); c+=float3(1.,.97,.93)*9.5*g*box(d,k,u,v,.62,.34,.35);
  k=normalize(float3(.95,.15,.22));u=normalize(cross(float3(0,1,0),k));v=cross(k,u); c+=SR*6.*g*box(d,k,u,v,.22,1.1,.5);
  k=normalize(float3(-.98,-.12,.12));u=normalize(cross(float3(0,1,0),k));v=cross(k,u); c+=SL*5.5*g*box(d,k,u,v,.26,1.,.5);
  k=normalize(float3(.15,.35,-1.));u=normalize(cross(float3(0,1,0),k));v=cross(k,u); c+=A*4.5*box(d,k,u,v,1.1,.8,.95);
  k=normalize(float3(.1,.25,1.));u=normalize(cross(float3(0,1,0),k));v=cross(k,u); c+=float3(1)*.35*box(d,k,u,v,1.2,.9,.95);
  return c; }
float3 back(float2 q){ float2 e=(q-float2(.36,.16))*float2(1.05,1.5); float g=exp(-dot(e,e)*2.0); float v=exp(-dot(q-float2(1.12,-.42),q-float2(1.12,-.42))*2.2);
#if LIGHT
  float3 a=A/max(A.x,max(A.y,A.z)),b=A2/max(A2.x,max(A2.y,A2.z)); return float3(1.44,1.46,1.52)*mix(float3(1),.10+.75*a,g*.62)*mix(float3(1),.18+.72*b,v*.50);
#else
  return float3(.0035,.0045,.008)+A*g*.85+A2*v*.55;
#endif
}
kernel void scene(device float4* o [[buffer(0)]],constant int4& u [[buffer(1)]],uint2 g [[thread_position_in_grid]]){
  g.y+=u.w; if(int(g.y)>=u.y) return; R r{(g.x*1973u+g.y*9277u+uint(u.z)*26699u)|1u}; for(int i=0;i<4;i++) r.n();
  float3 sum=0; const int S=8;
  for(int s=0;s<S;s++){
    float2 q=(float2(g)+float2(r.n(),r.n())-.5*float2(u.xy))/float(u.y); q.y=-q.y; q*=2.;
    float3 cam=float3(-2.12,-1.12,12.4), dir=normalize(float3(q*.36,-1.));
    float foc=12.2; float3 hit=cam+dir*foc/-dir.z; float a=6.2832*r.n(),rr=.10*sqrt(r.n()); float3 ro=cam+float3(cos(a),sin(a),0)*rr, rd=normalize(hit-ro);
    float3 T=1,L=0; bool in=false,first=true; int gid=0;
    for(int b=0;b<14;b++){
      float t=0,sg=in?-1:1; bool h=false; float2 m; float3 bc=float3(0,-.05,-.2); const float BR=4.3;
      float3 oc=ro-bc; float tb=dot(oc,rd); if(!in&&dot(oc,oc)-tb*tb>BR*BR){ L+=T*(first?back(q):studio(rd)); break; }
      if(!in) t=max(-tb-BR,0.);
      for(int i=0;i<220;i++){ m=map(ro+rd*t); float d=m.x*sg; if(d<.0006){h=true;break;} t+=d*.9; if(t>19) break; }
      if(!h){ L+=T*(first?back(q):(b<8&&rd.z<-.93?mix(studio(rd),back(q)*(LIGHT?1.05:1.6),.65):studio(rd))); break; }
      float3 p=ro+rd*t,n=nor(p)*sg; int id=in?gid:int(m.y); int kind=KIND[id]; float3 tint=TINT[id];
      if(kind==2){ float k2=1; if(SCENE==4){ tint=mix(float3(1.9,.20,.075),float3(2.3,1.35,.50),smoothstep(-1.3,1.5,p.y)); } L+=T*tint*k2*(LIGHT&&SCENE==7?.55:1.); break; }
      float a2=6.2832*r.n(),z=2*r.n()-1; float3 sph=float3(sqrt(1-z*z)*cos(a2),sqrt(1-z*z)*sin(a2),z);
      if(in) T*=exp(-(1.-tint)*t*(LIGHT?3.6:1.25));
      n=normalize(n+normalize(sph)*((kind==3?.05:in?.004:.010)*r.n()));
      float co=clamp(-dot(rd,n),0.,1.),eta=in?1.47:1./1.47; float r0=.04, F=r0+(1-r0)*pow(1-co,5.);
      if(kind==3){ T*=mix(tint,float3(1),pow(1-co,5.)); rd=reflect(rd,n); ro=p+n*.003; first=false; continue; }
#if SCENE==1
      if(kind==4){ // the console's screen: a quiet picture in its own colours
        float3 w=turn(p,float3(0),float3(-.20,.42,.13)); float2 e=w.xy/float2(1.30,.84); float3 pic=mix(float3(.03,.16,.75),float3(.95,.06,.10),smoothstep(-.9,.9,e.x+.35*e.y)); float hill=smoothstep(.02,-.02,e.y+.35-.18*sin(e.x*3.+1.)); float hill2=smoothstep(.02,-.02,e.y+.02-.22*sin(e.x*2.2-.6)); pic=pic*(.75+.4*e.y)+float3(.5,.35,.6)*.6*smoothstep(.27,.25,length((e-float2(.38,.38))*float2(1.55,1.))); pic=mix(pic,pic*.45,hill2); pic=mix(pic,pic*.4,hill);
        if(r.n()<F){ rd=reflect(rd,n); ro=p+n*.003; first=false; continue; } L+=T*pic*.95; break; }
#endif
      if(kind==1||(!in&&r.n()<(LIGHT?.16:.05))){ float3 w; if(r.n()<F) w=reflect(rd,n); else { w=normalize(n+sph); T*=kind==1?tint:tint*.9+.05; } ro=p+n*.003; rd=w; first=false; if(b>5){ float mx=max(T.x,max(T.y,T.z)); if(r.n()>mx) break; T/=mx; } continue; }
      float3 rf=refract(rd,n,eta); if(all(rf==0)) F=1;
      if(r.n()<F){ rd=reflect(rd,n); ro=p+n*.003; } else { rd=normalize(rf); ro=p-n*.003; in=!in; gid=id; }
      first=false; float mx=max(T.x,max(T.y,T.z)); if(b>5){ if(r.n()>mx) break; T/=mx; }
    }
    sum+=min(L,float3(9));
  }
  o[g.y*u.x+g.x]+=float4(sum/float(S)*1.15,1);
}
