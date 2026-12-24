#include <metal_stdlib>
using namespace metal;
// Landscapes of the screensaver. In front of this file: PLACE 0 lake 1 forest 2 sea 3 north, TIME 0 night 1 twilight 2 sunset 3 low sun 4 day,
// MOOD 0 clear 1 covered 2 snow, LAYER 0 sky 1 land (see-through where the sky is) 2 northern lights.
struct R { uint s; float n(){ s = s*747796405u+2891336453u; uint w=((s>>((s>>28)+4))^s)*277803737u; w=(w>>22)^w; return float(w)/4294967296.0; } };
float h21(float2 p){ int2 i=int2(p); uint n=uint(i.x)*1597334677u^uint(i.y)*3812015801u; n=(n^(n>>15))*2246822519u; n^=n>>13; n*=3266489917u; n^=n>>16; return float(n)/4294967296.; }
float3 nd(float2 x){ float2 p=floor(x),w=fract(x); float2 u=w*w*w*(w*(w*6.-15.)+10.),du=30.*w*w*(w*(w-2.)+1.);
  float a=h21(p),b=h21(p+float2(1,0)),c=h21(p+float2(0,1)),d=h21(p+float2(1,1)); float k1=b-a,k2=c-a,k4=a-b-c+d;
  return float3(a+k1*u.x+k2*u.y+k4*u.x*u.y,du*float2(k1+k4*u.y,k2+k4*u.x)); }
