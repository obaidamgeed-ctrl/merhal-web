self.addEventListener('install',()=>self.skipWaiting());
self.addEventListener('push',e=>{let d={};try{d=e.data.json()}catch(x){}
 e.waitUntil(self.registration.showNotification(d.title||'مرحال',{body:d.body||'',data:d.url||'./',dir:'rtl',lang:'ar',vibrate:[300,150,300,150,300],requireInteraction:true,tag:d.tag||d.url,renotify:true}))});
self.addEventListener('notificationclick',e=>{e.notification.close();const url=e.notification.data;
 e.waitUntil(clients.matchAll({type:'window',includeUncontrolled:true}).then(list=>{const w=list.find(c=>c.url.split(/[?#]/)[0]===url);return w?w.focus():clients.openWindow(url)}))});
/* keep libraries, fonts and pictures on the phone: show the saved copy at once, refresh it quietly */
self.addEventListener('fetch',e=>{const r=e.request,u=new URL(r.url);if(r.method!=='GET')return;
 const lib=/^(cdn\.jsdelivr\.net|fonts\.googleapis\.com|fonts\.gstatic\.com)$/.test(u.hostname),mine=u.origin===location.origin&&/\.(png|json)$/.test(u.pathname);
 if(!lib&&!mine)return;
 e.respondWith(caches.open('merhal-1').then(async c=>{const hit=await c.match(r),net=fetch(r).then(x=>{if(x.ok||x.type==='opaque')c.put(r,x.clone());return x});
  if(hit){e.waitUntil(net.catch(()=>{}));return hit}return net}))});
