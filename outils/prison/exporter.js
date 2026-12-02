// Fait tourner le code du decor de rendu2.html (sans le dessin 3D) et sauve les blocs : monde.bin + monde.json
const fs = require("fs");
const html = fs.readFileSync(__dirname + "/rendu2.html", "utf8");
let js = html.slice(html.indexOf("<script>") + 8);
js = js.slice(0, js.indexOf("// ================= LE MAILLAGE"));
const ctx = new Proxy({}, { get: (t, k) => k === "createRadialGradient" ? () => ({ addColorStop() {} }) : (typeof k === "string" ? (() => {}) : undefined), set: () => true });
global.location = { hash: "#vue=0" };
global.document = { createElement: () => ({ width: 0, height: 0, getContext: () => ctx }) };
const fin = `
const M=80,MX=SX+2*M,MZ=SZ+M,HM=new Int16Array(MX*MZ);
for(let gz=-M;gz<SZ;gz++)for(let gx=-M;gx<SX+M;gx++){if(gx>=0&&gx<SX&&gz>=0)continue;const loin=Math.max(-gx,gx-SX+1,-gz,0);let h=falaise(gx,gz);
 if(h<=MER+2){if(gz<-10)h=60+fbm(gx,gz)*50+Math.min(loin,200)*.4;else h=0}
 if(h>0){h+=(loin*.22+vn(gx/40,gz/40)*70*Math.min(1,loin/80))*Math.max(0,Math.min(1,(545-gz)/160));if(h<=MER+2)h=0}
 HM[(gz+M)*MX+gx+M]=Math.round(h)}
fs.writeFileSync(__dirname+"/monde.bin",G);fs.writeFileSync(__dirname+"/marge.bin",Buffer.from(HM.buffer));fs.writeFileSync(__dirname+"/hauteurs.bin",Buffer.from(HT.buffer));
fs.writeFileSync(__dirname+"/monde.json",JSON.stringify({SX,SY,SZ,MER,CX,M,MX,MZ,BL,PETITS,
 SITES:SITES.map(m=>({l:m.l,w:m.w,d:m.d,x0:m.x0,z0:m.z0,L:m.L,zone:m.zone})),ARENE,AFK,COUR,SPAWN:{x:CX,y:46,z:545},CORINDON:{x:CX,y:46,z:534}}));
console.log("ok",SX,SY,SZ,"blocs",BL.length,"petits",PETITS.length,"mines",SITES.length);
}`;
eval(js + fin);