float fbm(float2 p,int o){ float s=0,a=.5; for(int i=0;i<o;i++){ s+=a*nd(p).x; p=float2x2(float2(.8,.6),float2(-.6,.8))*p*2.03; a*=.5; } return s; }
constant float2x2 M2=float2x2(float2(.8,-.6),float2(.6,.8));
// ---- light of the hour
constant float3 SUNS[5]={float3(.85,.62,-.42),float3(-.70,.10,-.70),float3(-.86,.20,-.40),float3(-.80,.36,-.42),float3(-.62,.78,-.18)};
constant float3 SUNC[5]={float3(.21,.30,.52),float3(.24,.13,.18),float3(3.5,1.62,.70),float3(3.5,2.45,1.55),float3(3.5,3.15,2.7)};
constant float3 AMB[5]={float3(.030,.047,.094),float3(.085,.115,.25),float3(.23,.29,.52),float3(.33,.42,.62),float3(.40,.52,.74)};
constant float3 S0[5]={float3(.030,.052,.105),float3(.56,.23,.15),float3(1.02,.47,.22),float3(.98,.78,.58),float3(.70,.84,.98)};
constant float3 S1[5]={float3(.018,.034,.078),float3(.16,.125,.28),float3(.44,.29,.40),float3(.56,.64,.80),float3(.40,.60,.92)};
constant float3 S2[5]={float3(.0075,.016,.044),float3(.040,.066,.20),float3(.105,.16,.36),float3(.19,.34,.64),float3(.15,.33,.74)};
constant float3 S3[5]={float3(.0028,.0065,.022),float3(.018,.030,.11),float3(.035,.065,.19),float3(.075,.16,.42),float3(.06,.165,.50)};
float3 grey(float3 c){ float l=dot(c,float3(.30,.55,.15)); return l*float3(.88,.97,1.10); }
float3 cover(float3 c,float k){ return MOOD==0?c:mix(c,grey(c),TIME==0?.55:.80)*k*(TIME==0?2.1:1.); } // a covered night is lit by the snow and the towns
float3 sunc(){ return MOOD==0?SUNC[TIME]:cover(SUNC[TIME],.10); }
float3 amb(){ return MOOD==0?AMB[TIME]:cover(AMB[TIME],1.55); }
// ---- ground, 1 = 100 m, camera looks along -z
constant float SEA_SOFT=PLACE==2?1.:0.;
float ground(float2 x,int oct){
  float dist=-x.y;
#if PLACE==0
  float2 p=x*.021+float2(41.3,7.9);
#elif PLACE==1
  float2 p=x*.030+float2(12.7,31.4);
#elif PLACE==2
  float2 p=x*.034+float2(7.1,3.3);
#else
  float2 p=x*.019+float2(88.2,17.5);
#endif
  float a=0,b=1; float2 d=0;
  for(int i=0;i<oct;i++){ float3 n=nd(p); d+=n.yz; a+=b*n.x/(1.+dot(d,d)); b*=.5; p=M2*p*2.; }
#if PLACE==0
  float side=smoothstep(2.6,24.,abs(x.x+1.)-dist*.055); float back=smoothstep(52.,118.,dist);
  float peak=exp(-pow((x.x-6.)/34.,2.)-pow((dist-150.)/38.,2.)); float m=max(side*(.30+.35*smoothstep(10.,90.,dist)),back*.85);
  return a*(24.*m+20.*peak)-1.7+m*1.0+peak*11.;
#elif PLACE==1
  float far=smoothstep(30.,170.,dist); float valley=exp(-pow((x.x+4.+6.*sin(dist*.045))/(9.+dist*.10),2.));
  return a*(9.+30.*far)-valley*(3.2+5.*far)-2.4+far*1.5;
#elif PLACE==2
  // an archipelago: long islands with rocky feet, and one high island far out
  float f=fbm(x*float2(.017,.024)+float2(3.1,8.4),5); float room=smoothstep(26.,60.,dist)*smoothstep(330.,250.,dist); float open=1.-.85*exp(-pow((x.x-dist*.10)/(8.+dist*.10),2.));
  float m=smoothstep(.40,.72,f*open+.05)*room; float h=m*(5.+dist*.045)*(.35+1.1*a)-.75;
  float isle=exp(-pow((x.x-34.)/30.,2.)-pow((dist-215.)/34.,2.)); h=max(h,isle*(a*34.+7.)-2.2);
  float rocks=smoothstep(.66,.80,fbm(x*.21+2.7,4))*smoothstep(14.,24.,dist)*smoothstep(80.,50.,dist)*smoothstep(3.,8.,abs(x.x+1.)); return max(h,rocks*(1.1+1.3*a)-.35);
#else
  float side=smoothstep(3.,30.,abs(x.x-2.)-dist*.075); float back=smoothstep(70.,125.,dist); float pk=exp(-pow((x.x+30.)/20.,2.)-pow((dist-120.)/28.,2.))+.8*exp(-pow((x.x-34.)/22.,2.)-pow((dist-135.)/28.,2.));
  float m=max(side*(.32+.45*smoothstep(10.,90.,dist)),back*.62); return a*(25.*m+22.*pk)-1.6+m+pk*6.;
#endif
}
float2 tree(float2 x){ float best=0,id=0; float2 c=floor(x/.17);
  for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){ float2 q=c+float2(i,j); float r=h21(q+91.),r2=h21(q+17.); float2 o=(q+.5+(.7*float2(r,r2)-.35))*.17; float s=.24+.24*r2;
    float l=length(x-o)/(s*.27); if(l<1.){ float h=s*(1.-l); h*=1.-.18*(.5+.5*sin(h/s*42.)); if(h>best){best=h;id=r;} } } return float2(best,id); }
