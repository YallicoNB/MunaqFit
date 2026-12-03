import { writeFileSync, mkdirSync } from 'node:fs';

const staging=process.argv.includes('--staging')||process.env.MUNAQFIT_ENV==='staging'||process.env.VERCEL_ENV==='preview';
const apiUrl=(process.env.MUNAQFIT_API_URL??'').replace(/\/$/,'');
if(staging&&!apiUrl)throw new Error('Staging requiere MUNAQFIT_API_URL. No se usara la API de produccion.');
if(apiUrl){
  const url=new URL(apiUrl);
  if(url.protocol!=='https:'&&!['localhost','127.0.0.1'].includes(url.hostname))throw new Error('La API debe utilizar HTTPS.');
  if(url.username||url.password||url.search||url.hash||url.pathname!=='/api')throw new Error('Indica solo el origen publico de la API y /api, sin secretos.');
  if(staging&&url.hostname==='munaqfit-backend.onrender.com')throw new Error('Staging no puede utilizar la API de produccion.');
}
mkdirSync(new URL('../public/',import.meta.url),{recursive:true});
writeFileSync(new URL('../public/configuracion.js',import.meta.url),`window.MUNAQFIT_CONFIG=${JSON.stringify({apiUrl,entorno:staging?'staging':'default'})};\n`);
