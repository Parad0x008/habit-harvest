import fs from 'node:fs';
const icons=JSON.parse(fs.readFileSync('native/lucide.json','utf8'));
const out='.tools/glyphs/res/drawable';
fs.mkdirSync(out,{recursive:true});
for(const [id,paths] of Object.entries(icons)){
  if(!/^[a-z0-9_]+$/.test(id))throw Error(id);
  const nodes=paths.map(d=>'<path android:strokeWidth="1.85" android:strokeLineJoin="round" android:strokeLineCap="round" android:strokeColor="#ffffff" android:pathData="'+d+'"/>').join('');
  fs.writeFileSync(out+'/ic_lc_'+id+'.xml','<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'+nodes+'</vector>');
}
fs.writeFileSync('native/assets/icons.txt',Object.keys(icons).join('\n'));