float woods(float2 x,float g){
#if PLACE==1
  return smoothstep(.20,.30,fbm(x*.16+9.,4))*(1.-smoothstep(10.,19.,g+11.*(fbm(x*.13,5)-.5)))*smoothstep(170.,95.,-x.y+20.*fbm(x*.2,3));
#elif PLACE==2
  return smoothstep(.9,1.4,g)*smoothstep(.30,.42,fbm(x*.2+4.,4))*(1.-smoothstep(9.,14.,g+5.*fbm(x*.2,3)));
#else
  return smoothstep(.05,.16,g)*(1.-smoothstep(5.2,8.6,g+3.*fbm(x*.35,3)))*smoothstep(PLACE==3?.40:.24,PLACE==3?.52:.40,fbm(x*.16+9.,4));
#endif
}
constant bool WATER=PLACE!=1;
constant float FARTREE=PLACE==1?110.:PLACE==2?120.:75.;
float height(float2 x,int o,float t){ float g=ground(x,o); if(t<FARTREE&&(g>.04||!WATER)){ float w=woods(x,g); if(w>.01) g+=tree(x).x*w; } return g; }
// ---- sky
float cloud(float2 p){ float c=fbm(p*float2(.55,1.25)+float2(3.7+PLACE*2.3,1.2+PLACE*1.7)+.8*fbm(p*.7,4),7); return smoothstep(.50,.80,c); }
float3 sky(float3 rd,bool detail){
  float3 s=normalize(SUNS[TIME]); float y=max(rd.y,0.); float sd=clamp(dot(rd,s),0.,1.);
  float3 c=mix(S0[TIME],S1[TIME],smoothstep(0.,.17,y)); c=mix(c,S2[TIME],smoothstep(.10,.42,y)); c=mix(c,S3[TIME],smoothstep(.36,.95,y));
  float az=pow(clamp(dot(normalize(rd.xz),normalize(s.xz))*.5+.5,0.,1.),3.);
  if(TIME==1||TIME==2) c*=mix(float3(.50,.60,.86),float3(1.12,1.02,.94),az); else if(TIME==3) c*=mix(float3(.80,.86,.98),float3(1.1,1.03,.96),az);
#if MOOD==0
  if(TIME==2) c+=float3(1.,.55,.22)*(.55*pow(sd,10.)+.85*pow(sd,70.)); if(TIME==3) c+=float3(1.,.75,.45)*(.40*pow(sd,8.)+.6*pow(sd,60.)); if(TIME==4) c+=float3(1.,.95,.85)*.35*pow(sd,12.); if(TIME==1) c+=float3(.8,.35,.2)*.28*pow(sd,5.);
  if(rd.y>.012){ float2 p=rd.xz/(rd.y+.10)*1.05; float k=cloud(p),e=cloud(p+s.xz*.22); float fade=smoothstep(.02,.16,rd.y);
    float3 lit,body; if(TIME==0){ lit=float3(.050,.065,.105); body=float3(.014,.022,.045);} else if(TIME==1){ lit=mix(float3(.62,.25,.27),float3(.20,.14,.27),smoothstep(.05,.5,y)); body=float3(.055,.060,.14);} else if(TIME==2){ lit=mix(float3(1.5,.56,.36),float3(.86,.42,.48),smoothstep(.1,.55,y)); body=mix(float3(.24,.17,.27),float3(.12,.13,.25),smoothstep(.1,.5,y)); } else { lit=TIME==3?float3(1.35,1.10,.90):float3(1.25,1.27,1.30); body=TIME==3?float3(.52,.52,.62):float3(.62,.72,.86); }
    lit*=(.30+1.0*clamp(k-e+.35,0.,1.))*(.50+.75*(TIME>2?.7:az)); c=mix(c,mix(body,lit,.60*(1.-k*.45))+lit*.22,k*(TIME==0?.55:.80)*fade); }
  if(TIME<2&&detail){ // stars and Milky Way
    float2 u=float2(atan2(rd.x,-rd.z),rd.y)*90.; float amt=TIME==0?1.:.16; float2 b=float2(rd.x*.80+rd.y*.62-.10,rd.y*.80-rd.x*.62-.42); float band=exp(-b.y*b.y*26.)*(TIME==0?1.:0.);
    float dust=fbm(b*float2(3.5,8.)+3.,7); c+=float3(.075,.088,.145)*band*smoothstep(.36,.82,dust)*.75+float3(.10,.07,.09)*band*band*smoothstep(.45,.8,dust)*.5;
    for(int k=0;k<3;k++){ float2 q=u*(k==0?1.:k==1?2.1:3.9)+k*37.; float2 i=floor(q); float r=h21(i+k*131.+500.); float th=k==0?.90:k==1?.86-.10*band:.80-.30*band; if(r>th){ float2 o=float2(h21(i+7.),h21(i+77.))*.6+.2; float l=length((fract(q)-o)); float br=pow((r-th)/(1.-th),3.)*(k==0?1.5:k==1?.6:.26); float3 tint=mix(float3(1.,.86,.72),float3(.75,.85,1.),h21(i+19.)); c+=tint*br*amt*exp(-l*l*(k==0?260.:k==1?90.:34.))*smoothstep(.02,.22,rd.y); } } }
#else
  { float3 g=cover(mix(S1[TIME],S2[TIME],.35),1.0)*(TIME==0?.9:1.05); float2 p=rd.xz/(rd.y+.16)*.95; float k=fbm(p*float2(.6,1.1)+float2(3.+PLACE,8.)+1.1*fbm(p*.55,4),7); float l=fbm(p*float2(1.3,2.3)+float2(9.,2.),6); float3 o=g*(.55+.95*smoothstep(.28,.74,k))*(.88+.24*l); o=mix(cover(mix(S0[TIME],S1[TIME],.5),1.0)*1.05,o,smoothstep(.0,.26,y)); c=o+cover(SUNC[TIME],.035)*pow(sd,5.); }
#endif
  return c; }
float4 aurora(float3 rd){ // curtains: light summed along the ray through a sheet folded by noise
  float3 c=0; float al=0; if(rd.y<.03) return 0; for(int i=0;i<90;i++){ float f=float(i)/90.; float h=1.+1.5*f*f; float2 p=rd.xz/(rd.y+.14)*h*.62; float w=.55*fbm(p*.75+2.,4)+.12*sin(p.x*2.4); float x=p.y+1.55+1.5*(w-.35)+.10*p.x; float sh=exp(-abs(x)*(17.-7.*f))+.55*exp(-abs(x+.62)*(20.-9.*f)); float ray=.45+.85*smoothstep(.25,.75,fbm(float2(p.x*9.+x*2.,1.3),4)); float v=sh*ray*smoothstep(0.,.05,f)*exp(-f*3.4);
    float3 k=mix(float3(.10,1.,.42),float3(.42,.20,.95),smoothstep(.18,.75,f)); c+=k*v; al+=v; }
  float fade=smoothstep(.04,.20,rd.y); return float4(c*.085*fade,al); }
// ---- tracing
constant int NF=PLACE==1?9:9;
float march(float3 ro,float3 rd,float tmax,R r0,thread bool &hit){ R r=r0; float t=.05+r.n()*.05; hit=false; float lt=t; float TOP=PLACE==1?34.:48.;
  for(int i=0;i<900;i++){ float3 p=ro+rd*t; if(p.y>TOP&&rd.y>0) break; float h=p.y-height(p.xz,t<60?NF:8,t); if(h<.0005*t){ hit=true; float a=lt,b=t; for(int k=0;k<7;k++){ float m=.5*(a+b); float3 q=ro+rd*m; if(q.y-height(q.xz,t<60?NF:8,t)<0) b=m; else a=m; } return b; } lt=t; t+=max(h*(t<FARTREE?.22:.34),.0011*t); if(t>tmax) break; } return t; }
float shadow(float3 p,float3 s){ if(MOOD!=0) return 1; float k=1,t=.08; for(int i=0;i<110;i++){ float3 q=p+s*t; if(q.y>48.) break; float h=q.y-ground(q.xz,7); k=min(k,13.*h/t); if(k<.002) return 0; t+=clamp(h*.55,.06,3.); } return smoothstep(0.,1.,k); }
float3 hazec(float3 rd){ float3 s=normalize(SUNS[TIME]); float sd=clamp(dot(rd,s),0.,1.); float3 f=mix(S1[TIME],S0[TIME],TIME==2?.25+.75*pow(sd,3.5):.45)*(TIME==0?.80:TIME==1?.62:.80); if(TIME==2) f=mix(f,float3(.20,.22,.36),.35*(1.-sd)); return cover(f,TIME==0?1.:.92); }
float3 haze(float3 c,float t,float3 ro,float3 rd){ float y0=ro.y,y1=ro.y+rd.y*t; float w=MOOD==0?1.:1.9;
#if PLACE==1
  // the mist lies in the valleys: a thick layer with a soft, uneven top
  float den=0; const int N=14; for(int i=0;i<N;i++){ float u=(i+.5)/N*t; float3 p=ro+rd*u; float top=1.3+3.4*fbm(p.xz*.045+3.,4)+u*.012; den+=.048*smoothstep(top+2.6,top-1.6,p.y)+.0030*exp(-max(p.y,0.)*.05); } float a=1.-exp(-den*t/N*w);
#else
  float den=(.0052*exp(-max(.5*(max(y0,0.)+max(y1,0.)),0.)*.055)+.0009)*(PLACE==3?.72:PLACE==2?.85:1.); float a=1.-exp(-t*den*w);
#endif
  return mix(c,hazec(rd),a); }
float3 shade(float3 p,float t,float3 rd){
  float3 s=normalize(SUNS[TIME]); float e=max(.0011*t,.006); int o=t<60?10:9;
  float3 n=normalize(float3(height(p.xz-float2(e,0),o,t)-height(p.xz+float2(e,0),o,t),2*e,height(p.xz-float2(0,e),o,t)-height(p.xz+float2(0,e),o,t)));
  float g=ground(p.xz,9),ge=.35; float3 gn=normalize(float3(ground(p.xz-float2(ge,0),8)-ground(p.xz+float2(ge,0),8),2*ge,ground(p.xz-float2(0,ge),8)-ground(p.xz+float2(0,ge),8)));
  float w=woods(p.xz,g); float2 tr=t<FARTREE?tree(p.xz):float2(.12,h21(floor(p.xz/.17))); bool isTree=(tr.x>.012||t>=FARTREE)&&w>.28;
  float st=fbm(p.xz*1.4+p.y*2.3,6); float3 rock=mix(float3(.085,.075,.078),float3(.23,.19,.175),st)*(.75+.5*fbm(float2(p.y*5.,p.x*.4+p.z*.4),4)); if(PLACE==2) rock=mix(rock,float3(.17,.125,.095),.5);
  float3 col=mix(rock,float3(.070,.078,.036)*(.6+.9*st),smoothstep(.62,.84,gn.y)*(1.-smoothstep(7.,11.,p.y)));
  float lineY=PLACE==3?1.0:PLACE==1?60.:PLACE==2?90.:8.2; float line=lineY+(PLACE==3?2.:4.)*fbm(p.xz*.24,4)+gn.x*1.28*(PLACE==3?.4:1.); if(MOOD==2) line=-9.;
  float sn=smoothstep(line-.9,line+1.5,p.y)*smoothstep(MOOD==2?.34:.40,MOOD==2?.58:.66,n.y+.24*(st-.5)+(MOOD==2?.05:.012*(p.y-10.)));
  float ao=1; if(isTree){ col=mix(float3(.012,.024,.017),float3(.036,.052,.026),tr.y); ao=.30+.70*smoothstep(0.,.32,tr.x); sn=MOOD==2?smoothstep(.10,.55,n.y)*.72:(PLACE==3?smoothstep(.25,.7,n.y)*.35:0.); }
  col=mix(col,float3(.80,.84,.93),sn); if(WATER&&g<.10&&!isTree) col=mix(PLACE==3?float3(.045,.05,.06):float3(.055,.048,.045),col,smoothstep(.0,.10,g));
  float sh=shadow(p+gn*.12+float3(0,.05,0),s),di=clamp(dot(n,s),0.,1.); if(MOOD!=0) di=.5+.5*n.y;
  float3 L=sunc()*di*sh+amb()*(.45+.55*n.y)*ao; if(TIME==2&&MOOD==0) L+=float3(.40,.19,.13)*clamp(dot(n,normalize(float3(-s.x,.1,-s.z))),0.,1.)*.32*ao; else if(TIME>2&&MOOD==0) L+=sunc()*.055*clamp(.4-n.x*s.x-n.z*s.z,0.,1.)*ao; if(TIME==1) L+=float3(.36,.17,.17)*clamp(.35+.65*dot(n,normalize(float3(-.5,.3,-.4))),0.,1.)*ao*(MOOD==0?1.:.2);
#if PLACE==3
  if(TIME==0&&MOOD==0) L+=float3(.012,.085,.045)*(.35+.65*n.y)*ao;
#endif
  if(isTree&&MOOD==0) L+=sunc()*float3(.52,.5,.46)*sh*pow(clamp(dot(rd,s),0.,1.),5.)*.6;
  return col*L; }
float2 ripple(float2 p,float t){ float2 g=0; float a=PLACE==2?.075:.030,f=PLACE==2?1.1:2.4; for(int i=0;i<(PLACE==2?8:6);i++){ float2 q=p*float2(f*.42,f)+float2(i*7.3,i*3.1); g+=a*nd(q).yz*float2(.45,1.); a*=.62; f*=1.9; } float patch=smoothstep(.35,.62,fbm(p*float2(.045,.16)+5.,4)); return PLACE==2?g*(.55+.5*patch)*exp(-t*.006):g*(.16+.95*patch)*exp(-t*.010); }
float3 skyR(float3 rf){ float3 c=sky(rf,false);
#if PLACE==3
  if(TIME==0&&MOOD==0) c+=aurora(rf).xyz;
#endif
  return min(c,float3(5)); }
kernel void place(device float4* o [[buffer(0)]],constant int4& u [[buffer(1)]],uint2 g [[thread_position_in_grid]]){
  g.y+=u.w; if(int(g.y)>=u.y) return; R r{(g.x*1973u+g.y*9277u+uint(u.z)*26699u)|1u}; for(int i=0;i<4;i++) r.n();
  float2 q=(float2(g)+float2(r.n(),r.n())-.5*float2(u.xy))/float(u.y); q.y=-q.y;
  float3 ro=float3(0,.62,0); float tilt=.155; if(PLACE==1){ ro=float3(0,ground(float2(0),9)+3.4,0); tilt=.03; } if(PLACE==2){ ro.y=1.15; tilt=.115; }
  float3 rd=normalize(float3(q.x*.98,q.y*.98+tilt,-1.));
#if LAYER==0
  o[g.y*u.x+g.x]+=float4(sky(rd,true)*.92,1);
#elif LAYER==2
  float4 a=aurora(rd); o[g.y*u.x+g.x]+=float4(a.xyz,1);
#else
  float3 c; bool hit; float t=march(ro,rd,PLACE==1?300.:330.,r,hit); float tw=(WATER&&rd.y<0)?-ro.y/rd.y:1e9;
  if(tw<t&&tw<4000.){ float3 p=ro+rd*tw; float2 rp=ripple(p.xz,tw); float3 n=normalize(float3(-rp.x,1,-rp.y)); float3 rf=reflect(rd,n); rf.y=abs(rf.y)+.002; rf=normalize(rf);
    float F=.03+.97*pow(1.-clamp(dot(-rd,n),0.,1.),5.); F=clamp(F,0.,PLACE==2?.80:.94); bool h2; float3 p2=p+float3(0,.03,0); float t2=march(p2,rf,300.,r,h2);
    float3 rc=h2?haze(shade(p2+rf*t2,t2+tw,rf),t2+tw*.5,p2,rf):skyR(rf); float3 deep=(PLACE==2?float3(.030,.085,.105):float3(.030,.062,.090))*(amb()*1.1+sunc()*.05); 
    if(MOOD==0&&TIME!=1){ float3 hv=normalize(normalize(SUNS[TIME])-rd); rc+=sunc()*pow(clamp(dot(n,hv),0.,1.),420.)*2.2; }
    c=mix(deep,rc,F); c=haze(c,min(tw,400.)*.6,ro,rd); }
  else if(hit) c=haze(shade(ro+rd*t,t,rd),t,ro,rd); else return;
  o[g.y*u.x+g.x]+=float4(min(c,float3(8))*.92,1);
#endif
}
